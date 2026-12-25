package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.ai.ActionExecutionGuard
import com.example.ai.AiErrorRecord
import com.example.ai.AiProviderId
import com.example.ai.AiProviderState
import com.example.ai.AiRoutingMode
import com.example.ai.AiUsageStats
import com.example.ai.AutomationPlanEngine
import com.example.ai.AutomationTool
import com.example.ai.BackendHealthSnapshot
import com.example.ai.FreeAiResponse
import com.example.ai.FreeEligibilityGuard
import com.example.ai.NovaBackendClient
import com.example.ai.PlanStepStatus
import com.example.ai.ProviderConnectionStatus
import com.example.ai.ZeroCostAiGatewayClient
import com.example.ai.ZeroCostTaskType
import com.example.core.NetworkMonitor
import com.example.data.ActionStatus
import com.example.data.ActionType
import com.example.data.AutomationPlanRecord
import com.example.data.ChatMessage
import com.example.data.IntegrationConfig
import com.example.data.IntegrationStatus
import com.example.data.JobRecord
import com.example.data.JobSource
import com.example.data.JobStatus
import com.example.data.NovaAiService
import com.example.data.NovaRepository
import com.example.data.OutputAssetRecord
import com.example.data.PlanStatus
import com.example.data.Project
import com.example.data.ProjectCategory
import com.example.data.ProjectStatus
import com.example.data.TaskItem
import com.example.data.TaskPriority
import com.example.data.UiState
import com.example.data.Workflow
import com.example.video.HyperFramesComposition
import com.example.video.HyperFramesRenderAdapter
import com.example.video.RenderAdapterResult
import com.example.video.RenderJobState
import com.example.video.RenderJobStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "NovaViewModel"

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Thinking : AiStreamState
    data class Streaming(val partialText: String) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

