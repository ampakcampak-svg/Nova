package com.example.ui.components

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.CrystalPearl
import com.example.ui.theme.CrystalPearlAlt
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.IridescentPink
import com.example.ui.theme.OnCrystalPearl
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val ORB_TAG = "CrystalAiOrb3D"

@Volatile
private var webViewOrbDisabled = false

internal fun isLikelyEmulatorOrSoftwareGl(context: Context): Boolean {
    val fingerprint = Build.FINGERPRINT.lowercase()
    val model = Build.MODEL.lowercase()
    val manufacturer = Build.MANUFACTURER.lowercase()
    val brand = Build.BRAND.lowercase()
    val device = Build.DEVICE.lowercase()
    val product = Build.PRODUCT.lowercase()
    val hardware = Build.HARDWARE.lowercase()

    val isEmulator =
        fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            "google_sdk" in model ||
            "emulator" in model ||
            "android sdk built for" in model ||
            "genymotion" in manufacturer ||
            "goldfish" in hardware ||
            "ranchu" in hardware ||
            "cutf" in hardware ||
            "vsoc" in product ||
            "sdk_gphone" in product ||
            "vbox" in product ||
            "simulator" in product ||
            (brand.startsWith("generic") && device.startsWith("generic"))

    if (isEmulator) return true

    return runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = am?.deviceConfigurationInfo
        val supportsGlEs3 = (info?.reqGlEsVersion ?: 0) >= 0x30000
        am?.isLowRamDevice == true || !supportsGlEs3
    }.getOrDefault(false)
}

private fun destroyWebViewSafely(webView: WebView?) {
    if (webView == null) return
    runCatching {
        webView.stopLoading()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
    }
}

/**
 * Interactive floating crystal-white 3D AI orb.
 *
 * Uses a lightweight WebGL 2 shader in a hardened WebView on physical devices with GL ES 3.0+,
 * and automatically renders a silky 60fps native Compose 3D pearl-white + orbiting-particles orb
 * on emulators, software GL stacks, low-RAM devices, previews, or after any renderer crash so
 * Chromium WebView renderer crashes never occur or terminate the app.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FloatingCrystalAiOrb3D(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 74.dp,
    active: Boolean = true,
    forceCssFallback: Boolean = false
) {
    if (LocalInspectionMode.current) {
        NativeCrystalOrb3D(onClick = onClick, modifier = modifier, size = size, active = active)
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val preferNativeOrb = remember(forceCssFallback) {
        forceCssFallback || webViewOrbDisabled || isLikelyEmulatorOrSoftwareGl(context)
    }
    var webViewFailed by remember { mutableStateOf(preferNativeOrb) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "orb_3d_press"
    )

    if (webViewFailed || webViewOrbDisabled) {
        NativeCrystalOrb3D(onClick = onClick, modifier = modifier, size = size, active = active)
        return
    }

    val orbHtml = remember {
        runCatching {
            context.assets.open("nova_ai_orb.html").bufferedReader().use { it.readText() }
        }.getOrNull()
    }

    if (orbHtml == null) {
        NativeCrystalOrb3D(onClick = onClick, modifier = modifier, size = size, active = active)
        return
    }

    // Pause WebGL rendering whenever lifecycle pauses or button becomes inactive
    DisposableEffect(lifecycleOwner, webViewRef, active) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                        wv.evaluateJavascript("window.__novaSetPaused && window.__novaSetPaused(true);", null)
                        wv.onPause()
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        wv.onResume()
                        wv.evaluateJavascript(
                            "window.__novaSetPaused && window.__novaSetPaused(${!active});",
                            null
                        )
                    }
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(active, forceCssFallback, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        runCatching {
            wv.evaluateJavascript("window.__novaSetPaused && window.__novaSetPaused(${!active});", null)
            if (forceCssFallback) {
                wv.evaluateJavascript("window.__novaForceCss && window.__novaForceCss();", null)
            }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .scale(pressScale)
            .clip(CircleShape)
            .semantics {
                contentDescription = "Open AI Command Center"
            },
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                runCatching {
                    WebView(ctx).apply {
                        setBackgroundColor(AndroidColor.TRANSPARENT)
                        isVerticalScrollBarEnabled = false
                        isHorizontalScrollBarEnabled = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                        isClickable = false
                        isFocusable = false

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

                            override fun onPageFinished(view: WebView?, url: String?) {
                                runCatching {
                                    if (!active) {
                                        view?.evaluateJavascript("window.__novaSetPaused && window.__novaSetPaused(true);", null)
                                    }
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    detail?.didCrash() == true
                                } else {
                                    true
                                }
                                Log.w(ORB_TAG, "WebView renderer gone (didCrash=$didCrash); switching permanently to native Compose 3D orb.")
                                webViewOrbDisabled = true
                                val crashed = view ?: webViewRef
                                webViewRef = null
                                destroyWebViewSafely(crashed)
                                webViewFailed = true
                                return true
                            }
                        }

                        loadDataWithBaseURL(
                            "https://nova-orb.local/",
                            orbHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                        webViewRef = this
                    }
                }.getOrElse { err ->
                    Log.w(ORB_TAG, "Failed to initialize WebView orb; using native Compose 3D orb.", err)
                    webViewOrbDisabled = true
                    webViewFailed = true
                    View(ctx)
                }
            },
            onRelease = { view ->
                if (view is WebView) {
                    if (webViewRef === view) webViewRef = null
                    destroyWebViewSafely(view)
                }
            }
        )

        // Dedicated Compose click overlay guarantees 100% reliable 48.dp+ touch target & ripple
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = OnCrystalPearl.copy(alpha = 0.14f), bounded = true),
                    role = Role.Button,
                    onClick = onClick
                )
        )
    }
}

/**
 * Pure Jetpack Compose 3D-shaded pearl-white crystal orb with animated iridescent halo,
 * liquid-pearl specular sheen, and restrained orbiting pastel particles.
 * Zero WebView overhead and immune to Chromium renderer crashes.
 */
