# Kairo Architecture & Developer Guide

This document describes Kairo's module structure, Kotlin package layout, execution pipelines, theme/plugin architecture, and testing workflow.

---

## 1. Repository & Gradle Modules

```text
GemmA/                          # Root Gradle project (settings.gradle.kts)
├── app/                        # Main Kairo application module (com.kairo.agent)
├── oneui-theme-plugin/         # Official One UI 9.5 / SESL9 theme plugin APK (com.kairo.plugin.oneui)
├── chinese-lang-plugin/        # Official Simplified Chinese language pack APK (com.kairo.plugin.zh)
├── power-pack-plugin/          # Standalone Kairo Power Pack companion addon APK (com.damanmikey.kairo.powerpack)
├── docs/                       # Architecture docs & GitHub Pages site (kairo.mikeyslabs.xyz)
├── branches/                   # Git worktrees (ignored in .git/info/exclude; do not remove)
│   ├── google-play/            # Google Play release branch worktree
│   └── lite/                   # Google Play Lite worktree (com.kairo.agent.lite)
├── PLUGINS.md                  # Plugin SDK specification (com.kairo.agent.PLUGIN)
├── PLAY_STORE_GUIDE.md         # Local Play Store preparation & compliance checklist
├── PRIVACY_POLICY.md           # Canonical privacy policy (kept in sync with docs/privacy.html)
├── TERMS_OF_SERVICE.md         # Canonical terms of service (kept in sync with docs/terms.html)
└── CHANGELOG.md                # Release history
```

---

## 2. Toolchain & Build Configuration

Defined in [gradle/libs.versions.toml](../gradle/libs.versions.toml) and [app/build.gradle.kts](../app/build.gradle.kts):

- **Gradle / AGP / Kotlin**: Gradle `9.8.0`, Android Gradle Plugin `9.4.1`, Kotlin `2.3.20`
- **SDKs**: `compileSdk = 37`, `targetSdk = 36`, `minSdk = 26`
- **JDK**: Build bytecode targets Java 17 (`jvmToolchain(17)`), while Gradle requires JDK 25+ at build time to consume SESL9 Java 24 bytecode libraries (`compileSdk = 37`)
- **Primary Dependencies**:
  - Jetpack Compose (`2026.03.01` BOM), Navigation 3 (`1.0.1`), Lifecycle (`2.10.0`), Jetpack WindowManager (`androidx.window:window:1.5.0`)
  - Google ML Kit GenAI Prompt API (`com.google.mlkit:genai-prompt:1.0.0-beta5`) for Android AICore / Gemma 4
  - Health Connect Client (`1.1.0-rc01`)
  - Samsung SESL9 libraries (`sesl.*` via GitHub Packages `tribalfs/*`) + `io.github.oneuiproject:icons:1.1.0`
- **AAB Language Splits**: `bundle.language.enableSplit = false` ensures in-app language selection via `LocaleHelper` never hits missing resource splits in Play App Bundles.
- **Backup Privacy**: `backup_rules.xml` and `data_extraction_rules.xml` exclude local chats (`recent_chats.json`), the database domain containing long-term facts (`kairo_vector_memory.db`), the legacy memory migration file (`gemma_memory.json`), ephemeral memory, custom macros (`custom_macros.json`), and settings prefs (`kairo_settings.xml`).

---

## 3. Kotlin Package Map (`app/src/main/kotlin/com/kairo/agent/`)

