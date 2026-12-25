package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.ai.BackendHealthSnapshot
import com.example.ai.ServiceHealthItem
import com.example.data.OutputAssetRecord
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.CrystalSecondaryButton
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaScreenTopBar
import com.example.ui.components.PhaseNoticeBanner
import com.example.ui.components.StatusPill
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
fun IntegrationsScreen(
    health: BackendHealthSnapshot,
    isChecking: Boolean,
    outputs: List<OutputAssetRecord>,
    onBack: () -> Unit,
    onRefreshHealth: () -> Unit,
    onOpenAiProviders: () -> Unit,
    onOpenSettings: () -> Unit,
    onConnectYoutube: ((String) -> Unit) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val connectedCount = health.services.count { it.connected }
    val ytConnected = health.services.any { it.id == "youtube" && it.connected }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("integrations_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            NovaScreenTopBar(
                title = "Integrations",
                subtitle = "LIVE SERVICE HEALTH & ADAPTERS",
                onBack = onBack
            )
        }

        item {
            PhaseNoticeBanner(
                text = if (health.backendReachable) {
                    "Live health snapshot from backend (${health.checkedAtLabel}). Disconnected adapters remain disabled until configured server-side."
                } else {
                    "Backend is currently OFFLINE. Services are honestly marked DISCONNECTED until HYPERFRAMES_RENDER_URL is deployed and verified."
                },
                accent = if (health.backendReachable) IridescentMint else IridescentWarm
            )
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentGlow = if (connectedCount > 0) IridescentMint else IridescentWarm,
                useIridescentBorder = true,
                contentPadding = 16.dp
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        text = "$connectedCount / ${health.services.size} READY",
                        color = if (connectedCount > 0) IridescentMint else IridescentWarm
                    )
                    StatusPill(
                        text = if (health.backendConfigured) "HTTPS URL SET" else "NO BACKEND URL",
                        color = if (health.backendConfigured) IridescentCyan else IridescentPink,
                        dot = false
                    )
                }
                Spacer(Modifier.height(12.dp))
                CrystalPrimaryButton(
                    onClick = onRefreshHealth,
                    loading = isChecking,
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("integrations_refresh_button")
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = OnCrystalPearl, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Run Live Health Check", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CrystalSecondaryButton(
                        onClick = onOpenAiProviders,
                        accent = IridescentMint,
                        height = 48.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("AI Providers", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                    }
                    CrystalSecondaryButton(
                        onClick = onOpenSettings,
                        accent = IridescentLavender,
                        height = 48.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Settings", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                    }
                }
            }
        }

        items(health.services, key = { it.id }) { svc ->
            ServiceHealthCard(item = svc)
        }

        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("integrations_youtube_oauth_card"),
                accentGlow = if (ytConnected) IridescentMint else IridescentPink,
                contentPadding = 16.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.SmartDisplay, null, tint = IridescentPink, modifier = Modifier.size(20.dp))
                    Text("YouTube OAuth 2.0", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "OAuth secrets stay strictly on the Node.js backend. Videos never publish without explicit human approval.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(12.dp))
                CrystalSecondaryButton(
                    onClick = {
                        onConnectYoutube { authUrl ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)))
                            }
                        }
                    },
                    enabled = health.backendReachable,
                    accent = IridescentPink,
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("integrations_connect_youtube_button")
                ) {
                    Icon(Icons.Rounded.Link, null, tint = if (health.backendReachable) IridescentPink else TextMuted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (health.backendReachable) "Authorize Channel via OAuth" else "Backend Offline (OAuth Unavailable)",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (health.backendReachable) TextPrimary else TextMuted,
                        maxLines = 1
                    )
                }
            }
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentGlow = IridescentCyan,
                contentPadding = 16.dp
            ) {
                Text("Cloud Output Assets (${outputs.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                if (outputs.isEmpty()) {
                    Text(
                        text = "No rendered output files stored yet. Connect Cloud Storage and the HyperFrames render worker to persist MP4 outputs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        outputs.take(10).forEach { asset ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(asset.fileName, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text(
                                        text = "${asset.contentType} · ${asset.sizeBytes / 1024} KB · ${asset.storageProvider}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = TextMuted
                                    )
                                }
                                StatusPill(
                                    text = asset.status,
                                    color = if (asset.status == "UPLOADED") IridescentMint else IridescentWarm,
                                    dot = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceHealthCard(item: ServiceHealthItem) {
    val accent = when {
        item.connected -> IridescentMint
        item.status == "ERROR" -> IridescentPink
        else -> IridescentWarm
    }
    val icon = when (item.id) {
        "backend" -> Icons.Rounded.CloudQueue
        "firestore" -> Icons.Rounded.Storage
        "ai" -> Icons.Rounded.Shield
        "renderer" -> Icons.Rounded.VideoLibrary
        "n8n" -> Icons.Rounded.Hub
        "storage" -> Icons.Rounded.CloudQueue
        "youtube" -> Icons.Rounded.SmartDisplay
        else -> Icons.Rounded.CloudOff
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("health_card_${item.id}"),
        cornerRadius = 20.dp,
        accentGlow = accent,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .border(0.8.dp, accent.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.connected) Icons.Rounded.CheckCircle else icon,
                        contentDescription = item.label,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(item.label, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            StatusPill(text = item.status, color = accent)
        }
        Spacer(Modifier.height(6.dp))
        Text(text = item.detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}
