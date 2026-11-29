package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.ui.components.IntegratedCodeTab
import com.example.ui.components.IntegratedCodeWorkspace
import com.example.ui.viewmodel.CodeStudioUiState
import com.example.ui.viewmodel.DecryptedRevision

@Composable
fun CodeStudioScreen(
    state: CodeStudioUiState,
    onCodeChange: (String) -> Unit,
    onUndo: () -> Unit,
    onSetProjectMeta: (name: String, language: String) -> Unit,
    onCreateNewProject: (name: String, language: String) -> Unit,
    onCommitVersion: (tag: String, message: String) -> Unit,
    onRestoreRevision: (DecryptedRevision) -> Unit,
    onExportToGitHub: (repo: String, path: String, commitMsg: String) -> Unit,
    onDeployToVercel: (projectName: String) -> Unit,
    onAddConsoleLog: (String) -> Unit,
    onClearConsole: () -> Unit,
    onClearBanners: () -> Unit
) {
    var activeTab by rememberSaveable { mutableStateOf(IntegratedCodeTab.EDITOR) }
    IntegratedCodeWorkspace(
        state = state,
        activeTab = activeTab,
        onSelectTab = { activeTab = it },
        onCodeChange = onCodeChange,
        onUndo = onUndo,
        onSetProjectMeta = onSetProjectMeta,
        onCreateNewProject = onCreateNewProject,
        onCommitVersion = onCommitVersion,
        onRestoreRevision = onRestoreRevision,
        onExportToGitHub = onExportToGitHub,
        onDeployToVercel = onDeployToVercel,
        onAddConsoleLog = onAddConsoleLog,
        onClearConsole = onClearConsole,
        onClearBanners = onClearBanners,
        onBuildArtifactInChat = {}
    )
}
