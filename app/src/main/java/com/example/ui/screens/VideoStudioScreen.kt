package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.CrystalSecondaryButton
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaScreenTopBar
import com.example.ui.components.PhaseNoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.iridescentBorderBrush
import com.example.ui.theme.CrystalBorder
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentWarm
import com.example.ui.theme.OnCrystalPearl
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.video.HyperFramesComposition
import com.example.video.RenderJobState

@Composable
fun VideoStudioScreen(
    projects: List<Project>,
    renderJobState: RenderJobState,
    missingBackendRequirements: List<String>,
    isBackendConfigured: Boolean,
    onSubmitRender: (HyperFramesComposition, String) -> Unit,
    onPollRender: (String) -> Unit,
    onRetryRender: (String) -> Unit,
    onBack: () -> Unit,
    onSaveDraft: (JobSource, String, String, String) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var scriptBrief by remember { mutableStateOf("") }
    var selectedRatio by remember { mutableStateOf("9:16 Vertical") }
    var selectedFps by remember { mutableStateOf("30 FPS") }
    val videoProjects = remember(projects) {
        projects.filter { it.category == ProjectCategory.VIDEO.name || it.category == ProjectCategory.YOUTUBE.name }
    }
    val linkedProjectId = videoProjects.firstOrNull()?.id.orEmpty()

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_video_studio)
    } else null

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = IridescentCyan,
        unfocusedBorderColor = CrystalBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = IridescentCyan,
        unfocusedLabelColor = TextSecondary
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("video_studio_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            NovaScreenTopBar(
                title = "Video Studio",
                subtitle = "HYPERFRAMES · CRYSTAL ENGINE",
                onBack = onBack
            )
        }

        // Segmented Mode Toggle: HyperFrames Engine vs Production Brief
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedTab == 0) {
                    CrystalPrimaryButton(
                        onClick = { selectedTab = 0 },
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_tab_hyperframes")
                    ) {
                        Text("HyperFrames", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl, maxLines = 1)
                    }
                } else {
                    CrystalSecondaryButton(
                        onClick = { selectedTab = 0 },
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_tab_hyperframes")
                    ) {
                        Text("HyperFrames", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                    }
                }

                if (selectedTab == 1) {
                    CrystalPrimaryButton(
                        onClick = { selectedTab = 1 },
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_tab_brief")
                    ) {
                        Text("Briefs & Projects", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl, maxLines = 1)
                    }
                } else {
                    CrystalSecondaryButton(
                        onClick = { selectedTab = 1 },
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_tab_brief")
                    ) {
                        Text("Briefs & Projects", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                    }
                }
            }
        }

        if (selectedTab == 0) {
            item {
                HyperFramesStudioSection(
                    renderJobState = renderJobState,
                    missingBackendRequirements = missingBackendRequirements,
                    isBackendConfigured = isBackendConfigured,
                    onSubmitRender = onSubmitRender,
                    onPollRender = onPollRender,
                    onRetryRender = onRetryRender
                )
            }
        } else {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 8.5f)
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, iridescentBorderBrush(0.42f), RoundedCornerShape(24.dp))
                ) {
                    AsyncImage(
                        model = R.drawable.img_video_studio,
                        contentDescription = stringResource(R.string.cd_video_studio),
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
                                        IridescentCyan.copy(alpha = 0.22f),
                                        Color(0x660A0C12),
                                        IridescentLavender.copy(alpha = 0.25f)
                                    )
                                )
                            )
                    )
                }
            }

            item {
                PhaseNoticeBanner(
                    text = "Local HyperFrames preview works offline. Cloud MP4 rendering requires configuring the separate /render-server backend.",
                    accent = IridescentWarm
                )
            }

            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentGlow = IridescentCyan,
                    useIridescentBorder = true,
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Production Brief", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        StatusPill("DRAFT ONLY", IridescentLavender, dot = false)
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(120) },
                        label = { Text("Video Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_title_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Aspect Ratio", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("9:16 Vertical", "16:9 Wide", "1:1 Square").forEach { ratio ->
                            FilterChip(
                                selected = selectedRatio == ratio,
                                onClick = { selectedRatio = ratio },
                                label = { Text(ratio) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = IridescentCyan.copy(alpha = 0.24f),
                                    selectedLabelColor = TextPrimary
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Frame Rate Target", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("24 FPS", "30 FPS", "60 FPS").forEach { fps ->
                            FilterChip(
                                selected = selectedFps == fps,
                                onClick = { selectedFps = fps },
                                label = { Text(fps) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = IridescentLavender.copy(alpha = 0.26f),
                                    selectedLabelColor = TextPrimary
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = scriptBrief,
                        onValueChange = { scriptBrief = it.take(350) },
                        label = { Text("Hook / Shotlist Notes") },
                        minLines = 3,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_notes_input")
                    )
                    Spacer(Modifier.height(14.dp))
                    CrystalPrimaryButton(
                        onClick = {
                            onSaveDraft(
                                JobSource.VIDEO_STUDIO,
                                "Video Brief: ${title.trim()}",
                                "$selectedRatio · $selectedFps · ${scriptBrief.trim().ifEmpty { "Ready for Phase 2 render engine." }}",
                                linkedProjectId
                            )
                            title = ""
                            scriptBrief = ""
                        },
                        enabled = title.isNotBlank(),
                        height = 50.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_video_draft_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, null, tint = OnCrystalPearl, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Queue Brief (Phase 2)", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl)
                    }
                }
            }

            if (videoProjects.isNotEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), accentGlow = IridescentLavender) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.VideoLibrary, null, tint = IridescentLavender)
                            Text("Linked Video/YouTube Projects", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        Spacer(Modifier.height(8.dp))
                        videoProjects.take(4).forEach { proj ->
                            Text(
                                text = "· ${proj.title} (${proj.progress}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
