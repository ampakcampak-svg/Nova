package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NovaRepository(private val db: FirebaseFirestore) {
    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your NOVA workspace.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private inline fun <reified T> observeSubcollection(
        collection: String,
        orderField: String = "updatedAt",
        direction: Query.Direction = Query.Direction.DESCENDING
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/$collection"
        emitAll(
            userDoc(uid).collection(collection)
                .orderBy(orderField, direction)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProjects(): Flow<List<Project>> = observeSubcollection("projects")
    fun observeTasks(): Flow<List<TaskItem>> = observeSubcollection("tasks")
    fun observeWorkflows(): Flow<List<Workflow>> = observeSubcollection("workflows", "createdAt", Query.Direction.ASCENDING)
    fun observeJobs(): Flow<List<JobRecord>> = observeSubcollection("jobs", "createdAt", Query.Direction.DESCENDING)
    fun observeChatMessages(): Flow<List<ChatMessage>> = observeSubcollection("chatMessages", "createdAt", Query.Direction.ASCENDING)
    fun observeIntegrations(): Flow<List<IntegrationConfig>> = observeSubcollection("integrations", "createdAt", Query.Direction.ASCENDING)
    fun observeAutomationPlans(): Flow<List<AutomationPlanRecord>> = observeSubcollection("automationPlans", "updatedAt", Query.Direction.DESCENDING)
    fun observeOutputAssets(): Flow<List<OutputAssetRecord>> = observeSubcollection("outputAssets", "createdAt", Query.Direction.DESCENDING)

    suspend fun ensurePhase1Defaults(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            // Seed clearly labeled demo workflows only if empty
            val wfSnap = userDoc(uid).collection("workflows").limit(1).get().await()
            if (wfSnap.isEmpty) {
                val demoWorkflows = listOf(
                    Triple("wf_script_beat", "Script → Shotlist", "VIDEO") to "DEMO: Breaks a video outline into camera beats and lighting notes.",
                    Triple("wf_yt_packaging", "Title & Hook Lab", "YOUTUBE") to "DEMO: Drafts high-retention hook variations and metadata checklist.",
                    Triple("wf_release_notes", "APK Changelog Builder", "APP_DEV") to "DEMO: Summarizes sprint tasks into structured release notes.",
                    Triple("wf_daily_digest", "Creator Daily Brief", "SYSTEM") to "DEMO: Aggregates active projects and overdue tasks for review."
                )
                demoWorkflows.forEach { (meta, desc) ->
                    userDoc(uid).collection("workflows").document(meta.first).set(
                        mapOf(
                            "userId" to uid,
                            "name" to meta.second,
                            "description" to desc,
                            "category" to meta.third,
                            "status" to WorkflowStatus.READY.name,
                            "demoMode" to true,
                            "runCount" to 0L,
                            "lastRunLabel" to "Never run",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            // Seed honest DISCONNECTED integration slots (never pretending external services are connected)
            val intSnap = userDoc(uid).collection("integrations").limit(1).get().await()
            if (intSnap.isEmpty) {
                IntegrationProvider.entries.forEach { provider ->
                    val id = provider.name.lowercase(Locale.ROOT)
                    userDoc(uid).collection("integrations").document(id).set(
                        mapOf(
                            "userId" to uid,
                            "provider" to provider.name,
                            "displayName" to provider.displayName,
                            "status" to IntegrationStatus.DISCONNECTED.name,
                            "endpointHint" to "",
                            "statusMessage" to "Not connected. Secret credentials stay server-side in Phase 2.",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/defaults")
            Result.failure(e)
        }
    }

    // --- PROJECTS CRUD ---
    suspend fun createProject(
        title: String,
        description: String,
        category: ProjectCategory,
        status: ProjectStatus = ProjectStatus.ACTIVE,
        progress: Int = 0,
        tags: List<String> = emptyList()
    ): Result<String> {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Project title is required."))
        val cleanDesc = description.trim().take(500)
        val cleanTags = tags.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(8)
        val cleanProgress = progress.coerceIn(0, 100).toLong()
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("projects").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "category" to category.name,
                    "status" to status.name,
                    "progress" to cleanProgress,
                    "tags" to cleanTags,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logJobInternal(
                uid = uid,
                title = "Project Created: $cleanTitle",
                source = JobSource.PROJECT,
                status = JobStatus.COMPLETED,
                summary = "Created ${category.label} project (${status.label}).",
                projectId = ref.id,
                durationMs = 120L,
                demoRun = false
            )
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProject(
        projectId: String,
        title: String,
        description: String,
        category: ProjectCategory,
        status: ProjectStatus,
        progress: Int,
        tags: List<String>
    ): Result<Unit> {
        val cleanTitle = title.trim().take(120)
        if (projectId.isBlank() || cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Valid project ID and title required."))
        }
        val cleanTags = tags.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(8)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("projects").document(projectId)
            path = ref.path
            ref.update(
                mapOf(
                    "title" to cleanTitle,
                    "description" to description.trim().take(500),
                    "category" to category.name,
                    "status" to status.name,
                    "progress" to progress.coerceIn(0, 100).toLong(),
                    "tags" to cleanTags,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setProjectStatus(projectId: String, status: ProjectStatus, progress: Int? = null): Result<Unit> {
        if (projectId.isBlank()) return Result.failure(IllegalArgumentException("Invalid project ID."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("projects").document(projectId)
            path = ref.path
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (progress != null) updates["progress"] = progress.coerceIn(0, 100).toLong()
            ref.update(updates).await()
            logJobInternal(
                uid = uid,
                title = "Project ${status.label}",
                source = JobSource.PROJECT,
                status = JobStatus.COMPLETED,
                summary = "Updated lifecycle status to ${status.label}.",
                projectId = projectId,
                durationMs = 80L,
                demoRun = false
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String, title: String): Result<Unit> {
        if (projectId.isBlank()) return Result.failure(IllegalArgumentException("Invalid project ID."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("projects").document(projectId)
            path = ref.path
            ref.delete().await()
            logJobInternal(
                uid = uid,
                title = "Project Deleted: ${title.take(100)}",
                source = JobSource.PROJECT,
                status = JobStatus.COMPLETED,
                summary = "Removed project record permanently from workspace.",
                projectId = "",
                durationMs = 60L,
                demoRun = false
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- TASKS CRUD ---
    suspend fun createTask(
        title: String,
        projectId: String = "",
        priority: TaskPriority = TaskPriority.MEDIUM
    ): Result<String> {
        val cleanTitle = title.trim().take(140)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Task title is required."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("tasks").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "projectId" to projectId.take(128),
                    "title" to cleanTitle,
                    "priority" to priority.name,
                    "status" to TaskStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logJobInternal(
                uid = uid,
                title = "Task Queued: $cleanTitle",
                source = JobSource.PROJECT,
                status = JobStatus.COMPLETED,
                summary = "Added ${priority.label} priority task.",
                projectId = projectId.take(128),
                durationMs = 50L,
                demoRun = false
            )
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskStatus(task: TaskItem): Result<Unit> {
        val next = if (task.status == TaskStatus.COMPLETED.name) TaskStatus.PENDING else TaskStatus.COMPLETED
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("tasks").document(task.id)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to next.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        if (taskId.isBlank()) return Result.failure(IllegalArgumentException("Invalid task ID."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("tasks").document(taskId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- AUTOMATION WORKFLOWS (DEMO MODE IN PHASE 1) ---
    suspend fun runDemoWorkflow(workflow: Workflow): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/workflows/${workflow.id}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("workflows").document(workflow.id)
            path = ref.path

            ref.update(
                mapOf(
                    "status" to WorkflowStatus.RUNNING.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val startMs = System.currentTimeMillis()
            delay(850L)
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(350L)
            val stamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

            ref.update(
                mapOf(
                    "status" to WorkflowStatus.READY.name,
                    "runCount" to (workflow.runCount + 1L).coerceAtMost(100000L),
                    "lastRunLabel" to "Demo run at $stamp",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logJobInternal(
                uid = uid,
                title = "Demo Run: ${workflow.name}",
                source = JobSource.AUTOMATION,
                status = JobStatus.COMPLETED,
                summary = "Simulated Phase 1 workflow (${workflow.category}). No external API called.",
                projectId = "",
                durationMs = elapsedMs,
                demoRun = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            runCatching {
                userDoc(auth.currentUser?.uid ?: return@runCatching)
                    .collection("workflows").document(workflow.id)
                    .update(mapOf("status" to WorkflowStatus.READY.name, "updatedAt" to FieldValue.serverTimestamp()))
                    .await()
            }
            throw e
        } catch (e: Exception) {
            val uid = auth.currentUser?.uid
            if (uid != null) {
                runCatching {
                    userDoc(uid).collection("workflows").document(workflow.id)
                        .update(
                            mapOf(
                                "status" to WorkflowStatus.ERROR.name,
                                "lastRunLabel" to "Failed — retry",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    logJobInternal(
                        uid = uid,
                        title = "Demo Run Failed: ${workflow.name}",
                        source = JobSource.AUTOMATION,
                        status = JobStatus.FAILED,
                        summary = (e.localizedMessage ?: "Workflow run failed and recovered from RUNNING.").take(380),
                        projectId = "",
                        durationMs = 0L,
                        demoRun = true
                    )
                }
            }
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleWorkflowPause(workflow: Workflow): Result<Unit> {
        val next = if (workflow.status == WorkflowStatus.PAUSED.name) WorkflowStatus.READY else WorkflowStatus.PAUSED
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/workflows/${workflow.id}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("workflows").document(workflow.id)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to next.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- JOB HISTORY ---
    suspend fun logJob(
        title: String,
        source: JobSource,
        status: JobStatus,
        summary: String,
        projectId: String = "",
        durationMs: Long = 0L,
        demoRun: Boolean = false
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val id = logJobInternal(uid, title, source, status, summary, projectId, durationMs, demoRun)
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid ?: "unauthenticated"}/jobs")
            Result.failure(e)
        }
    }

    private suspend fun logJobInternal(
        uid: String,
        title: String,
        source: JobSource,
        status: JobStatus,
        summary: String,
        projectId: String,
        durationMs: Long,
        demoRun: Boolean
    ): String {
        val ref = userDoc(uid).collection("jobs").document()
        ref.set(
            mapOf(
                "userId" to uid,
                "title" to title.trim().take(140).ifEmpty { "NOVA Job" },
                "source" to source.name,
                "status" to status.name,
                "summary" to summary.trim().take(400),
                "projectId" to projectId.take(128),
                "durationMs" to durationMs.coerceIn(0L, 86400000L),
                "demoRun" to demoRun,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        return ref.id
    }

    suspend fun updateJobStatus(
        jobId: String,
        status: JobStatus,
        summary: String,
        durationMs: Long = 0L
    ): Result<Unit> {
        if (jobId.isBlank()) return Result.failure(IllegalArgumentException("Invalid job ID."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/jobs/$jobId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("jobs").document(jobId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to status.name,
                    "summary" to summary.trim().take(400),
                    "durationMs" to durationMs.coerceIn(0L, 86400000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteJob(jobId: String): Result<Unit> {
        if (jobId.isBlank()) return Result.failure(IllegalArgumentException("Invalid job ID."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/jobs/$jobId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("jobs").document(jobId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- AI CHAT MESSAGES ---
    suspend fun saveChatMessage(
        role: String,
        content: String,
        projectId: String = "",
        projectName: String = "",
        suggestedActionType: ActionType = ActionType.NONE,
        suggestedActionTitle: String = "",
        suggestedActionDetail: String = "",
        actionStatus: ActionStatus = ActionStatus.NONE
    ): Result<String> {
        val cleanContent = content.trim().take(4000)
        if (cleanContent.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatMessages"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("chatMessages").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "role" to role,
                    "content" to cleanContent,
                    "projectId" to projectId.take(128),
                    "projectName" to projectName.take(120),
                    "suggestedActionType" to suggestedActionType.name,
                    "suggestedActionTitle" to suggestedActionTitle.trim().take(160),
                    "suggestedActionDetail" to suggestedActionDetail.trim().take(400),
                    "actionStatus" to actionStatus.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically transitions a chat action from PENDING_CONFIRM -> CONFIRMED inside a Firestore
     * transaction so concurrent taps or multi-device requests can execute at most once.
     */
    suspend fun claimChatAction(messageId: String): Result<Boolean> {
        if (messageId.isBlank()) return Result.failure(IllegalArgumentException("Invalid message ID."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatMessages/$messageId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("chatMessages").document(messageId)
            path = ref.path
            val claimed = db.runTransaction { tx ->
                val snap = tx.get(ref)
                val current = snap.getString("actionStatus").orEmpty()
                if (current != ActionStatus.PENDING_CONFIRM.name) {
                    false
                } else {
                    tx.update(
                        ref,
                        mapOf(
                            "actionStatus" to ActionStatus.CONFIRMED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    true
                }
            }.await()
            Result.success(claimed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveChatAction(messageId: String, status: ActionStatus): Result<Unit> {
        if (messageId.isBlank() || (status != ActionStatus.CONFIRMED && status != ActionStatus.DISMISSED)) {
            return Result.failure(IllegalArgumentException("Invalid action resolution."))
        }
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatMessages/$messageId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("chatMessages").document(messageId)
            path = ref.path
            ref.update(
                mapOf(
                    "actionStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(messageIds: List<String>): Result<Unit> {
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("chatMessages")
            messageIds.forEach { id ->
                if (id.isNotBlank()) col.document(id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatMessages")
            Result.failure(e)
        }
    }

    // --- INTEGRATIONS (NON-SECRET METADATA ONLY) ---
    suspend fun updateIntegration(
        integration: IntegrationConfig,
        endpointHint: String,
        newStatus: IntegrationStatus,
        statusMessage: String
    ): Result<Unit> {
        val docId = integration.id.ifBlank { integration.provider.lowercase(Locale.ROOT) }
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/integrations/$docId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("integrations").document(docId)
            path = ref.path
            ref.update(
                mapOf(
                    "displayName" to integration.displayName.take(80).ifEmpty { integration.provider },
                    "status" to newStatus.name,
                    "endpointHint" to endpointHint.trim().take(200),
                    "statusMessage" to statusMessage.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logJobInternal(
                uid = uid,
                title = "Integration Check: ${integration.displayName}",
                source = JobSource.SETTINGS,
                status = if (newStatus == IntegrationStatus.ERROR) JobStatus.FAILED else JobStatus.COMPLETED,
                summary = statusMessage.take(380),
                projectId = "",
                durationMs = 240L,
                demoRun = false
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- AUTOMATION PLANS (PERSISTENT, APPROVAL-GATED) ---
    suspend fun createAutomationPlan(
        command: String,
        summary: String,
        freeTierEligible: Boolean,
        estimatedResources: String,
        unavailableDependencies: String,
        stepsJson: String
    ): Result<String> {
        val cleanCmd = command.trim().take(1200)
        if (cleanCmd.isEmpty()) return Result.failure(IllegalArgumentException("Command cannot be empty."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/automationPlans"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("automationPlans").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "command" to cleanCmd,
                    "summary" to summary.trim().take(400).ifEmpty { "Structured workflow plan" },
                    "status" to PlanStatus.DRAFT.name,
                    "freeTierEligible" to freeTierEligible,
                    "estimatedResources" to estimatedResources.trim().take(240),
                    "unavailableDependencies" to unavailableDependencies.trim().take(400),
                    "stepsJson" to stepsJson.take(8000).ifBlank { "[]" },
                    "executionLog" to "Plan created as DRAFT. Awaiting explicit approval.",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logJobInternal(
                uid = uid,
                title = "Plan Drafted: ${summary.take(60)}",
                source = JobSource.AUTOMATION,
                status = JobStatus.PENDING,
                summary = "Structured automation plan saved for review before execution.",
                projectId = "",
                durationMs = 0L,
                demoRun = false
            )
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveAutomationPlan(planId: String): Result<Boolean> {
        if (planId.isBlank()) return Result.failure(IllegalArgumentException("Invalid plan ID."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/automationPlans/$planId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("automationPlans").document(planId)
            path = ref.path
            val approved = db.runTransaction { tx ->
                val snap = tx.get(ref)
                val current = snap.getString("status").orEmpty()
                if (current != PlanStatus.DRAFT.name && current != PlanStatus.FAILED.name) {
                    false
                } else {
                    val prevLog = snap.getString("executionLog").orEmpty()
                    val stamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                    tx.update(
                        ref,
                        mapOf(
                            "status" to PlanStatus.APPROVED.name,
                            "executionLog" to "$prevLog\n[$stamp] Approved by user.".takeLast(2000),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    true
                }
            }.await()
            Result.success(approved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAutomationPlanStatus(
        planId: String,
        status: PlanStatus,
        stepsJson: String? = null,
        logLine: String? = null
    ): Result<Unit> {
        if (planId.isBlank()) return Result.failure(IllegalArgumentException("Invalid plan ID."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/automationPlans/$planId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("automationPlans").document(planId)
            path = ref.path
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val prevLog = snap.getString("executionLog").orEmpty()
                val stamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                val nextLog = if (!logLine.isNullOrBlank()) {
                    "$prevLog\n[$stamp] $logLine".takeLast(2000)
                } else prevLog
                val updates = mutableMapOf<String, Any>(
                    "status" to status.name,
                    "executionLog" to nextLog,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (stepsJson != null) updates["stepsJson"] = stepsJson.take(8000)
                tx.update(ref, updates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAutomationPlan(planId: String): Result<Unit> {
        if (planId.isBlank()) return Result.failure(IllegalArgumentException("Invalid plan ID."))
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/automationPlans/$planId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("automationPlans").document(planId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
