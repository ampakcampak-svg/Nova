package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.CrystalPearl
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.MidnightBase
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.video.HyperFramesAspect
import java.util.Locale

private const val HF_PREVIEW_TAG = "HyperFramesPreview"

private fun releasePreviewWebView(webView: WebView?) {
    if (webView == null) return
    runCatching {
        webView.stopLoading()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
    }
}

/**
 * Isolated HyperFrames HTML/CSS/JS live preview player with seekable timeline controls
 * (`window.__timelines.root`), lifecycle-aware pause/resume, and crash-safe
 * `onRenderProcessGone` recovery so Chromium renderer deaths never crash the app.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HyperFramesPreviewPlayer(
    htmlSource: String,
    aspect: HyperFramesAspect,
    totalDurationSec: Float,
    modifier: Modifier = Modifier
) {
    val previewAspect = when (aspect) {
        HyperFramesAspect.VERTICAL_9_16 -> 0.72f
        HyperFramesAspect.WIDE_16_9 -> 16f / 9f
        HyperFramesAspect.SQUARE_1_1 -> 1f
    }

    val context = LocalContext.current
    val previewHtml = remember(htmlSource) {
        if (isLikelyEmulatorOrSoftwareGl(context)) {
            htmlSource.replace("getContext('webgl2'", "getContext('disabled-webgl2'")
        } else {
            htmlSource
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var scrubSec by remember { mutableFloatStateOf(0f) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var rendererCrashed by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                        wv.evaluateJavascript("window.__hfSetHostPaused && window.__hfSetHostPaused(true);", null)
                        wv.onPause()
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        wv.onResume()
                        wv.evaluateJavascript("window.__hfSetHostPaused && window.__hfSetHostPaused(false);", null)
                    }
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(previewHtml, webViewRef, rendererCrashed) {
        if (rendererCrashed) return@LaunchedEffect
        scrubSec = 0f
        isPlaying = true
        runCatching {
            webViewRef?.loadDataWithBaseURL(
                "https://hyperframes.local/",
                previewHtml,
                "text/html",
                "UTF-8",
                null
            )
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(previewAspect)
                .clip(RoundedCornerShape(22.dp))
                .background(MidnightBase)
                .border(1.dp, iridescentBorderBrush(0.45f), RoundedCornerShape(22.dp))
                .testTag("hyperframes_preview_player"),
            contentAlignment = Alignment.Center
        ) {
            if (LocalInspectionMode.current) {
                Text(
                    text = "HyperFrames Preview (${aspect.label})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            } else if (rendererCrashed) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Preview renderer restarted",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "The embedded preview engine stopped unexpectedly. Your composition data is safe.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(2.dp))
                    CrystalSecondaryButton(
                        onClick = {
                            rendererCrashed = false
                            reloadNonce += 1
                        },
                        accent = IridescentCyan,
                        height = 48.dp,
                        modifier = Modifier.testTag("hf_reload_preview_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, null, tint = IridescentCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reload Preview", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }
            } else {
                key(reloadNonce) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            runCatching {
                                WebView(ctx).apply {
                                    setBackgroundColor(AndroidColor.parseColor("#0A0C12"))
                                    isVerticalScrollBarEnabled = false
                                    isHorizontalScrollBarEnabled = false
                                    settings.apply {
                                        javaScriptEnabled = true
                                        domStorageEnabled = false
                                        allowFileAccess = false
                                        allowContentAccess = false
                                        cacheMode = WebSettings.LOAD_NO_CACHE
                                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean = true

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean {
                                            val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                detail?.didCrash() == true
                                            } else {
                                                true
                                            }
                                            Log.w(HF_PREVIEW_TAG, "Preview WebView renderer gone (didCrash=$didCrash); recovering.")
                                            val crashed = view ?: webViewRef
                                            webViewRef = null
                                            releasePreviewWebView(crashed)
                                            rendererCrashed = true
                                            return true
                                        }
                                    }
                                    loadDataWithBaseURL(
                                        "https://hyperframes.local/",
                                        previewHtml,
                                        "text/html",
                                        "UTF-8",
                                        null
                                    )
                                    webViewRef = this
                                }
                            }.getOrElse { err ->
                                Log.w(HF_PREVIEW_TAG, "Failed to create preview WebView.", err)
                                rendererCrashed = true
                                View(ctx)
                            }
                        },
                        onRelease = { view ->
                            if (view is WebView) {
                                if (webViewRef === view) webViewRef = null
                                releasePreviewWebView(view)
                            }
                        }
                    )
                }
            }
        }

        // Playback controls & seek scrubber
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CrystalIconCircleButton(
                icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                onClick = {
                    val next = !isPlaying
                    isPlaying = next
                    runCatching {
                        webViewRef?.evaluateJavascript(
                            if (next) "window.__timelines && window.__timelines.root.play();"
                            else "window.__timelines && window.__timelines.root.pause();",
                            null
                        )
                    }
                },
                tint = IridescentCyan,
                modifier = Modifier.testTag("hf_play_pause_button")
            )
            CrystalIconCircleButton(
                icon = Icons.Rounded.Replay,
                contentDescription = "Restart preview",
                onClick = {
                    scrubSec = 0f
                    isPlaying = true
                    runCatching {
                        webViewRef?.evaluateJavascript(
                            "window.__timelines && (window.__timelines.root.seek(0), window.__timelines.root.play());",
                            null
                        )
                    }
                },
                tint = IridescentLavender,
                modifier = Modifier.testTag("hf_restart_button")
            )
            Slider(
                value = scrubSec.coerceIn(0f, totalDurationSec.coerceAtLeast(1f)),
                onValueChange = { target ->
                    scrubSec = target
                    isPlaying = false
                    runCatching {
                        webViewRef?.evaluateJavascript(
                            "window.__timelines && (window.__timelines.root.pause(), window.__timelines.root.seek(${String.format(Locale.US, "%.2f", target)}));",
                            null
                        )
                    }
                },
                valueRange = 0f..totalDurationSec.coerceAtLeast(1f),
                colors = SliderDefaults.colors(
                    thumbColor = CrystalPearl,
                    activeTrackColor = IridescentCyan,
                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("hf_timeline_scrubber")
            )
            Text(
                text = String.format(Locale.US, "%.1fs", totalDurationSec),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}
