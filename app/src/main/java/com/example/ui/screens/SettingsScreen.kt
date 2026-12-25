package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartDisplay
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.IntegrationConfig
import com.example.data.IntegrationProvider
import com.example.data.IntegrationStatus
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.CrystalSecondaryButton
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

@Composable
fun SettingsScreen(
    userEmail: String,
    integrations: List<IntegrationConfig>,
    onBack: () -> Unit,
    onOpenAiProviders: () -> Unit = {},
    onOpenIntegrations: () -> Unit = {},
    onSaveEndpoint: (IntegrationConfig, String) -> Unit,
    onTestConnection: (IntegrationConfig, String) -> Unit,
    onResetDisconnected: (IntegrationConfig) -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(onBack = onBack)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            NovaScreenTopBar(
                title = "Settings",
                subtitle = "INTEGRATIONS & SECURITY ARCHITECTURE",
                onBack = onBack
            )
        }

        item {
            PhaseNoticeBanner(
                text = stringResource(R.string.security_keys_notice),
                accent = IridescentLavender
            )
        }

        // Frosted Account Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentGlow = IridescentMint,
                useIridescentBorder = true,
                contentPadding = 16.dp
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
                        Text("Signed-in Creator", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(
                            text = userEmail.ifBlank { "Google Account" },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    StatusPill("AUTHENTICATED", IridescentMint)
                }
                Spacer(Modifier.height(14.dp))
                CrystalSecondaryButton(
                    onClick = onSignOut,
                    accent = IridescentPink,
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = IridescentPink,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out", style = MaterialTheme.typography.labelLarge, color = IridescentPink)
                }
            }
        }

        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_ai_providers_card"),
                cornerRadius = 22.dp,
                useIridescentBorder = true,
                accentGlow = IridescentMint,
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
                        Icon(Icons.Rounded.Shield, null, tint = IridescentMint, modifier = Modifier.size(20.dp))
                        Text("Zero-Cost AI Providers", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    StatusPill("FREE ONLY", IridescentMint, dot = false)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Manage Gemini Free, Groq Free & OpenRouter :free models with encrypted server-side keys and blocked paid fallbacks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(12.dp))
                CrystalPrimaryButton(
                    onClick = onOpenAiProviders,
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_ai_providers_button")
                ) {
                    Icon(Icons.Rounded.Shield, null, tint = OnCrystalPearl, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open AI Provider Dashboard", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl)
                }
                Spacer(Modifier.height(8.dp))
                CrystalSecondaryButton(
                    onClick = onOpenIntegrations,
                    accent = IridescentCyan,
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_integrations_button")
                ) {
                    Icon(Icons.Rounded.Hub, null, tint = IridescentCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Live Integrations Health", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            }
        }

        item {
            Text(
                text = "External Integrations",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        }

        items(integrations, key = { it.id.ifBlank { it.provider } }) { config ->
            IntegrationCard(
                config = config,
                onSave = { hint -> onSaveEndpoint(config, hint) },
                onTest = { hint -> onTestConnection(config, hint) },
                onReset = { onResetDisconnected(config) }
            )
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Security, null, tint = IridescentMint, modifier = Modifier.size(18.dp))
                    Text("Zero Client-Side Secrets Guarantee", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Only non-secret metadata (base URL hints, channel handles, and connection status) are saved in your private Firestore document. Secret API keys are rejected by security rules.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun IntegrationCard(
    config: IntegrationConfig,
    onSave: (String) -> Unit,
    onTest: (String) -> Unit,
    onReset: () -> Unit
) {
    val provider = IntegrationProvider.safeParse(config.provider)
    val status = IntegrationStatus.safeParse(config.status)
    var endpointHint by remember(config.endpointHint) { mutableStateOf(config.endpointHint) }

    val statusColor = when (status) {
        IntegrationStatus.CONNECTED -> IridescentMint
        IntegrationStatus.ERROR -> IridescentPink
        IntegrationStatus.DISCONNECTED -> IridescentWarm
    }
    val icon = when (provider) {
        IntegrationProvider.OPENAI -> Icons.Rounded.Api
        IntegrationProvider.N8N -> Icons.Rounded.Hub
        IntegrationProvider.STORAGE -> Icons.Rounded.CloudQueue
        IntegrationProvider.YOUTUBE -> Icons.Rounded.SmartDisplay
    }
    val iconTint = when (provider) {
        IntegrationProvider.OPENAI -> IridescentMint
        IntegrationProvider.N8N -> IridescentLavender
        IntegrationProvider.STORAGE -> IridescentCyan
        IntegrationProvider.YOUTUBE -> IridescentPink
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("integration_card_${provider.name.lowercase()}"),
        cornerRadius = 22.dp,
        accentGlow = statusColor,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Icon(icon, contentDescription = provider.displayName, tint = iconTint, modifier = Modifier.size(21.dp))
                Column {
                    Text(provider.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(provider.subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
            StatusPill(text = status.label, color = statusColor)
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = endpointHint,
            onValueChange = { endpointHint = it.take(200) },
            label = { Text("Non-secret endpoint / handle") },
            placeholder = { Text(provider.hintPlaceholder, color = TextMuted) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = iconTint,
                unfocusedBorderColor = CrystalBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedLabelColor = iconTint,
                unfocusedLabelColor = TextSecondary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("integration_input_${provider.name.lowercase()}")
        )

        if (config.statusMessage.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = config.statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (status == IntegrationStatus.ERROR) IridescentPink else TextSecondary
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CrystalPrimaryButton(
                onClick = { onSave(endpointHint) },
                height = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("integration_save_${provider.name.lowercase()}")
            ) {
                Icon(Icons.Rounded.Save, null, tint = OnCrystalPearl, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl, maxLines = 1)
            }
            CrystalSecondaryButton(
                onClick = { onTest(endpointHint) },
                accent = IridescentLavender,
                height = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("integration_test_${provider.name.lowercase()}")
            ) {
                Icon(Icons.Rounded.Refresh, null, tint = IridescentLavender, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Verify", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
            }
        }
        if (status != IntegrationStatus.DISCONNECTED || endpointHint.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            CrystalSecondaryButton(
                onClick = {
                    endpointHint = ""
                    onReset()
                },
                height = 48.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("integration_reset_${provider.name.lowercase()}")
            ) {
                Text("Reset to Disconnected", style = MaterialTheme.typography.labelLarge, color = TextSecondary, maxLines = 1)
            }
        }
    }
}
