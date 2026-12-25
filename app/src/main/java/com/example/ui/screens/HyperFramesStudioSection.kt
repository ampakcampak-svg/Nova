package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.CrystalSecondaryButton
import com.example.ui.components.ExpandableCrystalPanel
import com.example.ui.components.GlassCard
import com.example.ui.components.HyperFramesPreviewPlayer
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrystalBorder
import com.example.ui.theme.CrystalPearl
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.IridescentPink
import com.example.ui.theme.IridescentWarm
import com.example.ui.theme.MidnightBase
import com.example.ui.theme.OnCrystalPearl
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.video.HyperFramesAspect
import com.example.video.HyperFramesComposer
import com.example.video.HyperFramesComposition
import com.example.video.HyperFramesScene
import com.example.video.HyperFramesTransition
import com.example.video.RenderJobState
import com.example.video.RenderJobStatus
import com.example.video.SubtitleCue
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HyperFramesStudioSection(
    renderJobState: RenderJobState,
    missingBackendRequirements: List<String>,
    isBackendConfigured: Boolean,
    onSubmitRender: (HyperFramesComposition, String) -> Unit,
    onPollRender: (String) -> Unit,
    onRetryRender: (String) -> Unit
) {
    var composition by remember { mutableStateOf(HyperFramesComposer.starterComposition()) }
    var showSource by remember { mutableStateOf(false) }

    val generatedHtml = remember(composition) { HyperFramesComposer.buildHtml(composition) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = IridescentCyan,
        unfocusedBorderColor = CrystalBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = IridescentCyan,
        unfocusedLabelColor = TextSecondary
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Composition Status & Backend Readiness Card
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            accentGlow = if (isBackendConfigured) IridescentMint else IridescentWarm,
            useIridescentBorder = true,
            contentPadding = 14.dp
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill("COMPOSITION ${composition.status.label}", IridescentMint)
                StatusPill(
                    text = if (isBackendConfigured) "BACKEND CONFIGURED" else "BACKEND OFFLINE",
                    color = if (isBackendConfigured) IridescentCyan else IridescentWarm
                )
                StatusPill("${composition.scenes.size} SCENES · ${String.format(Locale.US, "%.1fs", composition.totalDurationSec)}", IridescentLavender, dot = false)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "HTML/CSS/JS deterministic timeline with seekable window.__timelines & optional WebGL 2 backdrop.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        // Live Interactive Preview Player
        HyperFramesPreviewPlayer(
            htmlSource = generatedHtml,
            aspect = composition.aspect,
            totalDurationSec = composition.totalDurationSec
        )

        // Composition Settings
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            accentGlow = IridescentCyan,
            contentPadding = 16.dp
        ) {
            Text("Composition Settings", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = composition.title,
                onValueChange = { composition = composition.copy(title = it.take(120)) },
                label = { Text("Composition Title") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hf_title_input")
            )
            Spacer(Modifier.height(10.dp))
            Text("Canvas Format", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HyperFramesAspect.entries.forEach { aspect ->
                    FilterChip(
                        selected = composition.aspect == aspect,
                        onClick = { composition = composition.copy(aspect = aspect) },
                        label = { Text(aspect.label) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = IridescentCyan.copy(alpha = 0.24f),
                            selectedLabelColor = TextPrimary
                        )
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Frame Rate", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(24, 30, 60).forEach { fps ->
                    FilterChip(
                        selected = composition.fps == fps,
                        onClick = { composition = composition.copy(fps = fps) },
                        label = { Text("$fps FPS") },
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
                value = composition.audioUrl,
                onValueChange = { composition = composition.copy(audioUrl = it.take(300)) },
                label = { Text("Optional Music Track (https:// URL)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = composition.narrationUrl,
                onValueChange = { composition = composition.copy(narrationUrl = it.take(300)) },
                label = { Text("Optional Narration / Voiceover (https:// URL)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hf_narration_input")
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Subtitles (${composition.subtitles.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                CrystalSecondaryButton(
                    onClick = {
                        val lastEnd = composition.subtitles.maxOfOrNull { it.endSec } ?: 0f
                        val nextEnd = (lastEnd + 2.5f).coerceAtMost(composition.totalDurationSec)
                        val start = lastEnd.coerceAtMost((nextEnd - 0.5f).coerceAtLeast(0f))
                        composition = composition.copy(
                            subtitles = composition.subtitles + SubtitleCue(
                                startSec = start,
                                endSec = nextEnd.coerceAtLeast(start + 0.5f),
                                text = "Caption ${composition.subtitles.size + 1}"
                            )
                        )
                    },
                    height = 48.dp,
                    modifier = Modifier.testTag("hf_add_subtitle_button")
                ) {
                    Icon(Icons.Rounded.Add, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Cue", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            }
            composition.subtitles.forEachIndexed { subIdx, cue ->
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = cue.text,
                        onValueChange = { updated ->
                            composition = composition.copy(
                                subtitles = composition.subtitles.toMutableList().also {
                                    it[subIdx] = cue.copy(text = updated.take(160))
                                }
                            )
                        },
                        label = {
                            Text("${String.format(Locale.US, "%.1f", cue.startSec)}s–${String.format(Locale.US, "%.1f", cue.endSec)}s")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            composition = composition.copy(
                                subtitles = composition.subtitles.filterIndexed { i, _ -> i != subIdx }
                            )
                        }
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, "Remove subtitle cue", tint = TextMuted)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("3D Crystal Backdrop (WebGL 2)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text("Deterministic shader synced to frame time", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                Switch(
                    checked = composition.includeThreeJsBackdrop,
                    onCheckedChange = { composition = composition.copy(includeThreeJsBackdrop = it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OnCrystalPearl,
                        checkedTrackColor = IridescentCyan
                    )
                )
            }
        }

        // Scene Timeline Editor
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Scenes & Timing", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            if (composition.scenes.size < 6) {
                CrystalSecondaryButton(
                    onClick = {
                        val nextIdx = composition.scenes.size + 1
                        composition = composition.copy(
                            scenes = composition.scenes + HyperFramesScene(
                                title = "Scene $nextIdx",
                                subtitle = "Add animated caption or image URL",
                                durationSec = 3.0f,
                                transition = HyperFramesTransition.FADE,
                                accentHex = listOf("#9BE8F5", "#CBB8FF", "#A8F0D1", "#F6C4DB")[nextIdx % 4]
                            )
                        )
                    },
                    height = 48.dp,
                    modifier = Modifier.testTag("hf_add_scene_button")
                ) {
                    Icon(Icons.Rounded.Add, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Scene", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            }
        }

        composition.scenes.forEachIndexed { idx, scene ->
            SceneEditorCard(
                index = idx,
                scene = scene,
                canDelete = composition.scenes.size > 1,
                fieldColors = fieldColors,
                onChange = { updated ->
                    composition = composition.copy(
                        scenes = composition.scenes.toMutableList().also { it[idx] = updated }
                    )
                },
                onDelete = {
                    composition = composition.copy(
                        scenes = composition.scenes.filterIndexed { i, _ -> i != idx }
                    )
                }
            )
        }

        // Generated HyperFrames HTML/CSS/JS Source Viewer
        ExpandableCrystalPanel(
            title = "Generated HyperFrames HTML",
            subtitle = "${generatedHtml.length} chars · CSP-hardened composition",
            expanded = showSource,
            onToggle = { showSource = !showSource },
            accent = IridescentLavender
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MidnightBase)
                    .border(0.8.dp, CrystalBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = generatedHtml.take(2600) + if (generatedHtml.length > 2600) "\n… (truncated preview)" else "",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextSecondary
                )
            }
        }

        // Honest Cloud MP4 Rendering Adapter Card
        val renderAccent = when (renderJobState.status) {
            RenderJobStatus.COMPLETED -> IridescentMint
            RenderJobStatus.RENDERING, RenderJobStatus.QUEUED -> IridescentCyan
            RenderJobStatus.FAILED -> IridescentPink
            RenderJobStatus.DISCONNECTED -> IridescentWarm
        }

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hf_render_status_card"),
            accentGlow = renderAccent,
            useIridescentBorder = true,
            contentPadding = 16.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isBackendConfigured) Icons.Rounded.CloudUpload else Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = renderAccent
                    )
                    Text("MP4 Cloud Render", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                }
                StatusPill(renderJobState.status.label, renderAccent)
            }
            Spacer(Modifier.height(8.dp))
            if (renderJobState.jobId.isNotBlank()) {
                Text(
                    text = "JOB ID · ${renderJobState.jobId}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextMuted
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = renderJobState.message.ifBlank { "Ready to send composition to remote render backend." },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            if (renderJobState.status == RenderJobStatus.RENDERING || renderJobState.progressPercent > 0) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (renderJobState.progressPercent.coerceIn(0, 100) / 100f) },
                    color = renderAccent,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                )
            }
            if (renderJobState.errorDetail.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = renderJobState.errorDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (renderJobState.status == RenderJobStatus.FAILED) IridescentPink else IridescentWarm
                )
            }
            if (!isBackendConfigured) {
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Missing to enable MP4 export:", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    missingBackendRequirements.forEach { req ->
                        Text("· $req", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
            }
            if (renderJobState.outputUrl.isNotBlank() && renderJobState.status == RenderJobStatus.COMPLETED) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Output: ${renderJobState.outputUrl}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = IridescentMint
                )
            }
            Spacer(Modifier.height(14.dp))
            CrystalPrimaryButton(
                onClick = { onSubmitRender(composition, generatedHtml) },
                height = 50.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hf_queue_render_button")
            ) {
                Icon(Icons.Rounded.CloudUpload, null, tint = OnCrystalPearl, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isBackendConfigured) "Render MP4 on Backend" else "Check Backend & Log Job",
                    style = MaterialTheme.typography.labelLarge,
                    color = OnCrystalPearl
                )
            }
            if (renderJobState.jobId.isNotBlank() && isBackendConfigured &&
                (renderJobState.status == RenderJobStatus.QUEUED || renderJobState.status == RenderJobStatus.RENDERING)
            ) {
                Spacer(Modifier.height(8.dp))
                CrystalSecondaryButton(
                    onClick = { onPollRender(renderJobState.jobId) },
                    height = 48.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = IridescentCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh Render Status", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            }
            if (renderJobState.retryable && renderJobState.jobId.isNotBlank() && isBackendConfigured) {
                Spacer(Modifier.height(8.dp))
                CrystalSecondaryButton(
                    onClick = { onRetryRender(renderJobState.jobId) },
                    accent = IridescentPink,
                    height = 48.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Replay, null, tint = IridescentPink, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry Render Job", style = MaterialTheme.typography.labelLarge, color = IridescentPink)
                }
            }
        }
    }
}

@Composable
private fun SceneEditorCard(
    index: Int,
    scene: HyperFramesScene,
    canDelete: Boolean,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onChange: (HyperFramesScene) -> Unit,
    onDelete: () -> Unit
) {
    val swatches = listOf(
        "#9BE8F5" to IridescentCyan,
        "#CBB8FF" to IridescentLavender,
        "#A8F0D1" to IridescentMint,
        "#F6C4DB" to IridescentPink,
        "#F2DCB0" to IridescentWarm
    )
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill("SCENE ${index + 1} · ${String.format(Locale.US, "%.1fs", scene.durationSec)}", IridescentCyan, dot = false)
            if (canDelete) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, "Remove scene", tint = TextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = scene.title,
            onValueChange = { onChange(scene.copy(title = it.take(120))) },
            label = { Text("Headline") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = scene.subtitle,
            onValueChange = { onChange(scene.copy(subtitle = it.take(200))) },
            label = { Text("Subtitle") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = scene.imageUrl,
            onValueChange = { onChange(scene.copy(imageUrl = it.take(300))) },
            label = { Text("Optional Background Image (https://)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Text("Duration: ${String.format(Locale.US, "%.1f", scene.durationSec)}s", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Slider(
            value = scene.durationSec,
            onValueChange = { onChange(scene.copy(durationSec = it)) },
            valueRange = 1f..12f,
            colors = SliderDefaults.colors(
                thumbColor = CrystalPearl,
                activeTrackColor = IridescentCyan,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
            )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HyperFramesTransition.entries.forEach { tr ->
                FilterChip(
                    selected = scene.transition == tr,
                    onClick = { onChange(scene.copy(transition = tr)) },
                    label = { Text(tr.label) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = IridescentLavender.copy(alpha = 0.24f),
                        selectedLabelColor = TextPrimary
                    )
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Accent:", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(Modifier.width(6.dp))
            swatches.forEach { (hex, col) ->
                val selected = scene.accentHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onChange(scene.copy(accentHex = hex)) }
                        .semantics {
                            contentDescription = "Select accent color $hex${if (selected) " (selected)" else ""}"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(col)
                            .border(if (selected) 2.5.dp else 0.8.dp, Color.White, CircleShape)
                    )
                }
            }
        }
    }
}
