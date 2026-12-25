package com.example.ai

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

data class ServiceHealthItem(
    val id: String,
    val label: String,
    val status: String,
    val connected: Boolean,
    val detail: String
)

data class BackendHealthSnapshot(
    val backendConfigured: Boolean,
    val backendReachable: Boolean,
    val checkedAtLabel: String = "",
    val services: List<ServiceHealthItem> = defaultDisconnectedServices()
) {
    val connectedTools: Set<AutomationTool>
        get() = buildSet {
            services.forEach { svc ->
                if (!svc.connected) return@forEach
                when (svc.id) {
                    "n8n" -> add(AutomationTool.N8N_WEBHOOK)
                    "renderer" -> add(AutomationTool.HYPERFRAMES_RENDER)
                    "storage" -> add(AutomationTool.CLOUD_STORAGE)
                    "youtube" -> add(AutomationTool.YOUTUBE_UPLOAD)
                }
            }
        }

    companion object {
        fun defaultDisconnectedServices(): List<ServiceHealthItem> = listOf(
            ServiceHealthItem("backend", "NOVA Backend API", "OFFLINE", false, "HYPERFRAMES_RENDER_URL not configured in Secrets."),
            ServiceHealthItem("firestore", "Firestore Admin", "DISCONNECTED", false, "Backend service account not verified."),
            ServiceHealthItem("ai", "Zero-Cost AI Gateway", "DISCONNECTED", false, "Requires ENCRYPTION_MASTER_KEY + Firestore on backend."),
            ServiceHealthItem("renderer", "HyperFrames Renderer", "DISCONNECTED", false, "Requires Cloud Run worker with Chromium + FFmpeg."),
            ServiceHealthItem("n8n", "n8n Webhooks", "DISCONNECTED", false, "Requires N8N_BASE_URL, N8N_WEBHOOK_SECRET & allowlist."),
            ServiceHealthItem("storage", "Cloud Storage", "DISCONNECTED", false, "Requires STORAGE_PROVIDER & STORAGE_BUCKET."),
            ServiceHealthItem("youtube", "YouTube OAuth 2.0", "DISCONNECTED", false, "Requires YOUTUBE_CLIENT_ID, SECRET & REDIRECT_URI.")
        )
    }
}

/**
 * Authenticated HTTPS client for the unified `/render-server` backend.
 * Reads optional base URLs safely via BuildConfig reflection and never fakes connected status.
 */
class NovaBackendClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun readBuildConfigString(fieldName: String): String {
        return try {
            val field = BuildConfig::class.java.getDeclaredField(fieldName)
            (field.get(null) as? String).orEmpty().trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun isSafeHttpsBaseUrl(raw: String): Boolean {
        if (raw.isBlank()) return false
        return try {
            val uri = URI(raw)
            val host = uri.host?.lowercase().orEmpty()
            uri.scheme.equals("https", ignoreCase = true) &&
                host.isNotBlank() &&
                host != "localhost" &&
                !host.startsWith("127.") &&
                !host.startsWith("10.") &&
                !host.startsWith("169.254.") &&
                !host.startsWith("192.168.")
        } catch (_: Exception) {
            false
        }
    }

    val backendBaseUrl: String
        get() {
            val primary = readBuildConfigString("HYPERFRAMES_RENDER_URL").ifBlank {
                readBuildConfigString("NOVA_AI_BACKEND_URL")
            }.trimEnd('/')
            return if (isSafeHttpsBaseUrl(primary)) primary else ""
        }

    val isConfigured: Boolean
        get() = backendBaseUrl.isNotBlank()

    private suspend fun idToken(): String? {
        return try {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchHealthSnapshot(): BackendHealthSnapshot = withContext(Dispatchers.IO) {
        val base = backendBaseUrl
        if (base.isBlank()) {
            return@withContext BackendHealthSnapshot(
                backendConfigured = false,
                backendReachable = false,
                checkedAtLabel = "Not configured",
                services = BackendHealthSnapshot.defaultDisconnectedServices()
            )
        }
        try {
            val req = Request.Builder().url("$base/health").get().build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || raw.isBlank()) {
                    return@withContext BackendHealthSnapshot(
                        backendConfigured = true,
                        backendReachable = false,
                        checkedAtLabel = "HTTP ${resp.code}",
                        services = BackendHealthSnapshot.defaultDisconnectedServices().map {
                            if (it.id == "backend") it.copy(status = "ERROR", detail = "Backend returned HTTP ${resp.code}.") else it
                        }
                    )
                }
                val json = JSONObject(raw)
                fun item(id: String, label: String, obj: JSONObject?, okValues: Set<String>): ServiceHealthItem {
                    val status = obj?.optString("status").orEmpty().ifBlank { "DISCONNECTED" }
                    val msg = obj?.optString("message").orEmpty().ifBlank { "No status message reported." }
                    return ServiceHealthItem(
                        id = id,
                        label = label,
                        status = status,
                        connected = status.uppercase() in okValues,
                        detail = msg
                    )
                }
                val items = listOf(
                    item("backend", "NOVA Backend API", json.optJSONObject("backend"), setOf("ONLINE", "CONNECTED")),
                    item("firestore", "Firestore Admin", json.optJSONObject("firestore"), setOf("CONNECTED")),
                    item("ai", "Zero-Cost AI Gateway", json.optJSONObject("ai"), setOf("READY", "CONNECTED")),
                    item("renderer", "HyperFrames Renderer", json.optJSONObject("renderer"), setOf("AVAILABLE", "CONNECTED")),
                    item("n8n", "n8n Webhooks", json.optJSONObject("n8n"), setOf("CONNECTED", "CONFIGURED")),
                    item("storage", "Cloud Storage", json.optJSONObject("storage"), setOf("CONNECTED")),
                    item("youtube", "YouTube OAuth 2.0", json.optJSONObject("youtube"), setOf("CONNECTED", "CONFIGURED"))
                )
                BackendHealthSnapshot(
                    backendConfigured = true,
                    backendReachable = true,
                    checkedAtLabel = json.optString("timestamp").take(19).replace('T', ' '),
                    services = items
                )
            }
        } catch (e: Exception) {
            BackendHealthSnapshot(
                backendConfigured = true,
                backendReachable = false,
                checkedAtLabel = "Unreachable",
                services = BackendHealthSnapshot.defaultDisconnectedServices().map {
                    if (it.id == "backend") it.copy(status = "ERROR", detail = (e.localizedMessage ?: "Connection failed").take(160)) else it
                }
            )
        }
    }

    suspend fun requestYoutubeAuthUrl(): Result<String> = withContext(Dispatchers.IO) {
        val base = backendBaseUrl
        if (base.isBlank()) return@withContext Result.failure(IllegalStateException("Backend URL not configured."))
        val token = idToken() ?: return@withContext Result.failure(IllegalStateException("Sign in required."))
        try {
            val req = Request.Builder()
                .url("$base/api/youtube/auth-url")
                .addHeader("Authorization", "Bearer $token")
                .post("{}".toRequestBody(jsonType))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(obj?.optString("error").orEmpty().ifBlank { "HTTP ${resp.code}" })
                    )
                }
                val authUrl = obj?.optString("authUrl").orEmpty()
                if (!authUrl.startsWith("https://")) {
                    return@withContext Result.failure(IllegalStateException("Invalid OAuth URL returned by server."))
                }
                Result.success(authUrl)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun triggerAllowlistedN8nWebhook(
        webhookKey: String,
        planId: String,
        stepId: String,
        idempotencyKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val base = backendBaseUrl
        if (base.isBlank()) return@withContext Result.failure(IllegalStateException("Backend URL not configured."))
        val token = idToken() ?: return@withContext Result.failure(IllegalStateException("Sign in required."))
        val body = JSONObject()
            .put("webhookKey", webhookKey)
            .put("planId", planId)
            .put("stepId", stepId)
            .put("payload", JSONObject().put("source", "android"))
            .toString()
        try {
            val req = Request.Builder()
                .url("$base/api/n8n/trigger")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Idempotency-Key", idempotencyKey)
                .post(body.toRequestBody(jsonType))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(obj?.optString("error").orEmpty().ifBlank { "n8n HTTP ${resp.code}" })
                    )
                }
                Result.success(obj?.optString("status").orEmpty().ifBlank { "TRIGGERED" })
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
