package com.example.ai

/**
 * Strict zero-spending gatekeeper.
 *
 * Enforces:
 * - Only explicitly allowlisted free-tier models are permitted.
 * - OpenRouter models MUST end with `:free` AND have $0 prompt & $0 completion pricing.
 * - Paid-only / billing-required / unknown models are always rejected.
 * - Secrets matching known API key patterns are redacted before leaving the app or entering prompts.
 * - Automatic fallback chains only ever include verified free models.
 */
object FreeEligibilityGuard {

    private val VERIFIED_FREE_MODELS: List<FreeModelEntry> = listOf(
        // Google Gemini API Free Tier
        FreeModelEntry(
            id = "gemini-2.5-flash",
            provider = AiProviderId.GEMINI_FREE,
            displayName = "Gemini 2.5 Flash (Free)",
            freeVerified = true,
            note = "Balanced speed & reasoning within free tier quota"
        ),
        FreeModelEntry(
            id = "gemini-2.5-flash-lite",
            provider = AiProviderId.GEMINI_FREE,
            displayName = "Gemini 2.5 Flash-Lite (Free)",
            freeVerified = true,
            note = "Fast, lightweight free tier fallback"
        ),
        FreeModelEntry(
            id = "gemini-2.0-flash",
            provider = AiProviderId.GEMINI_FREE,
            displayName = "Gemini 2.0 Flash (Free)",
            freeVerified = true,
            note = "General free-tier text & coding tasks"
        ),

        // Groq Free Developer Tier
        FreeModelEntry(
            id = "llama-3.3-70b-versatile",
            provider = AiProviderId.GROQ_FREE,
            displayName = "Llama 3.3 70B Versatile",
            freeVerified = true,
            note = "Strong planning, scripting & coding on Groq free tier"
        ),
        FreeModelEntry(
            id = "llama-3.1-8b-instant",
            provider = AiProviderId.GROQ_FREE,
            displayName = "Llama 3.1 8B Instant",
            freeVerified = true,
            note = "Ultra-fast low-quota fallback"
        ),
        FreeModelEntry(
            id = "mixtral-8x7b-32768",
            provider = AiProviderId.GROQ_FREE,
            displayName = "Mixtral 8x7B 32k",
            freeVerified = true,
            note = "Long-context summarization on free dev tier"
        ),
        FreeModelEntry(
            id = "gemma2-9b-it",
            provider = AiProviderId.GROQ_FREE,
            displayName = "Gemma 2 9B IT",
            freeVerified = true,
            note = "Compact general-purpose instruction model"
        ),

        // OpenRouter :free Models Only
        FreeModelEntry(
            id = "meta-llama/llama-3.3-70b-instruct:free",
            provider = AiProviderId.OPENROUTER_FREE,
            displayName = "Llama 3.3 70B Instruct (:free)",
            freeVerified = true,
            note = "Verified zero-cost OpenRouter endpoint"
        ),
        FreeModelEntry(
            id = "google/gemma-2-9b-it:free",
            provider = AiProviderId.OPENROUTER_FREE,
            displayName = "Gemma 2 9B IT (:free)",
            freeVerified = true,
            note = "Verified zero-cost OpenRouter endpoint"
        ),
        FreeModelEntry(
            id = "mistralai/mistral-7b-instruct:free",
            provider = AiProviderId.OPENROUTER_FREE,
            displayName = "Mistral 7B Instruct (:free)",
            freeVerified = true,
            note = "Verified zero-cost OpenRouter endpoint"
        ),
        FreeModelEntry(
            id = "qwen/qwen-2.5-7b-instruct:free",
            provider = AiProviderId.OPENROUTER_FREE,
            displayName = "Qwen 2.5 7B Instruct (:free)",
            freeVerified = true,
            note = "Verified zero-cost OpenRouter endpoint"
        ),
        FreeModelEntry(
            id = "deepseek/deepseek-r1-distill-llama-70b:free",
            provider = AiProviderId.OPENROUTER_FREE,
            displayName = "DeepSeek R1 Distill 70B (:free)",
            freeVerified = true,
            note = "Verified zero-cost reasoning endpoint"
        )
    )

    private val BLOCKED_PAID_KEYWORDS = listOf(
        "veo", "imagen", "ultra", "o1-pro", "o3-pro", "gpt-4o", "claude-3-opus", "claude-3.5-sonnet"
    )

