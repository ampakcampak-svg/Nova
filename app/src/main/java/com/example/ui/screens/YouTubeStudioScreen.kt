package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.IntegrationConfig
import com.example.data.IntegrationProvider
import com.example.data.IntegrationStatus
import com.example.data.JobSource
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.ExpandableCrystalPanel
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaScreenTopBar
import com.example.ui.components.PhaseNoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrystalBorder
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.IridescentPink
import com.example.ui.theme.OnCrystalPearl
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun YouTubeStudioScreen(
    integrations: List<IntegrationConfig>,
    onBack: () -> Unit,
    onSavePackage: (JobSource, String, String, String) -> Unit,
    onOpenSettings: () -> Unit
) {
    BackHandler(onBack = onBack)

    val ytConfig = remember(integrations) {
        integrations.firstOrNull { it.provider == IntegrationProvider.YOUTUBE.name }
    }
    val ytStatus = IntegrationStatus.safeParse(ytConfig?.status ?: IntegrationStatus.DISCONNECTED.name)

    var videoTitle by remember { mutableStateOf("") }
    var hookLine by remember { mutableStateOf("") }
    var descriptionDraft by remember { mutableStateOf("") }
    var checklistExpanded by remember { mutableStateOf(true) }

    val checklistItems = remember {
        listOf(
            "Opening 3-second retention hook scripted",
            "Thumbnail contrast concept defined",
            "Chapter timestamps planned",
            "Description links & CTA reviewed"
        )
    }
    val checkedStates = remember { mutableStateListOf(false, false, false, false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = IridescentPink,
        unfocusedBorderColor = CrystalBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = IridescentPink,
        unfocusedLabelColor = TextSecondary
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("youtube_studio_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            NovaScreenTopBar(
                title = "YouTube Studio",
                subtitle = "METADATA & PACKAGING · PHASE 1",
                onBack = onBack
            )
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentGlow = IridescentPink,
                onClick = onOpenSettings
            ) {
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.CloudOff, null, tint = IridescentPink)
                        Text("YouTube Data API", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    StatusPill(text = ytStatus.label, color = IridescentPink)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "External publishing and live analytics are disabled in Phase 1. Tap to review integration status in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentGlow = IridescentLavender,
                useIridescentBorder = true,
                contentPadding = 16.dp
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SmartDisplay, null, tint = IridescentPink)
                    Text("Upload Packaging Draft", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = videoTitle,
                    onValueChange = { videoTitle = it.take(100) },
                    label = { Text("YouTube Title (${videoTitle.length}/100)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("yt_title_input")
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = hookLine,
                    onValueChange = { hookLine = it.take(180) },
                    label = { Text("Opening Hook") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("yt_hook_input")
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = descriptionDraft,
                    onValueChange = { descriptionDraft = it.take(300) },
                    label = { Text("Chapters / Description Summary") },
                    minLines = 2,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("yt_description_input")
                )
                Spacer(Modifier.height(14.dp))
                CrystalPrimaryButton(
                    onClick = {
                        val checkedCount = checkedStates.count { it }
                        onSavePackage(
                            JobSource.YOUTUBE_STUDIO,
                            "YouTube Draft: ${videoTitle.trim()}",
                            "Checklist $checkedCount/4 ready · Hook: ${hookLine.trim().ifEmpty { "TBD" }}",
                            ""
                        )
                        videoTitle = ""
                        hookLine = ""
                        descriptionDraft = ""
                    },
                    enabled = videoTitle.isNotBlank(),
                    height = 50.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_yt_draft_button")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, null, tint = OnCrystalPearl, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Packaging Draft", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl)
                }
            }
        }

        item {
            ExpandableCrystalPanel(
                title = "Pre-Publish Checklist",
                subtitle = "${checkedStates.count { it }}/${checklistItems.size} complete",
                expanded = checklistExpanded,
                onToggle = { checklistExpanded = !checklistExpanded },
                accent = IridescentMint
            ) {
                checklistItems.forEachIndexed { index, label ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checkedStates[index],
                            onCheckedChange = { checkedStates[index] = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = IridescentMint,
                                checkmarkColor = OnCrystalPearl
                            )
                        )
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            }
        }

        item {
            PhaseNoticeBanner(
                text = "External publishing will unlock in Phase 2 once OAuth server-side credentials are configured.",
                accent = IridescentLavender
            )
        }
    }
}
