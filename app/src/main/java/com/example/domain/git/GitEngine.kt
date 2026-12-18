package com.example.domain.git

import android.content.Context
import android.util.Base64
import com.example.data.fs.ProjectFileManager
import com.example.data.local.GitDao
import com.example.data.local.SshKeyEntity
import com.example.domain.model.DiffLine
import com.example.domain.model.GitBranchInfo
import com.example.domain.model.GitChangeState
import com.example.domain.model.GitCommitInfo
import com.example.domain.model.GitConflictSection
import com.example.domain.model.GitHubIssueOrPr
import com.example.domain.model.GitHubReleaseSummary
import com.example.domain.model.GitHubRepoSummary
import com.example.domain.model.GitStatusEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class GitIndexData(
    val staged: Map<String, String> = emptyMap(), // relPath -> blobSha1
    val headTree: Map<String, String> = emptyMap(), // relPath -> blobSha1
    val commits: List<StoredCommit> = emptyList()
)

@Serializable
private data class StoredCommit(
    val hash: String,
    val message: String,
    val author: String,
    val timestamp: Long,
    val branch: String,
    val parentHash: String?,
    val tree: Map<String, String>
)

@Singleton
class GitEngine @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val fileManager: ProjectFileManager,
    private val okHttpClient: OkHttpClient,
    private val gitDao: GitDao,
    private val json: Json
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun initRepository(projectRoot: File, defaultBranch: String = "main") = withContext(Dispatchers.IO) {
        val gitDir = File(projectRoot, ".git")
        if (!gitDir.exists()) {
            File(gitDir, "objects").mkdirs()
            File(gitDir, "refs/heads").mkdirs()
            File(gitDir, "refs/remotes/origin").mkdirs()
            File(gitDir, "HEAD").writeText("ref: refs/heads/$defaultBranch\n")
            File(gitDir, "config").writeText("[core]\n\trepositoryformatversion = 0\n\tfilemode = false\n")
            saveIndex(projectRoot, GitIndexData())
        }
    }

    fun isGitInitialized(projectRoot: File): Boolean = File(projectRoot, ".git").exists()

    fun getCurrentBranch(projectRoot: File): String {
        val headFile = File(projectRoot, ".git/HEAD")
        if (!headFile.exists()) return "main"
        val content = headFile.readText().trim()
        return if (content.startsWith("ref: refs/heads/")) {
            content.removePrefix("ref: refs/heads/").trim()
        } else {
            content.take(8)
        }
    }

    fun getRemoteUrl(projectRoot: File): String {
        val cfg = File(projectRoot, ".git/config")
        if (!cfg.exists()) return ""
        val match = Regex("""url\s*=\s*(.+)""").find(cfg.readText())
        return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    fun setRemoteUrl(projectRoot: File, remoteUrl: String) {
        val cfg = File(projectRoot, ".git/config")
        val existing = if (cfg.exists()) cfg.readText() else "[core]\n\trepositoryformatversion = 0\n"
        val cleaned = existing.replace(Regex("""\[remote "origin"\][\s\S]*?(?=\n\[|\z)"""), "").trimEnd()
        cfg.writeText("$cleaned\n[remote \"origin\"]\n\turl = $remoteUrl\n")
    }

    suspend fun status(projectRoot: File): List<GitStatusEntry> = withContext(Dispatchers.IO) {
        if (!isGitInitialized(projectRoot)) return@withContext emptyList()
        val index = loadIndex(projectRoot)
        val workingFiles = fileManager.listAllRelativeFiles(projectRoot).toSet()
        val entries = mutableListOf<GitStatusEntry>()

        // Check staged changes vs HEAD
        val allStagedAndHeadKeys = index.staged.keys + index.headTree.keys
        for (path in allStagedAndHeadKeys.sorted()) {
            val stagedSha = index.staged[path]
            val headSha = index.headTree[path]
            if (stagedSha != null && stagedSha != headSha) {
                entries.add(GitStatusEntry(path, GitChangeState.STAGED, isStaged = true))
            } else if (stagedSha == null && headSha != null && path !in workingFiles) {
                entries.add(GitStatusEntry(path, GitChangeState.DELETED, isStaged = true))
            }
        }

        // Check working tree changes vs staged (or HEAD)
        for (path in workingFiles.sorted()) {
            val file = fileManager.resolveSafe(projectRoot, path)
            val content = runCatching { file.readText() }.getOrDefault("")
            if (content.contains("<<<<<<<") && content.contains("=======") && content.contains(">>>>>>>")) {
                entries.add(GitStatusEntry(path, GitChangeState.CONFLICT, isStaged = false))
                continue
            }
            val currentSha = sha1Hex(content.toByteArray())
            val baselineSha = index.staged[path] ?: index.headTree[path]
            when {
                baselineSha == null -> entries.add(GitStatusEntry(path, GitChangeState.UNTRACKED, isStaged = false))
                baselineSha != currentSha -> entries.add(GitStatusEntry(path, GitChangeState.MODIFIED, isStaged = false))
            }
        }

        for (path in index.headTree.keys) {
            if (path !in workingFiles && path !in index.staged) {
                entries.add(GitStatusEntry(path, GitChangeState.DELETED, isStaged = false))
            }
        }

        entries.distinctBy { "${it.relativePath}:${it.isStaged}" }
    }

    suspend fun stageFile(projectRoot: File, relativePath: String) = withContext(Dispatchers.IO) {
        initRepository(projectRoot)
        val index = loadIndex(projectRoot)
        val file = fileManager.resolveSafe(projectRoot, relativePath)
        val updatedStaged = index.staged.toMutableMap()
        if (file.exists() && file.isFile) {
            val sha = writeBlobObject(projectRoot, file.readBytes())
            updatedStaged[relativePath] = sha
        } else {
            updatedStaged.remove(relativePath)
        }
        saveIndex(projectRoot, index.copy(staged = updatedStaged))
    }

    suspend fun unstageFile(projectRoot: File, relativePath: String) = withContext(Dispatchers.IO) {
        val index = loadIndex(projectRoot)
        val updatedStaged = index.staged.toMutableMap()
        val headSha = index.headTree[relativePath]
        if (headSha != null) {
            updatedStaged[relativePath] = headSha
        } else {
            updatedStaged.remove(relativePath)
        }
        saveIndex(projectRoot, index.copy(staged = updatedStaged))
    }

    suspend fun stageAll(projectRoot: File) = withContext(Dispatchers.IO) {
        initRepository(projectRoot)
        val index = loadIndex(projectRoot)
        val files = fileManager.listAllRelativeFiles(projectRoot)
        val updatedStaged = mutableMapOf<String, String>()
        for (rel in files) {
            val f = fileManager.resolveSafe(projectRoot, rel)
            updatedStaged[rel] = writeBlobObject(projectRoot, f.readBytes())
        }
        saveIndex(projectRoot, index.copy(staged = updatedStaged))
    }

    suspend fun commit(
        projectRoot: File,
        message: String,
        author: String,
        email: String
    ): Result<GitCommitInfo> = withContext(Dispatchers.IO) {
        if (message.isBlank()) return@withContext Result.failure(IllegalArgumentException("Commit message cannot be empty"))
        initRepository(projectRoot)
        val index = loadIndex(projectRoot)
        if (index.staged.isEmpty() && index.headTree.isEmpty()) {
            stageAll(projectRoot)
        }
        val freshIndex = loadIndex(projectRoot)
        val newTree = freshIndex.staged.ifEmpty { freshIndex.headTree }
        val changedFiles = (newTree.keys + freshIndex.headTree.keys)
            .filter { newTree[it] != freshIndex.headTree[it] }
            .sorted()

        if (changedFiles.isEmpty() && freshIndex.commits.isNotEmpty()) {
            return@withContext Result.failure(IllegalStateException("Nothing staged to commit"))
        }

        val branch = getCurrentBranch(projectRoot)
        val parentHash = freshIndex.commits.firstOrNull { it.branch == branch }?.hash
            ?: freshIndex.commits.firstOrNull()?.hash
        val now = System.currentTimeMillis()
        val commitPayload = "tree ${newTree.hashCode()}\nparent ${parentHash.orEmpty()}\nauthor $author <$email> $now\n\n$message"
        val commitHash = writeCommitObject(projectRoot, commitPayload.toByteArray())

        val stored = StoredCommit(
            hash = commitHash,
            message = message.trim(),
            author = "$author <$email>",
            timestamp = now,
            branch = branch,
            parentHash = parentHash,
            tree = newTree
        )
        File(projectRoot, ".git/refs/heads/$branch").apply {
            parentFile?.mkdirs()
            writeText("$commitHash\n")
        }
        saveIndex(
            projectRoot,
            freshIndex.copy(
                headTree = newTree,
                staged = newTree,
                commits = listOf(stored) + freshIndex.commits
            )
        )
        Result.success(
            GitCommitInfo(
                hash = commitHash,
                shortHash = commitHash.take(7),
                message = stored.message,
                author = stored.author,
                timestamp = now,
                branch = branch,
                changedFiles = changedFiles
            )
        )
    }

    suspend fun getHistory(projectRoot: File): List<GitCommitInfo> = withContext(Dispatchers.IO) {
        if (!isGitInitialized(projectRoot)) return@withContext emptyList()
        val index = loadIndex(projectRoot)
        index.commits.map { c ->
            GitCommitInfo(
                hash = c.hash,
                shortHash = c.hash.take(7),
                message = c.message,
                author = c.author,
                timestamp = c.timestamp,
                branch = c.branch,
                changedFiles = c.tree.keys.toList()
            )
        }
    }

    suspend fun getBranches(projectRoot: File): List<GitBranchInfo> = withContext(Dispatchers.IO) {
        if (!isGitInitialized(projectRoot)) return@withContext emptyList()
        val current = getCurrentBranch(projectRoot)
        val headsDir = File(projectRoot, ".git/refs/heads")
        val branches = headsDir.listFiles()?.map { f ->
            GitBranchInfo(
                name = f.name,
                isCurrent = f.name == current,
                headHash = f.readText().trim().take(7)
            )
        }.orEmpty()
        if (branches.none { it.name == current }) {
            branches + GitBranchInfo(current, isCurrent = true, headHash = "HEAD")
        } else {
            branches.sortedByDescending { it.isCurrent }
        }
    }

    suspend fun createAndCheckoutBranch(projectRoot: File, branchName: String): Result<Unit> = withContext(Dispatchers.IO) {
        val clean = branchName.trim().replace(" ", "-")
        if (clean.isBlank()) return@withContext Result.failure(IllegalArgumentException("Invalid branch name"))
        initRepository(projectRoot)
        val current = getCurrentBranch(projectRoot)
        val curFile = File(projectRoot, ".git/refs/heads/$current")
        val headHash = if (curFile.exists()) curFile.readText().trim() else ""
        File(projectRoot, ".git/refs/heads/$clean").apply {
            parentFile?.mkdirs()
            writeText(if (headHash.isNotEmpty()) "$headHash\n" else "")
        }
        File(projectRoot, ".git/HEAD").writeText("ref: refs/heads/$clean\n")
        Result.success(Unit)
    }

    suspend fun checkoutBranch(projectRoot: File, branchName: String): Result<Unit> = withContext(Dispatchers.IO) {
        val refFile = File(projectRoot, ".git/refs/heads/$branchName")
        if (!refFile.exists()) return@withContext Result.failure(IllegalArgumentException("Branch $branchName not found"))
        val headHash = refFile.readText().trim()
        val index = loadIndex(projectRoot)
        val targetCommit = index.commits.firstOrNull { it.hash == headHash }
        if (targetCommit != null) {
            targetCommit.tree.forEach { (relPath, blobSha) ->
                val bytes = readObjectBytes(projectRoot, blobSha)
                if (bytes != null) {
                    val file = fileManager.resolveSafe(projectRoot, relPath)
                    file.parentFile?.mkdirs()
                    file.writeBytes(bytes)
                }
            }
            saveIndex(projectRoot, index.copy(headTree = targetCommit.tree, staged = targetCommit.tree))
        }
        File(projectRoot, ".git/HEAD").writeText("ref: refs/heads/$branchName\n")
        Result.success(Unit)
    }

    suspend fun diffFile(projectRoot: File, relativePath: String): List<DiffLine> = withContext(Dispatchers.IO) {
        val index = loadIndex(projectRoot)
        val baselineSha = index.headTree[relativePath]
        val oldText = baselineSha?.let { readObjectBytes(projectRoot, it)?.decodeToString() }.orEmpty()
        val newFile = fileManager.resolveSafe(projectRoot, relativePath)
        val newText = if (newFile.exists()) newFile.readText() else ""
        fileManager.computeLineDiff(oldText, newText)
    }

    fun parseConflicts(content: String): List<GitConflictSection> {
        val lines = content.lines()
        val sections = mutableListOf<GitConflictSection>()
        var i = 0
        var idx = 0
        while (i < lines.size) {
            if (lines[i].startsWith("<<<<<<<")) {
                val curLabel = lines[i].removePrefix("<<<<<<<").trim()
                val start = i
                val curLines = mutableListOf<String>()
                val incLines = mutableListOf<String>()
                i++
                var inIncoming = false
                var incLabel = "incoming"
                while (i < lines.size && !lines[i].startsWith(">>>>>>>")) {
                    if (lines[i].startsWith("=======")) {
                        inIncoming = true
                    } else if (inIncoming) {
                        incLines.add(lines[i])
                    } else {
                        curLines.add(lines[i])
                    }
                    i++
                }
                if (i < lines.size && lines[i].startsWith(">>>>>>>")) {
                    incLabel = lines[i].removePrefix(">>>>>>>").trim()
                }
                sections.add(
                    GitConflictSection(
                        index = idx++,
                        currentLabel = curLabel,
                        currentLines = curLines,
                        incomingLabel = incLabel,
                        incomingLines = incLines,
                        startLine = start,
                        endLine = i.coerceAtMost(lines.lastIndex)
                    )
                )
            }
            i++
        }
        return sections
    }

    fun resolveConflictInText(content: String, section: GitConflictSection, choice: String): String {
        val lines = content.lines().toMutableList()
        val replacement = when (choice) {
            "CURRENT" -> section.currentLines
            "INCOMING" -> section.incomingLines
            else -> section.currentLines + section.incomingLines
        }
        val before = lines.subList(0, section.startLine)
        val after = if (section.endLine + 1 < lines.size) lines.subList(section.endLine + 1, lines.size) else emptyList()
        return (before + replacement + after).joinToString("\n")
    }

    /**
     * Clones a real GitHub repository via GitHub REST API (public or private with PAT).
     */
    suspend fun cloneGitHubRepo(
        repoUrl: String,
        targetDir: File,
        githubToken: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val parsed = parseGitHubOwnerRepo(repoUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid GitHub URL (e.g. https://github.com/owner/repo)"))
        val (owner, repo) = parsed

        return@withContext try {
            val repoInfoReq = buildGitHubRequest("https://api.github.com/repos/$owner/$repo", githubToken)
            val defaultBranch = okHttpClient.newCall(repoInfoReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("GitHub API ${resp.code}: ${body.take(180)}"))
                }
                JSONObject(body).optString("default_branch", "main")
            }

            val treeUrl = "https://api.github.com/repos/$owner/$repo/git/trees/$defaultBranch?recursive=1"
            val treeJson = okHttpClient.newCall(buildGitHubRequest(treeUrl, githubToken)).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Failed to fetch repository tree (${resp.code})"))
                }
                JSONObject(body)
            }

            initRepository(targetDir, defaultBranch)
            setRemoteUrl(targetDir, "https://github.com/$owner/$repo.git")

            val treeArr = treeJson.optJSONArray("tree") ?: JSONArray()
            val downloadedTree = mutableMapOf<String, String>()
            var fetchedCount = 0

            for (i in 0 until treeArr.length()) {
                val entry = treeArr.optJSONObject(i) ?: continue
                if (entry.optString("type") != "blob") continue
                val path = entry.optString("path")
                val size = entry.optLong("size", 0L)
                if (path.isBlank() || size > 350_000L || fetchedCount >= 80) continue

                val rawUrl = "https://raw.githubusercontent.com/$owner/$repo/$defaultBranch/$path"
                val fileReq = Request.Builder().url(rawUrl).apply {
                    if (githubToken.isNotBlank()) addHeader("Authorization", "Bearer $githubToken")
                }.build()

                okHttpClient.newCall(fileReq).execute().use { fileResp ->
                    if (fileResp.isSuccessful) {
                        val bytes = fileResp.body?.bytes() ?: return@use
                        val dest = fileManager.resolveSafe(targetDir, path)
                        dest.parentFile?.mkdirs()
                        dest.writeBytes(bytes)
                        downloadedTree[path] = writeBlobObject(targetDir, bytes)
                        fetchedCount++
                    }
                }
            }

            val commitHash = writeCommitObject(targetDir, "Cloned $owner/$repo ($defaultBranch)".toByteArray())
            val stored = StoredCommit(
                hash = commitHash,
                message = "Clone from $owner/$repo",
                author = owner,
                timestamp = System.currentTimeMillis(),
                branch = defaultBranch,
                parentHash = null,
                tree = downloadedTree
            )
            saveIndex(targetDir, GitIndexData(staged = downloadedTree, headTree = downloadedTree, commits = listOf(stored)))
            File(targetDir, ".git/refs/heads/$defaultBranch").apply {
                parentFile?.mkdirs()
                writeText("$commitHash\n")
            }
            Result.success("$owner/$repo ($defaultBranch) — $fetchedCount files cloned")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pullFromGitHub(projectRoot: File, githubToken: String): Result<String> = withContext(Dispatchers.IO) {
        val remoteUrl = getRemoteUrl(projectRoot)
        val parsed = parseGitHubOwnerRepo(remoteUrl)
            ?: return@withContext Result.failure(IllegalStateException("No GitHub origin remote configured"))
        val (owner, repo) = parsed
        val branch = getCurrentBranch(projectRoot)

        return@withContext try {
            val treeUrl = "https://api.github.com/repos/$owner/$repo/git/trees/$branch?recursive=1"
            val treeJson = okHttpClient.newCall(buildGitHubRequest(treeUrl, githubToken)).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("GitHub fetch failed: HTTP ${resp.code}"))
                JSONObject(resp.body?.string().orEmpty())
            }
            val arr = treeJson.optJSONArray("tree") ?: JSONArray()
            val index = loadIndex(projectRoot)
            val updatedHead = index.headTree.toMutableMap()
            var updatedCount = 0
            var conflictCount = 0

            for (i in 0 until minOf(arr.length(), 60)) {
                val item = arr.optJSONObject(i) ?: continue
                if (item.optString("type") != "blob") continue
                val path = item.optString("path")
                if (item.optLong("size", 0L) > 350_000L) continue
                val rawUrl = "https://raw.githubusercontent.com/$owner/$repo/$branch/$path"
                val req = Request.Builder().url(rawUrl).apply {
                    if (githubToken.isNotBlank()) addHeader("Authorization", "Bearer $githubToken")
                }.build()
                okHttpClient.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use
                    val remoteText = r.body?.string() ?: return@use
                    val remoteSha = sha1Hex(remoteText.toByteArray())
                    val localFile = fileManager.resolveSafe(projectRoot, path)
                    val localText = if (localFile.exists()) localFile.readText() else null
                    val localSha = localText?.let { sha1Hex(it.toByteArray()) }
                    val baseSha = index.headTree[path]

                    if (localText != null && localSha != baseSha && baseSha != null && remoteSha != localSha) {
                        // Real 3-way conflict marker write!
                        val merged = "<<<<<<< HEAD ($branch)\n$localText\n=======\n$remoteText\n>>>>>>> origin/$branch\n"
                        localFile.writeText(merged)
                        conflictCount++
                    } else if (remoteSha != localSha) {
                        localFile.parentFile?.mkdirs()
                        localFile.writeText(remoteText)
                        updatedHead[path] = writeBlobObject(projectRoot, remoteText.toByteArray())
                        updatedCount++
                    }
                }
            }
            saveIndex(projectRoot, index.copy(headTree = updatedHead, staged = updatedHead))
            val msg = if (conflictCount > 0) {
                "Pulled $updatedCount files with $conflictCount merge conflict(s)"
            } else {
                "Pulled $updatedCount updated file(s) from origin/$branch"
            }
            Result.success(msg)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushToGitHub(projectRoot: File, githubToken: String): Result<String> = withContext(Dispatchers.IO) {
        if (githubToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("GitHub Personal Access Token required in Settings -> Git & Auth"))
        }
        val remoteUrl = getRemoteUrl(projectRoot)
        val parsed = parseGitHubOwnerRepo(remoteUrl)
            ?: return@withContext Result.failure(IllegalStateException("No GitHub origin remote configured"))
        val (owner, repo) = parsed
        val branch = getCurrentBranch(projectRoot)
        val index = loadIndex(projectRoot)
        val latest = index.commits.firstOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Create a commit before pushing"))

        return@withContext try {
            var pushed = 0
            for ((path, _) in latest.tree) {
                val file = fileManager.resolveSafe(projectRoot, path)
                if (!file.exists()) continue
                val existingSha = fetchGitHubFileSha(owner, repo, path, branch, githubToken)
                val bodyJson = JSONObject().apply {
                    put("message", latest.message)
                    put("content", Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
                    put("branch", branch)
                    if (existingSha != null) put("sha", existingSha)
                }
                val putReq = buildGitHubRequest("https://api.github.com/repos/$owner/$repo/contents/$path", githubToken)
                    .newBuilder()
                    .put(bodyJson.toString().toRequestBody(jsonMedia))
                    .build()
                okHttpClient.newCall(putReq).execute().use { resp ->
                    if (resp.isSuccessful) pushed++
                }
            }
            Result.success("Pushed $pushed file(s) to $owner/$repo ($branch)")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateSshKeyPair(label: String): SshKeyEntity = withContext(Dispatchers.IO) {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048)
        val pair = kpg.generateKeyPair()
        val id = UUID.randomUUID().toString().take(8)
        val sshDir = File(context.filesDir, "ssh").apply { mkdirs() }
        val privFile = File(sshDir, "id_rsa_$id")
        privFile.writeText(
            "-----BEGIN PRIVATE KEY-----\n" +
                Base64.encodeToString(pair.private.encoded, Base64.DEFAULT) +
                "-----END PRIVATE KEY-----\n"
        )
        val pubBase64 = Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP)
        val pubKeyText = "ssh-rsa $pubBase64 $label@nova-antigravity"
        val digest = MessageDigest.getInstance("SHA-256").digest(pair.public.encoded)
        val fp = "SHA256:" + Base64.encodeToString(digest, Base64.NO_WRAP).trimEnd('=')

        val entity = SshKeyEntity(
            id = id,
            label = label.ifBlank { "Nova Key $id" },
            algorithm = "RSA-2048",
            publicKey = pubKeyText,
            privateKeyPath = privFile.absolutePath,
            fingerprint = fp
        )
        gitDao.upsertSshKey(entity)
        entity
    }

    suspend fun readGitIgnore(projectRoot: File): String = withContext(Dispatchers.IO) {
        val f = fileManager.resolveSafe(projectRoot, ".gitignore")
        if (f.exists()) f.readText() else ""
    }

    suspend fun saveGitIgnore(projectRoot: File, content: String) = withContext(Dispatchers.IO) {
        fileManager.writeFile(projectRoot, ".gitignore", content)
    }

    suspend fun mergeBranch(projectRoot: File, sourceBranch: String): Result<String> = withContext(Dispatchers.IO) {
        val current = getCurrentBranch(projectRoot)
        if (current == sourceBranch) {
            return@withContext Result.failure(IllegalArgumentException("Already on branch $sourceBranch"))
        }
        val refFile = File(projectRoot, ".git/refs/heads/$sourceBranch")
        if (!refFile.exists()) {
            return@withContext Result.failure(IllegalArgumentException("Branch $sourceBranch not found"))
        }
        val srcHash = refFile.readText().trim()
        val index = loadIndex(projectRoot)
        val srcCommit = index.commits.firstOrNull { it.hash == srcHash }
            ?: return@withContext Result.failure(IllegalStateException("No commits on branch $sourceBranch"))

        val updatedHead = index.headTree.toMutableMap()
        var mergedCount = 0
        var conflictCount = 0
        for ((relPath, srcBlobSha) in srcCommit.tree) {
            val srcBytes = readObjectBytes(projectRoot, srcBlobSha) ?: continue
            val srcText = srcBytes.decodeToString()
            val curFile = fileManager.resolveSafe(projectRoot, relPath)
            val curText = if (curFile.exists()) curFile.readText() else null
            val curBlobSha = curText?.let { sha1Hex("blob ${it.toByteArray().size}\u0000$it".toByteArray()) }

            if (curText == null) {
                curFile.parentFile?.mkdirs()
                curFile.writeBytes(srcBytes)
                updatedHead[relPath] = srcBlobSha
                mergedCount++
            } else if (curBlobSha != srcBlobSha && curText != srcText) {
                val conflictBody = "<<<<<<< HEAD ($current)\n$curText\n=======\n$srcText\n>>>>>>> $sourceBranch\n"
                curFile.writeText(conflictBody)
                conflictCount++
            }
        }
        saveIndex(projectRoot, index.copy(staged = updatedHead))
        val msg = if (conflictCount > 0) {
            "Merged $sourceBranch: $mergedCount updated, $conflictCount conflict(s)"
        } else {
            "Merged $sourceBranch into $current ($mergedCount file(s))"
        }
        Result.success(msg)
    }

    suspend fun fetchFromGitHub(projectRoot: File, githubToken: String): Result<String> = withContext(Dispatchers.IO) {
        val remoteUrl = getRemoteUrl(projectRoot)
        val parsed = parseGitHubOwnerRepo(remoteUrl)
            ?: return@withContext Result.failure(IllegalStateException("No GitHub origin remote configured"))
        val (owner, repo) = parsed
        return@withContext try {
            val req = buildGitHubRequest("https://api.github.com/repos/$owner/$repo/branches", githubToken)
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Fetch failed: HTTP ${resp.code}"))
                }
                val arr = JSONArray(resp.body?.string().orEmpty())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name")
                    val sha = obj.optJSONObject("commit")?.optString("sha").orEmpty()
                    if (name.isNotBlank() && sha.isNotBlank()) {
                        File(projectRoot, ".git/refs/remotes/origin/$name").apply {
                            parentFile?.mkdirs()
                            writeText("$sha\n")
                        }
                    }
                }
                Result.success("Fetched ${arr.length()} remote branch(es) from $owner/$repo")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listUserRepos(githubToken: String): Result<List<GitHubRepoSummary>> = withContext(Dispatchers.IO) {
        if (githubToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Add a GitHub PAT in Settings -> Git & Auth"))
        }
        return@withContext try {
            val req = buildGitHubRequest("https://api.github.com/user/repos?sort=updated&per_page=30", githubToken)
            okHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("GitHub API ${resp.code}: ${body.take(150)}"))
                }
                val arr = JSONArray(body)
                val list = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    GitHubRepoSummary(
                        id = o.optLong("id"),
                        fullName = o.optString("full_name"),
                        name = o.optString("name"),
                        description = o.optString("description", ""),
                        htmlUrl = o.optString("html_url"),
                        cloneUrl = o.optString("clone_url"),
                        defaultBranch = o.optString("default_branch", "main"),
                        isPrivate = o.optBoolean("private", false),
                        stars = o.optInt("stargazers_count", 0)
                    )
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createGitHubRepo(
        name: String,
        description: String,
        isPrivate: Boolean,
        githubToken: String
    ): Result<GitHubRepoSummary> = withContext(Dispatchers.IO) {
        if (githubToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("GitHub PAT required"))
        }
        return@withContext try {
            val payload = JSONObject().apply {
                put("name", name.trim())
                put("description", description.trim())
                put("private", isPrivate)
                put("auto_init", true)
            }
            val req = buildGitHubRequest("https://api.github.com/user/repos", githubToken)
                .newBuilder()
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Create repo HTTP ${resp.code}: ${body.take(150)}"))
                }
                val o = JSONObject(body)
                Result.success(
                    GitHubRepoSummary(
                        id = o.optLong("id"),
                        fullName = o.optString("full_name"),
                        name = o.optString("name"),
                        description = o.optString("description", ""),
                        htmlUrl = o.optString("html_url"),
                        cloneUrl = o.optString("clone_url"),
                        defaultBranch = o.optString("default_branch", "main"),
                        isPrivate = o.optBoolean("private", false),
                        stars = o.optInt("stargazers_count", 0)
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listRepoIssuesAndPrs(
        remoteUrl: String,
        githubToken: String
    ): Result<List<GitHubIssueOrPr>> = withContext(Dispatchers.IO) {
        val (owner, repo) = parseGitHubOwnerRepo(remoteUrl)
            ?: return@withContext Result.failure(IllegalStateException("Not a GitHub repository"))
        return@withContext try {
            val req = buildGitHubRequest("https://api.github.com/repos/$owner/$repo/issues?state=open&per_page=25", githubToken)
            okHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Issues API HTTP ${resp.code}"))
                }
                val arr = JSONArray(body)
                val list = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    GitHubIssueOrPr(
                        number = o.optInt("number"),
                        title = o.optString("title"),
                        state = o.optString("state"),
                        author = o.optJSONObject("user")?.optString("login").orEmpty(),
                        isPullRequest = o.has("pull_request"),
                        htmlUrl = o.optString("html_url")
                    )
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listRepoReleases(
        remoteUrl: String,
        githubToken: String
    ): Result<List<GitHubReleaseSummary>> = withContext(Dispatchers.IO) {
        val (owner, repo) = parseGitHubOwnerRepo(remoteUrl)
            ?: return@withContext Result.failure(IllegalStateException("Not a GitHub repository"))
        return@withContext try {
            val req = buildGitHubRequest("https://api.github.com/repos/$owner/$repo/releases?per_page=15", githubToken)
            okHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Releases API HTTP ${resp.code}"))
                }
                val arr = JSONArray(body)
                val list = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    GitHubReleaseSummary(
                        tagName = o.optString("tag_name"),
                        name = o.optString("name").ifBlank { o.optString("tag_name") },
                        htmlUrl = o.optString("html_url"),
                        publishedAt = o.optString("published_at").take(10)
                    )
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchGitHubFileSha(
        owner: String,
        repo: String,
        path: String,
        branch: String,
        token: String
    ): String? {
        val req = buildGitHubRequest("https://api.github.com/repos/$owner/$repo/contents/$path?ref=$branch", token)
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null
                else JSONObject(resp.body?.string().orEmpty()).optString("sha").takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun buildGitHubRequest(url: String, token: String): Request {
        return Request.Builder()
            .url(url)
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "NovaAntigravityIDE/1.0")
            .apply {
                if (token.isNotBlank()) addHeader("Authorization", "Bearer $token")
            }
            .build()
    }

    private fun parseGitHubOwnerRepo(url: String): Pair<String, String>? {
        val clean = url.trim().removeSuffix(".git").removeSuffix("/")
        val regex = Regex("""github\.com[:/]([^/]+)/([^/]+)$""")
        val m = regex.find(clean) ?: return null
        return m.groupValues[1] to m.groupValues[2]
    }

    private fun writeBlobObject(projectRoot: File, bytes: ByteArray): String =
        writeGitObject(projectRoot, "blob", bytes)

    private fun writeCommitObject(projectRoot: File, bytes: ByteArray): String =
        writeGitObject(projectRoot, "commit", bytes)

    private fun writeGitObject(projectRoot: File, type: String, content: ByteArray): String {
        val header = "$type ${content.size}\u0000".toByteArray()
        val full = header + content
        val sha = sha1Hex(full)
        val objFile = File(projectRoot, ".git/objects/${sha.substring(0, 2)}/${sha.substring(2)}")
        if (!objFile.exists()) {
            objFile.parentFile?.mkdirs()
            val out = ByteArrayOutputStream()
            DeflaterOutputStream(out).use { it.write(full) }
            objFile.writeBytes(out.toByteArray())
        }
        return sha
    }

    private fun readObjectBytes(projectRoot: File, sha: String): ByteArray? {
        if (sha.length < 4) return null
        val objFile = File(projectRoot, ".git/objects/${sha.substring(0, 2)}/${sha.substring(2)}")
        if (!objFile.exists()) return null
        return runCatching {
            val inflated = InflaterInputStream(objFile.inputStream()).use { it.readBytes() }
            val nullIdx = inflated.indexOf(0.toByte())
            if (nullIdx >= 0) inflated.copyOfRange(nullIdx + 1, inflated.size) else inflated
        }.getOrNull()
    }

    private fun sha1Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-1").digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }

    private fun loadIndex(projectRoot: File): GitIndexData {
        val file = File(projectRoot, ".git/nova_index.json")
        if (!file.exists()) return GitIndexData()
        return runCatching { json.decodeFromString<GitIndexData>(file.readText()) }.getOrDefault(GitIndexData())
    }

    private fun saveIndex(projectRoot: File, data: GitIndexData) {
        val file = File(projectRoot, ".git/nova_index.json")
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(data))
    }
}
