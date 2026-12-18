package com.example.data.fs

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.model.DiffLine
import com.example.domain.model.DiffLineType
import com.example.domain.model.FileNode
import com.example.domain.model.FilePropertiesInfo
import com.example.domain.model.GitChangeState
import com.example.domain.model.ProjectTemplate
import com.example.domain.model.SearchMatch
import com.example.domain.model.SupportedLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class StorageBreakdown(
    val workspacesBytes: Long,
    val cacheBytes: Long,
    val projectSizes: Map<String, Long>
)

@Singleton
class ProjectFileManager @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    val workspacesRoot: File by lazy {
        File(context.filesDir, "workspaces").apply { mkdirs() }
    }

    /**
     * Resolves [relativePath] strictly confined inside [projectRoot].
     * Prevents path traversal via ".." or symlinks.
     */
    fun resolveSafe(projectRoot: File, relativePath: String): File {
        val cleaned = relativePath.trim().trimStart('/')
        val rootCanonical = projectRoot.canonicalFile
        val target = if (cleaned.isEmpty()) rootCanonical else File(rootCanonical, cleaned).canonicalFile
        if (target != rootCanonical && !target.path.startsWith(rootCanonical.path + File.separator)) {
            throw SecurityException("Access denied outside workspace root: $relativePath")
        }
        return target
    }

    suspend fun createProjectFromTemplate(
        name: String,
        template: ProjectTemplate
    ): Pair<String, File> = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString().take(8)
        val safeFolderName = name.lowercase()
            .replace(Regex("[^a-z0-9_-]"), "-")
            .trim('-')
            .ifBlank { "project" }
        val root = File(workspacesRoot, "${safeFolderName}_$id").apply { mkdirs() }

        val files = templateFiles(name, template)
        files.forEach { (relPath, content) ->
            val target = resolveSafe(root, relPath)
            target.parentFile?.mkdirs()
            target.writeText(content)
        }
        id to root
    }

    suspend fun createEmptyWorkspaceDir(name: String): Pair<String, File> = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString().take(8)
        val safeFolderName = name.lowercase()
            .replace(Regex("[^a-z0-9_-]"), "-")
            .trim('-')
            .ifBlank { "repo" }
        val root = File(workspacesRoot, "${safeFolderName}_$id").apply { mkdirs() }
        id to root
    }

    suspend fun listFileTree(
        projectRoot: File,
        gitStatusMap: Map<String, GitChangeState> = emptyMap(),
        diagnosticsByFile: Map<String, Pair<Int, Int>> = emptyMap(),
        showHidden: Boolean = true
    ): List<FileNode> = withContext(Dispatchers.IO) {
        if (!projectRoot.exists()) return@withContext emptyList()
        buildTreeNodes(projectRoot, projectRoot, 0, gitStatusMap, diagnosticsByFile, showHidden)
    }

    private fun buildTreeNodes(
        root: File,
        dir: File,
        depth: Int,
        gitStatusMap: Map<String, GitChangeState>,
        diagnosticsByFile: Map<String, Pair<Int, Int>>,
        showHidden: Boolean
    ): List<FileNode> {
        val children = dir.listFiles()
            ?.filter { file ->
                if (file.name == ".git") return@filter false
                if (!showHidden && file.name.startsWith(".")) return@filter false
                true
            }
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            ?: return emptyList()

        return children.map { file ->
            val relPath = file.relativeTo(root).path.replace(File.separatorChar, '/')
            val diag = diagnosticsByFile[relPath]
            if (file.isDirectory) {
                FileNode(
                    name = file.name,
                    relativePath = relPath,
                    isDirectory = true,
                    lastModified = file.lastModified(),
                    depth = depth,
                    children = buildTreeNodes(root, file, depth + 1, gitStatusMap, diagnosticsByFile, showHidden)
                )
            } else {
                FileNode(
                    name = file.name,
                    relativePath = relPath,
                    isDirectory = false,
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    depth = depth,
                    gitStatus = gitStatusMap[relPath],
                    errorCount = diag?.first ?: 0,
                    warningCount = diag?.second ?: 0
                )
            }
        }
    }

    suspend fun listAllRelativeFiles(projectRoot: File): List<String> = withContext(Dispatchers.IO) {
        if (!projectRoot.exists()) return@withContext emptyList()
        projectRoot.walkTopDown()
            .onEnter { it.name != ".git" && it.name != "build" && it.name != "node_modules" && it.name != ".gradle" }
            .filter { it.isFile }
            .map { it.relativeTo(projectRoot).path.replace(File.separatorChar, '/') }
            .sorted()
            .toList()
    }

    suspend fun readFile(projectRoot: File, relativePath: String): String = withContext(Dispatchers.IO) {
        val file = resolveSafe(projectRoot, relativePath)
        if (!file.exists() || !file.isFile) {
            throw IllegalArgumentException("File not found: $relativePath")
        }
        file.readText()
    }

    /**
     * Reads up to [maxBytes] for large-file safety on mobile devices.
     * Returns (text, isTruncated).
     */
    suspend fun readFileWithLimit(
        projectRoot: File,
        relativePath: String,
        maxBytes: Long = 1_500_000L
    ): Pair<String, Boolean> = withContext(Dispatchers.IO) {
        val file = resolveSafe(projectRoot, relativePath)
        if (!file.exists() || !file.isFile) {
            throw IllegalArgumentException("File not found: $relativePath")
        }
        if (file.length() <= maxBytes) {
            file.readText() to false
        } else {
            val bytes = ByteArray(maxBytes.toInt())
            file.inputStream().use { input ->
                val read = input.read(bytes)
                String(bytes, 0, read.coerceAtLeast(0), Charsets.UTF_8) to true
            }
        }
    }

    suspend fun writeFile(projectRoot: File, relativePath: String, content: String) = withContext(Dispatchers.IO) {
        val file = resolveSafe(projectRoot, relativePath)
        file.parentFile?.mkdirs()
        file.writeText(content)
    }

    suspend fun createDirectory(projectRoot: File, relativePath: String) = withContext(Dispatchers.IO) {
        val dir = resolveSafe(projectRoot, relativePath)
        dir.mkdirs()
    }

    suspend fun renamePath(projectRoot: File, oldRelPath: String, newRelPath: String): Boolean = withContext(Dispatchers.IO) {
        val src = resolveSafe(projectRoot, oldRelPath)
        val dst = resolveSafe(projectRoot, newRelPath)
        dst.parentFile?.mkdirs()
        src.renameTo(dst)
    }

    suspend fun copyPath(projectRoot: File, srcRelPath: String, destFolderRelPath: String): String = withContext(Dispatchers.IO) {
        val src = resolveSafe(projectRoot, srcRelPath)
        if (!src.exists()) throw IllegalArgumentException("Source missing: $srcRelPath")
        val targetFolder = resolveSafe(projectRoot, destFolderRelPath)
        targetFolder.mkdirs()
        var candidate = File(targetFolder, src.name)
        if (candidate.exists()) {
            val base = src.nameWithoutExtension
            val ext = src.extension
            var idx = 1
            while (candidate.exists()) {
                val nextName = if (src.isDirectory || ext.isBlank()) "${src.name}_copy$idx" else "${base}_copy$idx.$ext"
                candidate = File(targetFolder, nextName)
                idx++
            }
        }
        if (src.isDirectory) {
            src.copyRecursively(candidate, overwrite = false)
        } else {
            src.copyTo(candidate, overwrite = false)
        }
        candidate.relativeTo(projectRoot.canonicalFile).path.replace(File.separatorChar, '/')
    }

    suspend fun movePath(projectRoot: File, srcRelPath: String, destFolderRelPath: String): String = withContext(Dispatchers.IO) {
        val src = resolveSafe(projectRoot, srcRelPath)
        val targetFolder = resolveSafe(projectRoot, destFolderRelPath)
        targetFolder.mkdirs()
        val dst = resolveSafe(projectRoot, if (destFolderRelPath.isBlank()) src.name else "$destFolderRelPath/${src.name}")
        if (dst.canonicalFile == src.canonicalFile) return@withContext srcRelPath
        if (!src.renameTo(dst)) {
            if (src.isDirectory) src.copyRecursively(dst, overwrite = true) else src.copyTo(dst, overwrite = true)
            src.deleteRecursively()
        }
        dst.relativeTo(projectRoot.canonicalFile).path.replace(File.separatorChar, '/')
    }

    suspend fun duplicatePath(projectRoot: File, relPath: String): String = withContext(Dispatchers.IO) {
        val parentRel = relPath.substringBeforeLast('/', "")
        copyPath(projectRoot, relPath, parentRel)
    }

    suspend fun deletePath(projectRoot: File, relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val target = resolveSafe(projectRoot, relativePath)
        if (target == projectRoot.canonicalFile) return@withContext false
        target.deleteRecursively()
    }

    suspend fun batchDelete(projectRoot: File, relPaths: Set<String>): Int = withContext(Dispatchers.IO) {
        var deleted = 0
        relPaths.forEach { rel ->
            if (deletePath(projectRoot, rel)) deleted++
        }
        deleted
    }

    suspend fun getFileProperties(projectRoot: File, relativePath: String): FilePropertiesInfo = withContext(Dispatchers.IO) {
        val file = resolveSafe(projectRoot, relativePath)
        val lineCount = if (file.isFile && file.length() <= 2_000_000L) {
            runCatching { file.readLines().size }.getOrDefault(0)
        } else 0
        FilePropertiesInfo(
            name = file.name,
            relativePath = relativePath,
            absolutePath = file.absolutePath,
            isDirectory = file.isDirectory,
            sizeBytes = if (file.isDirectory) dirSize(file) else file.length(),
            lineCount = lineCount,
            lastModified = file.lastModified(),
            language = if (file.isDirectory) SupportedLanguage.PLAIN_TEXT else SupportedLanguage.fromFileName(file.name),
            canWrite = file.canWrite(),
            isHidden = file.name.startsWith(".")
        )
    }

    suspend fun deleteProjectDirectory(projectRoot: File) = withContext(Dispatchers.IO) {
        if (projectRoot.exists()) {
            projectRoot.deleteRecursively()
        }
    }

    suspend fun importDocumentIntoProject(
        projectRoot: File,
        uri: Uri,
        targetFolder: String = ""
    ): String = withContext(Dispatchers.IO) {
        val fileName = resolveDisplayName(uri) ?: "imported_${System.currentTimeMillis()}.txt"
        val relPath = if (targetFolder.isBlank()) fileName else "$targetFolder/$fileName"
        val targetFile = resolveSafe(projectRoot, relPath)
        targetFile.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { input ->
            targetFile.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Unable to read selected file")
        relPath
    }

    /**
     * Imports & extracts a ZIP archive from SAF [uri] into [projectRoot]/[targetFolder]
     * with strict Zip-Slip canonical boundary checks.
     */
    suspend fun importZipIntoProject(
        projectRoot: File,
        uri: Uri,
        targetFolder: String = ""
    ): Int = withContext(Dispatchers.IO) {
        val destBase = resolveSafe(projectRoot, targetFolder).apply { mkdirs() }
        val baseCanonical = destBase.canonicalFile
        var extractedCount = 0
        var totalBytes = 0L
        val maxTotalBytes = 64L * 1024L * 1024L // 64MB decompression bomb guard

        context.contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(baseCanonical, entry.name).canonicalFile
                    if (outFile != baseCanonical && !outFile.path.startsWith(baseCanonical.path + File.separator)) {
                        throw SecurityException("Blocked unsafe ZIP entry path: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { out ->
                            val buf = ByteArray(8192)
                            while (true) {
                                val read = zis.read(buf)
                                if (read <= 0) break
                                totalBytes += read
                                if (totalBytes > maxTotalBytes) {
                                    throw IllegalStateException("ZIP archive exceeds 64MB safety limit")
                                }
                                out.write(buf, 0, read)
                            }
                        }
                        extractedCount++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: throw IllegalStateException("Unable to open ZIP stream")

        extractedCount
    }

    /**
     * Exports [projectRoot] (or specific [relPaths] if non-empty) as a ZIP archive to SAF [destUri].
     */
    suspend fun exportZipToUri(
        projectRoot: File,
        destUri: Uri,
        relPaths: Set<String> = emptySet()
    ): Int = withContext(Dispatchers.IO) {
        var count = 0
        val rootCanonical = projectRoot.canonicalFile
        context.contentResolver.openOutputStream(destUri)?.use { os ->
            ZipOutputStream(os).use { zos ->
                val filesToZip: List<File> = if (relPaths.isEmpty()) {
                    rootCanonical.walkTopDown()
                        .onEnter { it.name != ".git" && it.name != "build" && it.name != ".gradle" }
                        .filter { it.isFile }
                        .toList()
                } else {
                    relPaths.flatMap { rel ->
                        val resolved = resolveSafe(rootCanonical, rel)
                        if (resolved.isDirectory) resolved.walkTopDown().filter { it.isFile }.toList()
                        else if (resolved.isFile) listOf(resolved)
                        else emptyList()
                    }.distinctBy { it.canonicalPath }
                }

                for (file in filesToZip) {
                    val entryName = file.relativeTo(rootCanonical).path.replace(File.separatorChar, '/')
                    zos.putNextEntry(ZipEntry(entryName))
                    file.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                    count++
                }
            }
        } ?: throw IllegalStateException("Unable to write ZIP archive")
        count
    }

    suspend fun computeStorageBreakdown(): StorageBreakdown = withContext(Dispatchers.IO) {
        val projSizes = workspacesRoot.listFiles()
            ?.filter { it.isDirectory }
            ?.associate { it.name to dirSize(it) }
            ?: emptyMap()
        StorageBreakdown(
            workspacesBytes = dirSize(workspacesRoot),
            cacheBytes = dirSize(context.cacheDir),
            projectSizes = projSizes
        )
    }

    suspend fun clearAppCache(): Long = withContext(Dispatchers.IO) {
        val before = dirSize(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        before
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    suspend fun searchInProject(
        projectRoot: File,
        query: String,
        caseSensitive: Boolean = false,
        useRegex: Boolean = false,
        maxResults: Int = 200
    ): List<SearchMatch> = withContext(Dispatchers.IO) {
        if (query.isBlank() || !projectRoot.exists()) return@withContext emptyList()
        val regex = if (useRegex) {
            runCatching {
                Regex(query, if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
            }.getOrNull() ?: return@withContext emptyList()
        } else null

        val matches = mutableListOf<SearchMatch>()
        val files = listAllRelativeFiles(projectRoot)
        for (relPath in files) {
            if (matches.size >= maxResults) break
            val file = resolveSafe(projectRoot, relPath)
            if (file.length() > 512_000L) continue
            val lines = runCatching { file.readLines() }.getOrNull() ?: continue
            lines.forEachIndexed { idx, lineText ->
                if (matches.size >= maxResults) return@forEachIndexed
                if (regex != null) {
                    val found = regex.find(lineText)
                    if (found != null) {
                        matches.add(
                            SearchMatch(
                                filePath = relPath,
                                line = idx + 1,
                                column = found.range.first + 1,
                                lineText = lineText.trimEnd(),
                                matchStartInLine = found.range.first,
                                matchEndInLine = found.range.last + 1
                            )
                        )
                    }
                } else {
                    val startIdx = lineText.indexOf(query, ignoreCase = !caseSensitive)
                    if (startIdx >= 0) {
                        matches.add(
                            SearchMatch(
                                filePath = relPath,
                                line = idx + 1,
                                column = startIdx + 1,
                                lineText = lineText.trimEnd(),
                                matchStartInLine = startIdx,
                                matchEndInLine = startIdx + query.length
                            )
                        )
                    }
                }
            }
        }
        matches
    }

    /**
     * Computes a real Myers/LCS line-by-line diff between [oldText] and [newText].
     */
    fun computeLineDiff(oldText: String, newText: String): List<DiffLine> {
        val oldLines = if (oldText.isEmpty()) emptyList() else oldText.lines()
        val newLines = if (newText.isEmpty()) emptyList() else newText.lines()
        val n = oldLines.size
        val m = newLines.size
        if (n * m > 400_000) {
            val result = mutableListOf<DiffLine>()
            oldLines.forEachIndexed { i, l -> result.add(DiffLine(DiffLineType.REMOVED, i + 1, null, l)) }
            newLines.forEachIndexed { j, l -> result.add(DiffLine(DiffLineType.ADDED, null, j + 1, l)) }
            return result
        }

        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                oldLines[i] == newLines[j] -> {
                    result.add(DiffLine(DiffLineType.CONTEXT, i + 1, j + 1, oldLines[i]))
                    i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(DiffLine(DiffLineType.REMOVED, i + 1, null, oldLines[i]))
                    i++
                }
                else -> {
                    result.add(DiffLine(DiffLineType.ADDED, null, j + 1, newLines[j]))
                    j++
                }
            }
        }
        while (i < n) {
            result.add(DiffLine(DiffLineType.REMOVED, i + 1, null, oldLines[i]))
            i++
        }
        while (j < m) {
            result.add(DiffLine(DiffLineType.ADDED, null, j + 1, newLines[j]))
            j++
        }
        return result
    }

    private fun templateFiles(name: String, template: ProjectTemplate): Map<String, String> {
        val slug = name.lowercase().replace(Regex("[^a-z0-9_-]"), "-").trim('-').ifBlank { "novacode-app" }
        return when (template) {
            ProjectTemplate.HTML -> mapOf(
                "README.md" to "# $name\n\nHTML5 & CSS workspace created in **NovaCode IDE**.\n",
                "index.html" to """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>$name</title>
                      <link rel="stylesheet" href="styles.css" />
                    </head>
                    <body>
                      <main class="shell">
                        <span class="badge">NOVACODE LIVE PREVIEW</span>
                        <h1>$name</h1>
                        <p>Edit <code>index.html</code>, <code>styles.css</code>, or <code>app.js</code> to see live updates.</p>
                        <button id="pulseBtn">Run Interactive Check</button>
                        <pre id="output">Ready.</pre>
                      </main>
                      <script src="app.js"></script>
                    </body>
                    </html>
                """.trimIndent(),
                "styles.css" to """
                    :root { --bg: #0b0e14; --card: #141b29; --accent: #38bdf8; --text: #e6edf3; }
                    body { margin: 0; font-family: system-ui, sans-serif; background: var(--bg); color: var(--text); min-height: 100vh; display: grid; place-items: center; }
                    .shell { background: var(--card); border: 1px solid #263147; border-radius: 16px; padding: 24px; max-width: 420px; width: 88%; }
                    .badge { font-size: 11px; letter-spacing: 0.12em; color: var(--accent); font-weight: 700; }
                    button { background: var(--accent); color: #0b0e14; border: none; border-radius: 8px; padding: 10px 16px; font-weight: 700; cursor: pointer; }
                """.trimIndent(),
                "app.js" to """
                    let count = 0;
                    const btn = document.getElementById("pulseBtn");
                    const out = document.getElementById("output");
                    if (btn && out) {
                      btn.addEventListener("click", () => {
                        count += 1;
                        console.log("Pulse clicked", count);
                        out.textContent = "Pulse #" + count + " @ " + new Date().toLocaleTimeString();
                      });
                    }
                """.trimIndent()
            )

            ProjectTemplate.CSS -> mapOf(
                "index.html" to "<!DOCTYPE html>\n<html>\n<head><link rel=\"stylesheet\" href=\"styles.css\" /></head>\n<body><section class=\"grid\"><div class=\"card\">Card 1</div><div class=\"card\">Card 2</div><div class=\"card\">Card 3</div></section></body>\n</html>\n",
                "styles.css" to "body { margin: 0; padding: 24px; background: #0d1117; color: #f8fafc; font-family: system-ui; }\n.grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(140px, 1fr)); gap: 14px; }\n.card { background: #161d2b; border: 1px solid #253248; border-radius: 12px; padding: 18px; text-align: center; }\n"
            )

            ProjectTemplate.JAVASCRIPT -> mapOf(
                "README.md" to "# $name\n\nModern ES6+ JavaScript starter.\n",
                "package.json" to "{\n  \"name\": \"$slug\",\n  \"version\": \"1.0.0\",\n  \"type\": \"module\"\n}\n",
                "index.html" to "<!DOCTYPE html>\n<html><body><h1>$name</h1><div id=\"app\"></div><script type=\"module\" src=\"src/main.js\"></script></body></html>\n",
                "src/main.js" to "export function formatGreeting(target) {\n  return `Hello from ${'$'}{target}!`;\n}\n\nconsole.log(formatGreeting(\"$name\"));\n"
            )

            ProjectTemplate.REACT -> mapOf(
                "package.json" to "{\n  \"name\": \"$slug\",\n  \"version\": \"1.0.0\",\n  \"dependencies\": {\n    \"react\": \"^18.3.0\",\n    \"react-dom\": \"^18.3.0\"\n  }\n}\n",
                "index.html" to "<!DOCTYPE html>\n<html><head><meta charset=\"UTF-8\" /><title>$name</title></head><body><div id=\"root\"></div></body></html>\n",
                "src/App.jsx" to """
                    import { useState } from "react";

                    export default function App() {
                      const [count, setCount] = useState(0);
                      return (
                        <main className="app-shell">
                          <h1>$name</h1>
                          <button onClick={() => setCount(c => c + 1)}>
                            Count: {count}
                          </button>
                        </main>
                      );
                    }
                """.trimIndent()
            )

            ProjectTemplate.VITE -> mapOf(
                "package.json" to "{\n  \"name\": \"$slug\",\n  \"private\": true,\n  \"version\": \"0.0.1\",\n  \"type\": \"module\",\n  \"scripts\": {\n    \"dev\": \"vite\",\n    \"build\": \"vite build\"\n  }\n}\n",
                "vite.config.ts" to "import { defineConfig } from 'vite';\n\nexport default defineConfig({\n  server: { port: 5173 }\n});\n",
                "index.html" to "<!DOCTYPE html>\n<html><head><meta charset=\"UTF-8\" /><title>$name</title></head><body><div id=\"app\"></div><script type=\"module\" src=\"/src/main.ts\"></script></body></html>\n",
                "src/main.ts" to "const app = document.querySelector<HTMLDivElement>('#app');\nif (app) {\n  app.innerHTML = '<h1>$name (Vite + TS)</h1>';\n}\n"
            )

            ProjectTemplate.NODE_JS -> mapOf(
                "package.json" to "{\n  \"name\": \"$slug\",\n  \"version\": \"1.0.0\",\n  \"type\": \"module\",\n  \"scripts\": {\n    \"start\": \"node src/server.js\"\n  }\n}\n",
                ".gitignore" to "node_modules/\n.env\n",
                "src/server.js" to """
                    import http from "node:http";

                    const port = process.env.PORT || 3000;
                    const server = http.createServer((req, res) => {
                      res.writeHead(200, { "Content-Type": "application/json" });
                      res.end(JSON.stringify({ service: "$name", path: req.url, status: "ok" }));
                    });

                    server.listen(port, () => console.log("Listening on port", port));
                """.trimIndent()
            )

            ProjectTemplate.PYTHON -> mapOf(
                "README.md" to "# $name\n\nPython automation project.\n",
                ".gitignore" to "__pycache__/\n*.pyc\n.venv/\n",
                "main.py" to """
                    import json
                    from processor import summarize_items

                    def main():
                        items = [
                            {"name": "parser", "status": "ready", "latency_ms": 12},
                            {"name": "indexer", "status": "ready", "latency_ms": 28},
                            {"name": "agent", "status": "active", "latency_ms": 45},
                        ]
                        report = summarize_items(items)
                        print(json.dumps(report, indent=2))

                    if __name__ == "__main__":
                        main()
                """.trimIndent(),
                "processor.py" to """
                    def summarize_items(items: list[dict]) -> dict:
                        total = len(items)
                        avg_ms = sum(item["latency_ms"] for item in items) / max(total, 1)
                        return {
                            "count": total,
                            "average_latency_ms": round(avg_ms, 2),
                            "modules": [i["name"] for i in items],
                        }
                """.trimIndent(),
                "config.json" to "{\n  \"project\": \"$name\",\n  \"environment\": \"development\",\n  \"strictMode\": true\n}\n"
            )

            ProjectTemplate.PHP -> mapOf(
                "README.md" to "# $name\n\nPHP 8 web & API starter.\n",
                "index.php" to """
                    <?php
                    declare(strict_types=1);

                    header('Content-Type: application/json');
                    ${'$'}payload = [
                        'project' => '$name',
                        'php_version' => PHP_VERSION,
                        'status' => 'healthy'
                    ];
                    echo json_encode(${'$'}payload, JSON_PRETTY_PRINT);
                """.trimIndent()
            )

            ProjectTemplate.KOTLIN -> mapOf(
                "README.md" to "# $name\n\nKotlin workspace created in **NovaCode IDE**.\n",
                ".gitignore" to "build/\n.gradle/\n*.iml\n",
                "build.gradle.kts" to "plugins {\n    kotlin(\"jvm\") version \"2.1.0\"\n    application\n}\n\napplication {\n    mainClass.set(\"app.MainKt\")\n}\n",
                "src/main/kotlin/Main.kt" to """
                    package app

                    data class BuildTarget(val name: String, val version: String)

                    fun main() {
                        val target = BuildTarget("$name", "1.0.0")
                        val engine = TaskEngine()
                        engine.register("compile", "Compiling Kotlin sources")
                        engine.register("verify", "Running diagnostics")
                        println("Booting ${'$'}{target.name} v${'$'}{target.version}")
                        engine.executeAll()
                    }
                """.trimIndent(),
                "src/main/kotlin/TaskEngine.kt" to """
                    package app

                    class TaskEngine {
                        private val tasks = mutableListOf<Pair<String, String>>()

                        fun register(id: String, description: String) {
                            tasks.add(id to description)
                        }

                        fun executeAll() {
                            for ((id, desc) in tasks) {
                                println("[TASK:${'$'}id] ${'$'}desc -> OK")
                            }
                        }
                    }
                """.trimIndent()
            )

            ProjectTemplate.MARKDOWN -> mapOf(
                "README.md" to "# $name\n\n## Overview\nTechnical specification and documentation workspace.\n\n- [ ] Architecture notes\n- [ ] API endpoints\n- [ ] Release checklist\n",
                "CHANGELOG.md" to "# Changelog\n\n## 0.1.0\n- Initialized documentation workspace\n"
            )

            ProjectTemplate.EMPTY -> mapOf(
                "README.md" to "# $name\n\nCreated in NovaCode IDE.\n",
                ".gitignore" to "*.log\n.DS_Store\n"
            )
        }
    }
}
