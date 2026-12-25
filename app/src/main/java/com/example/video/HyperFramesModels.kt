package com.example.video

import java.util.UUID

enum class HyperFramesAspect(val label: String, val width: Int, val height: Int, val ratioFloat: Float) {
    VERTICAL_9_16("9:16 Vertical", 1080, 1920, 9f / 16f),
    WIDE_16_9("16:9 Wide", 1920, 1080, 16f / 9f),
    SQUARE_1_1("1:1 Square", 1080, 1080, 1f)
}

enum class HyperFramesTransition(val label: String, val cssKey: String) {
    FADE("Soft Fade", "fade"),
    SLIDE_UP("Slide Up", "slide-up"),
    ZOOM_SOFT("Soft Zoom", "zoom-soft"),
    IRIS_GLOW("Iris Glow", "iris-glow")
}

enum class CompositionStatus(val label: String) {
    DRAFT("DRAFT"),
    READY("READY"),
    INVALID("INVALID")
}

enum class RenderJobStatus(val label: String) {
    DISCONNECTED("BACKEND OFFLINE"),
    QUEUED("QUEUED"),
    RENDERING("RENDERING"),
    COMPLETED("COMPLETED"),
    FAILED("FAILED")
}

data class SubtitleCue(
    val id: String = "sub_" + UUID.randomUUID().toString().take(6),
    val startSec: Float = 0f,
    val endSec: Float = 2.5f,
    val text: String = ""
)

data class HyperFramesScene(
    val id: String = "sc_" + UUID.randomUUID().toString().take(8),
    val title: String,
    val subtitle: String = "",
    val durationSec: Float = 3.0f,
    val transition: HyperFramesTransition = HyperFramesTransition.FADE,
    val accentHex: String = "#9BE8F5",
    val imageUrl: String = "",
    val use3dOrb: Boolean = true
)

data class HyperFramesComposition(
    val id: String = "hf_" + UUID.randomUUID().toString().take(8),
    val title: String,
    val aspect: HyperFramesAspect = HyperFramesAspect.VERTICAL_9_16,
    val fps: Int = 30,
    val audioUrl: String = "",
    val narrationUrl: String = "",
    val subtitles: List<SubtitleCue> = emptyList(),
    val includeThreeJsBackdrop: Boolean = true,
    val scenes: List<HyperFramesScene> = emptyList(),
    val status: CompositionStatus = CompositionStatus.READY
) {
    val totalDurationSec: Float
        get() = scenes.sumOf { it.durationSec.coerceIn(1f, 30f).toDouble() }.toFloat().coerceAtLeast(1f)
}

data class RenderJobState(
    val jobId: String = "",
    val status: RenderJobStatus = RenderJobStatus.DISCONNECTED,
    val progressPercent: Int = 0,
    val message: String = "",
    val outputUrl: String = "",
    val errorDetail: String = "",
    val retryable: Boolean = false
)
