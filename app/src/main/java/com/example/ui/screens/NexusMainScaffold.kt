package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.example.ui.components.LiquidGlassNavItem
import com.example.ui.components.NexusFramedLogo
import com.example.ui.components.NexusLiquidGlassFloatingBar
import com.example.ui.components.NexusLogoVariant
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ai.VoiceAndSpeechManager
import com.example.data.ai.VoiceIntentCommand
import com.example.data.model.WorkspaceMode
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.LocalNexusColors
import com.example.ui.theme.NexusTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.AuthSecurityViewModel
import com.example.ui.viewmodel.CodeStudioViewModel
import com.example.ui.viewmodel.WorkspaceViewModel
import kotlin.math.roundToInt

private enum class NexusDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    EXPLORE("Chat", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_explore"),
    LIBRARY("Archivo", Icons.Filled.Folder, Icons.Outlined.Folder, "nav_library"),
    CODE("Código", Icons.Filled.Code, Icons.Outlined.Code, "nav_code"),
    SETTINGS("Ajustes", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AuthenticatedNexusApp(
    currentUserId: String,
    displayName: String,
    userEmail: String,
    isCloudAuthenticated: Boolean = true,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current

    val securityVm: AuthSecurityViewModel = viewModel(
        key = "sec_$currentUserId",
        factory = AuthSecurityViewModel.provideFactory(
            appContext = context,
            currentUserId = currentUserId,
            displayName = displayName,
            email = userEmail,
            isCloudAuthenticated = isCloudAuthenticated
        )
    )
    val securityState by securityVm.uiState.collectAsStateWithLifecycle()

    val workspaceVm: WorkspaceViewModel = viewModel(
        key = "ws_$currentUserId",
        factory = WorkspaceViewModel.provideFactory(
            appContext = context,
            currentUserId = currentUserId,
            vaultKeyFlow = securityVm.vaultKey,
            isCloudAuthenticated = isCloudAuthenticated
        )
    )
    val workspaceState by workspaceVm.uiState.collectAsStateWithLifecycle()

    val studioVm: CodeStudioViewModel = viewModel(
        key = "studio_$currentUserId",
        factory = CodeStudioViewModel.provideFactory(
            appContext = context,
            currentUserId = currentUserId,
            vaultKeyFlow = securityVm.vaultKey,
            alertRecorder = { cat, sev, title, msg, url ->
                securityVm.recordSystemAlert(cat, sev, title, msg, url)
            },
            isCloudAuthenticated = isCloudAuthenticated
        )
    )
    val studioState by studioVm.uiState.collectAsStateWithLifecycle()

    val voiceManager = remember(context) { VoiceAndSpeechManager(context) }
    DisposableEffect(voiceManager) {
        onDispose { voiceManager.release() }
    }
    val isListening by voiceManager.isListening.collectAsStateWithLifecycle()
    val partialTranscript by voiceManager.partialTranscript.collectAsStateWithLifecycle()
    val voiceError by voiceManager.voiceError.collectAsStateWithLifecycle()
    val isSpeaking by voiceManager.isSpeaking.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var openEditorNonce by rememberSaveable { mutableIntStateOf(0) }
    var showQuickAccessibilityDialog by remember { mutableStateOf(false) }

    LaunchedEffect(workspaceState.latestCodeSnippet?.eventId) {
        val snippet = workspaceState.latestCodeSnippet
        if (snippet != null) {
            studioVm.importCodeFromChat(snippet.code, snippet.language, files = snippet.files, silent = true)
        }
    }

    if (selectedTab != 0) {
        BackHandler { selectedTab = 0 }
    }

    NexusTheme(
        themeMode = securityState.localPrefs.themeMode,
        accentTheme = securityState.localPrefs.accentTheme,
        fontScaleMultiplier = securityState.localPrefs.fontScale,
        highContrastMode = securityState.localPrefs.highContrastMode
    ) {
        if (securityState.requiresBiometricGate ||
            securityState.requiresVaultPassphraseGate ||
            securityState.requiresTwoFactorGate
        ) {
            NexusSecurityGateScreen(
                securityState = securityState,
                onBiometricSuccess = { securityVm.onBiometricAuthenticated() },
                onVerifyTwoFactor = { code -> securityVm.verifyTwoFactorCode(code) },
                onUnlockVault = { pass -> securityVm.unlockE2eeVaultWithPassphrase(pass) },
                onSignOut = onSignOut
            )
            return@NexusTheme
        }

        val nexusColors = LocalNexusColors.current
        val unreadAlerts = securityState.alerts.count { !it.acknowledged }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 680.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                titleContentColor = MaterialTheme.colorScheme.onBackground
                            ),
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    NexusFramedLogo(
                                        variant = NexusLogoVariant.HORIZONTAL,
                                        showAiTag = true
                                    )
                                    if (!isCloudAuthenticated) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                        ) {
                                            Text(
                                                text = "DEV",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    if (!workspaceState.isOnline) {
                                        Surface(
                                            shape = CircleShape,
                                            color = nexusColors.warning.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, nexusColors.warning)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.CloudOff,
                                                    contentDescription = "Sin conexión",
                                                    modifier = Modifier.size(12.dp),
                                                    tint = nexusColors.warning
                                                )
                                                Text(
                                                    "Offline",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = nexusColors.warning
                                                )
                                            }
                                        }
                                    } else if (securityState.vaultUnlocked) {
                                        Icon(
                                            Icons.Outlined.Lock,
                                            contentDescription = "Bóveda cifrada E2EE activa",
                                            modifier = Modifier.size(16.dp),
                                            tint = nexusColors.success
                                        )
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { showQuickAccessibilityDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("quick_accessibility_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FormatSize,
                                        contentDescription = "Cambiar tamaño de letra y contraste"
                                    )
                                }
                                IconButton(
                                    onClick = { selectedTab = 2 },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("alerts_bell_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadAlerts > 0) {
                                                Badge { Text(unreadAlerts.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Notifications,
                                            contentDescription = "Alertas críticas del sistema ($unreadAlerts sin leer)"
                                        )
                                    }
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        val navItems = remember {
                            NexusDestination.entries.map { dest ->
                                LiquidGlassNavItem(
                                    label = dest.label,
                                    selectedIcon = dest.selectedIcon,
                                    unselectedIcon = dest.unselectedIcon,
                                    tag = dest.tag
                                )
                            }
                        }
                        NexusLiquidGlassFloatingBar(
                            items = navItems,
                            selectedIndex = selectedTab,
                            onSelect = { selectedTab = it }
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.background,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            NexusDestination.entries.forEachIndexed { idx, dest ->
                                val selected = selectedTab == idx
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectedTab = idx },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag(dest.tag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (selectedTab) {
                            0 -> ResearchScreen(
                                state = workspaceState,
                                studioState = studioState,
                                voiceManager = voiceManager,
                                isListening = isListening,
                                partialTranscript = partialTranscript,
                                voiceError = voiceError,
                                isSpeaking = isSpeaking,
                                e2eeActive = securityState.vaultUnlocked,
                                openEditorNonce = openEditorNonce,
                                onSelectMode = { workspaceVm.setMode(it) },
                                onSelectAspect = { workspaceVm.setImageAspect(it) },
                                onAddAttachments = { workspaceVm.addAttachmentsFromUris(it) },
                                onAddDroppedAttachments = { uris, onDone ->
                                    workspaceVm.addAttachmentsFromUris(uris, onDone)
                                },
                                onAddBitmapAttachment = { bmp ->
                                    workspaceVm.addBitmapAttachment(bmp)
                                },
                                onGetThreadMarkdown = { workspaceVm.buildActiveThreadMarkdown() },
                                onRemoveAttachment = { workspaceVm.removeAttachment(it) },
                                onSubmitPrompt = { prompt ->
                                    workspaceVm.submitPrompt(
                                        rawPrompt = prompt,
                                        studioCode = studioState.code,
                                        studioLanguage = studioState.language,
                                        studioProjectName = studioState.projectName,
                                        studioVersion = studioState.currentVersion,
                                        studioFiles = studioState.files
                                    )
                                },
                                onRetryWithFlash = { workspaceVm.retryWithFlash() },
                                onStartNewThread = { workspaceVm.startNewThread() },
                                onEditImage = { workspaceVm.setEditingBitmap(it) },
                                onImportCodeFromChat = { code, lang ->
                                    studioVm.importCodeFromChat(code, lang)
                                },
                                onCodeChange = { studioVm.updateCode(it) },
                                onUndoCode = { studioVm.undoCode() },
                                onSetProjectMeta = { n, l -> studioVm.setProjectMeta(n, l) },
                                onCreateNewProject = { n, l -> studioVm.createNewProject(n, l) },
                                onGenerateCodeWithAi = { studioVm.generateCodeWithAi(it, workspaceState.attachments) },
                                onCommitVersion = { tag, msg -> studioVm.commitSnapshot(tag, msg) },
                                onRestoreRevision = { studioVm.restoreRevision(it) },
                                onExportToGitHub = { repo, path, msg -> studioVm.exportToGitHub(repo, path, msg) },
                                onDeployToVercel = { proj -> studioVm.deployToVercel(proj) },
                                onAddConsoleLog = { studioVm.addConsoleLog(it) },
                                onClearConsole = { studioVm.clearConsoleLogs() },
                                onClearStudioBanners = { studioVm.clearBanners() },
                                onBuildArtifactInChat = { format, codeOverride, langOverride ->
                                    workspaceVm.createAndInsertArtifactInChat(
                                        format = format,
                                        projectName = studioState.projectName,
                                        language = langOverride?.ifBlank { studioState.language } ?: studioState.language,
                                        version = studioState.currentVersion,
                                        code = codeOverride ?: studioState.code,
                                        extraFiles = if (codeOverride == null) {
                                            studioState.files.associate { it.path to it.content }
                                        } else {
                                            emptyMap()
                                        }
                                    )
                                },
                                onAttachArtifact = { artifact ->
                                    workspaceVm.attachGeneratedArtifact(artifact)
                                },
                                onSelectModel = { workspaceVm.setSelectedModel(it) },
                                onToggleWebSearch = { workspaceVm.setWebSearchEnabled(it) },
                                onToggleDeepResearch = { workspaceVm.setDeepResearchEnabled(it) },
                                onSelectSpace = { workspaceVm.selectSpace(it) },
                                onCreateSpace = { name, instr -> workspaceVm.createSpace(name, instr) },
                                onSelectFile = { studioVm.selectFile(it) },
                                onCreateFile = { studioVm.createFile(it) },
                                onDeleteFile = { studioVm.deleteFile(it) },
                                onSelectVisualElement = { studioVm.setSelectedVisualElement(it) },
                                onVoiceCommand = { cmd ->
                                    when (cmd) {
                                        is VoiceIntentCommand.SwitchTab -> selectedTab = cmd.tabIndex.coerceIn(0, 2)
                                        is VoiceIntentCommand.OpenCodeMode -> {
                                            workspaceVm.setMode(WorkspaceMode.CODE)
                                            openEditorNonce++
                                            selectedTab = 0
                                        }
                                        is VoiceIntentCommand.SwitchTheme -> {
                                            securityVm.setThemeMode(if (cmd.dark) ThemeMode.DARK else ThemeMode.LIGHT)
                                        }
                                        is VoiceIntentCommand.TriggerImageGen -> {
                                            workspaceVm.setMode(WorkspaceMode.IMAGE)
                                            workspaceVm.generateImage(cmd.prompt)
                                        }
                                        is VoiceIntentCommand.TriggerCodeGen -> {
                                            workspaceVm.setMode(WorkspaceMode.CODE)
                                            workspaceVm.submitPrompt(cmd.prompt)
                                        }
                                        is VoiceIntentCommand.TriggerDataAnalysis -> {
                                            workspaceVm.setMode(WorkspaceMode.DATA)
                                            workspaceVm.submitPrompt(cmd.prompt)
                                        }
                                        is VoiceIntentCommand.RunPrompt -> Unit
                                    }
                                }
                            )
                            1 -> LibraryScreen(
                                isOnline = workspaceState.isOnline,
                                forcedOffline = securityState.localPrefs.forcedOfflineMode,
                                threads = workspaceState.threads,
                                projects = studioState.projects,
                                essentialKnowledge = workspaceState.essentialKnowledge,
                                onToggleForcedOffline = { securityVm.setForcedOffline(it) },
                                onOpenThread = { threadId ->
                                    workspaceVm.selectThread(threadId)
                                    selectedTab = 0
                                },
                                onDeleteThread = { workspaceVm.deleteThread(it) },
                                onOpenProject = { proj ->
                                    studioVm.loadProject(proj)
                                    workspaceVm.setMode(WorkspaceMode.CODE)
                                    openEditorNonce++
                                    selectedTab = 0
                                },
                                spaces = workspaceState.spaces,
                                activeSpaceId = workspaceState.activeSpaceId,
                                onSelectSpace = { workspaceVm.selectSpace(it) },
                                onCreateSpace = { name, instr -> workspaceVm.createSpace(name, instr) },
                                onDeleteSpace = { workspaceVm.deleteSpace(it) }
                            )
                            2 -> CodeStudioScreen(
                                state = studioState,
                                onCodeChange = { studioVm.updateCode(it) },
                                onUndo = { studioVm.undoCode() },
                                onSetProjectMeta = { n, l -> studioVm.setProjectMeta(n, l) },
                                onCreateNewProject = { n, l -> studioVm.createNewProject(n, l) },
                                onCommitVersion = { tag, msg -> studioVm.commitSnapshot(tag, msg) },
                                onRestoreRevision = { studioVm.restoreRevision(it) },
                                onExportToGitHub = { repo, path, msg -> studioVm.exportToGitHub(repo, path, msg) },
                                onDeployToVercel = { proj -> studioVm.deployToVercel(proj) },
                                onAddConsoleLog = { studioVm.addConsoleLog(it) },
                                onClearConsole = { studioVm.clearConsoleLogs() },
                                onClearBanners = { studioVm.clearBanners() }
                            )
                            3 -> SecurityAndIntegrationsScreen(
                                state = securityState,
                                userEmail = userEmail,
                                isCloudAuthenticated = isCloudAuthenticated,
                                isOnline = workspaceState.isOnline,
                                forcedOffline = securityState.localPrefs.forcedOfflineMode,
                                onToggleForcedOffline = { securityVm.setForcedOffline(it) },
                                onSetupE2eePassphrase = { securityVm.setupE2eeVault(it) },
                                onToggleBiometric = { securityVm.setBiometricLock(it) },
                                onEnableTwoFactor = { sec, code -> securityVm.enableTwoFactor(sec, code) },
                                onDisableTwoFactor = { securityVm.disableTwoFactor() },
                                onThemeModeChange = { securityVm.setThemeMode(it) },
                                onFontScaleChange = { securityVm.setFontScale(it) },
                                onHighContrastChange = { securityVm.setHighContrastMode(it) },
                                onPushPreferencesChange = { en, s, d, sy ->
                                    securityVm.setPushAlertPreferences(en, s, d, sy)
                                },
                                onTestPushNotification = { securityVm.sendTestPushNotification() },
                                onSaveGitHubConfig = { tok, repo -> securityVm.saveGitHubConfig(tok, repo) },
                                onSaveVercelConfig = { tok, proj -> securityVm.saveVercelConfig(tok, proj) },
                                onSaveSlackWebhook = { url -> securityVm.saveSlackWebhook(url) },
                                onTestSlackAlert = { securityVm.sendTestSlackAlert() },
                                onAcknowledgeAlert = { securityVm.acknowledgeAlert(it) },
                                onClearMessages = { securityVm.clearMessages() },
                                onSignOut = onSignOut,
                                onAccentThemeChange = { securityVm.setAccentTheme(it) },
                                onSelectedModelChange = { securityVm.setSelectedModelId(it.modelId) },
                                onSaveExternalAiKey = { provider, key -> securityVm.saveExternalAiKey(provider, key) },
                                onSaveSupabaseConfig = { url, anon -> securityVm.saveSupabaseConfig(url, anon) },
                                onTestSupabase = { url, anon -> securityVm.testSupabaseConnection(url, anon) },
                                onTestStripe = { key -> securityVm.testStripeKey(key) }
                            )
                        }
                    }
                }
            }
        }

        if (showQuickAccessibilityDialog) {
            val prefs = securityState.localPrefs
            AlertDialog(
                onDismissRequest = { showQuickAccessibilityDialog = false },
                title = { Text("Accesibilidad Rápida") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Tamaño de letra: ${(prefs.fontScale * 100).roundToInt()}%",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Slider(
                            value = prefs.fontScale,
                            onValueChange = { securityVm.setFontScale(it) },
                            valueRange = 0.85f..1.75f,
                            steps = 5
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = prefs.themeMode == ThemeMode.DARK,
                                onClick = { securityVm.setThemeMode(ThemeMode.DARK) },
                                label = { Text("Oscuro") }
                            )
                            FilterChip(
                                selected = prefs.themeMode == ThemeMode.LIGHT,
                                onClick = { securityVm.setThemeMode(ThemeMode.LIGHT) },
                                label = { Text("Claro") }
                            )
                        }
                        Text("Paleta de Color", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AccentTheme.entries.forEach { accent ->
                                FilterChip(
                                    selected = prefs.accentTheme == accent,
                                    onClick = { securityVm.setAccentTheme(accent) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .background(Color(accent.swatchHex), CircleShape)
                                        )
                                    },
                                    label = { Text(accent.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Contraste máximo")
                            Switch(
                                checked = prefs.highContrastMode,
                                onCheckedChange = { securityVm.setHighContrastMode(it) }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showQuickAccessibilityDialog = false }) {
                        Text("Listo")
                    }
                }
            )
        }
    }
}
