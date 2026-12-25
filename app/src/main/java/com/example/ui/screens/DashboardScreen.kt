package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.JobRecord
import com.example.data.JobSource
import com.example.data.JobStatus
import com.example.data.Project
import com.example.data.ProjectCategory
import com.example.data.ProjectStatus
import com.example.data.TaskItem
import com.example.data.TaskPriority
import com.example.data.TaskStatus
import com.example.data.Workflow
import com.example.data.WorkflowStatus
import com.example.ui.components.CrystalIconCircleButton
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.KpiTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.navigation.NovaScreen
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CrystalBorder
import com.example.ui.theme.CrystalFillStrong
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
fun DashboardScreen(
    userName: String,
    projects: List<Project>,
    tasks: List<TaskItem>,
    workflows: List<Workflow>,
    jobs: List<JobRecord>,
    isOnline: Boolean,
    onNavigate: (NovaScreen) -> Unit,
    onAddTask: (String, TaskPriority) -> Unit,
    onToggleTask: (TaskItem) -> Unit,
    onDeleteTask: (TaskItem) -> Unit
) {
    var showAddTaskDialog by remember { mutableStateOf(false) }

    val activeProjectsList = remember(projects) {
        projects.filter { it.status == ProjectStatus.ACTIVE.name }
    }
    val pendingTasks = remember(tasks) {
        tasks.filter { it.status != TaskStatus.COMPLETED.name }
    }
    val completedJobs = remember(jobs) {
        jobs.count { it.status == JobStatus.COMPLETED.name }
    }
    val pendingJobs = remember(jobs) {
        jobs.count { it.status == JobStatus.PENDING.name }
    }
    val failedJobs = remember(jobs) {
        jobs.count { it.status == JobStatus.FAILED.name }
    }
    val readyWorkflows = remember(workflows) {
        workflows.count { it.status == WorkflowStatus.READY.name || it.status == WorkflowStatus.RUNNING.name }
    }
    val displayName = userName.ifBlank { "Creator" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Luxury Greeting Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "NOVA",
                            style = MaterialTheme.typography.labelMedium,
                            color = IridescentCyan
                        )
                        StatusPill(
                            text = if (isOnline) "ONLINE" else "OFFLINE",
                            color = if (isOnline) IridescentMint else IridescentWarm
                        )
                    }
                    Text(
                        text = "Hello, $displayName",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Crystal workspace · Phase 1 ready",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    CrystalIconCircleButton(
                        icon = Icons.Rounded.History,
                        contentDescription = stringResource(R.string.cd_jobs),
                        onClick = { onNavigate(NovaScreen.JOB_HISTORY) },
                        modifier = Modifier.testTag("dashboard_jobs_button")
                    )
                    CrystalIconCircleButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        onClick = { onNavigate(NovaScreen.SETTINGS) },
                        modifier = Modifier.testTag("dashboard_settings_button")
                    )
                }
            }
        }

        // Asymmetric Bento Hero: Tall Primary Card + Stacked Right Metrics
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Tall Featured Crystal Workspace Tile
                GlassCard(
                    modifier = Modifier
                        .weight(1.22f)
                        .height(236.dp)
                        .testTag("dashboard_ai_hero_card"),
                    cornerRadius = 26.dp,
                    accentGlow = IridescentLavender,
                    useIridescentBorder = true,
                    onClick = { onNavigate(NovaScreen.AI_COMMAND) },
                    contentPadding = 16.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = IridescentCyan,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            StatusPill("AI READY", IridescentCyan, dot = false)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${activeProjectsList.size}",
                                style = MaterialTheme.typography.displayLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = "Active Projects",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Tap to plan with NOVA AI",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Command Center",
                                style = MaterialTheme.typography.labelLarge,
                                color = IridescentLavender
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = IridescentLavender,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Stacked Secondary KPIs
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .height(236.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiTile(
                        label = "Pending Tasks",
                        value = pendingTasks.size.toString(),
                        icon = Icons.Rounded.TaskAlt,
                        accent = IridescentPink,
                        compact = true,
                        onClick = { showAddTaskDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("kpi_pending_tasks")
                    )
                    KpiTile(
                        label = "Completed Jobs",
                        value = completedJobs.toString(),
                        icon = Icons.Rounded.CheckCircle,
                        accent = IridescentMint,
                        compact = true,
                        onClick = { onNavigate(NovaScreen.JOB_HISTORY) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("kpi_completed_jobs")
                    )
                }
            }
        }

        // Job Status Summary Bar
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("kpi_automation_status"),
                cornerRadius = 20.dp,
                contentPadding = 14.dp,
                onClick = { onNavigate(NovaScreen.JOB_HISTORY) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Text("JOB STATUS", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(
                            text = "${workflows.size} demo flows · $readyWorkflows ready",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusPill("$completedJobs ok", IridescentMint, dot = false)
                        if (pendingJobs > 0) StatusPill("$pendingJobs queue", IridescentWarm, dot = false)
                        if (failedJobs > 0) StatusPill("$failedJobs err", IridescentPink, dot = false)
                    }
                }
            }
        }

        // Asymmetric Creator Shortcuts Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(
                    title = "Studios & Shortcuts",
                    actionLabel = "All Studios",
                    onAction = { onNavigate(NovaScreen.STUDIOS_HUB) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ShortcutGlassTile(
                        title = "Video\nStudio",
                        subtitle = "Draft briefs",
                        icon = Icons.Rounded.VideoLibrary,
                        accent = IridescentCyan,
                        onClick = { onNavigate(NovaScreen.VIDEO_STUDIO) },
                        modifier = Modifier
                            .weight(1.12f)
                            .testTag("module_video_studio")
                    )
                    ShortcutGlassTile(
                        title = "YouTube\nStudio",
                        subtitle = "Packaging",
                        icon = Icons.Rounded.SmartDisplay,
                        accent = IridescentPink,
                        onClick = { onNavigate(NovaScreen.YOUTUBE_STUDIO) },
                        modifier = Modifier
                            .weight(0.88f)
                            .testTag("module_youtube_studio")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ShortcutGlassTile(
                        title = "Automation",
                        subtitle = "Demo workflows",
                        icon = Icons.Rounded.RocketLaunch,
                        accent = IridescentMint,
                        onClick = { onNavigate(NovaScreen.AUTOMATION) },
                        modifier = Modifier
                            .weight(0.88f)
                            .testTag("module_automation")
                    )
                    ShortcutGlassTile(
                        title = "App Dev Studio",
                        subtitle = "Specs & modules",
                        icon = Icons.Rounded.Code,
                        accent = IridescentLavender,
                        onClick = { onNavigate(NovaScreen.APP_DEV_STUDIO) },
                        modifier = Modifier
                            .weight(1.12f)
                            .testTag("module_app_dev")
                    )
                }
            }
        }

        // Active Projects Shelf
        item {
            SectionHeader(
                title = "Active Projects",
                actionLabel = "Manage",
                onAction = { onNavigate(NovaScreen.PROJECTS) }
            )
        }

        if (activeProjectsList.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onNavigate(NovaScreen.PROJECTS) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, null, tint = IridescentCyan)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("No active projects yet", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Open Project Manager to create your first build.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    activeProjectsList.take(5).forEach { project ->
                        val cat = ProjectCategory.safeParse(project.category)
                        val accent = when (cat) {
                            ProjectCategory.VIDEO -> IridescentCyan
                            ProjectCategory.YOUTUBE -> IridescentPink
                            ProjectCategory.APP_DEV -> IridescentLavender
                            ProjectCategory.AUTOMATION -> IridescentMint
                            ProjectCategory.GENERAL -> IridescentWarm
                        }
                        GlassCard(
                            modifier = Modifier.width(214.dp),
                            cornerRadius = 22.dp,
                            accentGlow = accent,
                            onClick = { onNavigate(NovaScreen.PROJECTS) },
                            contentPadding = 14.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(cat.label, accent, dot = false)
                                Text("${project.progress}%", style = MaterialTheme.typography.labelMedium, color = accent)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = project.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (project.progress.coerceIn(0L, 100L) / 100f) },
                                color = accent,
                                trackColor = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                    }
                }
            }
        }

        // Pending Tasks Section
        item {
            SectionHeader(
                title = "Tasks",
                actionLabel = "+ Add",
                onAction = { showAddTaskDialog = true }
            )
        }

        if (tasks.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.TaskAlt,
                    title = "Clear horizon",
                    description = "Capture a quick production task or ask NOVA AI to generate tasks from your projects.",
                    accent = IridescentLavender,
                    action = {
                        CrystalPrimaryButton(
                            onClick = { showAddTaskDialog = true },
                            modifier = Modifier.testTag("empty_add_task_button")
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = OnCrystalPearl, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add First Task", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl)
                        }
                    }
                )
            }
        } else {
            items(tasks.take(5), key = { it.id }) { task ->
                val done = task.status == TaskStatus.COMPLETED.name
                val priorityColor = when (TaskPriority.safeParse(task.priority)) {
                    TaskPriority.HIGH -> IridescentPink
                    TaskPriority.MEDIUM -> IridescentWarm
                    TaskPriority.LOW -> IridescentCyan
                }
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    accentGlow = if (done) null else priorityColor,
                    contentPadding = 10.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onToggleTask(task) },
                            modifier = Modifier.testTag("toggle_task_${task.id}")
                        ) {
                            Icon(
                                imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = if (done) "Mark task pending" else "Complete task",
                                tint = if (done) IridescentMint else TextSecondary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (done) TextMuted else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${TaskPriority.safeParse(task.priority).label} priority",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (done) TextMuted else priorityColor
                            )
                        }
                        IconButton(
                            onClick = { onDeleteTask(task) },
                            modifier = Modifier.testTag("delete_task_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete task",
                                tint = TextMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        // Recent Activity
        item {
            SectionHeader(
                title = "Recent Activity",
                actionLabel = "Full Log",
                onAction = { onNavigate(NovaScreen.JOB_HISTORY) }
            )
        }

        if (jobs.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = IridescentCyan)
                        Text(
                            text = "Actions across Projects, AI Command, and Demo Workflows will appear here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(jobs.take(4), key = { it.id }) { job ->
                ActivityRowCard(job = job, onClick = { onNavigate(NovaScreen.JOB_HISTORY) })
            }
        }
    }

    if (showAddTaskDialog) {
        AddTaskDialog(
            onDismiss = { showAddTaskDialog = false },
            onConfirm = { title, priority ->
                onAddTask(title, priority)
                showAddTaskDialog = false
            }
        )
    }
}

