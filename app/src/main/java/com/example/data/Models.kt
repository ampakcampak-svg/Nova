package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProjectCategory(val label: String) {
    VIDEO("Video"),
    YOUTUBE("YouTube"),
    APP_DEV("App Dev"),
    AUTOMATION("Automation"),
    GENERAL("General");

    companion object {
        fun safeParse(raw: String): ProjectCategory =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class ProjectStatus(val label: String) {
    ACTIVE("Active"),
    PENDING("Pending"),
    COMPLETED("Completed"),
    ARCHIVED("Archived");

    companion object {
        fun safeParse(raw: String): ProjectStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class TaskPriority(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High");

    companion object {
        fun safeParse(raw: String): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class TaskStatus(val label: String) {
    PENDING("Pending"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed");

    companion object {
        fun safeParse(raw: String): TaskStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class WorkflowStatus(val label: String) {
    IDLE("Idle"),
    RUNNING("Running"),
    READY("Ready"),
    ERROR("Error"),
    PAUSED("Paused");

    companion object {
        fun safeParse(raw: String): WorkflowStatus =
            entries.firstOrNull { it.name == raw } ?: READY
    }
}

enum class JobSource(val label: String) {
    AI_COMMAND("AI Command"),
    AUTOMATION("Automation"),
    PROJECT("Project"),
    VIDEO_STUDIO("Video Studio"),
    YOUTUBE_STUDIO("YouTube Studio"),
    APP_DEV("App Dev"),
    SETTINGS("Settings");

    companion object {
        fun safeParse(raw: String): JobSource =
            entries.firstOrNull { it.name == raw } ?: PROJECT
    }
}

enum class JobStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Running"),
    COMPLETED("Completed"),
    FAILED("Failed");

    companion object {
        fun safeParse(raw: String): JobStatus =
            entries.firstOrNull { it.name == raw } ?: COMPLETED
    }
}

enum class IntegrationProvider(val displayName: String, val subtitle: String, val hintPlaceholder: String) {
    OPENAI("OpenAI", "External LLM routing & batch prompts", "https://api.openai.com/v1"),
    N8N("n8n", "Self-hosted workflow webhooks", "https://n8n.yourdomain.com/webhook"),
    STORAGE("Cloud Storage", "S3 / GCS / R2 media asset bucket", "s3://nova-creator-assets"),
    YOUTUBE("YouTube Data API", "Channel analytics & upload staging", "@YourChannelHandle");

    companion object {
        fun safeParse(raw: String): IntegrationProvider =
            entries.firstOrNull { it.name == raw } ?: OPENAI
    }
}

enum class IntegrationStatus(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTED("Connected"),
    ERROR("Error");

    companion object {
        fun safeParse(raw: String): IntegrationStatus =
            entries.firstOrNull { it.name == raw } ?: DISCONNECTED
    }
}

enum class ActionType {
    NONE, CREATE_PROJECT, CREATE_TASK, LOG_JOB;

    companion object {
        fun safeParse(raw: String): ActionType =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class ActionStatus {
    NONE, PENDING_CONFIRM, CONFIRMED, DISMISSED;

    companion object {
        fun safeParse(raw: String): ActionStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

@Keep
@IgnoreExtraProperties
data class Project(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = ProjectCategory.GENERAL.name,
    val status: String = ProjectStatus.ACTIVE.name,
    val progress: Long = 0L,
    val tags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val priority: String = TaskPriority.MEDIUM.name,
    val status: String = TaskStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Workflow(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = "SYSTEM",
    val status: String = WorkflowStatus.READY.name,
    val demoMode: Boolean = true,
    val runCount: Long = 0L,
    val lastRunLabel: String = "Never run",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class JobRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val source: String = JobSource.PROJECT.name,
    val status: String = JobStatus.COMPLETED.name,
    val summary: String = "",
    val projectId: String = "",
    val durationMs: Long = 0L,
    val demoRun: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val content: String = "",
    val projectId: String = "",
    val projectName: String = "",
    val suggestedActionType: String = ActionType.NONE.name,
    val suggestedActionTitle: String = "",
    val suggestedActionDetail: String = "",
    val actionStatus: String = ActionStatus.NONE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IntegrationConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val provider: String = IntegrationProvider.OPENAI.name,
    val displayName: String = "",
    val status: String = IntegrationStatus.DISCONNECTED.name,
    val endpointHint: String = "",
    val statusMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class PlanStatus(val label: String) {
    DRAFT("Draft"),
    APPROVED("Approved"),
    EXECUTING("Executing"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    companion object {
        fun safeParse(raw: String): PlanStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

@Keep
@IgnoreExtraProperties
data class AutomationPlanRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val command: String = "",
    val summary: String = "",
    val status: String = PlanStatus.DRAFT.name,
    val freeTierEligible: Boolean = true,
    val estimatedResources: String = "",
    val unavailableDependencies: String = "",
    val stepsJson: String = "[]",
    val executionLog: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OutputAssetRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val jobId: String = "",
    val fileName: String = "",
    val contentType: String = "",
    val sizeBytes: Long = 0L,
    val storageProvider: String = "NONE",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
