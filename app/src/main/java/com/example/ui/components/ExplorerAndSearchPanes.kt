package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.FileNode
import com.example.domain.model.FilePropertiesInfo
import com.example.domain.model.SearchMatch
import com.example.ui.theme.LocalIdePalette

@Composable
fun ExplorerPane(
    projectName: String,
    fileTree: List<FileNode>,
    expandedDirs: Set<String>,
    activeFilePath: String?,
    isMultiSelectMode: Boolean,
    selectedPaths: Set<String>,
    clipboardPath: String?,
    recentFiles: List<String>,
    favoriteFiles: Set<String>,
    inspectedProperties: FilePropertiesInfo?,
    onToggleDir: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenamePath: (String, String) -> Unit,
    onCopyPath: (String, Boolean) -> Unit,
    onPastePath: (String) -> Unit,
    onDuplicatePath: (String) -> Unit,
    onDeletePath: (String) -> Unit,
    onToggleMultiSelect: () -> Unit,
    onToggleSelectPath: (String) -> Unit,
    onBatchDelete: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onInspectProperties: (String) -> Unit,
    onDismissProperties: () -> Unit,
    onShareFile: (String) -> Unit,
    onImportFiles: () -> Unit,
    onImportZip: () -> Unit,
    onExportZip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    var showCreateDialog by remember { mutableStateOf<Boolean?>(null) }
    var renamingPath by remember { mutableStateOf<String?>(null) }
    var menuForPath by remember { mutableStateOf<String?>(null) }

    val flattened = remember(fileTree, expandedDirs) {
        buildList {
            fun walk(nodes: List<FileNode>) {
                for (n in nodes) {
                    add(n)
                    if (n.isDirectory && n.relativePath in expandedDirs) {
                        walk(n.children)
                    }
                }
            }
            walk(fileTree)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = projectName.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row {
                IconButton(onClick = { showCreateDialog = true }, modifier = Modifier.testTag("new_file_btn")) {
                    Icon(Icons.Default.NoteAdd, contentDescription = "New File", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { showCreateDialog = false }, modifier = Modifier.testTag("new_folder_btn")) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = "New Folder", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onImportFiles, modifier = Modifier.testTag("import_files_btn")) {
                    Icon(Icons.Default.UploadFile, contentDescription = "Import Files", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onImportZip, modifier = Modifier.testTag("import_zip_btn")) {
                    Icon(Icons.Default.FolderZip, contentDescription = "Import & Extract ZIP", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onExportZip, modifier = Modifier.testTag("export_zip_btn")) {
                    Icon(Icons.Default.Archive, contentDescription = "Export Workspace ZIP", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onToggleMultiSelect, modifier = Modifier.testTag("multiselect_btn")) {
                    Icon(Icons.Default.Checklist, contentDescription = "Multi-select", tint = if (isMultiSelectMode) palette.primary else palette.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (clipboardPath != null || isMultiSelectMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceElevated)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isMultiSelectMode) {
                    Text("${selectedPaths.size} selected", style = MaterialTheme.typography.labelSmall, color = palette.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = onBatchDelete, enabled = selectedPaths.isNotEmpty()) {
                        Text("Delete Selected", color = palette.error)
                    }
                } else if (clipboardPath != null) {
                    Text("Clipboard: ${clipboardPath.substringAfterLast('/')}", style = MaterialTheme.typography.labelSmall, color = palette.secondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { onPastePath("") }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Paste Root")
                    }
                }
            }
        }

        if (favoriteFiles.isNotEmpty() || recentFiles.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(favoriteFiles.toList()) { fav ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = palette.surfaceElevated,
                        modifier = Modifier.clickable { onOpenFile(fav) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = palette.warning, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(fav.substringAfterLast('/'), style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                        }
                    }
                }
                items(recentFiles.filterNot { it in favoriteFiles }.take(5)) { rec ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = palette.surfaceOverlay,
                        modifier = Modifier.clickable { onOpenFile(rec) }
                    ) {
                        Text(
                            text = rec.substringAfterLast('/'),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(flattened, key = { it.relativePath }) { node ->
                val isExpanded = node.relativePath in expandedDirs
                val isSelected = node.relativePath == activeFilePath
                val isChecked = node.relativePath in selectedPaths
                val isFav = node.relativePath in favoriteFiles

                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) palette.selectionBackground else palette.surface)
                            .clickable {
                                if (isMultiSelectMode) onToggleSelectPath(node.relativePath)
                                else if (node.isDirectory) onToggleDir(node.relativePath)
                                else onOpenFile(node.relativePath)
                            }
                            .padding(start = (8 + node.depth * 14).dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                            .testTag("tree_node_${node.relativePath}")
                    ) {
                        if (isMultiSelectMode) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { onToggleSelectPath(node.relativePath) }
                            )
                        }
                        if (node.isDirectory) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Spacer(Modifier.width(20.dp))
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = palette.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isFav) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = palette.warning, modifier = Modifier.size(12.dp))
                        }
                        if (node.errorCount > 0) {
                            Text("${node.errorCount}", style = MaterialTheme.typography.labelSmall, color = palette.error, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                        if (node.gitStatus != null) {
                            Text(node.gitStatus.badge, style = MaterialTheme.typography.labelSmall, color = palette.warning, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                        IconButton(onClick = { menuForPath = node.relativePath }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Actions for ${node.name}",
                                tint = palette.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = menuForPath == node.relativePath,
                        onDismissRequest = { menuForPath = null }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            onClick = {
                                renamingPath = node.relativePath
                                menuForPath = null
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy") },
                            onClick = {
                                onCopyPath(node.relativePath, false)
                                menuForPath = null
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Cut / Move") },
                            onClick = {
                                onCopyPath(node.relativePath, true)
                                menuForPath = null
                            }
                        )
                        if (node.isDirectory && clipboardPath != null) {
                            DropdownMenuItem(
                                text = { Text("Paste Into Folder") },
                                onClick = {
                                    onPastePath(node.relativePath)
                                    menuForPath = null
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            onClick = {
                                onDuplicatePath(node.relativePath)
                                menuForPath = null
                            }
                        )
                        if (!node.isDirectory) {
                            DropdownMenuItem(
                                text = { Text(if (isFav) "Remove Favorite" else "Add Favorite") },
                                onClick = {
                                    onToggleFavorite(node.relativePath)
                                    menuForPath = null
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share File") },
                                onClick = {
                                    onShareFile(node.relativePath)
                                    menuForPath = null
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Properties") },
                            onClick = {
                                onInspectProperties(node.relativePath)
                                menuForPath = null
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = palette.error) },
                            leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = palette.error) },
                            onClick = {
                                onDeletePath(node.relativePath)
                                menuForPath = null
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog != null) {
        val isFile = showCreateDialog == true
        var relPath by remember { mutableStateOf(if (isFile) "src/NewFile.kt" else "src/utils") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = null },
            title = { Text(if (isFile) "Create File" else "Create Folder") },
            text = {
                OutlinedTextField(
                    value = relPath,
                    onValueChange = { relPath = it },
                    label = { Text("Relative path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (relPath.isNotBlank()) {
                        if (isFile) onCreateFile(relPath.trim()) else onCreateFolder(relPath.trim())
                    }
                    showCreateDialog = null
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = null }) { Text("Cancel") }
            }
        )
    }

    if (renamingPath != null) {
        val oldPath = renamingPath!!
        var updated by remember(oldPath) { mutableStateOf(oldPath) }
        AlertDialog(
            onDismissRequest = { renamingPath = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = updated,
                    onValueChange = { updated = it },
                    label = { Text("New path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (updated.isNotBlank() && updated.trim() != oldPath) {
                        onRenamePath(oldPath, updated.trim())
                    }
                    renamingPath = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renamingPath = null }) { Text("Cancel") }
            }
        )
    }

    if (inspectedProperties != null) {
        val p = inspectedProperties
        AlertDialog(
            onDismissRequest = onDismissProperties,
            title = { Text(p.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Path: ${p.relativePath}", style = MaterialTheme.typography.bodySmall)
                    Text("Type: ${if (p.isDirectory) "Directory" else p.language.displayName}", style = MaterialTheme.typography.bodySmall)
                    Text("Size: ${p.sizeBytes} bytes", style = MaterialTheme.typography.bodySmall)
                    Text("Lines: ${p.lineCount}", style = MaterialTheme.typography.bodySmall)
                    Text("Permissions: ${if (p.canWrite) "Read/Write" else "Read-Only"}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissProperties) { Text("Close") }
            }
        )
    }
}

@Composable
fun GlobalSearchPane(
    query: String,
    useRegex: Boolean,
    caseSensitive: Boolean,
    results: List<SearchMatch>,
    onQueryChange: (String) -> Unit,
    onUpdateOptions: (Boolean?, Boolean?) -> Unit,
    onSelectMatch: (SearchMatch) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.surface)
            .padding(12.dp)
    ) {
        Text("SEARCH WORKSPACE", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search across files...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("global_search_input")
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = caseSensitive,
                onClick = { onUpdateOptions(null, !caseSensitive) },
                label = { Text("Aa Case") }
            )
            FilterChip(
                selected = useRegex,
                onClick = { onUpdateOptions(!useRegex, null) },
                label = { Text(".* Regex") }
            )
        }
        Spacer(Modifier.height(6.dp))
        Text("${results.size} match(es)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
        Spacer(Modifier.height(6.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(results) { match ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surfaceElevated)
                        .clickable { onSelectMatch(match) }
                        .padding(10.dp)
                ) {
                    Column {
                        Text(
                            text = "${match.filePath}:${match.line}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary
                        )
                        Text(
                            text = match.lineText.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