@Composable
private fun ShortcutGlassTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier.heightIn(min = 122.dp),
        cornerRadius = 22.dp,
        accentGlow = accent,
        onClick = onClick,
        contentPadding = 14.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f))
                        .border(0.75.dp, accent.copy(alpha = 0.40f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(17.dp))
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(15.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ActivityRowCard(job: JobRecord, onClick: () -> Unit = {}) {
    val statusColor = when (JobStatus.safeParse(job.status)) {
        JobStatus.COMPLETED -> IridescentMint
        JobStatus.PENDING -> IridescentWarm
        JobStatus.RUNNING -> IridescentCyan
        JobStatus.FAILED -> IridescentPink
    }
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        accentGlow = statusColor,
        onClick = onClick,
        contentPadding = 13.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.15f))
                    .border(0.75.dp, statusColor.copy(alpha = 0.36f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayCircleOutline,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = job.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${JobSource.safeParse(job.source).label} · ${if (job.demoRun) "DEMO RUN" else job.summary}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(text = JobStatus.safeParse(job.status).label, color = statusColor, dot = false)
        }
    }
}

@Composable
private fun AddTaskDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, TaskPriority) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalElevated,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text("New Task", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task title") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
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
                        .testTag("add_task_title_input")
                )
                Text("Priority", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskPriority.entries.forEach { option ->
                        FilterChip(
                            selected = priority == option,
                            onClick = { priority = option },
                            label = { Text(option.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrystalFillStrong,
                                selectedLabelColor = TextPrimary
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            CrystalPrimaryButton(
                onClick = { if (title.isNotBlank()) onConfirm(title, priority) },
                enabled = title.isNotBlank(),
                height = 48.dp,
                modifier = Modifier.testTag("confirm_add_task_button")
            ) {
                Text("Save Task", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