```text
com.kairo.agent
├── MainActivity.kt                        # Primary Compose host (LocaleHelper + GemmATheme)
├── AboutActivity.kt                       # About, Credits, MIT license, in-app legal & license viewer
├── AssistantOverlayActivity.kt            # Translucent ACTION_ASSIST / floating sheet host
├── LaunchOverlayActivity.kt               # Widget / QS tile trampolining activity to overlay
├── Navigation.kt / NavigationKeys.kt      # Nav3 display wrapper
│
├── agent/                                 # ReAct tool-calling pipeline & sandboxed tools
│   ├── AgentRunner.kt                     # Single & Multi-Agent (Planner + Synthesizer) orchestrator
│   ├── AndroidAgentTools.kt               # Tool registry, execution router & confirmation callbacks
│   ├── LocalPythonScriptRunner.kt         # Pure-Kotlin math/expression evaluator + optional Termux python3
│   ├── McpClientManager.kt                # JSON-RPC 2.0 over HTTP Model Context Protocol client
│   ├── PluginToolBridge.kt                # Bound Messenger IPC executor for Addon plugin tools
│   ├── ScreenContextHolder.kt             # Transient AssistStructure / bitmap holder for overlay handoff
│   └── tools/
│       ├── DeviceControlTools.kt          # Flashlight, brightness, alarms, timers, apps, split-screen, UI automation
│       ├── CommunicationTools.kt          # Contacts, dial/call, SMS, WhatsApp, email, Calendar, Health, Notifications
│       └── ContextAndWebTools.kt          # Weather (Open-Meteo), web search (Bing/DDG/Wikipedia), location, Python, URLs
│
├── data/                                  # Persistence, localization, export, docs & plugin discovery
│   ├── AgentSettingsStore.kt              # SharedPreferences backing AgentSettings & EngineBackendMode
│   ├── ChatExportFormatter.kt             # Pure-Kotlin Markdown & JSON formatters for SAF local export
│   ├── ChatHistoryStore.kt                # JSON storage for multi-turn conversation threads & response versions
│   ├── EphemeralMemoryStore.kt            # 7-day rolling screen/clipboard/document snippet store
│   ├── LocalDocumentExtractor.kt          # SAF `.pdf` (`FlateDecode` + `PdfRenderer` page 1) & text/CSV/JSON reader
│   ├── LocaleHelper.kt                    # Runtime per-app locale wrapping (`en`, `nl`, `de`, `ru`, `zh`, plugins)
│   ├── MacroStore.kt                      # On-device custom `/macro` slash preset persistence (`custom_macros.json`)
│   ├── MemoryStore.kt                     # Persistent `<memory>` user facts injected into system prompt
│   ├── OverlayHandoffHolder.kt            # One-shot overlay -> MainScreen conversation handoff
│   └── PluginManager.kt                   # Discovers `com.kairo.agent.PLUGIN`, parses metadata/toolsJson/scopes & validates signatures
│
├── engine/                                # Inference backends & hardware telemetry
│   ├── GemmaAssistantEngine.kt            # Streams responses across AICore / Local HTTP / Opt-in Cloud AI
│   ├── CompatibilityChecker.kt            # SoC allowlist + AICore Stable/Preview profile detection
│   └── HardwareGuard.kt                   # Reads thermal/battery telemetry and triggers throttling notices
│
├── remote/                                # Local Wi-Fi Web Remote Control
│   ├── KairoRemoteServer.kt               # Embedded HTTP/1.1 LAN server + KairoRemoteBridge callbacks
│   └── KairoRemoteService.kt              # Foreground service (`dataSync`) lifecycle manager
│
├── service/                               # Android system service integrations
│   ├── GemmAVoiceInteractionService.kt
│   ├── GemmAVoiceInteractionSessionService.kt
│   ├── WakeWordService.kt                 # Foreground (`microphone`) SpeechRecognizer loop for "Hey Kairo"
│   ├── KairoNotificationListenerService.kt
│   └── KairoAccessibilityService.kt       # Optional Accessibility UI inspection & tap/swipe gestures
│
├── ui/
│   ├── theme/                             # Theme.kt, Color.kt, Type.kt, OneUiSurface.kt, OneUiTypography.kt
│   ├── components/                        # Gated Kairo* wrappers (SESL9 vs Material3), PrivacyDialogs, FoldablePosture, PluginObserver, icons, markdown, sparkle/haptics
│   ├── main/                              # MainScreen, MainDrawer, MainSheets, MainDialogs, ConversationTurnItem, MainScreenViewModel, SettingsScreen, SettingsSubmenus, UpdateScreen
│   ├── onboarding/                        # 6-step scrollable onboarding flow (cover-screen & fold safe)
│   └── overlay/                           # GemmaAssistantSheet floating bottom sheet (mini-mode, persona chips, RMS rim glow)
│
├── update/                                # AppEdition Play/GitHub gate, UpdateChecker, PluginUpdateNotifier
├── voice/VoiceController.kt               # SpeechRecognizer + TextToSpeech controller
└── widget/                                # Home (4x1) & Cover Screen (2x1) widgets with Twidget-aligned rounded glass blur tinting
```

