package com.example.video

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
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface RenderAdapterResult {
    data class Unconfigured(val requirements: List<String>) : RenderAdapterResult
    data class Success(val state: RenderJobState) : RenderAdapterResult
    data class Failure(val message: String, val jobId: String = "", val retryable: Boolean = true) : RenderAdapterResult
}

/**
 * Client adapter that communicates exclusively with a separate server-side HyperFrames
 * rendering service (`@hyperframes/producer` + headless Chrome + FFmpeg).
 *
 * Security safeguards:
 * - Never holds rendering credentials or cloud storage secrets in the client app.
 * - Requires HTTPS endpoint and rejects loopback/private/metadata IP targets.
 * - Attaches the signed-in user's Firebase ID token (`Authorization: Bearer`).
 * - Never simulates a completed MP4 when no backend is configured.
 */
class HyperFramesRenderAdapter(
    private val configuredBaseUrl: String = ""
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val safeJobIdRegex = Regex("^[a-zA-Z0-9_-]{4,64}$")

    val missingRequirements: List<String> = listOf(
        "Deploy the separate /render-server backend (Node.js 22.19+, FFmpeg, headless Chrome, @hyperframes/producer).",
        "Set HYPERFRAMES_RENDER_URL in AI Studio Secrets to the deployed HTTPS endpoint.",
        "Configure server-side storage credentials (RENDER_STORAGE_BUCKET + Firebase Admin service account) for MP4 uploads."
    )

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

    suspend fun submitRenderJob(
        composition: HyperFramesComposition,
        htmlSource: String,
        idempotencyKey: String = ""
    ): RenderAdapterResult = withContext(Dispatchers.IO) {
        val baseUrl = validatedBaseUrl()
            ?: return@withContext RenderAdapterResult.Unconfigured(missingRequirements)

        val token = runCatching {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull()

        if (token.isNullOrBlank()) {
            return@withContext RenderAdapterResult.Failure(
                message = "Authentication required: sign in with Google before submitting a render job.",
                retryable = false
            )
        }

        val payload = JSONObject().apply {
            put("compositionId", HyperFramesComposer.sanitizeId(composition.id))
            put("title", composition.title.take(120))
            put("width", composition.aspect.width)
            put("height", composition.aspect.height)
            put("fps", composition.fps.coerceIn(24, 60))
            put("durationSec", composition.totalDurationSec)
            put("format", "mp4")
            put("includeThreeJs", composition.includeThreeJsBackdrop)
            put("html", htmlSource)
        }

        val requestBuilder = Request.Builder()
            .url("$baseUrl/api/render-jobs")
            .header("Authorization", "Bearer $token")
        if (idempotencyKey.matches(safeJobIdRegex)) {
            requestBuilder.header("Idempotency-Key", idempotencyKey)
        }
        val request = requestBuilder
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        runCatching {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errText = runCatching { JSONObject(body).optString("error") }.getOrNull()
                        ?.ifBlank { "HTTP ${resp.code}" } ?: "HTTP ${resp.code}"
                    return@withContext RenderAdapterResult.Failure(
                        message = "Render backend rejected job: $errText",
                        retryable = resp.code >= 500 || resp.code == 429
                    )
                }
                val json = JSONObject(body)
                RenderAdapterResult.Success(parseRenderState(json))
            }
        }.getOrElse { err ->
            RenderAdapterResult.Failure(
                message = "Could not reach HyperFrames backend: ${err.localizedMessage ?: "network error"}",
                retryable = true
            )
        }
    }

    suspend fun pollRenderJob(jobId: String): RenderAdapterResult = withContext(Dispatchers.IO) {
        val baseUrl = validatedBaseUrl()
            ?: return@withContext RenderAdapterResult.Unconfigured(missingRequirements)
        if (!safeJobIdRegex.matches(jobId)) {
            return@withContext RenderAdapterResult.Failure("Invalid render job ID.", jobId, retryable = false)
        }
        val token = runCatching {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull() ?: return@withContext RenderAdapterResult.Failure("Sign in required.", jobId, retryable = false)

        val request = Request.Builder()
            .url("$baseUrl/api/render-jobs/$jobId")
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        runCatching {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext RenderAdapterResult.Failure(
                        message = "Status check failed (HTTP ${resp.code}).",
                        jobId = jobId,
                        retryable = true
                    )
                }
                RenderAdapterResult.Success(parseRenderState(JSONObject(body)))
            }
        }.getOrElse { err ->
            RenderAdapterResult.Failure(
                message = err.localizedMessage ?: "Polling error.",
                jobId = jobId,
                retryable = true
            )
        }
    }

    suspend fun retryRenderJob(jobId: String): RenderAdapterResult = withContext(Dispatchers.IO) {
        val baseUrl = validatedBaseUrl()
            ?: return@withContext RenderAdapterResult.Unconfigured(missingRequirements)
        if (!safeJobIdRegex.matches(jobId)) {
            return@withContext RenderAdapterResult.Failure("Invalid render job ID.", jobId, retryable = false)
        }
        val token = runCatching {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull() ?: return@withContext RenderAdapterResult.Failure("Sign in required.", jobId, retryable = false)

        val request = Request.Builder()
            .url("$baseUrl/api/render-jobs/$jobId/retry")
            .header("Authorization", "Bearer $token")
            .post("{}".toRequestBody(jsonMedia))
            .build()

        runCatching {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext RenderAdapterResult.Failure(
                        message = "Retry failed (HTTP ${resp.code}).",
                        jobId = jobId,
                        retryable = true
                    )
                }
                RenderAdapterResult.Success(parseRenderState(JSONObject(body)))
            }
        }.getOrElse { err ->
            RenderAdapterResult.Failure(
                message = err.localizedMessage ?: "Retry request failed.",
                jobId = jobId,
                retryable = true
            )
        }
    }

    private fun parseRenderState(json: JSONObject): RenderJobState {
        val status = when (json.optString("status").uppercase(Locale.ROOT)) {
            "QUEUED", "PENDING" -> RenderJobStatus.QUEUED
            "RENDERING", "RUNNING", "PROCESSING" -> RenderJobStatus.RENDERING
            "COMPLETED", "DONE", "SUCCEEDED" -> RenderJobStatus.COMPLETED
            "FAILED", "ERROR" -> RenderJobStatus.FAILED
            else -> RenderJobStatus.FAILED
        }
        val safeOutput = HyperFramesComposer.sanitizeHttpsUrl(json.optString("outputUrl"))
        return RenderJobState(
            jobId = json.optString("jobId").take(64),
            status = status,
            progressPercent = json.optInt("progress", 0).coerceIn(0, 100),
            message = json.optString("message").take(260),
            outputUrl = if (status == RenderJobStatus.COMPLETED) safeOutput else "",
            errorDetail = json.optString("error").take(260),
            retryable = status == RenderJobStatus.FAILED
        )
    }
}
