package com.example

import com.example.ai.AutomationPlanEngine
import com.example.ai.AutomationStep
import com.example.ai.AutomationTool
import com.example.ai.BackendHealthSnapshot
import com.example.ai.PlanStepStatus
import com.example.video.HyperFramesComposer
import com.example.video.HyperFramesComposition
import com.example.video.HyperFramesScene
import com.example.video.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterPlatformUnitTest {

    @Test
    fun animeEditYouTubeShortPlanFlagsDisconnectedServicesHonestly() {
        val plan = AutomationPlanEngine.planFromNaturalLanguageCommand(
            command = "Create a 45-second anime edit with subtitles and prepare it as a YouTube Short",
            connectedTools = emptySet()
        )
        assertFalse(plan.hasCycle)
        assertFalse(plan.canExecuteAll)
        assertTrue(plan.steps.any { it.tool == AutomationTool.HYPERFRAMES_RENDER && it.status == PlanStepStatus.BLOCKED_DISCONNECTED })
        assertTrue(plan.steps.any { it.tool == AutomationTool.CLOUD_STORAGE && it.status == PlanStepStatus.BLOCKED_DISCONNECTED })
        assertTrue(plan.steps.any { it.tool == AutomationTool.YOUTUBE_UPLOAD && it.status == PlanStepStatus.BLOCKED_DISCONNECTED })
        assertTrue(plan.unavailableDependencies.contains("HyperFrames Render"))
        assertTrue(plan.unavailableDependencies.contains("YouTube Upload"))
    }

    @Test
    fun n8nWebhookPlanBecomesReadyWhenN8nIsConnected() {
        val plan = AutomationPlanEngine.planFromNaturalLanguageCommand(
            command = "Trigger n8n webhook to notify team",
            connectedTools = setOf(AutomationTool.N8N_WEBHOOK)
        )
        assertFalse(plan.hasCycle)
        val n8nStep = plan.steps.first { it.tool == AutomationTool.N8N_WEBHOOK }
        assertEquals(PlanStepStatus.READY_FOR_APPROVAL, n8nStep.status)
        assertTrue(n8nStep.requiresApproval)
    }

    @Test
    fun jsonWorkflowPlanParserRespectsDependenciesAndForcesApprovalForRiskyTools() {
        val rawJson = """
            ```json
            {
              "summary": "Custom video pipeline",
              "estimatedResources": "1 worker",
              "freeTierEligible": false,
              "steps": [
                {"id": "yt", "title": "Draft YT", "tool": "YOUTUBE_PUBLISH", "dependsOn": ["proj"], "requiresApproval": false, "detail": "Draft only"},
                {"id": "proj", "title": "Create Project", "tool": "FIRESTORE_TASKS", "dependsOn": [], "requiresApproval": false, "detail": "Local DB"}
              ]
            }
            ```
        """.trimIndent()

        val plan = AutomationPlanEngine.parseJsonWorkflowPlan(
            command = "Upload video",
            rawJson = rawJson,
            connectedTools = emptySet()
        )
        assertFalse(plan.hasCycle)
        assertEquals(2, plan.steps.size)
        // Topological sort must place 'proj' before 'yt'
        assertEquals("proj", plan.steps[0].id)
        assertEquals("yt", plan.steps[1].id)
        // YouTube publish MUST stay approval-gated and BLOCKED_DISCONNECTED
        assertTrue(plan.steps[1].requiresApproval)
        assertEquals(PlanStepStatus.BLOCKED_DISCONNECTED, plan.steps[1].status)
    }

    @Test
    fun topologicalSortDetectsTwoNodeCycle() {
        val a = AutomationStep("a", 1, AutomationTool.TASK_DB, "A", "", PlanStepStatus.READY_FOR_APPROVAL, dependsOn = listOf("b"))
        val b = AutomationStep("b", 2, AutomationTool.JOB_LOG, "B", "", PlanStepStatus.READY_FOR_APPROVAL, dependsOn = listOf("a"))
        val (_, hasCycle) = AutomationPlanEngine.topologicalSort(listOf(a, b))
        assertTrue(hasCycle)
    }

    @Test
    fun topologicalSortDetectsSelfCycle() {
        val a = AutomationStep("a", 1, AutomationTool.TASK_DB, "A", "", PlanStepStatus.READY_FOR_APPROVAL, dependsOn = listOf("a"))
        val (_, hasCycle) = AutomationPlanEngine.topologicalSort(listOf(a))
        assertTrue(hasCycle)
    }

    @Test
    fun stepsJsonRoundTripPreservesMetadataAndEscapesQuotes() {
        val original = listOf(
            AutomationStep(
                id = "s1",
                order = 1,
                tool = AutomationTool.PROJECT_DB,
                title = "Build \"Crystal\" reel",
                detail = "Line 1\nLine 2",
                status = PlanStepStatus.READY_FOR_APPROVAL,
                dependsOn = emptyList(),
                requiresApproval = false,
                estimatedResource = "1 write",
                freeTierEligible = true
            ),
            AutomationStep(
                id = "s2",
                order = 2,
                tool = AutomationTool.YOUTUBE_UPLOAD,
                title = "Upload draft",
                detail = "Needs OAuth",
                status = PlanStepStatus.BLOCKED_DISCONNECTED,
                dependsOn = listOf("s1"),
                requiresApproval = true,
                estimatedResource = "1600 units",
                freeTierEligible = true
            )
        )
        val json = AutomationPlanEngine.serializeStepsJson(original)
        val restored = AutomationPlanEngine.deserializeStepsJson(json)
        assertEquals(2, restored.size)
        assertEquals("Build \"Crystal\" reel", restored[0].title)
        assertEquals("Line 1\nLine 2", restored[0].detail)
        assertEquals(listOf("s1"), restored[1].dependsOn)
        assertEquals(PlanStepStatus.BLOCKED_DISCONNECTED, restored[1].status)
    }

    @Test
    fun hyperFramesNarrationAndSubtitlesAreSanitizedAndEscaped() {
        val comp = HyperFramesComposition(
            title = "Subtitle Test",
            audioUrl = "http://insecure.example.com/music.mp3",
            narrationUrl = "https://cdn.example.com/voiceover.mp3",
            subtitles = listOf(
                SubtitleCue(startSec = 0.0f, endSec = 2.0f, text = "Hello </script><script>alert(1)</script>")
            ),
            scenes = listOf(HyperFramesScene(title = "Intro", durationSec = 4f))
        )
        val html = HyperFramesComposer.buildHtml(comp)
        assertTrue(html.contains("data-track=\"narration\""))
        assertTrue(html.contains("https://cdn.example.com/voiceover.mp3"))
        assertFalse(html.contains("http://insecure.example.com/music.mp3"))
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("\\u003C/script\\u003E"))
        assertTrue(html.contains("id=\"subtitle-bar\""))
    }

    @Test
    fun defaultHealthSnapshotNeverFakesConnectedServices() {
        val services = BackendHealthSnapshot.defaultDisconnectedServices()
        assertEquals(7, services.size)
        assertTrue(services.none { it.connected })
    }
}
