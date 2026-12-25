package com.example

import com.example.video.HyperFramesAspect
import com.example.video.HyperFramesComposer
import com.example.video.HyperFramesRenderAdapter
import com.example.video.HyperFramesScene
import com.example.video.RenderAdapterResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperFramesUnitTest {

    @Test
    fun composer_escapes_html_and_emits_hyperframes_contract() {
        val comp = HyperFramesComposer.starterComposition(
            title = "<script>alert(1)</script> Intro",
            aspect = HyperFramesAspect.VERTICAL_9_16,
            fps = 30
        ).copy(
            scenes = listOf(
                HyperFramesScene(
                    title = "<b>Bold</b> \"Scene\"",
                    subtitle = "Safe & sound",
                    durationSec = 3.0f,
                    imageUrl = "javascript:alert(1)",
                    accentHex = "#FF0000"
                )
            )
        )

        val html = HyperFramesComposer.buildHtml(comp)
        assertTrue(html.contains("data-composition-id="))
        assertTrue(html.contains("window.__timelines"))
        assertTrue(html.contains("Content-Security-Policy"))
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertFalse(html.contains("javascript:alert(1)"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        // Invalid accent hex falls back safely to pale cyan
        assertTrue(html.contains("--accent:#9BE8F5;"))
    }

    @Test
    fun sanitizeHttpsUrl_blocks_unsafe_and_private_targets() {
        assertEquals("", HyperFramesComposer.sanitizeHttpsUrl("http://example.com/a.png"))
        assertEquals("", HyperFramesComposer.sanitizeHttpsUrl("javascript:alert(1)"))
        assertEquals("", HyperFramesComposer.sanitizeHttpsUrl("data:text/html,hi"))
        assertEquals("", HyperFramesComposer.sanitizeHttpsUrl("https://127.0.0.1/render"))
        assertEquals("", HyperFramesComposer.sanitizeHttpsUrl("https://169.254.169.254/latest"))
        assertEquals("", HyperFramesComposer.sanitizeHttpsUrl("https://192.168.1.5/file.png"))
        assertEquals(
            "https://cdn.example.com/asset.png",
            HyperFramesComposer.sanitizeHttpsUrl("https://cdn.example.com/asset.png")
        )
    }

    @Test
    fun renderAdapter_reports_unconfigured_honestly_when_url_missing() = runTest {
        val adapter = HyperFramesRenderAdapter("")
        assertFalse(adapter.isConfigured())

        val comp = HyperFramesComposer.starterComposition()
        val result = adapter.submitRenderJob(comp, HyperFramesComposer.buildHtml(comp))
        assertTrue(result is RenderAdapterResult.Unconfigured)
        val missing = (result as RenderAdapterResult.Unconfigured).requirements
        assertTrue(missing.size >= 3)
    }

    @Test
    fun renderAdapter_rejects_insecure_or_loopback_endpoints() {
        assertFalse(HyperFramesRenderAdapter("http://render.example.com").isConfigured())
        assertFalse(HyperFramesRenderAdapter("https://localhost:8080").isConfigured())
        assertFalse(HyperFramesRenderAdapter("https://127.0.0.1:8080").isConfigured())
        assertTrue(HyperFramesRenderAdapter("https://render.example.com").isConfigured())
    }
}