class NovaViewModel(
    private val repository: NovaRepository,
    private val aiService: NovaAiService,
    networkMonitor: NetworkMonitor
) : ViewModel() {

    private fun <T> Flow<List<T>>.toUiStateFlow(label: String): StateFlow<UiState<List<T>>> =
        this.map<List<T>, UiState<List<T>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.message ?: "Failed to load $label."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val isOnline: StateFlow<Boolean> = networkMonitor.observeIsOnline()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val projectsState: StateFlow<UiState<List<Project>>> =
        repository.observeProjects().toUiStateFlow("projects")

    val tasksState: StateFlow<UiState<List<TaskItem>>> =
        repository.observeTasks().toUiStateFlow("tasks")

    val workflowsState: StateFlow<UiState<List<Workflow>>> =
        repository.observeWorkflows().toUiStateFlow("workflows")

    val jobsState: StateFlow<UiState<List<JobRecord>>> =
        repository.observeJobs().toUiStateFlow("job history")

    val chatMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        repository.observeChatMessages().toUiStateFlow("conversation history")

    val integrationsState: StateFlow<UiState<List<IntegrationConfig>>> =
        repository.observeIntegrations().toUiStateFlow("integrations")

    val automationPlansState: StateFlow<UiState<List<AutomationPlanRecord>>> =
        repository.observeAutomationPlans().toUiStateFlow("automation plans")

    val outputAssetsState: StateFlow<UiState<List<OutputAssetRecord>>> =
        repository.observeOutputAssets().toUiStateFlow("output assets")

    val backendClient = NovaBackendClient()

    private val _backendHealth = MutableStateFlow(
        BackendHealthSnapshot(
            backendConfigured = backendClient.isConfigured,
            backendReachable = false,
            checkedAtLabel = if (backendClient.isConfigured) "Pending check" else "Not configured"
        )
    )
    val backendHealth: StateFlow<BackendHealthSnapshot> = _backendHealth.asStateFlow()

    private val _isCheckingHealth = MutableStateFlow(false)
    val isCheckingHealth: StateFlow<Boolean> = _isCheckingHealth.asStateFlow()

    private val _aiStreamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val aiStreamState: StateFlow<AiStreamState> = _aiStreamState.asStateFlow()

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    private val _runningWorkflowIds = MutableStateFlow<Set<String>>(emptySet())
    val runningWorkflowIds: StateFlow<Set<String>> = _runningWorkflowIds.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val renderBackendUrl: String = runCatching {
        BuildConfig::class.java.getField("HYPERFRAMES_RENDER_URL").get(null) as? String
    }.getOrNull().orEmpty()

    val hyperFramesAdapter = HyperFramesRenderAdapter(renderBackendUrl)
    private val executionGuard = ActionExecutionGuard()
    private var activeRenderJobRecordId: String = ""

    private val _renderJobState = MutableStateFlow(
        RenderJobState(
            status = if (hyperFramesAdapter.isConfigured()) RenderJobStatus.QUEUED else RenderJobStatus.DISCONNECTED,
            message = if (hyperFramesAdapter.isConfigured()) {
                "Cloud render endpoint configured. Ready to submit MP4 jobs."
            } else {
                "No rendering backend URL configured (HYPERFRAMES_RENDER_URL is empty). Local preview is active; MP4 export requires the separate /render-server host."
            }
        )
    )
    val renderJobState: StateFlow<RenderJobState> = _renderJobState.asStateFlow()

    // --- ZERO-COST AI PROVIDER MANAGEMENT ---
    private val aiBackendUrl: String = runCatching {
        BuildConfig::class.java.getField("NOVA_AI_BACKEND_URL").get(null) as? String
    }.getOrNull().orEmpty().ifBlank { renderBackendUrl }

    val aiGatewayClient = ZeroCostAiGatewayClient(aiBackendUrl)

    private val _aiProviders = MutableStateFlow(AiProviderId.entries.map { AiProviderState(provider = it) })
    val aiProviders: StateFlow<List<AiProviderState>> = _aiProviders.asStateFlow()

    private val _aiRoutingMode = MutableStateFlow(AiRoutingMode.AUTO_FREE_ONLY)
    val aiRoutingMode: StateFlow<AiRoutingMode> = _aiRoutingMode.asStateFlow()

    private val _selectedAiProvider = MutableStateFlow(AiProviderId.GEMINI_FREE)
    val selectedAiProvider: StateFlow<AiProviderId> = _selectedAiProvider.asStateFlow()

    private val _selectedTaskType = MutableStateFlow(ZeroCostTaskType.CHAT)
    val selectedTaskType: StateFlow<ZeroCostTaskType> = _selectedTaskType.asStateFlow()

    private val _aiUsageStats = MutableStateFlow(AiUsageStats())
    val aiUsageStats: StateFlow<AiUsageStats> = _aiUsageStats.asStateFlow()

    private val _aiErrorHistory = MutableStateFlow<List<AiErrorRecord>>(emptyList())
    val aiErrorHistory: StateFlow<List<AiErrorRecord>> = _aiErrorHistory.asStateFlow()

    private val _activeProviderBadge = MutableStateFlow(
        if (aiGatewayClient.isConfigured()) "Zero-Cost Gateway" else "Built-in Gemini (No Key)"
    )
    val activeProviderBadge: StateFlow<String> = _activeProviderBadge.asStateFlow()

    private val _preservedUnsentPrompt = MutableStateFlow<String?>(null)
    val preservedUnsentPrompt: StateFlow<String?> = _preservedUnsentPrompt.asStateFlow()

    private val _testingProvider = MutableStateFlow<AiProviderId?>(null)
    val testingProvider: StateFlow<AiProviderId?> = _testingProvider.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensurePhase1Defaults().onFailure { err ->
                Log.w(TAG, "Defaults initialization skipped/failed: ${err.message}")
            }
        }
        refreshServiceHealth()
    }

    fun selectProjectForAi(projectId: String?) {
        _selectedProjectId.value = projectId
    }

    private fun emitMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    // --- PROJECTS ---
    fun createProject(
        title: String,
        description: String,
        category: ProjectCategory,
        status: ProjectStatus,
        progress: Int,
        tagsRaw: String
    ) {
        val tags = tagsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(8)
        viewModelScope.launch {
            repository.createProject(title, description, category, status, progress, tags)
                .onSuccess { emitMessage("Project created") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to create project") }
        }
    }

    fun updateProject(
        projectId: String,
        title: String,
        description: String,
        category: ProjectCategory,
        status: ProjectStatus,
        progress: Int,
        tagsRaw: String
    ) {
        val tags = tagsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(8)
        viewModelScope.launch {
            repository.updateProject(projectId, title, description, category, status, progress, tags)
                .onSuccess { emitMessage("Project updated") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to update project") }
        }
    }

    fun archiveProject(project: Project) {
        val next = if (project.status == ProjectStatus.ARCHIVED.name) ProjectStatus.ACTIVE else ProjectStatus.ARCHIVED
        viewModelScope.launch {
            repository.setProjectStatus(project.id, next)
                .onSuccess { emitMessage(if (next == ProjectStatus.ARCHIVED) "Project archived" else "Project restored") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to update status") }
        }
    }

    fun deleteProject(project: Project) {
        viewModelScope.launch {
            repository.deleteProject(project.id, project.title)
                .onSuccess {
                    if (_selectedProjectId.value == project.id) _selectedProjectId.value = null
                    emitMessage("Project deleted")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to delete project") }
        }
    }

    // --- TASKS ---
    fun addTask(title: String, projectId: String = "", priority: TaskPriority = TaskPriority.MEDIUM) {
        viewModelScope.launch {
            repository.createTask(title, projectId, priority)
                .onSuccess { emitMessage("Task added") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to add task") }
        }
    }

    fun toggleTask(task: TaskItem) {
        viewModelScope.launch {
            repository.toggleTaskStatus(task)
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to toggle task") }
        }
    }

    fun deleteTask(task: TaskItem) {
        viewModelScope.launch {
            repository.deleteTask(task.id)
                .onSuccess { emitMessage("Task removed") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to delete task") }
        }
    }

    // --- AUTOMATION (DEMO WORKFLOWS) ---
    fun runDemoWorkflow(workflow: Workflow) {
        if (workflow.id in _runningWorkflowIds.value) return
        viewModelScope.launch {
            _runningWorkflowIds.value = _runningWorkflowIds.value + workflow.id
            repository.runDemoWorkflow(workflow)
                .onSuccess { emitMessage("Demo workflow finished: ${workflow.name}") }
                .onFailure { emitMessage(it.localizedMessage ?: "Workflow run failed") }
            _runningWorkflowIds.value = _runningWorkflowIds.value - workflow.id
        }
    }

    fun toggleWorkflowPause(workflow: Workflow) {
        viewModelScope.launch {
            repository.toggleWorkflowPause(workflow)
                .onFailure { emitMessage(it.localizedMessage ?: "Could not toggle workflow") }
        }
    }

    // --- LIVE HEALTH & INTEGRATION ADAPTERS ---
    fun refreshServiceHealth() {
        if (_isCheckingHealth.value) return
        viewModelScope.launch {
            _isCheckingHealth.value = true
            try {
                _backendHealth.value = backendClient.fetchHealthSnapshot()
            } finally {
                _isCheckingHealth.value = false
            }
        }
    }

    fun requestYoutubeAuthUrl(onUrlReady: (String) -> Unit) {
        viewModelScope.launch {
            backendClient.requestYoutubeAuthUrl()
                .onSuccess { url -> onUrlReady(url) }
                .onFailure { err -> emitMessage(err.localizedMessage ?: "YouTube OAuth not configured on backend.") }
        }
    }

    // --- NATURAL LANGUAGE AUTOMATION PLANS (PERSISTENT, APPROVAL-GATED) ---
    fun generateStructuredPlan(command: String) {
        val clean = FreeEligibilityGuard.redactSecretsFromPrompt(command.trim())
        if (clean.isEmpty()) return
        val connectedTools = _backendHealth.value.connectedTools
        val structured = AutomationPlanEngine.planFromNaturalLanguageCommand(clean, connectedTools)
        if (structured.hasCycle) {
            emitMessage(structured.cycleError.ifBlank { "Plan contains a dependency cycle and was rejected." })
            return
        }
        viewModelScope.launch {
            repository.createAutomationPlan(
                command = structured.command,
                summary = structured.summary,
                freeTierEligible = structured.freeTierEligible,
                estimatedResources = structured.estimatedResources,
                unavailableDependencies = structured.unavailableDependencies.joinToString(", "),
                stepsJson = AutomationPlanEngine.serializeStepsJson(structured.steps)
            ).onSuccess {
                emitMessage(
                    if (structured.unavailableDependencies.isNotEmpty()) {
                        "Draft saved (${structured.unavailableDependencies.size} disconnected service(s) flagged)"
                    } else {
                        "Structured plan saved as DRAFT for review"
                    }
                )
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Failed to save plan")
            }
        }
    }

    fun approveAndExecutePlan(plan: AutomationPlanRecord) {
        val guardKey = "plan_${plan.id}"
        if (!executionGuard.tryAcquire(guardKey)) return
        viewModelScope.launch {
            try {
                val claim = repository.approveAutomationPlan(plan.id)
                if (claim.getOrNull() != true) {
                    emitMessage("Plan was already processed or cancelled.")
                    return@launch
                }
                repository.updateAutomationPlanStatus(
                    planId = plan.id,
                    status = PlanStatus.EXECUTING,
                    logLine = "Execution started after explicit user approval."
                )

                val steps = AutomationPlanEngine.deserializeStepsJson(plan.stepsJson).toMutableList()
                val connectedTools = _backendHealth.value.connectedTools
                var blockedCount = 0
                var completedCount = 0

                for (i in steps.indices) {
                    val step = steps[i]
                    if (step.tool.isExternal && step.tool !in connectedTools) {
                        steps[i] = step.copy(status = PlanStepStatus.BLOCKED_DISCONNECTED)
                        blockedCount += 1
                        continue
                    }
                    when (step.tool) {
                        AutomationTool.PROJECT_DB -> {
                            val res = repository.createProject(
                                title = plan.summary.take(80),
                                description = "Created from approved automation plan: ${plan.command.take(200)}",
                                category = ProjectCategory.AUTOMATION,
                                status = ProjectStatus.ACTIVE,
                                progress = 0,
                                tags = listOf("auto-plan")
                            )
                            steps[i] = step.copy(status = if (res.isSuccess) PlanStepStatus.COMPLETED else PlanStepStatus.FAILED)
                            if (res.isSuccess) completedCount += 1 else blockedCount += 1
                        }
                        AutomationTool.TASK_DB -> {
                            val res = repository.createTask(step.title, priority = TaskPriority.MEDIUM)
                            steps[i] = step.copy(status = if (res.isSuccess) PlanStepStatus.COMPLETED else PlanStepStatus.FAILED)
                            if (res.isSuccess) completedCount += 1 else blockedCount += 1
                        }
                        AutomationTool.JOB_LOG -> {
                            val res = repository.logJob(
                                title = "Plan Run: ${plan.summary.take(60)}",
                                source = JobSource.AUTOMATION,
                                status = if (blockedCount == 0) JobStatus.COMPLETED else JobStatus.FAILED,
                                summary = "$completedCount completed, $blockedCount blocked/disconnected.",
                                demoRun = false
                            )
                            steps[i] = step.copy(status = if (res.isSuccess) PlanStepStatus.COMPLETED else PlanStepStatus.FAILED)
                            if (res.isSuccess) completedCount += 1 else blockedCount += 1
                        }
                        AutomationTool.N8N_WEBHOOK -> {
                            val idem = ActionExecutionGuard.newIdempotencyKey("n8n", plan.id)
                            val res = backendClient.triggerAllowlistedN8nWebhook("content_pipeline", plan.id, step.id, idem)
                            steps[i] = step.copy(status = if (res.isSuccess) PlanStepStatus.COMPLETED else PlanStepStatus.FAILED)
                            if (res.isSuccess) completedCount += 1 else blockedCount += 1
                        }
                        else -> {
                            steps[i] = step.copy(status = PlanStepStatus.BLOCKED_DISCONNECTED)
                            blockedCount += 1
                        }
                    }
                }

                val finalStatus = if (blockedCount == 0) PlanStatus.COMPLETED else PlanStatus.FAILED
                val summaryLog = if (blockedCount == 0) {
                    "Completed all $completedCount steps."
                } else {
                    "Stopped honestly: $completedCount completed, $blockedCount blocked/disconnected (never faked)."
                }
                repository.updateAutomationPlanStatus(
                    planId = plan.id,
                    status = finalStatus,
                    stepsJson = AutomationPlanEngine.serializeStepsJson(steps),
                    logLine = summaryLog
                )
                emitMessage(summaryLog)
            } finally {
                executionGuard.release(guardKey)
            }
        }
    }

    fun cancelAutomationPlan(plan: AutomationPlanRecord) {
        viewModelScope.launch {
            repository.updateAutomationPlanStatus(
                planId = plan.id,
                status = PlanStatus.CANCELLED,
                logLine = "Cancelled by user."
            ).onSuccess { emitMessage("Plan cancelled") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to cancel plan") }
        }
    }

    fun retryAutomationPlan(plan: AutomationPlanRecord) {
        approveAndExecutePlan(plan)
    }

    fun deleteAutomationPlan(plan: AutomationPlanRecord) {
        viewModelScope.launch {
            repository.deleteAutomationPlan(plan.id)
                .onSuccess { emitMessage("Plan removed") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to delete plan") }
        }
    }

    // --- STUDIO / JOB LOGGING ---
    fun logStudioDraft(source: JobSource, title: String, summary: String, projectId: String = "") {
        viewModelScope.launch {
            repository.logJob(
                title = title,
                source = source,
                status = JobStatus.PENDING,
                summary = summary,
                projectId = projectId,
                durationMs = 0L,
                demoRun = false
            ).onSuccess {
                emitMessage("Saved draft to Job History (Phase 2 ready)")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Failed to save draft")
            }
        }
    }

    fun deleteJob(job: JobRecord) {
        viewModelScope.launch {
            repository.deleteJob(job.id)
                .onSuccess { emitMessage("Job removed") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to delete job") }
        }
    }

    // --- HYPERFRAMES CLOUD RENDERING ADAPTER ---
    fun submitHyperFramesRender(composition: HyperFramesComposition, htmlSource: String) {
        val guardKey = "render_${composition.id}"
        val currentStatus = _renderJobState.value.status
        if (currentStatus == RenderJobStatus.QUEUED && _renderJobState.value.jobId.isNotBlank() ||
            currentStatus == RenderJobStatus.RENDERING ||
            !executionGuard.tryAcquire(guardKey)
        ) {
            emitMessage("Render job already active for this composition.")
            return
        }
        val idempotencyKey = ActionExecutionGuard.newIdempotencyKey("hf", composition.id)
        viewModelScope.launch {
            try {
                _renderJobState.value = _renderJobState.value.copy(
                    status = RenderJobStatus.QUEUED,
                    progressPercent = 0,
                    message = "Contacting HyperFrames render backend…",
                    errorDetail = "",
                    retryable = false
                )
                when (val result = hyperFramesAdapter.submitRenderJob(composition, htmlSource, idempotencyKey)) {
                    is RenderAdapterResult.Unconfigured -> {
                        val jobId = "hf_unconfigured_${System.currentTimeMillis().toString().takeLast(6)}"
                        _renderJobState.value = RenderJobState(
                            jobId = jobId,
                            status = RenderJobStatus.DISCONNECTED,
                            progressPercent = 0,
                            message = "Render NOT executed — cloud backend is not configured yet.",
                            errorDetail = result.requirements.joinToString(" "),
                            retryable = false
                        )
                        activeRenderJobRecordId = ""
                        repository.logJob(
                            title = "HyperFrames Render Blocked: ${composition.title.take(60)}",
                            source = JobSource.VIDEO_STUDIO,
                            status = JobStatus.FAILED,
                            summary = "$jobId · Backend offline (HYPERFRAMES_RENDER_URL missing). Preview ready; MP4 not rendered.",
                            projectId = "",
                            durationMs = 0L,
                            demoRun = false
                        )
                        emitMessage("Render backend offline — see requirements below.")
                    }
                    is RenderAdapterResult.Success -> {
                        _renderJobState.value = result.state
                        repository.logJob(
                            title = "HyperFrames MP4: ${composition.title.take(60)}",
                            source = JobSource.VIDEO_STUDIO,
                            status = when (result.state.status) {
                                RenderJobStatus.COMPLETED -> JobStatus.COMPLETED
                                RenderJobStatus.FAILED -> JobStatus.FAILED
                                RenderJobStatus.RENDERING -> JobStatus.RUNNING
                                else -> JobStatus.PENDING
                            },
                            summary = "${result.state.jobId} · ${result.state.status.label} (${result.state.progressPercent}%)",
                            projectId = "",
                            durationMs = 0L,
                            demoRun = false
                        ).onSuccess { recordId -> activeRenderJobRecordId = recordId }
                        emitMessage("Submitted render job ${result.state.jobId}")
                    }
                    is RenderAdapterResult.Failure -> {
                        _renderJobState.value = RenderJobState(
                            jobId = result.jobId,
                            status = RenderJobStatus.FAILED,
                            progressPercent = 0,
                            message = "Render submission failed",
                            errorDetail = result.message,
                            retryable = result.retryable
                        )
                        repository.logJob(
                            title = "HyperFrames Error: ${composition.title.take(60)}",
                            source = JobSource.VIDEO_STUDIO,
                            status = JobStatus.FAILED,
                            summary = result.message.take(350),
                            projectId = "",
                            durationMs = 0L,
                            demoRun = false
                        ).onSuccess { recordId -> activeRenderJobRecordId = recordId }
                        emitMessage(result.message)
                    }
                }
            } finally {
                executionGuard.release(guardKey)
            }
        }
    }

    fun pollHyperFramesRender(jobId: String) {
        if (jobId.isBlank()) return
        viewModelScope.launch {
            when (val result = hyperFramesAdapter.pollRenderJob(jobId)) {
                is RenderAdapterResult.Success -> {
                    _renderJobState.value = result.state
                    if (activeRenderJobRecordId.isNotBlank()) {
                        val mappedStatus = when (result.state.status) {
                            RenderJobStatus.COMPLETED -> JobStatus.COMPLETED
                            RenderJobStatus.FAILED -> JobStatus.FAILED
                            RenderJobStatus.RENDERING -> JobStatus.RUNNING
                            else -> JobStatus.PENDING
                        }
                        repository.updateJobStatus(
                            jobId = activeRenderJobRecordId,
                            status = mappedStatus,
                            summary = "${result.state.jobId} · ${result.state.status.label} (${result.state.progressPercent}%)" +
                                if (result.state.outputUrl.isNotBlank()) " · Output ready" else ""
                        )
                    }
                }
                is RenderAdapterResult.Failure -> {
                    _renderJobState.value = _renderJobState.value.copy(
                        status = RenderJobStatus.FAILED,
                        errorDetail = result.message,
                        retryable = result.retryable
                    )
                    if (activeRenderJobRecordId.isNotBlank()) {
                        repository.updateJobStatus(
                            jobId = activeRenderJobRecordId,
                            status = JobStatus.FAILED,
                            summary = "$jobId · Poll failed: ${result.message.take(260)}"
                        )
                    }
                }
                is RenderAdapterResult.Unconfigured -> _renderJobState.value = _renderJobState.value.copy(
                    status = RenderJobStatus.DISCONNECTED
                )
            }
        }
    }

    fun retryHyperFramesRender(jobId: String) {
        if (jobId.isBlank()) return
        val guardKey = "retry_$jobId"
        if (!executionGuard.tryAcquire(guardKey)) return
        viewModelScope.launch {
            try {
                when (val result = hyperFramesAdapter.retryRenderJob(jobId)) {
                    is RenderAdapterResult.Success -> {
                        _renderJobState.value = result.state
                        if (activeRenderJobRecordId.isNotBlank()) {
                            repository.updateJobStatus(
                                jobId = activeRenderJobRecordId,
                                status = JobStatus.PENDING,
                                summary = "$jobId · Retry queued (${result.state.progressPercent}%)"
                            )
                        }
                        emitMessage("Retry queued for $jobId")
                    }
                    is RenderAdapterResult.Failure -> {
                        _renderJobState.value = _renderJobState.value.copy(
                            status = RenderJobStatus.FAILED,
                            errorDetail = result.message,
                            retryable = result.retryable
                        )
                        emitMessage(result.message)
                    }
                    is RenderAdapterResult.Unconfigured -> {
                        emitMessage("Configure HYPERFRAMES_RENDER_URL before retrying.")
                    }
                }
            } finally {
                executionGuard.release(guardKey)
            }
        }
    }

    // --- ZERO-COST AI PROVIDER ACTIONS ---
    fun setAiRoutingMode(mode: AiRoutingMode) {
        _aiRoutingMode.value = mode
    }

    fun selectAiProvider(provider: AiProviderId) {
        _selectedAiProvider.value = provider
    }

    fun selectAiTaskType(taskType: ZeroCostTaskType) {
        _selectedTaskType.value = taskType
    }

    fun selectFreeModel(provider: AiProviderId, modelId: String) {
        when (val check = FreeEligibilityGuard.verifyModelEligibility(provider, modelId)) {
            is FreeEligibilityGuard.EligibilityDecision.Rejected -> {
                recordAiError(provider, modelId, check.reason, false)
                emitMessage(check.reason)
            }
            is FreeEligibilityGuard.EligibilityDecision.Allowed -> {
                _aiProviders.value = _aiProviders.value.map {
                    if (it.provider == provider) it.copy(selectedModelId = check.entry.id) else it
                }
                emitMessage("Selected free model: ${check.entry.displayName}")
            }
        }
    }

    fun refreshAiProvidersFromServer() {
        if (!aiGatewayClient.isConfigured()) {
            emitMessage("Server AI gateway offline — configure NOVA_AI_BACKEND_URL or HYPERFRAMES_RENDER_URL.")
            return
        }
        viewModelScope.launch {
            aiGatewayClient.fetchProviders()
                .onSuccess { (states, usage, errors) ->
                    _aiProviders.value = states
                    _aiUsageStats.value = usage
                    _aiErrorHistory.value = errors
                    emitMessage("Synced provider states from server")
                }
                .onFailure { err ->
                    emitMessage(err.localizedMessage ?: "Failed to sync providers")
                }
        }
    }

    fun saveServerApiKey(provider: AiProviderId, rawKey: String) {
        if (!aiGatewayClient.isConfigured()) {
            recordAiError(provider, "", "Server gateway offline; API key was NOT saved on device.", false)
            emitMessage("Gateway offline — key refused so it is never stored on device.")
            return
        }
        viewModelScope.launch {
            aiGatewayClient.saveServerKey(provider, rawKey)
                .onSuccess { msg ->
                    _aiProviders.value = _aiProviders.value.map {
                        if (it.provider == provider) {
                            it.copy(
                                hasServerKey = true,
                                status = ProviderConnectionStatus.DISCONNECTED,
                                lastError = "",
                                lastCheckedLabel = "Key saved (untested)"
                            )
                        } else it
                    }
                    emitMessage(msg)
                }
                .onFailure { err ->
                    recordAiError(provider, "", err.localizedMessage ?: "Key upload failed", false)
                    emitMessage(err.localizedMessage ?: "Failed to save key on server")
                }
        }
    }

    fun removeServerApiKey(provider: AiProviderId) {
        if (!aiGatewayClient.isConfigured()) {
            emitMessage("Server AI gateway offline.")
            return
        }
        viewModelScope.launch {
            aiGatewayClient.removeServerKey(provider)
                .onSuccess { msg ->
                    _aiProviders.value = _aiProviders.value.map {
                        if (it.provider == provider) {
                            it.copy(
                                hasServerKey = false,
                                status = ProviderConnectionStatus.DISCONNECTED,
                                lastError = "",
                                lastCheckedLabel = "Removed"
                            )
                        } else it
                    }
                    emitMessage(msg)
                }
                .onFailure { err ->
                    emitMessage(err.localizedMessage ?: "Failed to remove key")
                }
        }
    }

    fun testAiProvider(provider: AiProviderId) {
        val state = _aiProviders.value.firstOrNull { it.provider == provider } ?: return
        if (!aiGatewayClient.isConfigured()) {
            val msg = "Gateway offline — cannot run live connectivity test without server backend."
            _aiProviders.value = _aiProviders.value.map {
                if (it.provider == provider) it.copy(status = ProviderConnectionStatus.ERROR, lastError = msg, lastCheckedLabel = "Offline") else it
            }
            recordAiError(provider, state.selectedModelId, msg, false)
            emitMessage(msg)
            return
        }
        viewModelScope.launch {
            _testingProvider.value = provider
            aiGatewayClient.testConnection(provider, state.selectedModelId)
                .onSuccess { (status, message) ->
                    _aiProviders.value = _aiProviders.value.map {
                        if (it.provider == provider) {
                            it.copy(
                                status = status,
                                lastError = if (status == ProviderConnectionStatus.CONNECTED) "" else message,
                                lastCheckedLabel = "Just tested"
                            )
                        } else it
                    }
                    if (status != ProviderConnectionStatus.CONNECTED) {
                        recordAiError(provider, state.selectedModelId, message, status == ProviderConnectionStatus.QUOTA_EXHAUSTED)
                    }
                    emitMessage("${provider.displayName}: ${status.label}")
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Connectivity test failed"
                    _aiProviders.value = _aiProviders.value.map {
                        if (it.provider == provider) it.copy(status = ProviderConnectionStatus.ERROR, lastError = msg) else it
                    }
                    recordAiError(provider, state.selectedModelId, msg, false)
                    emitMessage(msg)
                }
            _testingProvider.value = null
        }
    }

    fun clearPreservedUnsentPrompt() {
        _preservedUnsentPrompt.value = null
    }

    private fun recordAiError(provider: AiProviderId, modelId: String, reason: String, quota: Boolean) {
        val stamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        val item = AiErrorRecord(
            id = "err_${System.currentTimeMillis()}",
            provider = provider,
            modelId = modelId,
            reason = reason.take(200),
            timestampLabel = stamp,
            quotaExhausted = quota
        )
        _aiErrorHistory.value = (listOf(item) + _aiErrorHistory.value).take(20)
        _aiUsageStats.value = _aiUsageStats.value.let {
            if (quota) it.copy(quotaExhaustedHits = it.quotaExhaustedHits + 1)
            else it.copy(failedRequests = it.failedRequests + 1)
        }
    }

    // --- AI COMMAND CENTER ---
    fun sendAiMessage(
        prompt: String,
        selectedProject: Project?,
        currentHistory: List<ChatMessage>
    ) {
        val clean = FreeEligibilityGuard.redactSecretsFromPrompt(prompt.trim())
        if (clean.isEmpty() || _aiStreamState.value is AiStreamState.Thinking || _aiStreamState.value is AiStreamState.Streaming) {
            return
        }
        val taskType = _selectedTaskType.value
        val routingMode = _aiRoutingMode.value
        val preferredProvider = _selectedAiProvider.value
        val preferredState = _aiProviders.value.firstOrNull { it.provider == preferredProvider }
        val preferredModel = preferredState?.selectedModelId ?: FreeEligibilityGuard.defaultModelFor(preferredProvider)

        viewModelScope.launch {
            _usageBumpRequest()
            _aiStreamState.value = AiStreamState.Thinking
            val startTime = System.currentTimeMillis()

            // Try separate zero-cost AI gateway first when configured & either manual or server keys exist
            val useExternalGateway = aiGatewayClient.isConfigured() &&
                (routingMode == AiRoutingMode.MANUAL || _aiProviders.value.any { it.hasServerKey })

            if (useExternalGateway) {
                val historyPairs = currentHistory.takeLast(8).map { it.role to it.content }
                when (val resp = aiGatewayClient.generate(
                    prompt = clean,
                    taskType = taskType,
                    routingMode = routingMode,
                    preferredProvider = preferredProvider,
                    preferredModelId = preferredModel,
                    history = historyPairs
                )) {
                    is FreeAiResponse.Success -> {
                        val r = resp.result
                        _preservedUnsentPrompt.value = null
                        _activeProviderBadge.value = "${r.provider.displayName} · ${r.modelId.substringAfterLast('/')}"
                        _aiUsageStats.value = _aiUsageStats.value.let {
                            it.copy(
                                successfulRequests = it.successfulRequests + 1,
                                fallbacksTriggered = it.fallbacksTriggered + if (r.fallbackUsed) 1 else 0
                            )
                        }
                        val parsedReply = AutomationPlanEngine.parseActionProposal(r.text)
                        val hasAction = parsedReply.actionType != ActionType.NONE && parsedReply.actionTitle.isNotBlank()
                        repository.saveChatMessage(
                            role = "USER",
                            content = clean,
                            projectId = selectedProject?.id.orEmpty(),
                            projectName = selectedProject?.title.orEmpty()
                        )
                        repository.saveChatMessage(
                            role = "ASSISTANT",
                            content = parsedReply.message,
                            projectId = selectedProject?.id.orEmpty(),
                            projectName = selectedProject?.title.orEmpty(),
                            suggestedActionType = parsedReply.actionType,
                            suggestedActionTitle = parsedReply.actionTitle,
                            suggestedActionDetail = parsedReply.actionDetail,
                            actionStatus = if (hasAction) ActionStatus.PENDING_CONFIRM else ActionStatus.NONE
                        )
                        repository.logJob(
                            title = "AI (${r.provider.displayName}): ${clean.take(40)}",
                            source = JobSource.AI_COMMAND,
                            status = JobStatus.COMPLETED,
                            summary = "${r.modelId} · ${taskType.label}${if (r.fallbackUsed) " (free fallback)" else ""}${if (hasAction) " · plan ready" else ""}",
                            projectId = selectedProject?.id.orEmpty(),
                            durationMs = (System.currentTimeMillis() - startTime).coerceAtLeast(100L),
                            demoRun = false
                        )
                        _aiStreamState.value = AiStreamState.Idle
                    }
                    is FreeAiResponse.QuotaExhausted -> {
                        _preservedUnsentPrompt.value = clean
                        recordAiError(resp.provider ?: preferredProvider, preferredModel, resp.message, true)
                        _aiStreamState.value = AiStreamState.Error(
                            "${resp.message} Unsent message preserved — retry after quota resets or add another free provider."
                        )
                    }
                    is FreeAiResponse.Unavailable -> {
                        _preservedUnsentPrompt.value = clean
                        recordAiError(preferredProvider, preferredModel, resp.message, false)
                        _aiStreamState.value = AiStreamState.Error(
                            "${resp.message} Unsent message preserved — no paid fallback attempted."
                        )
                    }
                    is FreeAiResponse.Error -> {
                        _preservedUnsentPrompt.value = clean
                        recordAiError(resp.provider ?: preferredProvider, preferredModel, resp.message, false)
                        _aiStreamState.value = AiStreamState.Error(
                            "${resp.message} Unsent message preserved."
                        )
                    }
                }
                return@launch
            }

            // Explicit MANUAL selection without server gateway must stop honestly (no silent switch!)
            if (routingMode == AiRoutingMode.MANUAL) {
                val msg = "${preferredProvider.displayName} is unavailable (server gateway offline or no encrypted server key). Unsent message preserved — no silent fallback."
                _preservedUnsentPrompt.value = clean
                recordAiError(preferredProvider, preferredModel, msg, false)
                _aiStreamState.value = AiStreamState.Error(msg)
                return@launch
            }

            // Built-in zero-key Firebase AI Logic (preserves existing Phase 1 AI Command Center)
            if (!isOnline.value) {
                _preservedUnsentPrompt.value = clean
                _aiStreamState.value = AiStreamState.Error("Offline: unsent message preserved. Retry when back online.")
                return@launch
            }

            repository.saveChatMessage(
                role = "USER",
                content = clean,
                projectId = selectedProject?.id.orEmpty(),
                projectName = selectedProject?.title.orEmpty()
            ).onFailure {
                _preservedUnsentPrompt.value = clean
                emitMessage(it.localizedMessage ?: "Failed to save message")
                _aiStreamState.value = AiStreamState.Idle
                return@launch
            }

            try {
                val reply = aiService.streamReply(
                    prompt = clean,
                    selectedProject = selectedProject,
                    historyMessages = currentHistory,
                    taskType = taskType,
                    onStreamingText = { partial ->
                        if (partial.isNotEmpty()) {
                            _aiStreamState.value = AiStreamState.Streaming(partial)
                        }
                    }
                )
                val duration = (System.currentTimeMillis() - startTime).coerceAtLeast(100L)
                val hasAction = reply.actionType != ActionType.NONE && reply.actionTitle.isNotBlank()
                _preservedUnsentPrompt.value = null
                _activeProviderBadge.value = "Built-in Gemini (Free · No Key)"
                _aiUsageStats.value = _aiUsageStats.value.copy(
                    successfulRequests = _aiUsageStats.value.successfulRequests + 1
                )
                repository.saveChatMessage(
                    role = "ASSISTANT",
                    content = reply.message,
                    projectId = selectedProject?.id.orEmpty(),
                    projectName = selectedProject?.title.orEmpty(),
                    suggestedActionType = reply.actionType,
                    suggestedActionTitle = reply.actionTitle,
                    suggestedActionDetail = reply.actionDetail,
                    actionStatus = if (hasAction) ActionStatus.PENDING_CONFIRM else ActionStatus.NONE
                )
                repository.logJob(
                    title = "AI Command: ${clean.take(48)}",
                    source = JobSource.AI_COMMAND,
                    status = JobStatus.COMPLETED,
                    summary = if (hasAction) "Reply saved with confirmable ${reply.actionType.name} action." else "Reply generated via built-in Firebase AI Logic.",
                    projectId = selectedProject?.id.orEmpty(),
                    durationMs = duration,
                    demoRun = false
                )
                _aiStreamState.value = AiStreamState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                _preservedUnsentPrompt.value = clean
                recordAiError(AiProviderId.GEMINI_FREE, "built-in", "AI request timed out.", false)
                _aiStreamState.value = AiStreamState.Error("AI response timed out. Unsent message preserved — tap Retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                val errMsg = e.localizedMessage ?: "Unable to reach NOVA AI right now."
                val isQuota = errMsg.contains("quota", ignoreCase = true) || errMsg.contains("429")
                _preservedUnsentPrompt.value = clean
                recordAiError(AiProviderId.GEMINI_FREE, "built-in", errMsg, isQuota)
                _aiStreamState.value = AiStreamState.Error("$errMsg Unsent message preserved.")
            }
        }
    }

    private fun _usageBumpRequest() {
        _aiUsageStats.value = _aiUsageStats.value.copy(totalRequests = _aiUsageStats.value.totalRequests + 1)
    }

    fun dismissAiError() {
        if (_aiStreamState.value is AiStreamState.Error) {
            _aiStreamState.value = AiStreamState.Idle
        }
    }

    fun confirmSuggestedAction(message: ChatMessage) {
        if (ActionStatus.safeParse(message.actionStatus) != ActionStatus.PENDING_CONFIRM) {
            return
        }
        val guardKey = "action_${message.id}"
        if (!executionGuard.tryAcquire(guardKey)) {
            return
        }
        val actionType = ActionType.safeParse(message.suggestedActionType)
        viewModelScope.launch {
            try {
                // Atomically claim PENDING_CONFIRM -> CONFIRMED before executing mutation (prevents duplicate execution)
                val claim = repository.claimChatAction(message.id)
                if (claim.isFailure) {
                    emitMessage(claim.exceptionOrNull()?.localizedMessage ?: "Could not lock action for execution")
                    return@launch
                }
                if (claim.getOrNull() != true) {
                    emitMessage("Action was already processed.")
                    return@launch
                }

                val executionResult = when (actionType) {
                    ActionType.CREATE_PROJECT -> repository.createProject(
                        title = message.suggestedActionTitle,
                        description = message.suggestedActionDetail,
                        category = ProjectCategory.GENERAL,
                        status = ProjectStatus.ACTIVE,
                        progress = 0,
                        tags = listOf("ai-created")
                    )
                    ActionType.CREATE_TASK -> repository.createTask(
                        title = message.suggestedActionTitle,
                        projectId = message.projectId,
                        priority = TaskPriority.MEDIUM
                    )
                    ActionType.LOG_JOB -> repository.logJob(
                        title = message.suggestedActionTitle,
                        source = JobSource.AI_COMMAND,
                        status = JobStatus.PENDING,
                        summary = message.suggestedActionDetail,
                        projectId = message.projectId,
                        durationMs = 0L,
                        demoRun = false
                    )
                    ActionType.NONE -> Result.success("")
                }
                executionResult.onSuccess {
                    emitMessage("Action executed & saved")
                }.onFailure { err ->
                    repository.logJob(
                        title = "Action Failed: ${message.suggestedActionTitle.take(60)}",
                        source = JobSource.AI_COMMAND,
                        status = JobStatus.FAILED,
                        summary = (err.localizedMessage ?: "Execution failed after approval lock.").take(350),
                        projectId = message.projectId,
                        durationMs = 0L,
                        demoRun = false
                    )
                    emitMessage(err.localizedMessage ?: "Action failed")
                }
            } finally {
                executionGuard.release(guardKey)
            }
        }
    }

    fun dismissSuggestedAction(message: ChatMessage) {
        if (ActionStatus.safeParse(message.actionStatus) != ActionStatus.PENDING_CONFIRM) return
        val guardKey = "action_${message.id}"
        if (!executionGuard.tryAcquire(guardKey)) return
        viewModelScope.launch {
            try {
                repository.resolveChatAction(message.id, ActionStatus.DISMISSED)
                    .onSuccess { emitMessage("Action dismissed") }
                    .onFailure { emitMessage(it.localizedMessage ?: "Failed to dismiss action") }
            } finally {
                executionGuard.release(guardKey)
            }
        }
    }

    fun clearChat(messages: List<ChatMessage>) {
        viewModelScope.launch {
            repository.clearChatHistory(messages.map { it.id })
                .onSuccess { emitMessage("Conversation history cleared") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to clear chat") }
        }
    }

    // --- SETTINGS INTEGRATIONS (NO SECRETS STORED) ---
    fun saveIntegrationMetadata(
        integration: IntegrationConfig,
        endpointHint: String
    ) {
        val cleanHint = endpointHint.trim()
        val (status, message) = if (cleanHint.isEmpty()) {
            IntegrationStatus.DISCONNECTED to "No endpoint configured. Server-side secret required in Phase 2."
        } else {
            IntegrationStatus.DISCONNECTED to "Endpoint saved ($cleanHint). Awaiting server-side secret provisioning in Phase 2."
        }
        viewModelScope.launch {
            repository.updateIntegration(integration, cleanHint, status, message)
                .onSuccess { emitMessage("${integration.displayName} metadata saved") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to save integration") }
        }
    }

    fun runHonestConnectionCheck(integration: IntegrationConfig, endpointHint: String) {
        val cleanHint = endpointHint.trim()
        val message = if (cleanHint.isEmpty()) {
            "Check failed: no endpoint configured and no server-side API secret attached."
        } else {
            "Connection check returned ERROR: Phase 1 does not attach live external API credentials for ${integration.displayName}."
        }
        viewModelScope.launch {
            repository.updateIntegration(integration, cleanHint, IntegrationStatus.ERROR, message)
                .onSuccess { emitMessage("${integration.displayName}: Error (no live credentials)") }
                .onFailure { emitMessage(it.localizedMessage ?: "Check failed") }
        }
    }

    fun resetIntegrationDisconnected(integration: IntegrationConfig) {
        viewModelScope.launch {
            repository.updateIntegration(
                integration,
                "",
                IntegrationStatus.DISCONNECTED,
                "Disconnected. No secret keys stored on device."
            ).onSuccess { emitMessage("${integration.displayName} reset to Disconnected") }
        }
    }
}
