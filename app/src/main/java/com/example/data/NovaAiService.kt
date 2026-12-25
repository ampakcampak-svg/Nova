package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "NovaAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ParsedAiReply(
    val message: String,
    val actionType: ActionType = ActionType.NONE,
    val actionTitle: String = "",
    val actionDetail: String = ""
)

class NovaAiService {

    private val systemPrompt = content {
        text(
            """
            You are NOVA, the built-in AI command copilot inside NOVA Creator OS (Phase 1).
            Help creators plan video productions, YouTube scripts/hooks, app sprints, tasks, and automation workflows.
            Be concise, tactical, and direct for a mobile screen.
            Never claim external services (OpenAI, n8n, cloud storage, YouTube upload API) are connected yet.
            Video rendering and external publishing are scheduled for Phase 2.

            When the user explicitly asks to create a project, add a task, or log a job/plan item,
            append ONE optional action block at the very end using this exact format:
            [[ACTION:CREATE_PROJECT|Short Title|Brief description]]
            or
            [[ACTION:CREATE_TASK|Short Task Title|Priority or context detail]]
            or
            [[ACTION:LOG_JOB|Short Job Title|Brief summary]]
            Do not add an [[ACTION:...]] block for general Q&A.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamReply(
        prompt: String,
        selectedProject: Project?,
        historyMessages: List<ChatMessage>,
        taskType: com.example.ai.ZeroCostTaskType = com.example.ai.ZeroCostTaskType.CHAT,
        onStreamingText: (String) -> Unit
    ): ParsedAiReply {
        val safePrompt = com.example.ai.FreeEligibilityGuard.redactSecretsFromPrompt(prompt)
        val sdkHistory: List<Content> = historyMessages.takeLast(10).map { msg ->
            val role = if (msg.role == "USER") "user" else "model"
            content(role) { text(com.example.ai.FreeEligibilityGuard.redactSecretsFromPrompt(msg.content)) }
        }

        val taskLine = "Capability Mode: ${taskType.label} — ${taskType.systemHint}\n"
        val contextualPrompt = if (selectedProject != null) {
            "${taskLine}Selected Project Context: \"${selectedProject.title}\" (Category: ${selectedProject.category}, Status: ${selectedProject.status}, Progress: ${selectedProject.progress}%). ${selectedProject.description}\n\nUser request: $safePrompt"
        } else {
            "$taskLine$safePrompt"
        }

        val fullText = runWithFallback { model ->
            val chat = model.startChat(history = sdkHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(contextualPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamingText(com.example.ai.AutomationPlanEngine.stripTagsForStreaming(buffer.toString()))
                }
            }
            buffer.toString()
        }

        return com.example.ai.AutomationPlanEngine.parseActionProposal(fullText)
    }
}