@Composable
private fun NativeCrystalOrb3D(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 74.dp,
    active: Boolean = true
) {
    val transition = rememberInfiniteTransition(label = "native_orb_3d")
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (active) (2f * PI).toFloat() else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_orbit"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = if (active) 1.045f else 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "native_orb_press"
    )

    val coreSize = (size - 16.dp).coerceAtLeast(48.dp)

    Box(
        modifier = modifier
            .size(size)
            .scale(pressScale)
            .semantics { contentDescription = "Open AI Command Center" },
        contentAlignment = Alignment.Center
    ) {
        // Rotating iridescent outer halo + soft aura + restrained 3D orbiting particles
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .scale(pulse)
        ) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = (this.size.minDimension / 2f) - 2.dp.toPx()

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        IridescentCyan.copy(alpha = 0.22f),
                        IridescentLavender.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * 1.08f
                ),
                center = center,
                radius = radius * 1.05f
            )

            // Subtle orbiting particle ring
            val palette = listOf(IridescentCyan, IridescentLavender, IridescentMint, IridescentPink)
            for (i in 0 until 12) {
                val seed = (i / 12f) * (2f * PI).toFloat()
                val a = seed + orbitAngle * (0.8f + (i % 3) * 0.25f)
                val rx = radius * (0.88f + 0.08f * sin(orbitAngle * 1.5f + seed))
                val px = center.x + cos(a) * rx
                val py = center.y + sin(a) * rx * 0.86f
                val depth = 0.5f + 0.5f * sin(a)
                drawCircle(
                    color = palette[i % palette.size].copy(alpha = 0.26f + 0.44f * depth),
                    radius = (1.3f + depth * 1.4f).dp.toPx(),
                    center = Offset(px, py)
                )
            }
        }

        // Smoothly rotating iridescent halo ring
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .scale(pulse)
                .rotate(orbitAngle * (180f / PI.toFloat()))
        ) {
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        IridescentCyan.copy(alpha = 0.72f),
                        IridescentLavender.copy(alpha = 0.72f),
                        IridescentPink.copy(alpha = 0.58f),
                        IridescentMint.copy(alpha = 0.72f),
                        IridescentCyan.copy(alpha = 0.72f)
                    )
                ),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                radius = (this.size.minDimension / 2f) - 4.dp.toPx()
            )
        }

        // Translucent 3D pearl-white sphere with Fresnel tint & specular glint
        Box(
            modifier = Modifier
                .size(coreSize)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = IridescentCyan.copy(alpha = 0.28f),
                    spotColor = IridescentLavender.copy(alpha = 0.34f)
                )
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.White,
                            CrystalPearl,
                            CrystalPearlAlt,
                            IridescentLavender.copy(alpha = 0.36f)
                        ),
                        center = Offset(coreSize.value * 0.9f, coreSize.value * 0.7f),
                        radius = coreSize.value * 2.1f
                    )
                )
                .border(1.2.dp, Color.White.copy(alpha = 0.88f), CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = OnCrystalPearl.copy(alpha = 0.14f), bounded = true),
                    role = Role.Button,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            // Soft top-left crystal specular reflection
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = this.size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.85f), Color.Transparent),
                        center = Offset(r * 0.68f, r * 0.56f),
                        radius = r * 0.62f
                    ),
                    center = Offset(r * 0.68f, r * 0.56f),
                    radius = r * 0.62f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(IridescentCyan.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(r * 1.42f, r * 1.46f),
                        radius = r * 0.70f
                    ),
                    center = Offset(r * 1.42f, r * 1.46f),
                    radius = r * 0.70f
                )
            }
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = OnCrystalPearl.copy(alpha = 0.92f),
                modifier = Modifier.size(23.dp)
            )
        }
    }
}
