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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiErrorRecord
import com.example.ai.AiProviderId
import com.example.ai.AiProviderState
import com.example.ai.AiRoutingMode
import com.example.ai.AiUsageStats
import com.example.ai.ProviderConnectionStatus
import com.example.ai.ZeroCostTaskType
import com.example.ui.components.CrystalIconCircleButton
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.CrystalSecondaryButton
import com.example.ui.components.ExpandableCrystalPanel
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaScreenTopBar
import com.example.ui.components.PhaseNoticeBanner
import com.example.ui.components.StatusPill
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
fun AiProvidersScreen(
    providers: List<AiProviderState>,
    routingMode: AiRoutingMode,
    selectedProvider: AiProviderId,
    usageStats: AiUsageStats,
    errorHistory: List<AiErrorRecord>,
    isGatewayConfigured: Boolean,
    testingProvider: AiProviderId?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSetRoutingMode: (AiRoutingMode) -> Unit,
    onSelectProvider: (AiProviderId) -> Unit,
    onSelectFreeModel: (AiProviderId, String) -> Unit,
    onSaveServerKey: (AiProviderId, String) -> Unit,
    onRemoveServerKey: (AiProviderId) -> Unit,
    onTestProvider: (AiProviderId) -> Unit
) {
    BackHandler(onBack = onBack)
    var errorsExpanded by remember { mutableStateOf(errorHistory.isNotEmpty()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_providers_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            NovaScreenTopBar(
                title = "Zero-Cost AI",
                subtitle = "VERIFIED FREE MODELS · NO PAID FALLBACK",
                onBack = onBack,
                trailing = {
                    if (isGatewayConfigured) {
                        CrystalIconCircleButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Refresh provider states from server",
                            onClick = onRefresh,
                            tint = IridescentCyan,
                            modifier = Modifier.testTag("ai_providers_refresh_button")
                        )
                    }
                }
            )
        }

        // Strict zero-spending protection lock banner
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                useIridescentBorder = true,
                accentGlow = IridescentMint,
                contentPadding = 16.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = IridescentMint, modifier = Modifier.size(22.dp))
                    Text(
                        text = "Zero-Spending Lock Active",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill("PAID FALLBACK: BLOCKED", IridescentMint, dot = false)
                    StatusPill("AUTO-BILLING: DISABLED", IridescentCyan, dot = false)
                    StatusPill("KEYS: SERVER ONLY", IridescentLavender, dot = false)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Only verified free-tier models are allowed. Requests stop cleanly when free quotas run out. NOVA never buys credits, upgrades plans, or switches to paid models.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Honest gateway status card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                accentGlow = if (isGatewayConfigured) IridescentCyan else IridescentWarm,
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (isGatewayConfigured) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (isGatewayConfigured) IridescentCyan else IridescentWarm,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = if (isGatewayConfigured) "Encrypted Gateway Ready" else "Server Gateway Offline",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                    }
                    StatusPill(
                        text = if (isGatewayConfigured) "HTTPS GATEWAY" else "OFFLINE",
                        color = if (isGatewayConfigured) IridescentCyan else IridescentWarm
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isGatewayConfigured) {
                        "API keys sent here are encrypted with AES-256-GCM on your authenticated backend server. Built-in Gemini remains available in Auto mode without any key."
                    } else {
                        "Set NOVA_AI_BACKEND_URL (or HYPERFRAMES_RENDER_URL) in AI Studio Secrets to enable BYO encrypted server keys for Gemini, Groq, and OpenRouter. Keys are refused while offline so nothing is stored on device."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                if (isGatewayConfigured) {
                    Spacer(Modifier.height(10.dp))
                    CrystalSecondaryButton(
                        onClick = onRefresh,
                        accent = IridescentCyan,
                        height = 48.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_providers_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, null, tint = IridescentCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sync Status from Server", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }
            }
        }

        // Routing Mode Selector (Auto Free Only vs Manual)
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                accentGlow = IridescentLavender,
                contentPadding = 16.dp
            ) {
                Text("Provider Routing Mode", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (routingMode == AiRoutingMode.AUTO_FREE_ONLY) {
                        "Automatically falls back ONLY between verified free-tier providers with available quota."
                    } else {
                        "Pins requests strictly to the chosen provider. Stops honestly if offline or out of quota — no silent switch."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiRoutingMode.entries.forEach { mode ->
                        FilterChip(
                            selected = routingMode == mode,
                            onClick = { onSetRoutingMode(mode) },
                            label = { Text(mode.label, maxLines = 1) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IridescentLavender.copy(alpha = 0.25f),
                                selectedLabelColor = TextPrimary
                            ),
                            modifier = Modifier.testTag("routing_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                if (routingMode == AiRoutingMode.MANUAL) {
                    Spacer(Modifier.height(10.dp))
                    Text("Pinned Provider", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiProviderId.entries.forEach { id ->
                            FilterChip(
                                selected = selectedProvider == id,
                                onClick = { onSelectProvider(id) },
                                label = { Text(id.displayName, maxLines = 1) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrystalFillStrong,
                                    selectedLabelColor = TextPrimary
                                ),
                                modifier = Modifier.testTag("pin_provider_${id.wireId}")
                            )
                        }
                    }
                }
            }
        }

        // Usage Statistics Row (scrollable on narrow phones)
        item {
            Text("Session Usage Statistics", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UsageStatPill("Total", usageStats.totalRequests, IridescentCyan)
                UsageStatPill("OK", usageStats.successfulRequests, IridescentMint)
                UsageStatPill("Quota 429", usageStats.quotaExhaustedHits, IridescentWarm)
                UsageStatPill("Fallbacks", usageStats.fallbacksTriggered, IridescentLavender)
                UsageStatPill("Errors", usageStats.failedRequests, IridescentPink)
            }
        }

        item {
            Text("Free-Tier Providers", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        }

        // Provider Cards
        items(providers, key = { it.provider.wireId }) { state ->
            ZeroCostProviderCard(
                state = state,
                isGatewayConfigured = isGatewayConfigured,
                isPinned = routingMode == AiRoutingMode.MANUAL && selectedProvider == state.provider,
                isTesting = testingProvider == state.provider,
                onSelectModel = { modelId -> onSelectFreeModel(state.provider, modelId) },
                onSaveKey = { key -> onSaveServerKey(state.provider, key) },
                onRemoveKey = { onRemoveServerKey(state.provider) },
                onTest = { onTestProvider(state.provider) }
            )
        }

        // Supported Capabilities Notice
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                accentGlow = IridescentCyan,
                contentPadding = 16.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = IridescentCyan, modifier = Modifier.size(18.dp))
                    Text("Zero-Cost Capabilities", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ZeroCostTaskType.entries.forEach { cap ->
                        StatusPill(cap.label, IridescentCyan, dot = false)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Text workflows (chat, scripts, storyboards, summaries, planning, code, YouTube SEO, and automation blueprints) use verified free-tier models. Video rendering, image generation, and audio transcription are NOT unlimited.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Expandable Error History Panel
        item {
            ExpandableCrystalPanel(
                title = "Error History (${errorHistory.size})",
                subtitle = if (errorHistory.isEmpty()) "No provider errors recorded" else "Recent quota, connectivity & validation blocks",
                expanded = errorsExpanded,
                onToggle = { errorsExpanded = !errorsExpanded },
                accent = IridescentPink,
                modifier = Modifier.testTag("ai_error_history_panel")
            ) {
                if (errorHistory.isEmpty()) {
                    Text(
                        text = "All requests and guard checks have been clean so far.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        errorHistory.forEach { rec ->
                            PhaseNoticeBanner(
                                text = "[${rec.timestampLabel}] ${rec.provider.displayName}" +
                                    (if (rec.modelId.isNotBlank()) " · ${rec.modelId}" else "") +
                                    ": ${rec.reason}",
                                accent = if (rec.quotaExhausted) IridescentWarm else IridescentPink
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsageStatPill(label: String, count: Int, accent: androidx.compose.ui.graphics.Color) {
    GlassCard(
        cornerRadius = 18.dp,
        accentGlow = accent,
        contentPadding = 12.dp
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.headlineSmall,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ZeroCostProviderCard(
    state: AiProviderState,
    isGatewayConfigured: Boolean,
    isPinned: Boolean,
    isTesting: Boolean,
    onSelectModel: (String) -> Unit,
    onSaveKey: (String) -> Unit,
    onRemoveKey: () -> Unit,
    onTest: () -> Unit
) {
    val provider = state.provider
    var apiKeyDraft by remember(provider.wireId) { mutableStateOf("") }
    var showKey by remember(provider.wireId) { mutableStateOf(false) }

    val statusColor = when (state.status) {
        ProviderConnectionStatus.CONNECTED -> IridescentMint
        ProviderConnectionStatus.QUOTA_EXHAUSTED -> IridescentWarm
        ProviderConnectionStatus.ERROR -> IridescentPink
        ProviderConnectionStatus.DISCONNECTED -> TextMuted
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_provider_card_${provider.wireId}"),
        cornerRadius = 22.dp,
        useIridescentBorder = isPinned || state.status == ProviderConnectionStatus.CONNECTED,
        accentGlow = if (state.status == ProviderConnectionStatus.CONNECTED) IridescentMint else statusColor,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Text(
                    text = provider.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusPill(provider.tierLabel, IridescentCyan, dot = false)
                    StatusPill(
                        text = if (state.hasServerKey) "KEY ENCRYPTED" else "NO KEY",
                        color = if (state.hasServerKey) IridescentMint else TextMuted,
                        dot = false
                    )
                    if (isPinned) {
                        StatusPill("PINNED", IridescentLavender, dot = false)
                    }
                }
            }
            StatusPill(state.status.label, statusColor)
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = state.quotaInfo,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Checked: ${state.lastCheckedLabel} · Requests: ${state.requestsCount}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )

        if (state.lastError.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            PhaseNoticeBanner(text = state.lastError, accent = IridescentPink)
        }

        Spacer(Modifier.height(12.dp))
        Text("Verified Free Models", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            state.availableModels.forEach { model ->
                FilterChip(
                    selected = state.selectedModelId == model.id,
                    onClick = { onSelectModel(model.id) },
                    label = { Text(model.displayName, maxLines = 1) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = IridescentMint.copy(alpha = 0.22f),
                        selectedLabelColor = TextPrimary
                    ),
                    modifier = Modifier.testTag("model_chip_${provider.wireId}_${model.id.hashCode()}")
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = apiKeyDraft,
            onValueChange = { apiKeyDraft = it.take(256) },
            enabled = isGatewayConfigured,
            label = { Text(if (isGatewayConfigured) "Server API key (${provider.keyPrefixHint})" else "Server gateway offline") },
            placeholder = { Text("Encrypted server-side only; never stored locally", color = TextMuted) },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                autoCorrectEnabled = false
            ),
            trailingIcon = {
                IconButton(onClick = { showKey = !showKey }, enabled = isGatewayConfigured) {
                    Icon(
                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showKey) "Hide key" else "Show key",
                        tint = TextSecondary
                    )
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = IridescentCyan,
                unfocusedBorderColor = CrystalBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                disabledTextColor = TextMuted,
                disabledBorderColor = CrystalBorder.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_key_input_${provider.wireId}")
        )

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CrystalPrimaryButton(
                onClick = {
                    val submitted = apiKeyDraft
                    apiKeyDraft = ""
                    showKey = false
                    onSaveKey(submitted)
                },
                enabled = isGatewayConfigured && apiKeyDraft.trim().length >= 10,
                height = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_key_save_${provider.wireId}")
            ) {
                Icon(Icons.Rounded.Lock, null, tint = OnCrystalPearl, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save Key", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl, maxLines = 1)
            }
            CrystalSecondaryButton(
                onClick = onTest,
                enabled = !isTesting,
                accent = IridescentCyan,
                height = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_provider_test_${provider.wireId}")
            ) {
                Icon(Icons.Rounded.NetworkCheck, null, tint = IridescentCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isTesting) "Testing…" else "Test", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
            }
        }

        if (state.hasServerKey && isGatewayConfigured) {
            Spacer(Modifier.height(8.dp))
            CrystalSecondaryButton(
                onClick = onRemoveKey,
                accent = IridescentPink,
                height = 48.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_key_remove_${provider.wireId}")
            ) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = IridescentPink, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Remove Server Key", style = MaterialTheme.typography.labelLarge, color = IridescentPink, maxLines = 1)
            }
        } else if (!isGatewayConfigured) {
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Key, null, tint = TextMuted, modifier = Modifier.size(14.dp))
                Text(
                    text = "Key input locked while server gateway is offline.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}
