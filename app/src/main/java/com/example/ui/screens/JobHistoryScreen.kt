package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.JobRecord
import com.example.data.JobSource
import com.example.data.JobStatus
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrystalFillStrong
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.IridescentPink
import com.example.ui.theme.IridescentWarm
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JobHistoryScreen(
    jobs: List<JobRecord>,
    onBack: () -> Unit,
    onDeleteJob: (JobRecord) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedSource by remember { mutableStateOf<JobSource?>(null) }
    val filtered = remember(jobs, selectedSource) {
        if (selectedSource == null) jobs else jobs.filter { it.source == selectedSource!!.name }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("job_history_screen")
    ) {
        NovaScreenTopBar(
            title = "Job History",
            subtitle = "${jobs.size} PERSISTENT EXECUTION LOGS",
            onBack = onBack
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedSource == null,
                onClick = { selectedSource = null },
                label = { Text("All (${jobs.size})") },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CrystalFillStrong,
                    selectedLabelColor = TextPrimary
                ),
                modifier = Modifier.testTag("job_filter_all")
            )
            JobSource.entries.forEach { src ->
                val count = jobs.count { it.source == src.name }
                if (count > 0 || src == JobSource.AUTOMATION || src == JobSource.AI_COMMAND) {
                    FilterChip(
                        selected = selectedSource == src,
                        onClick = { selectedSource = src },
                        label = { Text("${src.label} ($count)") },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = IridescentLavender.copy(alpha = 0.24f),
                            selectedLabelColor = TextPrimary
                        )
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 128.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Rounded.History,
                        title = "No execution logs yet",
                        description = "Run a demo workflow, create a project, or save a studio brief to populate your persistent audit trail.",
                        accent = IridescentCyan
                    )
                }
            } else {
                items(filtered, key = { it.id }) { job ->
                    val status = JobStatus.safeParse(job.status)
                    val color = when (status) {
                        JobStatus.COMPLETED -> IridescentMint
                        JobStatus.PENDING -> IridescentWarm
                        JobStatus.RUNNING -> IridescentCyan
                        JobStatus.FAILED -> IridescentPink
                    }
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp,
                        accentGlow = color,
                        contentPadding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlowRow(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusPill(JobSource.safeParse(job.source).label, IridescentLavender, dot = false)
                                StatusPill(status.label, color)
                                if (job.demoRun) {
                                    StatusPill("DEMO", IridescentWarm, dot = false)
                                }
                            }
                            IconButton(
                                onClick = { onDeleteJob(job) },
                                modifier = Modifier.testTag("delete_job_${job.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete job log",
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(job.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        if (job.summary.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(job.summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        if (job.durationMs > 0L) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "DURATION · ${job.durationMs} ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}
