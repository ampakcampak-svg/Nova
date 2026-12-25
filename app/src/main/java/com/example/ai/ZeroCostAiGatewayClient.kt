package com.example.ai

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Client adapter for the separate server-side Zero-Cost AI Gateway (`/api/ai/` endpoints).
 *
 * Security safeguards:
 * - Never stores API keys in frontend state, local storage, Firestore, or logs.
 * - Sends user API keys ONLY over HTTPS to the authenticated server endpoint for AES-256-GCM encryption at rest.
 * - Attaches Firebase ID token (`Authorization: Bearer`) to every request.
 * - Blocks insecure `http://`, loopback, private, and cloud metadata endpoints.
 * - Redacts secret patterns from prompts prior to transmission.
 * - Never simulates connected providers or fabricates AI replies when offline.
 */
class ZeroCostAiGatewayClient(
    private val configuredBaseUrl: String = ""
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun validatedBaseUrl(): String? {
        val raw = configuredBaseUrl.trim().trimEnd('/')
        if (raw.isEmpty()) return null
        return try {
            val uri = URI(raw)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            if (scheme != "https" || host.isBlank()) return null
            if (host == "localhost" || host == "127.0.0.1" || host.startsWith("169.254.") ||
                host.startsWith("10.") || host.startsWith("192.168.")
            ) {
                return null
            }
            raw
        } catch (_: Exception) {
            null
        }
    }

    fun isConfigured(): Boolean = validatedBaseUrl() != null

    val missingConfigMessage: String =
        "Server AI Gateway is not configured (set NOVA_AI_BACKEND_URL or HYPERFRAMES_RENDER_URL in AI Studio Secrets). API keys are never stored on device."

    private suspend fun idToken(): String? = runCatching {
        Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
    }.getOrNull()

    suspend fun fetchProviders(): Result<Triple<List<AiProviderState>, AiUsageStats, List<AiErrorRecord>>> =
        withContext(Dispatchers.IO) {
            val base = validatedBaseUrl() ?: return@withContext Result.failure(IllegalStateException(missingConfigMessage))
            val token = idToken() ?: return@withContext Result.failure(IllegalStateException("Sign in with Google required."))
            val req = Request.Builder()
                .url("$base/api/ai/providers")
                .header("Authorization", "Bearer $token")
                .get()
                .build()

            runCatching {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error(parseErrorMessage(body, resp.code))
                    }
                    val root = JSONObject(body)
                    val providersJson = root.optJSONArray("providers") ?: JSONArray()
                    val states = AiProviderId.entries.map { id ->
                        val found = (0 until providersJson.length())
                            .map { providersJson.getJSONObject(it) }
                            .firstOrNull { AiProviderId.fromWireId(it.optString("provider")) == id }
                        if (found == null) {
                            AiProviderState(provider = id)
                        } else {
                            val status = when (found.optString("status").uppercase(Locale.ROOT)) {
                                "CONNECTED" -> ProviderConnectionStatus.CONNECTED
                                "QUOTA_EXHAUSTED" -> ProviderConnectionStatus.QUOTA_EXHAUSTED
                                "ERROR" -> ProviderConnectionStatus.ERROR
                                else -> ProviderConnectionStatus.DISCONNECTED
                            }
                            val selected = found.optString("selectedModelId")
                                .takeIf { FreeEligibilityGuard.verifyModelEligibility(id, it) is FreeEligibilityGuard.EligibilityDecision.Allowed }
                                ?: FreeEligibilityGuard.defaultModelFor(id)
                            AiProviderState(
                                provider = id,
                                status = status,
                                hasServerKey = found.optBoolean("hasKey", false),
                                selectedModelId = selected,
                                requestsCount = found.optInt("requestsCount", 0),
                                lastError = found.optString("lastError").take(220),
                                lastCheckedLabel = found.optString("lastCheckedLabel", "Never tested").take(60),
                                quotaInfo = found.optString("quotaInfo").ifBlank { id.quotaSummary }.take(220)
                            )
                        }
                    }
                    val u = root.optJSONObject("usage") ?: JSONObject()
                    val usage = AiUsageStats(
                        totalRequests = u.optInt("totalRequests", 0),
                        successfulRequests = u.optInt("successfulRequests", 0),
                        quotaExhaustedHits = u.optInt("quotaExhaustedHits", 0),
                        failedRequests = u.optInt("failedRequests", 0),
                        fallbacksTriggered = u.optInt("fallbacksTriggered", 0)
                    )
                    val errsJson = root.optJSONArray("errors") ?: JSONArray()
                    val errors = (0 until errsJson.length()).mapNotNull { idx ->
                        val obj = errsJson.optJSONObject(idx) ?: return@mapNotNull null
                        val prov = AiProviderId.fromWireId(obj.optString("provider")) ?: return@mapNotNull null
                        AiErrorRecord(
                            id = obj.optString("id", "err_$idx"),
                            provider = prov,
                            modelId = obj.optString("modelId"),
                            reason = obj.optString("reason").take(200),
                            timestampLabel = obj.optString("timestampLabel").take(40),
                            quotaExhausted = obj.optBoolean("quotaExhausted", false)
                        )
                    }
                    Triple(states, usage, errors)
                }
            }
        }

    suspend fun saveServerKey(provider: AiProviderId, apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val base = validatedBaseUrl() ?: return@withContext Result.failure(IllegalStateException(missingConfigMessage))
        val cleanKey = apiKey.trim()
        if (cleanKey.length < 10 || cleanKey.length > 256) {
            return@withContext Result.failure(IllegalArgumentException("API key format looks invalid."))
        }
        val token = idToken() ?: return@withContext Result.failure(IllegalStateException("Sign in with Google required."))
        val payload = JSONObject().put("apiKey", cleanKey)
        val req = Request.Builder()
            .url("$base/api/ai/providers/${provider.wireId}/key")
            .header("Authorization", "Bearer $token")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(body, resp.code))
                "Key encrypted and stored on server for ${provider.displayName}."
            }
        }
    }

    suspend fun removeServerKey(provider: AiProviderId): Result<String> = withContext(Dispatchers.IO) {
        val base = validatedBaseUrl() ?: return@withContext Result.failure(IllegalStateException(missingConfigMessage))
        val token = idToken() ?: return@withContext Result.failure(IllegalStateException("Sign in with Google required."))
        val req = Request.Builder()
            .url("$base/api/ai/providers/${provider.wireId}/key")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(body, resp.code))
                "Removed server key for ${provider.displayName}."
            }
        }
    }

    suspend fun testConnection(provider: AiProviderId, modelId: String): Result<Pair<ProviderConnectionStatus, String>> =
        withContext(Dispatchers.IO) {
            when (val check = FreeEligibilityGuard.verifyModelEligibility(provider, modelId)) {
                is FreeEligibilityGuard.EligibilityDecision.Rejected ->
                    return@withContext Result.failure(IllegalArgumentException(check.reason))
                is FreeEligibilityGuard.EligibilityDecision.Allowed -> Unit
            }
            val base = validatedBaseUrl() ?: return@withContext Result.failure(IllegalStateException(missingConfigMessage))
            val token = idToken() ?: return@withContext Result.failure(IllegalStateException("Sign in with Google required."))
            val payload = JSONObject().put("modelId", modelId)
            val req = Request.Builder()
                .url("$base/api/ai/providers/${provider.wireId}/test")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            runCatching {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val status = if (resp.code == 429) ProviderConnectionStatus.QUOTA_EXHAUSTED else ProviderConnectionStatus.ERROR
                        return@withContext Result.success(status to parseErrorMessage(body, resp.code))
                    }
                    val json = JSONObject(body)
                    val status = when (json.optString("status").uppercase(Locale.ROOT)) {
                        "CONNECTED" -> ProviderConnectionStatus.CONNECTED
                        "QUOTA_EXHAUSTED" -> ProviderConnectionStatus.QUOTA_EXHAUSTED
                        else -> ProviderConnectionStatus.ERROR
                    }
                    status to json.optString("message", "Connectivity check completed.").take(220)
                }
            }
        }

    suspend fun generate(
        prompt: String,
        taskType: ZeroCostTaskType,
        routingMode: AiRoutingMode,
        preferredProvider: AiProviderId,
        preferredModelId: String,
        history: List<Pair<String, String>>
    ): FreeAiResponse = withContext(Dispatchers.IO) {
        val base = validatedBaseUrl()
            ?: return@withContext FreeAiResponse.Unavailable(missingConfigMessage, gatewayOffline = true)

        if (routingMode == AiRoutingMode.MANUAL) {
            when (val guard = FreeEligibilityGuard.verifyModelEligibility(preferredProvider, preferredModelId)) {
                is FreeEligibilityGuard.EligibilityDecision.Rejected ->
                    return@withContext FreeAiResponse.Error(guard.reason, preferredProvider)
                is FreeEligibilityGuard.EligibilityDecision.Allowed -> Unit
            }
        }

        val token = idToken()
            ?: return@withContext FreeAiResponse.Unavailable("Sign in with Google before running AI requests.")

        val safePrompt = FreeEligibilityGuard.redactSecretsFromPrompt(prompt).take(4000)
        val historyJson = JSONArray()
        history.takeLast(8).forEach { (role, text) ->
            historyJson.put(
                JSONObject()
                    .put("role", role)
                    .put("content", FreeEligibilityGuard.redactSecretsFromPrompt(text).take(1200))
            )
        }

        val payload = JSONObject()
            .put("prompt", safePrompt)
            .put("taskType", taskType.name)
            .put("systemHint", taskType.systemHint)
            .put("routingMode", routingMode.name)
            .put("provider", preferredProvider.wireId)
            .put("modelId", preferredModelId)
            .put("allowPaidFallback", false) // Hardcoded zero-cost lock
            .put("history", historyJson)

        val req = Request.Builder()
            .url("$base/api/ai/generate")
            .header("Authorization", "Bearer $token")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 429) {
                    return@withContext FreeAiResponse.QuotaExhausted(
                        message = parseErrorMessage(body, resp.code)
                    )
                }
                if (resp.code == 503) {
                    return@withContext FreeAiResponse.Unavailable(
                        message = parseErrorMessage(body, resp.code),
                        gatewayOffline = false
                    )
                }
                if (!resp.isSuccessful) {
                    return@withContext FreeAiResponse.Error(parseErrorMessage(body, resp.code))
                }
                val json = JSONObject(body)
                val usedProv = AiProviderId.fromWireId(json.optString("provider")) ?: preferredProvider
                FreeAiResponse.Success(
                    FreeAiResult(
                        text = json.optString("text"),
                        provider = usedProv,
                        modelId = json.optString("modelId", preferredModelId),
                        fallbackUsed = json.optBoolean("fallbackUsed", false),
                        quotaInfo = json.optString("quotaInfo").take(200)
                    )
                )
            }
        }.getOrElse { err ->
            FreeAiResponse.Unavailable(
                message = "Could not reach zero-cost AI gateway: ${err.localizedMessage ?: "network error"}",
                gatewayOffline = true
            )
        }
    }

    private fun parseErrorMessage(body: String, code: Int): String =
        runCatching { JSONObject(body).optString("error") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.take(220)
            ?: "Server returned HTTP $code."
}