---

## 4. Key Design Patterns

### Clean Screen Routing Without Bleed-Through
`MainScreenContent` uses a `MainRoute` state (`CHAT`, `SETTINGS`, `UPDATES`) driven by `AnimatedContent` while keeping `listState` and `drawerState` hoisted cleanly. Unmounting inactive screens eliminates touch/accessibility bleed-through across navigation transitions, while opening bottom sheets (`ModelStatusSheet`, `ConnectionsSheet`, `ReleaseNotesSheet`, `MemorySheet`) preserves the underlying Settings or Chat state.

### Backend & Safety Guardrails
- **Default privacy & warning gates**: `EngineBackendMode.AUTO` prefers `AICORE` and falls back cleanly without sending data externally unless the user configures `LOCAL_HTTP` or explicitly completes the 2-step confirmation for `CLOUD_AI`. Outbound HTTP/browser flows (`UpdateScreen`, `AboutActivity`, `SettingsScreen` remote MCP/plugin checks, and external tools across `MainScreen`/`AssistantOverlayActivity`) pass through `ExternalAccessWarningDialog` / `ToolConfirmationDialog` with per-category `"Don't show again"` preferences (`AgentSettingsStore.suppressedExternalWarnings`), restorable in **Settings → Memory & Connections** (device actions remain permanently guarded).
- **Thermal protection**: `HardwareGuard` surfaces live thermal throttling inside the chat UI and lets `AgentRunner` scale down multi-agent overhead when warm.
- **Foldable / Cover Screen & Flex Mode**: `FoldablePosture.kt` observes Jetpack WindowManager `FoldingFeature` state so horizontal half-opened postures (e.g., Galaxy Z Flip7 Flex Mode) keep the composer & controls cleanly below the hinge crease while responses scroll above, and compact cover displays (`< 360dp` width or `< 540dp` height) tighten card height and padding across `MainScreen`, `SettingsScreen`, `AboutActivity`, `OnboardingScreen`, and `GemmaAssistantSheet`.

### Plugin-Gated SESL9 Styling
Native SESL9 controls (`PluginControls.kt`, `PluginSurfaces.kt`, `PluginIcons.kt`) activate **only** when `com.kairo.plugin.oneui` declares `kairo.plugin.ui_engine=sesl9` and is selected. Disabling or uninstalling the theme immediately restores stock Compose Material 3 controls via `SharedPreferences` and package broadcast observers in `Theme.kt`. See [oneui-integration.md](oneui-integration.md) for component details.

---

## 5. Verification & Testing Commands

```bash
# Unit tests & full Android Lint
./gradlew testDebugUnitTest lintDebug --no-daemon

# Build release APKs (main app + official plugins)
./gradlew :app:assembleRelease :oneui-theme-plugin:assembleRelease :chinese-lang-plugin:assembleRelease :power-pack-plugin:assembleRelease --no-daemon

# Instrumentation tests on connected device / emulator
./gradlew connectedDebugAndroidTest --no-daemon
```

### Multi-Display Foldable Debugging (`adb` / Samsung Z Flip7)
When taking screenshots on a dual-display foldable device, pass the explicit display ID from `dumpsys SurfaceFlinger --display-id` so multi-display warnings do not corrupt PNG output on stdout:

```bash
adb shell dumpsys SurfaceFlinger --display-id
adb exec-out screencap -d <display-id> -p > screen.png
```
