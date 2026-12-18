package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.DiagnosticSeverity
import com.example.ui.components.SettingsPanel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.NovaAntigravityTheme
import com.example.ui.viewmodel.IdeViewModel
import com.example.ui.viewmodel.WorkspaceRoute
import dagger.hilt.android.AndroidEntryPoint
import java.io.File

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: IdeViewModel = hiltViewModel()
            val context = LocalContext.current
            val state by viewModel.state.collectAsStateWithLifecycle()
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val projects by viewModel.projects.collectAsStateWithLifecycle()
            val installedExtensions by viewModel.installedExtensions.collectAsStateWithLifecycle()
            val extensionThemes by viewModel.extensionThemes.collectAsStateWithLifecycle()
            val extensionCommands by viewModel.extensionCommands.collectAsStateWithLifecycle()
            val extensionLogs by viewModel.extensionLogs.collectAsStateWithLifecycle()
            val jsStatuses by viewModel.jsStatusContributions.collectAsStateWithLifecycle()
            val sshKeys by viewModel.sshKeys.collectAsStateWithLifecycle()
            val palette by viewModel.activePalette.collectAsStateWithLifecycle()

            var showDashboardSettings by remember { mutableStateOf(false) }

            val importFilesLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) viewModel.importFilesFromUri(uris)
            }

            val importZipLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) viewModel.importZipIntoWorkspace(uri)
            }

            val exportZipLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                if (uri != null) viewModel.exportWorkspaceZip(uri)
            }

            val importVsixLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) viewModel.importVsixFromUri(uri)
            }

            val exportBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) viewModel.exportBackupToUri(context, uri)
            }

            val importBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) viewModel.importBackupFromUri(context, uri)
            }

            NovaAntigravityTheme(palette = palette) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    when (state.route) {
                        WorkspaceRoute.DASHBOARD -> DashboardScreen(
                            projects = projects,
                            isGitBusy = state.isGitBusy,
                            gitFeedback = state.gitFeedback,
                            onCreateProject = viewModel::createProject,
                            onCloneRepo = viewModel::cloneRepository,
                            onOpenProject = viewModel::openProject,
                            onDeleteProject = viewModel::deleteProject,
                            onOpenSettings = { showDashboardSettings = true }
                        )

                        WorkspaceRoute.IDE -> WorkspaceScreen(
                            state = state,
                            preferences = preferences,
                            installedExtensions = installedExtensions,
                            extensionThemes = extensionThemes,
                            extensionCommands = extensionCommands,
                            extensionLogs = extensionLogs,
                            jsStatuses = jsStatuses,
                            sshKeys = sshKeys,
                            viewModel = viewModel,
                            onImportProjectFiles = { importFilesLauncher.launch(arrayOf("*/*")) },
                            onImportZip = { importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                            onExportZip = {
                                val slug = state.activeProject?.name?.lowercase()?.replace(" ", "-") ?: "workspace"
                                exportZipLauncher.launch("$slug.zip")
                            },
                            onShareFile = { relPath ->
                                val rootPath = state.activeProject?.rootPath ?: return@WorkspaceScreen
                                runCatching {
                                    val file = File(File(rootPath), relPath).canonicalFile
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share ${file.name}"))
                                }.onFailure { err ->
                                    viewModel.pushNotification("Share Error", err.localizedMessage ?: "Cannot share file", DiagnosticSeverity.ERROR)
                                }
                            },
                            onImportVsix = { importVsixLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                            onExportBackup = { exportBackupLauncher.launch("novacode-settings-backup.json") },
                            onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
                        )
                    }

                    if (showDashboardSettings) {
                        AlertDialog(
                            onDismissRequest = { showDashboardSettings = false },
                            title = { Text("NovaCode IDE Settings") },
                            text = {
                                Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                                    SettingsPanel(
                                        preferences = preferences,
                                        extensionThemes = extensionThemes,
                                        sshKeys = sshKeys,
                                        storageBreakdown = state.storageBreakdown,
                                        onSelectTheme = viewModel::setTheme,
                                        onSelectExtTheme = viewModel::setExtensionTheme,
                                        onSaveCustomTheme = viewModel::saveCustomTheme,
                                        onUpdateEditor = viewModel::updateEditorSettings,
                                        onUpdateTerminalPreview = viewModel::updateTerminalAndPreviewSettings,
                                        onUpdateAiProvider = viewModel::updateAiProvider,
                                        onSaveApiKey = viewModel::saveApiKey,
                                        onUpdateToolPolicy = viewModel::updateToolPolicy,
                                        onUpdateGitIdentity = viewModel::updateGitIdentity,
                                        onGenerateSshKey = viewModel::generateSshKey,
                                        onDeleteSshKey = viewModel::deleteSshKey,
                                        onUpdateLspUrl = viewModel::updateExternalLspUrl,
                                        onRefreshStorage = viewModel::refreshStorageBreakdown,
                                        onClearCache = viewModel::clearAppCache,
                                        onExportBackup = { exportBackupLauncher.launch("novacode-settings-backup.json") },
                                        onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { showDashboardSettings = false }) { Text("Done") }
                            }
                        )
                    }
                }
            }
        }
    }
}