    private val SECRET_PATTERNS = listOf(
        Regex("AIza[0-9A-Za-z_\\-]{20,}"),
        Regex("gsk_[0-9A-Za-z]{20,}"),
        Regex("sk-or-[0-9A-Za-z\\-_]{20,}"),
        Regex("sk-[0-9A-Za-z]{20,}"),
        Regex("(?i)bearer\\s+[0-9A-Za-z._\\-]{20,}")
    )

    fun verifiedModelsFor(provider: AiProviderId): List<FreeModelEntry> =
        VERIFIED_FREE_MODELS.filter { it.provider == provider }

    fun defaultModelFor(provider: AiProviderId): String =
        verifiedModelsFor(provider).first().id

    sealed interface EligibilityDecision {
        data class Allowed(val entry: FreeModelEntry) : EligibilityDecision
        data class Rejected(val reason: String) : EligibilityDecision
    }

    /**
     * Strictly verifies whether a provider/model pair is eligible for zero-cost execution.
     */
    fun verifyModelEligibility(
        provider: AiProviderId,
        modelId: String,
        promptPriceUsd: Double = 0.0,
        completionPriceUsd: Double = 0.0
    ): EligibilityDecision {
        val cleanId = modelId.trim()
        if (cleanId.isEmpty()) {
            return EligibilityDecision.Rejected("Model ID is empty.")
        }
        val lower = cleanId.lowercase()
        if (BLOCKED_PAID_KEYWORDS.any { it in lower }) {
            return EligibilityDecision.Rejected("Blocked: '$cleanId' matches a paid-tier model pattern.")
        }
        if (promptPriceUsd > 0.0 || completionPriceUsd > 0.0) {
            return EligibilityDecision.Rejected(
                "Blocked: '$cleanId' reports non-zero pricing (prompt=$promptPriceUsd, completion=$completionPriceUsd)."
            )
        }
        if (provider == AiProviderId.OPENROUTER_FREE && !lower.endsWith(":free")) {
            return EligibilityDecision.Rejected(
                "Blocked: OpenRouter model '$cleanId' lacks the mandatory ':free' suffix."
            )
        }
        val allowlisted = VERIFIED_FREE_MODELS.firstOrNull {
            it.provider == provider && it.id.equals(cleanId, ignoreCase = true)
        } ?: return EligibilityDecision.Rejected(
            "Blocked: '$cleanId' is not explicitly verified as free for ${provider.displayName}."
        )

        if (!allowlisted.freeVerified) {
            return EligibilityDecision.Rejected("Blocked: '$cleanId' is not marked free-verified.")
        }
        return EligibilityDecision.Allowed(allowlisted)
    }

    /**
     * Builds a strictly free-only fallback chain based on routing mode and provider health.
     * Paid, unverified, disconnected (without server key), or quota-exhausted providers are excluded.
     */
    fun buildFallbackChain(
        routingMode: AiRoutingMode,
        manualProvider: AiProviderId,
        providers: List<AiProviderState>
    ): List<Pair<AiProviderId, String>> {
        val candidates = if (routingMode == AiRoutingMode.MANUAL) {
            providers.filter { it.provider == manualProvider }
        } else {
            providers.sortedBy {
                when (it.status) {
                    ProviderConnectionStatus.CONNECTED -> 0
                    ProviderConnectionStatus.DISCONNECTED -> 1
                    ProviderConnectionStatus.ERROR -> 2
                    ProviderConnectionStatus.QUOTA_EXHAUSTED -> 3
                }
            }
        }

        return candidates.mapNotNull { state ->
            if (!state.hasServerKey) return@mapNotNull null
            if (state.status == ProviderConnectionStatus.QUOTA_EXHAUSTED) return@mapNotNull null
            when (verifyModelEligibility(state.provider, state.selectedModelId)) {
                is EligibilityDecision.Allowed -> state.provider to state.selectedModelId
                is EligibilityDecision.Rejected -> null
            }
        }
    }

    /**
     * Strips accidental API keys/tokens from text before sending prompts to any AI model or logs.
     */
    fun redactSecretsFromPrompt(text: String): String {
        var sanitized = text
        SECRET_PATTERNS.forEach { regex ->
            sanitized = regex.replace(sanitized, "[REDACTED_SECRET]")
        }
        return sanitized
    }
}
