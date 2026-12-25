package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.ZeroCostTaskType
import com.example.data.ActionStatus
import com.example.data.ActionType
import com.example.data.ChatMessage
import com.example.data.Project
import com.example.ui.components.CrystalIconCircleButton
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.CrystalSecondaryButton
import com.example.ui.components.CrystalTypingDots
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.iridescentBorderBrush
import com.example.ui.theme.CrystalBorder
import com.example.ui.theme.CrystalFillStrong
import com.example.ui.theme.CrystalPearl
import com.example.ui.theme.CrystalPearlAlt
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.IridescentPink
import com.example.ui.theme.OnCrystalPearl
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TintPink
import com.example.viewmodel.AiStreamState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiCommandScreen(
    messages: List<ChatMessage>,
    projects: List<Project>,
    selectedProjectId: String?,
    aiStreamState: AiStreamState,
    onSelectProject: (String?) -> Unit,
    onSendMessage: (String, Project?) -> Unit,
    onConfirmAction: (ChatMessage) -> Unit,
    onDismissAction: (ChatMessage) -> Unit,
    onDismissError: () -> Unit,
    onClearHistory: () -> Unit,
    activeProviderBadge: String = "Built-in Gemini (No Key)",
    selectedTaskType: ZeroCostTaskType = ZeroCostTaskType.CHAT,
    preservedUnsentPrompt: String? = null,
    onSelectTaskType: (ZeroCostTaskType) -> Unit = {},
    onOpenAiProviders: () -> Unit = {},
    onDismissPreservedPrompt: () -> Unit = {}
) {
    var draft by remember { mutableStateOf("") }
    val selectedProject = remember(projects, selectedProjectId) {
        projects.firstOrNull { it.id == selectedProjectId }
    }
    val listState = rememberLazyListState()
    val isBusy = aiStreamState is AiStreamState.Thinking || aiStreamState is AiStreamState.Streaming

    LaunchedEffect(messages.size, aiStreamState) {
        val target = (messages.size + if (isBusy) 1 else 0).coerceAtLeast(0)
        if (target > 0) listState.animateScrollToItem(target - 1)
    }

    val imeOpen = WindowInsets.isImeVisible

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (imeOpen) {
                    Modifier.imePadding()
                } else {
                    Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 96.dp)
                }
            )
            .testTag("ai_command_screen")
    ) {
        NovaScreenTopBar(
            title = "AI Command",
            subtitle = activeProviderBadge.uppercase(),
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CrystalIconCircleButton(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "Manage zero-cost AI providers",
                        onClick = onOpenAiProviders,
                        tint = IridescentCyan,
                        modifier = Modifier.testTag("open_ai_providers_button")
                    )
                    if (messages.isNotEmpty()) {
                        CrystalIconCircleButton(
                            icon = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear conversation history",
                            onClick = onClearHistory,
                            tint = TextSecondary,
                            modifier = Modifier.testTag("clear_chat_button")
                        )
                    }
                }
            }
        )

        // Zero-cost capability task selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = IridescentMint, modifier = Modifier.size(15.dp))
            ZeroCostTaskType.entries.forEach { task ->
                FilterChip(
                    selected = selectedTaskType == task,
                    onClick = { onSelectTaskType(task) },
                    label = { Text(task.label, maxLines = 1) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = IridescentMint.copy(alpha = 0.22f),
                        selectedLabelColor = TextPrimary
                    ),
                    modifier = Modifier.testTag("ai_task_chip_${task.name.lowercase()}")
                )
            }
        }

        // Frosted Project Context Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.FolderOpen, null, tint = TextMuted, modifier = Modifier.size(15.dp))
            FilterChip(
                selected = selectedProjectId == null,
                onClick = { onSelectProject(null) },
                label = { Text("All Workspace") },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CrystalFillStrong,
                    selectedLabelColor = TextPrimary
                ),
                modifier = Modifier.testTag("ai_project_chip_none")
            )
            projects.forEach { proj ->
                FilterChip(
                    selected = selectedProjectId == proj.id,
                    onClick = { onSelectProject(proj.id) },
                    label = { Text(proj.title, maxLines = 1) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = IridescentLavender.copy(alpha = 0.24f),
                        selectedLabelColor = TextPrimary
                    ),
                    modifier = Modifier.testTag("ai_project_chip_${proj.id}")
                )
            }
        }

        // Conversation History
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty() && aiStreamState is AiStreamState.Idle) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            useIridescentBorder = true,
                            accentGlow = IridescentLavender,
                            contentPadding = 18.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(listOf(Color.White, CrystalPearlAlt))
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, null, tint = OnCrystalPearl, modifier = Modifier.size(20.dp))
                                }
                                Column {
                                    Text(
                                        "Ready to assist",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary
                                    )
                                    Text(
                                        "Select a project context and ask NOVA to plan scripts, create tasks, or propose new projects.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        val suggestions = listOf(
                            "Create a project for my YouTube AI workflow series",
                            "Add a task to finalize video hook variations",
                            "Give me a 3-shot intro storyboard for a tech reel"
                        )
                        suggestions.forEach { prompt ->
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 18.dp,
                                contentPadding = 14.dp,
                                onClick = { draft = prompt }
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                ChatMessageBubble(
                    message = msg,
                    onConfirmAction = { onConfirmAction(msg) },
                    onDismissAction = { onDismissAction(msg) }
                )
            }

            when (aiStreamState) {
                is AiStreamState.Thinking -> {
                    item {
                        GlassCard(
                            cornerRadius = 20.dp,
                            accentGlow = IridescentCyan,
                            contentPadding = 14.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CrystalTypingDots()
                                Text(
                                    "NOVA is thinking",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
                is AiStreamState.Streaming -> {
                    item {
                        GlassCard(
                            cornerRadius = 20.dp,
                            useIridescentBorder = true,
                            accentGlow = IridescentLavender,
                            contentPadding = 14.dp
                        ) {
                            StatusPill("STREAMING", IridescentCyan)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = aiStreamState.partialText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
                is AiStreamState.Error -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(TintPink)
                                .border(0.9.dp, IridescentPink.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = aiStreamState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IridescentPink,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onDismissError) {
                                    Icon(Icons.Rounded.Close, "Dismiss error", tint = IridescentPink)
                                }
                            }
                        }
                    }
                }
                AiStreamState.Idle -> Unit
            }
        }

        // Preserved unsent prompt recovery & retry banner (offline / no-quota mode)
        AnimatedVisibility(visible = !preservedUnsentPrompt.isNullOrBlank()) {
            val saved = preservedUnsentPrompt.orEmpty()
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("preserved_prompt_banner"),
                cornerRadius = 18.dp,
                accentGlow = IridescentPink,
                contentPadding = 12.dp
            ) {
                Text(
                    text = "Unsent prompt preserved (no paid fallback used)",
                    style = MaterialTheme.typography.labelSmall,
                    color = IridescentPink
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = saved,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    maxLines = 2
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CrystalPrimaryButton(
                        onClick = {
                            onDismissError()
                            onDismissPreservedPrompt()
                            onSendMessage(saved, selectedProject)
                        },
                        enabled = !isBusy,
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("retry_preserved_prompt_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, null, tint = OnCrystalPearl, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl, maxLines = 1)
                    }
                    CrystalSecondaryButton(
                        onClick = {
                            draft = saved
                            onDismissPreservedPrompt()
                        },
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("restore_preserved_prompt_button")
                    ) {
                        Text("Edit", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                    }
                    CrystalSecondaryButton(
                        onClick = onDismissPreservedPrompt,
                        height = 48.dp,
                        modifier = Modifier.testTag("dismiss_preserved_prompt_button")
                    ) {
                        Icon(Icons.Rounded.Close, "Dismiss preserved prompt", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Frosted Message Composer with Floating Pearl Send Button
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            cornerRadius = 26.dp,
            useIridescentBorder = true,
            contentPadding = 8.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text(
                            if (selectedProject != null) "Ask about ${selectedProject.title}…" else "Command NOVA…",
                            color = TextMuted
                        )
                    },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IridescentCyan.copy(alpha = 0.55f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = IridescentCyan
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_message_input")
                )
                val canSend = draft.isNotBlank() && !isBusy
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .shadow(if (canSend) 10.dp else 0.dp, CircleShape)
                        .clip(CircleShape)
                        .background(
                            if (canSend) {
                                Brush.radialGradient(listOf(Color.White, CrystalPearl, CrystalPearlAlt))
                            } else {
                                Brush.radialGradient(listOf(CrystalFillStrong, CrystalFillStrong))
                            }
                        )
                        .border(1.dp, iridescentBorderBrush(if (canSend) 0.55f else 0.18f), CircleShape)
                        .clickable(enabled = canSend) {
                            val prompt = draft
                            draft = ""
                            onSendMessage(prompt, selectedProject)
                        }
                        .testTag("ai_send_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_message),
                        tint = if (canSend) OnCrystalPearl else TextMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onConfirmAction: () -> Unit,
    onDismissAction: () -> Unit
) {
    val isUser = message.role == "USER"
    val actionType = ActionType.safeParse(message.suggestedActionType)
    val actionStatus = ActionStatus.safeParse(message.actionStatus)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlassCard(
            modifier = Modifier.widthIn(max = 316.dp),
            cornerRadius = 22.dp,
            accentGlow = if (isUser) IridescentCyan else IridescentLavender,
            useIridescentBorder = isUser,
            contentPadding = 14.dp
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isUser) "YOU" else "NOVA AI",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) IridescentCyan else IridescentLavender
                )
                if (message.projectName.isNotBlank()) {
                    Text(
                        text = "· ${message.projectName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }

        AnimatedVisibility(visible = actionType != ActionType.NONE && message.suggestedActionTitle.isNotBlank()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(0.95f),
                cornerRadius = 20.dp,
                useIridescentBorder = actionStatus == ActionStatus.PENDING_CONFIRM,
                accentGlow = when (actionStatus) {
                    ActionStatus.CONFIRMED -> IridescentMint
                    ActionStatus.DISMISSED -> null
                    else -> IridescentLavender
                },
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = when (actionType) {
                            ActionType.CREATE_PROJECT -> "CREATE PROJECT"
                            ActionType.CREATE_TASK -> "CREATE TASK"
                            ActionType.LOG_JOB -> "LOG JOB"
                            ActionType.NONE -> "ACTION"
                        },
                        color = IridescentLavender
                    )
                    if (actionStatus != ActionStatus.PENDING_CONFIRM) {
                        StatusPill(
                            text = actionStatus.name,
                            color = if (actionStatus == ActionStatus.CONFIRMED) IridescentMint else TextMuted,
                            dot = false
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message.suggestedActionTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                if (message.suggestedActionDetail.isNotBlank()) {
                    Text(
                        text = message.suggestedActionDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                if (actionStatus == ActionStatus.PENDING_CONFIRM) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CrystalPrimaryButton(
                            onClick = onConfirmAction,
                            height = 48.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("confirm_action_${message.id}")
                        ) {
                            Icon(Icons.Rounded.Check, null, tint = OnCrystalPearl, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Confirm", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl)
                        }
                        CrystalSecondaryButton(
                            onClick = onDismissAction,
                            height = 48.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dismiss_action_${message.id}")
                        ) {
                            Icon(Icons.Rounded.Close, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dismiss", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
