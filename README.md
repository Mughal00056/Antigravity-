# Nova Antigravity IDE

Native Android AI-powered code editor and agentic workspace built with **Kotlin**, **Jetpack Compose (Material 3)**, **Hilt**, **Room**, **DataStore**, and **OkHttp**.

## Architecture

- **UI Layer (`com.example.ui`)**: Responsive mobile-first & tablet split-pane Jetpack Compose workspace (`DashboardScreen`, `WorkspaceScreen`, `CodeEditorPane`, `AgentPanel`, `BottomPanel`, `GitPanel`, `ExtensionsPanel`, `SettingsAndOverlays`).
- **ViewModel (`com.example.ui.viewmodel.IdeViewModel`)**: Reactive `StateFlow` orchestration of workspace files, tabs, LSP diagnostics, AI agent runs, terminal sessions, Git operations, and Open VSX extensions.
- **Domain Engines (`com.example.domain`)**:
  - `editor`: 12-language lexical `SyntaxHighlighter` (Kotlin, Java, Python, JS, TS, HTML, CSS, JSON, XML, Dart, Markdown, Plain Text) + `LspEngine` (folding, bracket matching, auto-indent, completions, go-to-definition, diagnostics).
  - `agent`: `AgentOrchestrator` with real project context indexing, multi-step planning, line-by-line diff generation, and approval/rejection workflow.
  - `terminal`: Real `ProcessBuilder` shell execution with streaming output, session history, working directory tracking, cancellation, and destructive-command confirmation.
  - `git`: Pure-Kotlin `.git` object store, staging, commits, branches, LCS diffs, 3-way conflict resolution, GitHub REST clone/pull/push, and RSA SSH key generation.
  - `extensions`: Open VSX marketplace search, `.vsix` package extraction, compatibility verification, and declarative theme/snippet/command activation.
- **Data Layer (`com.example.data`)**: Room database (`IdeDatabase`), `SettingsDataStore`, `ProjectFileManager` (path-confined workspace I/O & SAF imports), and `AiProviderClient` (Gemini, OpenAI, Anthropic, and custom OpenAI-compatible endpoints).

## Build & Installation

1. Open the project in Android Studio or build via Gradle:
   ```bash
   ./gradlew :app:assembleDebug
   ```
2. Run unit and Robolectric tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
3. Configure your Gemini, OpenAI, Anthropic, or Custom API key inside **Settings -> AI Provider & API Key Manager** (or set `GEMINI_API_KEY` in AI Studio Secrets).
