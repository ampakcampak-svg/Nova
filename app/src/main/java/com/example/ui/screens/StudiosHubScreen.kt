package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.navigation.NovaScreen
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.IridescentPink
import com.example.ui.theme.IridescentWarm
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun StudiosHubScreen(
    jobCount: Int,
    disconnectedCount: Int,
    onNavigate: (NovaScreen) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("studios_hub_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NovaScreenTopBar(
                title = "Studios",
                subtitle = "ALL CREATOR OS MODULES"
            )
        }

        item {
            HubDestinationCard(
                title = "Video Studio",
                subtitle = "Scene planner, aspect ratio specs & storyboard drafts. Rendering arrives in Phase 2.",
                badge = "DRAFT STUDIO",
                accent = IridescentCyan,
                icon = Icons.Rounded.VideoLibrary,
                tag = "hub_video_studio",
                onClick = { onNavigate(NovaScreen.VIDEO_STUDIO) }
            )
        }
        item {
            HubDestinationCard(
                title = "YouTube Studio",
                subtitle = "Title, hook, chapter outline & upload checklist. External publishing disabled in Phase 1.",
                badge = "DISCONNECTED",
                accent = IridescentPink,
                icon = Icons.Rounded.SmartDisplay,
                tag = "hub_youtube_studio",
                onClick = { onNavigate(NovaScreen.YOUTUBE_STUDIO) }
            )
        }
        item {
            HubDestinationCard(
                title = "App Development Studio",
                subtitle = "Architecture specs, sprint checklists & module readiness tracker.",
                badge = "READY",
                accent = IridescentLavender,
                icon = Icons.Rounded.Code,
                tag = "hub_app_dev_studio",
                onClick = { onNavigate(NovaScreen.APP_DEV_STUDIO) }
            )
        }
        item {
            HubDestinationCard(
                title = "Job History",
                subtitle = "Complete execution audit log across AI commands, demos, studios & project actions.",
                badge = "$jobCount LOGS",
                accent = IridescentMint,
                icon = Icons.Rounded.History,
                tag = "hub_job_history",
                onClick = { onNavigate(NovaScreen.JOB_HISTORY) }
            )
        }
        item {
            HubDestinationCard(
                title = "Zero-Cost AI Providers",
                subtitle = "Gemini Free, Groq Free & OpenRouter :free only. Server-encrypted keys, strict zero-spend lock.",
                badge = "FREE ONLY",
                accent = IridescentMint,
                icon = Icons.Rounded.Shield,
                tag = "hub_ai_providers",
                onClick = { onNavigate(NovaScreen.AI_PROVIDERS) }
            )
        }
        item {
            HubDestinationCard(
                title = "Integrations",
                subtitle = "Live health for Backend, Firestore, HyperFrames, n8n, Storage, YouTube OAuth & AI.",
                badge = "HEALTH MONITOR",
                accent = IridescentCyan,
                icon = Icons.Rounded.Hub,
                tag = "hub_integrations",
                onClick = { onNavigate(NovaScreen.INTEGRATIONS) }
            )
        }
        item {
            HubDestinationCard(
                title = "Settings & Metadata",
                subtitle = "Account, non-secret endpoints & security policy. Zero client-side API secrets.",
                badge = "$disconnectedCount OFFLINE",
                accent = IridescentWarm,
                icon = Icons.Rounded.Settings,
                tag = "hub_settings",
                onClick = { onNavigate(NovaScreen.SETTINGS) }
            )
        }
    }
}

@Composable
private fun HubDestinationCard(
    title: String,
    subtitle: String,
    badge: String,
    accent: Color,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        cornerRadius = 22.dp,
        accentGlow = accent,
        useIridescentBorder = true,
        onClick = onClick,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f))
                        .border(0.8.dp, accent.copy(alpha = 0.40f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(21.dp))
                }
                StatusPill(text = badge, color = accent, dot = false)
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Open $title",
                    tint = TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}
