package com.example

import com.example.ai.AiProviderId
import com.example.ai.AiProviderState
import com.example.ai.AiRoutingMode
import com.example.ai.FreeAiResponse
import com.example.ai.FreeEligibilityGuard
import com.example.ai.FreeEligibilityGuard.EligibilityDecision
import com.example.ai.ProviderConnectionStatus
import com.example.ai.ZeroCostAiGatewayClient
import com.example.ai.ZeroCostTaskType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZeroCostAiUnitTest {

    @Test
    fun allThreeProvidersExposeVerifiedFreeAllowlists() {
        val gemini = FreeEligibilityGuard.verifiedModelsFor(AiProviderId.GEMINI_FREE)
        val groq = FreeEligibilityGuard.verifiedModelsFor(AiProviderId.GROQ_FREE)
        val openRouter = FreeEligibilityGuard.verifiedModelsFor(AiProviderId.OPENROUTER_FREE)

        assertTrue(gemini.isNotEmpty() && gemini.all { it.freeVerified })
        assertTrue(groq.isNotEmpty() && groq.all { it.freeVerified })
        assertTrue(openRouter.isNotEmpty() && openRouter.all { it.freeVerified && it.id.endsWith(":free") })
    }

    @Test
    fun verifyModelEligibilityAllowsKnownFreeModels() {
        assertTrue(
            FreeEligibilityGuard.verifyModelEligibility(AiProviderId.GEMINI_FREE, "gemini-2.5-flash")
                is EligibilityDecision.Allowed
        )
        assertTrue(
            FreeEligibilityGuard.verifyModelEligibility(AiProviderId.GROQ_FREE, "llama-3.3-70b-versatile")
                is EligibilityDecision.Allowed
        )
        assertTrue(
            FreeEligibilityGuard.verifyModelEligibility(
                AiProviderId.OPENROUTER_FREE,
                "meta-llama/llama-3.3-70b-instruct:free",
                promptPriceUsd = 0.0,
                completionPriceUsd = 0.0
            ) is EligibilityDecision.Allowed
        )
    }

    @Test
    fun verifyModelEligibilityRejectsPaidAndUnverifiedModels() {
        val cases = listOf(
            Triple(AiProviderId.GEMINI_FREE, "gemini-ultra", 0.0 to 0.0),
            Triple(AiProviderId.GEMINI_FREE, "veo-3-generate", 0.0 to 0.0),
            Triple(AiProviderId.GEMINI_FREE, "imagen-3.0-generate", 0.0 to 0.0),
            Triple(AiProviderId.GEMINI_FREE, "", 0.0 to 0.0),
            Triple(AiProviderId.GROQ_FREE, "gpt-4o", 0.0 to 0.0),
            Triple(AiProviderId.GROQ_FREE, "unknown-experimental-model", 0.0 to 0.0),
            Triple(AiProviderId.OPENROUTER_FREE, "meta-llama/llama-3.3-70b-instruct", 0.0 to 0.0),
            Triple(
                AiProviderId.OPENROUTER_FREE,
                "meta-llama/llama-3.3-70b-instruct:free",
                0.0005 to 0.0
            ),
            Triple(
                AiProviderId.OPENROUTER_FREE,
                "meta-llama/llama-3.3-70b-instruct:free",
                0.0 to 0.0012
            ),
            Triple(AiProviderId.OPENROUTER_FREE, "anthropic/claude-3.5-sonnet", 0.0 to 0.0)
        )

        cases.forEach { (provider, modelId, pricing) ->
            val decision = FreeEligibilityGuard.verifyModelEligibility(
                provider = provider,
                modelId = modelId,
                promptPriceUsd = pricing.first,
                completionPriceUsd = pricing.second
            )
            assertTrue(
                "Expected rejection for $provider / $modelId / $pricing",
                decision is EligibilityDecision.Rejected
            )
        }
    }

    @Test
    fun redactSecretsStripsKnownApiKeyAndTokenPatterns() {
        val raw = buildString {
            append("Gemini=").append("AIzaSyDUMMY1234567890ABCDEFGHIJKLMN ")
            append("Groq=").append("gsk_DUMMY1234567890ABCDEFGHIJKLMN ")
            append("OR=").append("sk-or-v1-DUMMY1234567890ABCDEFGHIJKLMN ")
            append("OAI=").append("sk-DUMMY1234567890ABCDEFGHIJKLMN ")
            append("Auth=").append("Bearer eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.payload")
        }

        val redacted = FreeEligibilityGuard.redactSecretsFromPrompt(raw)
        assertFalse(redacted.contains("AIzaSy"))
        assertFalse(redacted.contains("gsk_DUMMY"))
        assertFalse(redacted.contains("sk-or-v1-"))
        assertFalse(redacted.contains("sk-DUMMY"))
        assertFalse(redacted.contains("eyJhbGciOiJSUzI1NiIs"))
        assertTrue(redacted.contains("[REDACTED_SECRET]"))
    }

    @Test
    fun buildFallbackChainAutoExcludesNoKeyQuotaExhaustedAndInvalidModels() {
        val states = listOf(
            AiProviderState(
                provider = AiProviderId.GEMINI_FREE,
                status = ProviderConnectionStatus.QUOTA_EXHAUSTED,
                hasServerKey = true,
                selectedModelId = "gemini-2.5-flash"
            ),
            AiProviderState(
                provider = AiProviderId.GROQ_FREE,
                status = ProviderConnectionStatus.DISCONNECTED,
                hasServerKey = false,
                selectedModelId = "llama-3.3-70b-versatile"
            ),
            AiProviderState(
                provider = AiProviderId.OPENROUTER_FREE,
                status = ProviderConnectionStatus.CONNECTED,
                hasServerKey = true,
                selectedModelId = "meta-llama/llama-3.3-70b-instruct:free"
            )
        )

        val chain = FreeEligibilityGuard.buildFallbackChain(
            routingMode = AiRoutingMode.AUTO_FREE_ONLY,
            manualProvider = AiProviderId.GEMINI_FREE,
            providers = states
        )

        assertEquals(
            listOf(AiProviderId.OPENROUTER_FREE to "meta-llama/llama-3.3-70b-instruct:free"),
            chain
        )

        val tampered = states.map {
            if (it.provider == AiProviderId.OPENROUTER_FREE) {
                it.copy(selectedModelId = "meta-llama/llama-3.3-70b-instruct")
            } else it
        }
        val emptyChain = FreeEligibilityGuard.buildFallbackChain(
            routingMode = AiRoutingMode.AUTO_FREE_ONLY,
            manualProvider = AiProviderId.GEMINI_FREE,
            providers = tampered
        )
        assertTrue(emptyChain.isEmpty())
    }

    @Test
    fun buildFallbackChainManualModeNeverFallsBackToAnotherProvider() {
        val states = listOf(
            AiProviderState(
                provider = AiProviderId.GEMINI_FREE,
                status = ProviderConnectionStatus.QUOTA_EXHAUSTED,
                hasServerKey = true,
                selectedModelId = "gemini-2.5-flash"
            ),
            AiProviderState(
                provider = AiProviderId.GROQ_FREE,
                status = ProviderConnectionStatus.CONNECTED,
                hasServerKey = true,
                selectedModelId = "llama-3.3-70b-versatile"
            )
        )

        val chain = FreeEligibilityGuard.buildFallbackChain(
            routingMode = AiRoutingMode.MANUAL,
            manualProvider = AiProviderId.GEMINI_FREE,
            providers = states
        )
        assertTrue(chain.isEmpty())
    }

    @Test
    fun gatewayClientRejectsInsecureAndPrivateUrls() {
        val blockedUrls = listOf(
            "",
            "http://example.com",
            "https://localhost:8080",
            "https://127.0.0.1:8443",
            "https://169.254.169.254",
            "https://10.0.0.5",
            "https://192.168.1.20",
            "not-a-valid-url"
        )
        blockedUrls.forEach { url ->
            assertFalse("Expected URL rejected: $url", ZeroCostAiGatewayClient(url).isConfigured())
        }
        assertTrue(ZeroCostAiGatewayClient("https://nova-gateway.example.com").isConfigured())
    }

    @Test
    fun gatewayClientReturnsUnavailableHonestlyWhenUnconfigured() = runBlocking {
        val client = ZeroCostAiGatewayClient("")
        val response = client.generate(
            prompt = "Plan my creator sprint",
            taskType = ZeroCostTaskType.PROJECT_PLANNING,
            routingMode = AiRoutingMode.AUTO_FREE_ONLY,
            preferredProvider = AiProviderId.GEMINI_FREE,
            preferredModelId = "gemini-2.5-flash",
            history = emptyList()
        )
        assertTrue(response is FreeAiResponse.Unavailable)
        assertTrue((response as FreeAiResponse.Unavailable).gatewayOffline)
    }
}
