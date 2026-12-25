package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.core.NetworkMonitor
import com.example.core.signOutUser
import com.example.data.IntegrationStatus
import com.example.data.NovaAiService
import com.example.data.NovaRepository
import com.example.data.UiState
import com.example.ui.components.FloatingCrystalAiOrb3D
import com.example.ui.components.OfflineBanner
import com.example.ui.components.iridescentBorderBrush
import com.example.ui.components.obsidianBackdrop
import com.example.ui.navigation.NovaScreen
import com.example.ui.screens.AiCommandScreen
import com.example.ui.screens.AiProvidersScreen
import com.example.ui.screens.AppDevStudioScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.IntegrationsScreen
import com.example.ui.screens.JobHistoryScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudiosHubScreen
import com.example.ui.screens.VideoStudioScreen
import com.example.ui.screens.YouTubeStudioScreen
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CrystalBorder
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.NovaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private data class BottomNavTab(
    val screen: NovaScreen,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val PrimaryTabs = listOf(
    BottomNavTab(NovaScreen.DASHBOARD, "Home", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    BottomNavTab(NovaScreen.AI_COMMAND, "AI", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai"),
    BottomNavTab(NovaScreen.PROJECTS, "Projects", Icons.Rounded.FolderOpen, Icons.Outlined.FolderOpen, "nav_projects"),
    BottomNavTab(NovaScreen.AUTOMATION, "Auto", Icons.Rounded.RocketLaunch, Icons.Outlined.RocketLaunch, "nav_automation"),
    BottomNavTab(NovaScreen.STUDIOS_HUB, "Studios", Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_hub")
)

@Composable
fun NovaAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            NovaWorkspace(
                uid = uid,
                userName = user.displayName ?: user.email?.substringBefore("@").orEmpty(),
                userEmail = user.email.orEmpty(),
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun NovaWorkspace(
    uid: String,
    userName: String,
    userEmail: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: NovaViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                val db = FirebaseFirestore.getInstance(
                    appContext.getString(R.string.firestore_database_id)
                )
                NovaViewModel(
                    repository = NovaRepository(db),
                    aiService = NovaAiService(),
                    networkMonitor = NetworkMonitor(appContext)
                )
            }
        }
    )

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val workflowsState by viewModel.workflowsState.collectAsStateWithLifecycle()
    val jobsState by viewModel.jobsState.collectAsStateWithLifecycle()
    val chatState by viewModel.chatMessagesState.collectAsStateWithLifecycle()
    val integrationsState by viewModel.integrationsState.collectAsStateWithLifecycle()
    val automationPlansState by viewModel.automationPlansState.collectAsStateWithLifecycle()
    val outputAssetsState by viewModel.outputAssetsState.collectAsStateWithLifecycle()
    val backendHealth by viewModel.backendHealth.collectAsStateWithLifecycle()
    val isCheckingHealth by viewModel.isCheckingHealth.collectAsStateWithLifecycle()
    val aiStreamState by viewModel.aiStreamState.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()
    val runningWorkflowIds by viewModel.runningWorkflowIds.collectAsStateWithLifecycle()
    val renderJobState by viewModel.renderJobState.collectAsStateWithLifecycle()
    val aiProviders by viewModel.aiProviders.collectAsStateWithLifecycle()
    val aiRoutingMode by viewModel.aiRoutingMode.collectAsStateWithLifecycle()
    val selectedAiProvider by viewModel.selectedAiProvider.collectAsStateWithLifecycle()
    val selectedTaskType by viewModel.selectedTaskType.collectAsStateWithLifecycle()
    val aiUsageStats by viewModel.aiUsageStats.collectAsStateWithLifecycle()
    val aiErrorHistory by viewModel.aiErrorHistory.collectAsStateWithLifecycle()
    val activeProviderBadge by viewModel.activeProviderBadge.collectAsStateWithLifecycle()
    val preservedUnsentPrompt by viewModel.preservedUnsentPrompt.collectAsStateWithLifecycle()
    val testingProvider by viewModel.testingProvider.collectAsStateWithLifecycle()

    val projects = (projectsState as? UiState.Success)?.data.orEmpty()
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val workflows = (workflowsState as? UiState.Success)?.data.orEmpty()
    val jobs = (jobsState as? UiState.Success)?.data.orEmpty()
    val chatMessages = (chatState as? UiState.Success)?.data.orEmpty()
    val integrations = (integrationsState as? UiState.Success)?.data.orEmpty()
    val automationPlans = (automationPlansState as? UiState.Success)?.data.orEmpty()
    val outputAssets = (outputAssetsState as? UiState.Success)?.data.orEmpty()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val backStack = remember { mutableStateListOf(NovaScreen.DASHBOARD) }
    val currentScreen = backStack.lastOrNull() ?: NovaScreen.DASHBOARD

    fun navigateTo(target: NovaScreen) {
        if (target == currentScreen) return
        val isPrimary = PrimaryTabs.any { it.screen == target }
        if (isPrimary) {
            backStack.clear()
            backStack.add(target)
        } else {
            backStack.add(target)
        }
    }

    fun navigateBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        } else {
            backStack.clear()
            backStack.add(NovaScreen.DASHBOARD)
        }
    }

    val selectedTabScreen = when (currentScreen) {
        NovaScreen.VIDEO_STUDIO,
        NovaScreen.YOUTUBE_STUDIO,
        NovaScreen.APP_DEV_STUDIO,
        NovaScreen.JOB_HISTORY,
        NovaScreen.INTEGRATIONS,
        NovaScreen.SETTINGS,
        NovaScreen.AI_PROVIDERS -> NovaScreen.STUDIOS_HUB
        else -> currentScreen
    }

    val showFloatingAiButton = currentScreen == NovaScreen.DASHBOARD ||
        currentScreen == NovaScreen.STUDIOS_HUB ||
        currentScreen == NovaScreen.AUTOMATION

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = 104.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = CharcoalElevated.copy(alpha = 0.96f),
                    contentColor = TextPrimary,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .border(0.8.dp, CrystalBorder, RoundedCornerShape(18.dp))
                )
            }
        }
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .obsidianBackdrop()
                .statusBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                OfflineBanner(isOnline = isOnline)

                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            (fadeIn(tween(240)) + slideInVertically(
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                            ) { it / 28 }) togetherWith fadeOut(tween(170))
                        },
                        label = "crystal_screen_transition"
                    ) { screen ->
                        when (screen) {
                            NovaScreen.DASHBOARD -> DashboardScreen(
                                userName = userName,
                                projects = projects,
                                tasks = tasks,
                                workflows = workflows,
                                jobs = jobs,
                                isOnline = isOnline,
                                onNavigate = ::navigateTo,
                                onAddTask = { title, priority ->
                                    viewModel.addTask(title, priority = priority)
                                },
                                onToggleTask = viewModel::toggleTask,
                                onDeleteTask = viewModel::deleteTask
                            )

                            NovaScreen.AI_COMMAND -> AiCommandScreen(
                                messages = chatMessages,
                                projects = projects,
                                selectedProjectId = selectedProjectId,
                                aiStreamState = aiStreamState,
                                onSelectProject = viewModel::selectProjectForAi,
                                onSendMessage = { prompt, proj ->
                                    viewModel.sendAiMessage(prompt, proj, chatMessages)
                                },
                                onConfirmAction = viewModel::confirmSuggestedAction,
                                onDismissAction = viewModel::dismissSuggestedAction,
                                onDismissError = viewModel::dismissAiError,
                                onClearHistory = { viewModel.clearChat(chatMessages) },
                                activeProviderBadge = activeProviderBadge,
                                selectedTaskType = selectedTaskType,
                                preservedUnsentPrompt = preservedUnsentPrompt,
                                onSelectTaskType = viewModel::selectAiTaskType,
                                onOpenAiProviders = { navigateTo(NovaScreen.AI_PROVIDERS) },
                                onDismissPreservedPrompt = viewModel::clearPreservedUnsentPrompt
                            )

                            NovaScreen.AI_PROVIDERS -> AiProvidersScreen(
                                providers = aiProviders,
                                routingMode = aiRoutingMode,
                                selectedProvider = selectedAiProvider,
                                usageStats = aiUsageStats,
                                errorHistory = aiErrorHistory,
                                isGatewayConfigured = viewModel.aiGatewayClient.isConfigured(),
                                testingProvider = testingProvider,
                                onBack = ::navigateBack,
                                onRefresh = viewModel::refreshAiProvidersFromServer,
                                onSetRoutingMode = viewModel::setAiRoutingMode,
                                onSelectProvider = viewModel::selectAiProvider,
                                onSelectFreeModel = viewModel::selectFreeModel,
                                onSaveServerKey = viewModel::saveServerApiKey,
                                onRemoveServerKey = viewModel::removeServerApiKey,
                                onTestProvider = viewModel::testAiProvider
                            )

                            NovaScreen.PROJECTS -> ProjectsScreen(
                                projects = projects,
                                onCreateProject = viewModel::createProject,
                                onUpdateProject = viewModel::updateProject,
                                onArchiveProject = viewModel::archiveProject,
                                onDeleteProject = viewModel::deleteProject
                            )

                            NovaScreen.AUTOMATION -> AutomationScreen(
                                workflows = workflows,
                                plans = automationPlans,
                                jobs = jobs,
                                runningWorkflowIds = runningWorkflowIds,
                                onGeneratePlan = viewModel::generateStructuredPlan,
                                onApprovePlan = viewModel::approveAndExecutePlan,
                                onCancelPlan = viewModel::cancelAutomationPlan,
                                onRetryPlan = viewModel::retryAutomationPlan,
                                onDeletePlan = viewModel::deleteAutomationPlan,
                                onOpenIntegrations = { navigateTo(NovaScreen.INTEGRATIONS) },
                                onRunDemoWorkflow = viewModel::runDemoWorkflow,
                                onTogglePause = viewModel::toggleWorkflowPause,
                                onOpenJobHistory = { navigateTo(NovaScreen.JOB_HISTORY) }
                            )

                            NovaScreen.STUDIOS_HUB -> StudiosHubScreen(
                                jobCount = jobs.size,
                                disconnectedCount = if (integrations.isEmpty()) 4 else integrations.count {
                                    it.status != IntegrationStatus.CONNECTED.name
                                },
                                onNavigate = ::navigateTo
                            )

                            NovaScreen.VIDEO_STUDIO -> VideoStudioScreen(
                                projects = projects,
                                renderJobState = renderJobState,
                                missingBackendRequirements = viewModel.hyperFramesAdapter.missingRequirements,
                                isBackendConfigured = viewModel.hyperFramesAdapter.isConfigured(),
                                onSubmitRender = viewModel::submitHyperFramesRender,
                                onPollRender = viewModel::pollHyperFramesRender,
                                onRetryRender = viewModel::retryHyperFramesRender,
                                onBack = ::navigateBack,
                                onSaveDraft = viewModel::logStudioDraft
                            )

                            NovaScreen.YOUTUBE_STUDIO -> YouTubeStudioScreen(
                                integrations = integrations,
                                onBack = ::navigateBack,
                                onSavePackage = viewModel::logStudioDraft,
                                onOpenSettings = { navigateTo(NovaScreen.SETTINGS) }
                            )

                            NovaScreen.APP_DEV_STUDIO -> AppDevStudioScreen(
                                projects = projects,
                                onBack = ::navigateBack,
                                onAddDevTask = { title, priority ->
                                    viewModel.addTask(title, priority = priority)
                                },
                                onLogSpec = viewModel::logStudioDraft
                            )

                            NovaScreen.JOB_HISTORY -> JobHistoryScreen(
                                jobs = jobs,
                                onBack = ::navigateBack,
                                onDeleteJob = viewModel::deleteJob
                            )

                            NovaScreen.INTEGRATIONS -> IntegrationsScreen(
                                health = backendHealth,
                                isChecking = isCheckingHealth,
                                outputs = outputAssets,
                                onBack = ::navigateBack,
                                onRefreshHealth = viewModel::refreshServiceHealth,
                                onOpenAiProviders = { navigateTo(NovaScreen.AI_PROVIDERS) },
                                onOpenSettings = { navigateTo(NovaScreen.SETTINGS) },
                                onConnectYoutube = viewModel::requestYoutubeAuthUrl
                            )

                            NovaScreen.SETTINGS -> SettingsScreen(
                                userEmail = userEmail,
                                integrations = integrations,
                                onBack = ::navigateBack,
                                onOpenAiProviders = { navigateTo(NovaScreen.AI_PROVIDERS) },
                                onOpenIntegrations = { navigateTo(NovaScreen.INTEGRATIONS) },
                                onSaveEndpoint = viewModel::saveIntegrationMetadata,
                                onTestConnection = viewModel::runHonestConnectionCheck,
                                onResetDisconnected = viewModel::resetIntegrationDisconnected,
                                onSignOut = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onSignOutComplete = onSignedOut
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // Floating circular AI action button with animated iridescent halo
            AnimatedVisibility(
                visible = showFloatingAiButton,
                enter = fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.72f)),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = 16.dp, bottom = 92.dp)
            ) {
                FloatingCrystalAiOrb3D(
                    onClick = { navigateTo(NovaScreen.AI_COMMAND) },
                    active = showFloatingAiButton,
                    modifier = Modifier.testTag("floating_ai_button")
                )
            }

            // Floating translucent crystal-glass bottom navigation dock
            FloatingCrystalBottomBar(
                selectedScreen = selectedTabScreen,
                onSelect = ::navigateTo,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun FloatingCrystalBottomBar(
    selectedScreen: NovaScreen,
    onSelect: (NovaScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val dockShape = RoundedCornerShape(30.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 20.dp,
                shape = dockShape,
                ambientColor = Color.Black.copy(alpha = 0.50f),
                spotColor = IridescentLavender.copy(alpha = 0.16f)
            )
            .clip(dockShape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xC21D2234),
                        Color(0xB8141826)
                    )
                )
            )
            .drawBehind {
                // Soft top specular glass reflection
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.20f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.44f
                    )
                )
            }
            .border(width = 1.1.dp, brush = iridescentBorderBrush(alpha = 0.42f), shape = dockShape)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PrimaryTabs.forEach { tab ->
                val selected = selectedScreen == tab.screen
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.04f else 0.96f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                    label = "tab_scale"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) TextPrimary else TextMuted,
                    animationSpec = tween(200),
                    label = "tab_tint"
                )
                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .scale(scale)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            brush = if (selected) {
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.22f),
                                        IridescentCyan.copy(alpha = 0.14f),
                                        IridescentLavender.copy(alpha = 0.16f)
                                    )
                                )
                            } else {
                                Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .border(
                            width = if (selected) 0.9.dp else 0.dp,
                            color = if (selected) Color.White.copy(alpha = 0.42f) else Color.Transparent,
                            shape = RoundedCornerShape(24.dp)
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelect(tab.screen) }
                        )
                        .testTag(tab.tag),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = iconTint,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = iconTint,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1
                        )
                        if (selected) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .size(width = 14.dp, height = 2.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(IridescentCyan, IridescentLavender, IridescentMint)
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}
