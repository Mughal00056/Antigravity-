package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Commit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.domain.model.DiffLine
import com.example.domain.model.GitBranchInfo
import com.example.domain.model.GitCommitInfo
import com.example.domain.model.GitConflictSection
import com.example.domain.model.GitHubIssueOrPr
import com.example.domain.model.GitHubReleaseSummary
import com.example.domain.model.GitHubRepoSummary
import com.example.domain.model.GitStatusEntry
import com.example.ui.theme.LocalIdePalette

@Composable
fun GitPanel(
    isInitialized: Boolean,
    currentBranch: String,
    remoteUrl: String,
    statusList: List<GitStatusEntry>,
    history: List<GitCommitInfo>,
    branches: List<GitBranchInfo>,
    selectedDiffPath: String?,
    selectedDiffLines: List<DiffLine>,
    conflictFilePath: String?,
    conflictSections: List<GitConflictSection>,
    gitIgnoreContent: String?,
    githubRepos: List<GitHubRepoSummary>,
    githubIssues: List<GitHubIssueOrPr>,
    githubReleases: List<GitHubReleaseSummary>,
    isBusy: Boolean,
    feedback: String?,
    onInitGit: () -> Unit,
    onStage: (String, Boolean) -> Unit,
    onStageAll: () -> Unit,
    onCommit: (String) -> Unit,
    onFetch: () -> Unit,
    onPull: () -> Unit,
    onPush: () -> Unit,
    onSetRemote: (String) -> Unit,
    onCreateBranch: (String) -> Unit,
    onCheckoutBranch: (String) -> Unit,
    onMergeBranch: (String) -> Unit,
    onOpenGitIgnore: () -> Unit,
    onSaveGitIgnore: (String) -> Unit,
    onDismissGitIgnore: () -> Unit,
    onOpenDiff: (String) -> Unit,
    onCloseDiff: () -> Unit,
    onResolveConflict: (GitConflictSection, String) -> Unit,
    onLoadGitHubRepos: () -> Unit,
    onCreateGitHubRepo: (String, String, Boolean) -> Unit,
    onCloneGitHubRepo: (String) -> Unit,
    onLoadGitHubIssuesAndReleases: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    var subTab by remember { mutableIntStateOf(0) } // 0=Git, 1=GitHub
    var commitMessage by remember { mutableStateOf("") }
    var showBranchDialog by remember { mutableStateOf(false) }
    var showRemoteDialog by remember { mutableStateOf(false) }
    var showCreateRepoDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.surface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("SOURCE CONTROL", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showBranchDialog = true }) {
                    Icon(Icons.Default.CallSplit, contentDescription = "Branches & Merge", tint = palette.primary, modifier = Modifier.size(18.dp))
                }
                Text(currentBranch, style = MaterialTheme.typography.labelSmall, color = palette.primary)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { subTab = 0 }) {
                Text("Git", color = if (subTab == 0) palette.primary else palette.textSecondary, fontWeight = if (subTab == 0) FontWeight.Bold else FontWeight.Normal)
            }
            TextButton(onClick = { subTab = 1 }) {
                Text("GitHub", color = if (subTab == 1) palette.primary else palette.textSecondary, fontWeight = if (subTab == 1) FontWeight.Bold else FontWeight.Normal)
            }
            Spacer(Modifier.weight(1f))
            if (isInitialized && subTab == 0) {
                TextButton(onClick = onOpenGitIgnore) { Text(".gitignore") }
            }
        }

        if (!feedback.isNullOrBlank()) {
            Text(feedback, style = MaterialTheme.typography.bodySmall, color = palette.info)
        }

        if (subTab == 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onLoadGitHubRepos, enabled = !isBusy, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("My Repos")
                }
                Button(onClick = { showCreateRepoDialog = true }, enabled = !isBusy, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("New Repo")
                }
            }
            OutlinedButton(onClick = onLoadGitHubIssuesAndReleases, enabled = !isBusy, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                Text("Sync Origin Issues, PRs & Releases")
            }
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (githubIssues.isNotEmpty()) {
                    item { Text("OPEN ISSUES & PRs (${githubIssues.size})", style = MaterialTheme.typography.labelSmall, color = palette.primary) }
                    items(githubIssues) { issue ->
                        Surface(shape = RoundedCornerShape(8.dp), color = palette.surfaceElevated, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = "${if (issue.isPullRequest) "PR" else "Issue"} #${issue.number}: ${issue.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textPrimary
                                )
                                Text("${issue.state} • @${issue.author}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            }
                        }
                    }
                }
                if (githubReleases.isNotEmpty()) {
                    item { Text("RELEASES (${githubReleases.size})", style = MaterialTheme.typography.labelSmall, color = palette.secondary) }
                    items(githubReleases) { rel ->
                        Surface(shape = RoundedCornerShape(8.dp), color = palette.surfaceElevated, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(rel.name, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                                Text(rel.tagName, style = MaterialTheme.typography.labelSmall, color = palette.primary)
                            }
                        }
                    }
                }
                if (githubRepos.isNotEmpty()) {
                    item { Text("REPOSITORIES (${githubRepos.size})", style = MaterialTheme.typography.labelSmall, color = palette.textMuted) }
                    items(githubRepos, key = { it.id }) { repo ->
                        Surface(shape = RoundedCornerShape(8.dp), color = palette.surfaceElevated, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(repo.fullName, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                                    Text("${if (repo.isPrivate) "Private" else "Public"} • ★ ${repo.stars}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                                }
                                TextButton(onClick = { onCloneGitHubRepo(repo.cloneUrl) }) { Text("Clone") }
                            }
                        }
                    }
                }
            }
        } else {
            if (!isInitialized) {
                Button(onClick = onInitGit, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Initialize Git Repository")
                }
                return
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onFetch, enabled = !isBusy, modifier = Modifier.weight(1f).height(44.dp)) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Fetch")
                }
                OutlinedButton(onClick = onPull, enabled = !isBusy, modifier = Modifier.weight(1f).height(44.dp)) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Pull")
                }
                OutlinedButton(onClick = onPush, enabled = !isBusy, modifier = Modifier.weight(1f).height(44.dp)) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Push")
                }
                TextButton(onClick = { showRemoteDialog = true }) { Text("Remote") }
            }

            OutlinedTextField(
                value = commitMessage,
                onValueChange = { commitMessage = it },
                label = { Text("Commit message") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("git_commit_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onStageAll, modifier = Modifier.weight(1f).height(44.dp)) { Text("Stage All") }
                Button(
                    onClick = {
                        if (commitMessage.isNotBlank()) {
                            onCommit(commitMessage)
                            commitMessage = ""
                        }
                    },
                    enabled = commitMessage.isNotBlank(),
                    modifier = Modifier.weight(1f).height(44.dp).testTag("git_commit_button")
                ) {
                    Icon(Icons.Default.Commit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Commit")
                }
            }

            if (selectedDiffPath != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.surfaceElevated,
                    modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(10.dp))
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Diff: $selectedDiffPath", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                            TextButton(onClick = onCloseDiff) { Text("Close") }
                        }
                        if (conflictFilePath == selectedDiffPath && conflictSections.isNotEmpty()) {
                            conflictSections.forEach { sec ->
                                Surface(color = palette.warning.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Conflict #${sec.index + 1} (${sec.currentLabel} vs ${sec.incomingLabel})", style = MaterialTheme.typography.labelSmall, color = palette.warning)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TextButton(onClick = { onResolveConflict(sec, "CURRENT") }) { Text("Current") }
                                            TextButton(onClick = { onResolveConflict(sec, "INCOMING") }) { Text("Incoming") }
                                            TextButton(onClick = { onResolveConflict(sec, "BOTH") }) { Text("Both") }
                                        }
                                    }
                                }
                            }
                        }
                        DiffPreviewBox(lines = selectedDiffLines.take(50))
                    }
                }
            }

            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item { Text("CHANGES (${statusList.size})", style = MaterialTheme.typography.labelSmall, color = palette.textMuted) }
                items(statusList) { entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surfaceElevated)
                            .clickable { onOpenDiff(entry.relativePath) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(entry.state.badge, style = MaterialTheme.typography.labelSmall, color = if (entry.isStaged) palette.success else palette.warning, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(entry.relativePath, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onStage(entry.relativePath, !entry.isStaged) }) {
                            Icon(imageVector = if (entry.isStaged) Icons.Default.Remove else Icons.Default.Add, contentDescription = if (entry.isStaged) "Unstage" else "Stage", tint = palette.primary, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(6.dp))
                    Text("COMMIT HISTORY (${history.size})", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                }
                items(history.take(20), key = { it.hash }) { commit ->
                    Surface(shape = RoundedCornerShape(8.dp), color = palette.surfaceElevated, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(commit.message, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, fontWeight = FontWeight.Medium)
                                Text(commit.shortHash, style = MaterialTheme.typography.labelSmall, color = palette.primary)
                            }
                            Text("${commit.branch} • ${commit.author}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                        }
                    }
                }
            }
        }
    }

    if (showBranchDialog) {
        var newBranch by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBranchDialog = false },
            title = { Text("Git Branches & Merge") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    branches.forEach { b ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onCheckoutBranch(b.name)
                                    showBranchDialog = false
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            if (b.isCurrent) Icon(Icons.Default.Check, contentDescription = null, tint = palette.success, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(b.name, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, modifier = Modifier.weight(1f))
                            if (!b.isCurrent) {
                                TextButton(onClick = {
                                    onMergeBranch(b.name)
                                    showBranchDialog = false
                                }) { Text("Merge") }
                            }
                        }
                    }
                    OutlinedTextField(value = newBranch, onValueChange = { newBranch = it }, label = { Text("New branch name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (newBranch.isNotBlank()) {
                        onCreateBranch(newBranch)
                        showBranchDialog = false
                    }
                }) { Text("Create & Switch") }
            },
            dismissButton = { TextButton(onClick = { showBranchDialog = false }) { Text("Close") } }
        )
    }

    if (showRemoteDialog) {
        var url by remember { mutableStateOf(remoteUrl) }
        AlertDialog(
            onDismissRequest = { showRemoteDialog = false },
            title = { Text("Origin Remote URL") },
            text = {
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("https://github.com/owner/repo.git") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    onSetRemote(url)
                    showRemoteDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRemoteDialog = false }) { Text("Cancel") } }
        )
    }

    if (gitIgnoreContent != null) {
        var draft by remember(gitIgnoreContent) { mutableStateOf(gitIgnoreContent) }
        AlertDialog(
            onDismissRequest = onDismissGitIgnore,
            title = { Text("Edit .gitignore") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    minLines = 6,
                    placeholder = { Text("build/\n.env\n*.log") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = { Button(onClick = { onSaveGitIgnore(draft) }) { Text("Save") } },
            dismissButton = { TextButton(onClick = onDismissGitIgnore) { Text("Cancel") } }
        )
    }

    if (showCreateRepoDialog) {
        var repoName by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var isPrivate by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showCreateRepoDialog = false },
            title = { Text("Create GitHub Repository") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = repoName, onValueChange = { repoName = it }, label = { Text("Repository name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isPrivate, onCheckedChange = { isPrivate = it })
                        Text("Private repository")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateGitHubRepo(repoName, desc, isPrivate)
                    showCreateRepoDialog = false
                }, enabled = repoName.isNotBlank()) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateRepoDialog = false }) { Text("Cancel") } }
        )
    }
}
