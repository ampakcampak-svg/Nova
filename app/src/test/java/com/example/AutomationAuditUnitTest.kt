package com.example

import com.example.ai.ActionExecutionGuard
import com.example.ai.AutomationPlanEngine
import com.example.ai.AutomationTool
import com.example.ai.PlanStepStatus
import com.example.data.ActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomationAuditUnitTest {

    @Test
    fun parseActionProposalHandlesSingleActionAcrossAllProviders() {
        val raw = "I can set that up for you.\n[[ACTION:CREATE_PROJECT|AI Shorts Series|Batch weekly 60s tutorials]]"
        val parsed = AutomationPlanEngine.parseActionProposal(raw)

        assertEquals("I can set that up for you.", parsed.message)
        assertEquals(ActionType.CREATE_PROJECT, parsed.actionType)
        assertEquals("AI Shorts Series", parsed.actionTitle)
        assertEquals("Batch weekly 60s tutorials", parsed.actionDetail)
    }

    @Test
    fun parseActionProposalIgnoresInvalidActionTypesAndGeneralQa() {
        val generalQa = "Here are 3 hook ideas for your next video."
        val parsedQa = AutomationPlanEngine.parseActionProposal(generalQa)
        assertEquals(ActionType.NONE, parsedQa.actionType)
        assertEquals(generalQa, parsedQa.message)

        val unknownAction = "Done [[ACTION:EXECUTE_SHELL|rm -rf /|bad]]"
        val parsedBad = AutomationPlanEngine.parseActionProposal(unknownAction)
        assertEquals(ActionType.NONE, parsedBad.actionType)
    }

    @Test
    fun stripTagsForStreamingHidesIncompleteActionAndPlanBlocks() {
        assertEquals(
            "Building your plan",
            AutomationPlanEngine.stripTagsForStreaming("Building your plan [[ACTION:CREATE_TASK|Draft")
        )
        assertEquals(
            "Sequencing steps",
            AutomationPlanEngine.stripTagsForStreaming("Sequencing steps [[PLAN_STEP:N8N_WEBHOOK|Ping")
        )
    }

    @Test
    fun structuredPlanMarksDisconnectedExternalToolsHonestlyAsBlocked() {
        val raw = """
            Here is your launch pipeline:
            [[PLAN_STEP:PROJECT_DB|Launch Reel|Create project workspace]]
            [[PLAN_STEP:TASK_DB|Write Hook|Draft 3s opener]]
            [[PLAN_STEP:N8N_WEBHOOK|Notify Discord|Send webhook payload]]
            [[PLAN_STEP:HYPERFRAMES_RENDER|Render MP4|Export 1080x1920 composition]]
            [[PLAN_STEP:CLOUD_STORAGE|Archive MP4|Upload to S3/GCS bucket]]
            [[PLAN_STEP:YOUTUBE_UPLOAD|Publish Video|Upload via YouTube Data API]]
        """.trimIndent()

        val plan = AutomationPlanEngine.parseStructuredPlan(raw, connectedTools = emptySet())
        assertEquals(6, plan.steps.size)
        assertTrue(plan.hasBlockedSteps)

        assertEquals(PlanStepStatus.READY_FOR_APPROVAL, plan.steps[0].status)
        assertEquals(PlanStepStatus.READY_FOR_APPROVAL, plan.steps[1].status)
        assertEquals(PlanStepStatus.BLOCKED_DISCONNECTED, plan.steps[2].status)
        assertEquals(PlanStepStatus.BLOCKED_DISCONNECTED, plan.steps[3].status)
        assertEquals(PlanStepStatus.BLOCKED_DISCONNECTED, plan.steps[4].status)
        assertEquals(PlanStepStatus.BLOCKED_DISCONNECTED, plan.steps[5].status)
    }

    @Test
    fun structuredPlanUnlocksExternalToolOnlyWhenExplicitlyConnected() {
        val raw = """
            [[PLAN_STEP:HYPERFRAMES_RENDER|Render MP4|Export 1080p]]
            [[PLAN_STEP:YOUTUBE_UPLOAD|Upload Video|Publish Short]]
        """.trimIndent()

        val plan = AutomationPlanEngine.parseStructuredPlan(
            raw = raw,
            connectedTools = setOf(AutomationTool.HYPERFRAMES_RENDER)
        )
        assertEquals(PlanStepStatus.READY_FOR_APPROVAL, plan.steps[0].status)
        assertEquals(PlanStepStatus.BLOCKED_DISCONNECTED, plan.steps[1].status)
    }

    @Test
    fun singleActionBlockLiftsIntoOneStepReadyPlan() {
        val raw = "Queued proposal. [[ACTION:CREATE_TASK|Review script|HIGH priority]]"
        val plan = AutomationPlanEngine.parseStructuredPlan(raw, emptySet())
        assertEquals(1, plan.steps.size)
        assertEquals(AutomationTool.TASK_DB, plan.steps[0].tool)
        assertEquals(PlanStepStatus.READY_FOR_APPROVAL, plan.steps[0].status)
        assertFalse(plan.hasBlockedSteps)
    }

    @Test
    fun executionGuardBlocksConcurrentDuplicateOperationsAndReleasesCleanly() {
        val guard = ActionExecutionGuard()
        assertTrue(guard.tryAcquire("action_msg123"))
        assertTrue(guard.isInFlight("action_msg123"))
        assertFalse("Duplicate tap must be blocked", guard.tryAcquire("action_msg123"))

        guard.release("action_msg123")
        assertFalse(guard.isInFlight("action_msg123"))
        assertTrue(guard.tryAcquire("action_msg123"))

        assertFalse("Blank key must be rejected", guard.tryAcquire("   "))
    }

    @Test
    fun idempotencyKeyGeneratorProducesSafeUniqueKeys() {
        val k1 = ActionExecutionGuard.newIdempotencyKey("hf", "comp/01:test")
        val k2 = ActionExecutionGuard.newIdempotencyKey("hf", "comp/01:test")
        val safeRegex = Regex("^[a-zA-Z0-9_-]{4,64}$")

        assertTrue(safeRegex.matches(k1))
        assertTrue(safeRegex.matches(k2))
        assertTrue(k1 != k2)
    }
}
