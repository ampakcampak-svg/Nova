package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.ai.AutomationPlanEngine
import com.example.ai.PlanStepStatus
import com.example.data.AutomationPlanRecord
import com.example.data.JobRecord
import com.example.data.JobSource
import com.example.data.PlanStatus
import com.example.data.Workflow
import com.example.data.WorkflowStatus
import com.example.ui.components.CrystalIconCircleButton
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.CrystalSecondaryButton
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ExpandableCrystalPanel
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaScreenTopBar
import com.example.ui.components.PhaseNoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrystalBorder
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.IridescentPink
import com.example.ui.theme.IridescentWarm
import com.example.ui.theme.OnCrystalPearl
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationScreen(
    workflows: List<Workflow>,
    plans: List<AutomationPlanRecord>,
    jobs: List<JobRecord>,
    runningWorkflowIds: Set<String>,
    onGeneratePlan: (String) -> Unit,
    onApprovePlan: (AutomationPlanRecord) -> Unit,
    onCancelPlan: (AutomationPlanRecord) -> Unit,
    onRetryPlan: (AutomationPlanRecord) -> Unit,
    onDeletePlan: (AutomationPlanRecord) -> Unit,
    onOpenIntegrations: () -> Unit,
    onRunDemoWorkflow: (Workflow) -> Unit,
    onTogglePause: (Workflow) -> Unit,
    onOpenJobHistory: () -> Unit
) {
    val executionHistory = remember(jobs) {
        jobs.filter { it.source == JobSource.AUTOMATION.name }
    }
    var commandText by remember { mutableStateOf("") }
    var historyExpanded by remember { mutableStateOf(true) }

    val quickExamples = listOf(
        "Create a 45-second anime edit with subtitles and prepare it as a YouTube Short",
        "Trigger n8n content_pipeline webhook after creating project tasks",
        "Prepare a YouTube Short draft with narration and hook"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("automation_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            NovaScreenTopBar(
                title = "Automation",
                subtitle = "NL PLAN ENGINE & WORKFLOWS"
            )
        }

        // Natural Language Automation Plan Composer
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("nl_plan_composer_card"),
                accentGlow = IridescentCyan,
                useIridescentBorder = true,
                contentPadding = 16.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = IridescentCyan, modifier = Modifier.size(20.dp))
                        Text("Command → Structured Plan", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    StatusPill("APPROVAL GATED", IridescentMint, dot = false)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Converts natural-language requests into dependency-ordered plans. Checks real integration health and never runs disconnected tools or auto-publishes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it.take(1200) },
                    label = { Text("Describe the workflow you want to plan") },
                    placeholder = { Text("e.g., Create a 45s video with subtitles and YouTube draft", color = TextMuted) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IridescentCyan,
                        unfocusedBorderColor = CrystalBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = IridescentCyan,
                        unfocusedLabelColor = TextSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nl_plan_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickExamples.forEachIndexed { idx, sample ->
                        FilterChip(
                            selected = false,
                            onClick = { commandText = sample },
                            label = {
                                Text(
                                    when (idx) {
                                        0 -> "Anime Edit Short"
                                        1 -> "n8n Webhook Flow"
                                        else -> "YouTube Draft"
                                    }
                                )
                            },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = CrystalBorder.copy(alpha = 0.25f),
                                labelColor = TextPrimary
                            )
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CrystalPrimaryButton(
                        onClick = {
                            if (commandText.isNotBlank()) {
                                onGeneratePlan(commandText)
                                commandText = ""
                            }
                        },
                        enabled = commandText.isNotBlank(),
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("generate_plan_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = OnCrystalPearl, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Build Plan", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl, maxLines = 1)
                    }
                    CrystalSecondaryButton(
                        onClick = onOpenIntegrations,
                        accent = IridescentLavender,
                        height = 48.dp,
                        modifier = Modifier.testTag("automation_open_integrations_button")
                    ) {
                        Text("Health", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                    }
                }
            }
        }

        // Persisted Automation Plans
        if (plans.isNotEmpty()) {
            item {
                Text(
                    text = "Structured Plans (${plans.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            }
            items(plans, key = { it.id }) { plan ->
                AutomationPlanCard(
                    plan = plan,
                    onApprove = { onApprovePlan(plan) },
                    onCancel = { onCancelPlan(plan) },
                    onRetry = { onRetryPlan(plan) },
                    onDelete = { onDeletePlan(plan) }
                )
            }
        }

        item {
            PhaseNoticeBanner(
                text = "Below are clearly labeled Phase 1 DEMO workflow simulations. Manual runs persist to Job History without calling external webhooks.",
                accent = IridescentWarm
            )
        }

        if (workflows.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.RocketLaunch,
                    title = "Preparing demo workflows…",
                    description = "Workflow definitions are initialized in your workspace automatically.",
                    accent = IridescentLavender
                )
            }
        } else {
            items(workflows, key = { it.id }) { workflow ->
                val isRunning = workflow.id in runningWorkflowIds || workflow.status == WorkflowStatus.RUNNING.name
                val status = if (isRunning) WorkflowStatus.RUNNING else WorkflowStatus.safeParse(workflow.status)
                val statusColor = when (status) {
                    WorkflowStatus.READY -> IridescentMint
                    WorkflowStatus.RUNNING -> IridescentCyan
                    WorkflowStatus.PAUSED -> IridescentWarm
                    WorkflowStatus.ERROR -> IridescentPink
                    WorkflowStatus.IDLE -> TextMuted
                }

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workflow_card_${workflow.id}"),
                    cornerRadius = 22.dp,
                    accentGlow = if (status == WorkflowStatus.PAUSED) null else statusColor,
                    useIridescentBorder = isRunning,
                    contentPadding = 16.dp
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(text = "DEMO", color = IridescentWarm, dot = false)
                        StatusPill(text = status.label, color = statusColor)
                        Text(
                            text = "${workflow.runCount} runs",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(workflow.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(workflow.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column {
                            Text("LAST EXECUTION", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Text(workflow.lastRunLabel, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CrystalIconCircleButton(
                                icon = if (status == WorkflowStatus.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (status == WorkflowStatus.PAUSED) "Resume workflow" else "Pause workflow",
                                onClick = { if (!isRunning) onTogglePause(workflow) },
                                tint = IridescentWarm,
                                modifier = Modifier.testTag("pause_workflow_${workflow.id}")
                            )
                            CrystalPrimaryButton(
                                onClick = { onRunDemoWorkflow(workflow) },
                                enabled = !isRunning && status != WorkflowStatus.PAUSED,
                                loading = isRunning,
                                height = 48.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("run_workflow_${workflow.id}")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = OnCrystalPearl, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run Demo", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Smooth Expanding/Collapsing Execution History Panel
        item {
            ExpandableCrystalPanel(
                title = "Execution History",
                subtitle = "${executionHistory.size} recorded automation runs",
                expanded = historyExpanded,
                onToggle = { historyExpanded = !historyExpanded },
                accent = IridescentCyan
            ) {
                if (executionHistory.isEmpty()) {
                    Text(
                        text = "No runs recorded yet. Build a structured plan or tap \"Run Demo\" on any workflow card.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        executionHistory.take(8).forEach { job ->
                            ActivityRowCard(job = job, onClick = onOpenJobHistory)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutomationPlanCard(
    plan: AutomationPlanRecord,
    onApprove: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val planStatus = PlanStatus.safeParse(plan.status)
    val steps = remember(plan.stepsJson) { AutomationPlanEngine.deserializeStepsJson(plan.stepsJson) }
    var logExpanded by remember { mutableStateOf(false) }

    val statusColor = when (planStatus) {
        PlanStatus.COMPLETED -> IridescentMint
        PlanStatus.APPROVED, PlanStatus.EXECUTING -> IridescentCyan
        PlanStatus.FAILED -> IridescentPink
        PlanStatus.CANCELLED -> TextMuted
        PlanStatus.DRAFT -> IridescentLavender
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("plan_card_${plan.id}"),
        cornerRadius = 22.dp,
        accentGlow = statusColor,
        useIridescentBorder = planStatus == PlanStatus.DRAFT || planStatus == PlanStatus.EXECUTING,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(planStatus.label, statusColor)
                StatusPill(
                    text = if (plan.freeTierEligible) "FREE TIER" else "CHECK QUOTA",
                    color = if (plan.freeTierEligible) IridescentMint else IridescentWarm,
                    dot = false
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, "Delete plan", tint = TextMuted)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(plan.summary, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text("\"${plan.command}\"", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        if (plan.estimatedResources.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("Resources: ${plan.estimatedResources}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        if (plan.unavailableDependencies.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Unavailable dependencies: ${plan.unavailableDependencies}",
                style = MaterialTheme.typography.bodySmall,
                color = IridescentWarm
            )
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEach { step ->
                val stepColor = when (step.status) {
                    PlanStepStatus.COMPLETED -> IridescentMint
                    PlanStepStatus.BLOCKED_DISCONNECTED, PlanStepStatus.FAILED -> IridescentWarm
                    PlanStepStatus.APPROVED -> IridescentCyan
                    PlanStepStatus.CANCELLED -> TextMuted
                    PlanStepStatus.READY_FOR_APPROVAL -> IridescentLavender
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusPill("${step.order}. ${step.tool.label}", stepColor, dot = false)
                        if (step.dependsOn.isNotEmpty()) {
                            Text(
                                text = "deps: ${step.dependsOn.joinToString(",")}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = TextMuted
                            )
                        }
                    }
                    Text(
                        text = "${step.title} — ${step.status.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        when (planStatus) {
            PlanStatus.DRAFT -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CrystalPrimaryButton(
                    onClick = onApprove,
                    height = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("plan_approve_${plan.id}")
                ) {
                    Icon(Icons.Rounded.Check, null, tint = OnCrystalPearl, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Approve", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl, maxLines = 1)
                }
                CrystalSecondaryButton(
                    onClick = onCancel,
                    accent = IridescentPink,
                    height = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("plan_cancel_${plan.id}")
                ) {
                    Icon(Icons.Rounded.Cancel, null, tint = IridescentPink, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = IridescentPink, maxLines = 1)
                }
            }
            PlanStatus.FAILED -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CrystalPrimaryButton(
                    onClick = onRetry,
                    height = 48.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Replay, null, tint = OnCrystalPearl, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retry", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl, maxLines = 1)
                }
                CrystalSecondaryButton(
                    onClick = onCancel,
                    height = 48.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextSecondary, maxLines = 1)
                }
            }
            else -> Unit
        }
        if (plan.executionLog.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            ExpandableCrystalPanel(
                title = "Execution Log",
                subtitle = "Persistent status trace",
                expanded = logExpanded,
                onToggle = { logExpanded = !logExpanded },
                accent = statusColor
            ) {
                Text(
                    text = plan.executionLog,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextSecondary
                )
            }
        }
    }
}
