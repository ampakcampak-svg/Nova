package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.JobSource
import com.example.data.Project
import com.example.data.ProjectCategory
import com.example.data.TaskPriority
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.ExpandableCrystalPanel
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.iridescentBorderBrush
import com.example.ui.theme.CrystalBorder
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.OnCrystalPearl
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AppDevStudioScreen(
    projects: List<Project>,
    onBack: () -> Unit,
    onAddDevTask: (String, TaskPriority) -> Unit,
    onLogSpec: (JobSource, String, String, String) -> Unit
) {
    BackHandler(onBack = onBack)

    var specTitle by remember { mutableStateOf("") }
    var specDetail by remember { mutableStateOf("") }
    var matrixExpanded by remember { mutableStateOf(true) }

    val appProjects = remember(projects) {
        projects.filter { it.category == ProjectCategory.APP_DEV.name }
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_dev_studio)
    } else null

    val modules = listOf(
        Triple("Compose Crystal Shell", "READY", IridescentMint),
        Triple("Firebase Auth & Firestore", "READY", IridescentMint),
        Triple("Firebase AI Logic Streaming", "READY", IridescentMint),
        Triple("External Webhook Runner", "PHASE 2", IridescentLavender),
        Triple("Video Render Worker", "PHASE 2", IridescentLavender),
        Triple("YouTube Upload OAuth", "PHASE 2", IridescentLavender)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("app_dev_studio_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            NovaScreenTopBar(
                title = "App Dev Studio",
                subtitle = "ARCHITECTURE & SPRINT TRACKER",
                onBack = onBack
            )
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 8.5f)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, iridescentBorderBrush(0.42f), RoundedCornerShape(24.dp))
            ) {
                AsyncImage(
                    model = R.drawable.img_dev_studio,
                    contentDescription = stringResource(R.string.cd_dev_studio),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    IridescentLavender.copy(alpha = 0.24f),
                                    Color(0x660A0C12),
                                    IridescentCyan.copy(alpha = 0.20f)
                                )
                            )
                        )
                )
            }
        }

        item {
            ExpandableCrystalPanel(
                title = "NOVA Module Matrix",
                subtitle = "3 ready · 3 planned for Phase 2",
                expanded = matrixExpanded,
                onToggle = { matrixExpanded = !matrixExpanded },
                accent = IridescentLavender
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    modules.forEach { (name, state, accent) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = accent, modifier = Modifier.size(16.dp))
                                Text(name, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 2)
                            }
                            StatusPill(state, accent, dot = false)
                        }
                    }
                }
            }
        }

        item {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = IridescentLavender,
                unfocusedBorderColor = CrystalBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedLabelColor = IridescentLavender,
                unfocusedLabelColor = TextSecondary
            )
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentGlow = IridescentCyan,
                useIridescentBorder = true,
                contentPadding = 16.dp
            ) {
                Text("Queue Feature Spec / Dev Task", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = specTitle,
                    onValueChange = { specTitle = it.take(120) },
                    label = { Text("Feature or Sprint Item") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dev_spec_title_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = specDetail,
                    onValueChange = { specDetail = it.take(280) },
                    label = { Text("Technical Notes") },
                    minLines = 2,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dev_spec_notes_input")
                )
                Spacer(Modifier.height(14.dp))
                CrystalPrimaryButton(
                    onClick = {
                        val title = specTitle.trim()
                        onAddDevTask(title, TaskPriority.HIGH)
                        onLogSpec(
                            JobSource.APP_DEV,
                            "Dev Spec: $title",
                            specDetail.trim().ifEmpty { "Queued from App Dev Studio." },
                            appProjects.firstOrNull()?.id.orEmpty()
                        )
                        specTitle = ""
                        specDetail = ""
                    },
                    enabled = specTitle.isNotBlank(),
                    height = 50.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("queue_dev_task_button")
                ) {
                    Icon(Icons.Rounded.AddTask, null, tint = OnCrystalPearl, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add to Tasks & Job History", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl)
                }
            }
        }

        if (appProjects.isNotEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), accentGlow = IridescentCyan) {
                    Text("Active App Dev Projects", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    appProjects.forEach { p ->
                        Text("· ${p.title} (${p.progress}%)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }
    }
}
