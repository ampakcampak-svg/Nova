package com.example.ai

enum class AiProviderId(
    val wireId: String,
    val displayName: String,
    val tierLabel: String,
    val keyPrefixHint: String,
    val quotaSummary: String
) {
    GEMINI_FREE(
        wireId = "gemini",
        displayName = "Google Gemini API",
        tierLabel = "FREE TIER",
        keyPrefixHint = "AIza…",
        quotaSummary = "Rate-limited Google AI Studio free tier. Quotas vary by model and day; not unlimited."
    ),
    GROQ_FREE(
        wireId = "groq",
        displayName = "Groq",
        tierLabel = "FREE DEV TIER",
        keyPrefixHint = "gsk_…",
        quotaSummary = "Developer free tier with per-minute & daily token limits. Stops cleanly on HTTP 429."
    ),
    OPENROUTER_FREE(
        wireId = "openrouter",
        displayName = "OpenRouter",
        tierLabel = ":FREE ONLY",
        keyPrefixHint = "sk-or-…",
        quotaSummary = "Strictly restricted to zero-cost :free models ($0 prompt & $0 completion). Paid fallback blocked."
    );

    companion object {
        fun fromWireId(raw: String): AiProviderId? =
            entries.firstOrNull { it.wireId.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
    }
}

enum class AiRoutingMode(val label: String) {
    AUTO_FREE_ONLY("Auto (Free Only)"),
    MANUAL("Manual")
}

enum class ProviderConnectionStatus(val label: String) {
    DISCONNECTED("DISCONNECTED"),
    CONNECTED("CONNECTED"),
    QUOTA_EXHAUSTED("QUOTA EXHAUSTED"),
    ERROR("ERROR")
}

enum class ZeroCostTaskType(val label: String, val systemHint: String) {
    CHAT("Chat", "Respond concisely as NOVA Creator OS copilot."),
    SCRIPT_GENERATION("Script", "Write a tight, structured creator video script with hook, body beats, and CTA."),
    STORYBOARDING("Storyboard", "Produce a numbered visual storyboard with framing, motion, and caption cues."),
    SUMMARIZATION("Summary", "Summarize cleanly into concise key bullets and next actions."),
    PROJECT_PLANNING("Plan", "Create a realistic milestone plan with clear mobile-friendly steps."),
    CODING_ASSIST("Code", "Provide clean, safe, minimal code guidance without unsafe shell execution."),
    YOUTUBE_METADATA("YT SEO", "Generate 3 retention titles, a short description outline, and 8 relevant tags."),
    WORKFLOW_PLANNING("Workflow", "Design a clear step-by-step automation workflow blueprint.")
}

data class FreeModelEntry(
    val id: String,
    val provider: AiProviderId,
    val displayName: String,
    val freeVerified: Boolean,
    val promptPriceUsd: Double = 0.0,
    val completionPriceUsd: Double = 0.0,
    val note: String = ""
)

data class AiProviderState(
    val provider: AiProviderId,
    val status: ProviderConnectionStatus = ProviderConnectionStatus.DISCONNECTED,
    val hasServerKey: Boolean = false,
    val selectedModelId: String = FreeEligibilityGuard.defaultModelFor(provider),
    val availableModels: List<FreeModelEntry> = FreeEligibilityGuard.verifiedModelsFor(provider),
    val requestsCount: Int = 0,
    val lastError: String = "",
    val lastCheckedLabel: String = "Never tested",
    val quotaInfo: String = provider.quotaSummary
)

data class AiUsageStats(
    val totalRequests: Int = 0,
    val successfulRequests: Int = 0,
    val quotaExhaustedHits: Int = 0,
    val failedRequests: Int = 0,
    val fallbacksTriggered: Int = 0
)

data class AiErrorRecord(
    val id: String,
    val provider: AiProviderId,
    val modelId: String,
    val reason: String,
    val timestampLabel: String,
    val quotaExhausted: Boolean = false
)

data class FreeAiResult(
    val text: String,
    val provider: AiProviderId,
    val modelId: String,
    val fallbackUsed: Boolean,
    val quotaInfo: String
)

sealed interface FreeAiResponse {
    data class Success(val result: FreeAiResult) : FreeAiResponse
    data class QuotaExhausted(val message: String, val provider: AiProviderId? = null) : FreeAiResponse
    data class Unavailable(val message: String, val gatewayOffline: Boolean = false) : FreeAiResponse
    data class Error(val message: String, val provider: AiProviderId? = null) : FreeAiResponse
}
