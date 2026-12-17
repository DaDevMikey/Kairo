# Changelog

## v1.7.5
- **Customization Settings**: Moved app icon selection and seasonal appearance controls into a dedicated **Customization** category. Choose the standard, automatic seasonal, or individual holiday launcher icons, and control in-app icon colors and the winter snow overlay in one place.
- **Google Play Release Readiness**: Bumped the Play build to version code 38.

## Unreleased (v1.6.x)
- **Kairo Power Pack Companion Addon (`:power-pack-plugin`, `com.damanmikey.kairo.powerpack`)**: Added standalone open-source companion addon APK unlocking `power_shell`, `power_python`, `power_brightness`, `power_ui_read`/`tap`/`swipe`/`global` (via `PowerAccessibilityService`), and `power_release_check` over UID-verified `Messenger` IPC (`CallerVerifier` + least-privilege service binding), complete with dark One-UI-matching `PowerPackActivity` setup & updater UI.
- **Remote & Opt-In Automatic Plugin Updates + Play Gate**: Added opt-in background plugin update checks (`autoCheckPluginUpdates`, 12h periodic + startup dedupe), `PluginUpdateNotifier` notifications deep-linking into **Settings → Plugins & Extensions**, Settings badges, `kairo.plugin.config_activity` **Open / Configure** launcher, least-privilege `PluginToolBridge` service binding, accurate `AndroidAgentTools` device vs internet confirmation classification, reactive `/` & `@` plugin chip refresh (`rememberPluginRevision`), R8 ProGuard keep rules, and `BuildConfig.ALLOW_IN_APP_APK_DOWNLOAD` (`AppEdition`) so Google Play builds open GitHub release pages or plugin activities instead of downloading APKs internally.
- **Twidget Widget Blur, Licenses, FGS Safety & QoL**: Updated `WidgetBackground` + `widget_bg_glass.xml` to preserve 26dp rounded corners and One UI Home glass blur via `setBackgroundTintList`, expanded widget info/broadcast handling (`KairoCoverWidgetProvider`), added `oneui-design.txt` & `apache-2.0-libraries.txt` notices + `thatjoshguy67/twidget` credit link in `AboutActivity`, guarded `WakeWordService` with `RECORD_AUDIO` permission & `ServiceCompat.startForeground`, fixed incognito/attachment state resets, improved Z Flip7 cover composer layout, expanded accessible touch targets, and synced `PRIVACY_POLICY.md` / `docs/privacy.html` Health Connect & Play disclosures.

## v1.6.0
- **Long-Chat Scroll Fix & ChatGPT-Style Typing Haptics**: Added a dedicated bottom anchor sentinel (`chat_bottom_anchor`) and `stickToBottom` streaming auto-scroll in `MainScreen` so tall multi-paragraph responses scroll cleanly to the very end without stalling; added `StreamingHapticsEffect` (`75ms`-throttled soft ticks while streaming + confirmation pulse on finish, toggleable via **Typing Haptic Feedback** in Settings) across `MainScreen` and `GemmaAssistantSheet`; changed user prompt reuse button icon from Edit to `Replay` reload icon and enabled hardware `Enter` send (`Shift+Enter` newline).
- **Response Version Persistence & Deep Chat Search**: Upgraded `ChatHistoryStore` (`SavedTurn.versions` & `selectedVersionIndex`) so regenerated answer variants survive restarts, and expanded Drawer search across all turns and answers in saved conversations.
- **Custom Slash Macros (`/macro`)**: Added `MacroStore` + `ManageMacrosDialog` in Settings and `/` bar (pre-populated with `/morning` and `/clip`) for reusable local prompt templates.
- **Z Flip7 Flex-Mode Hinge Split & Cover-Display Adaptation**: Added `androidx.window:window:1.5.0` and `FoldablePosture` observer to split chat scrolling above horizontal half-opened hinges while keeping controls comfortably below the crease, plus compact cover-screen detection (`< 360dp` width or `< 540dp` height) across `MainScreen` and `GemmaAssistantSheet`.
- **Local Document & PDF QA**: Added `LocalDocumentExtractor` via Storage Access Framework (`OpenDocument` `.pdf`, `.txt`, `.md`, `.csv`, `.json`) with uncompressed & `FlateDecode` PDF text extraction, `PdfRenderer` page-1 vision bitmap attachment, and rolling `EphemeralMemoryStore` indexing without runtime storage permissions.
- **Per-Chat & Memory Export (Markdown / JSON)**: Added `ChatExportFormatter` + Storage Access Framework `CreateDocument` export launchers from Active Chat, Saved Chats, and the Memories sheet (zero storage permissions).
- **Dynamic Plugin Permissions & Tool Registry (`PluginToolBridge`)**: Added opt-in per-plugin `PluginScope` checkboxes (`read_device`, `internet`, `files`, `overlay`, `ui_actions`), `kairo.plugin.tools_json` schema registration into Kairo's tool dispatcher and `/` picker, and bound `Messenger` IPC execution (`MSG_EXECUTE_TOOL` / `MSG_TOOL_RESULT`).
- **Architecture & Modular Refactor**: Split `AndroidAgentTools.kt` into focused domain tool modules (`agent/tools/DeviceControlTools.kt`, `CommunicationTools.kt`, `ContextAndWebTools.kt`), decomposed `MainScreen.kt` into `MainDrawer.kt`, `MainSheets.kt`, `ConversationTurnItem.kt`, and `MainScreen.kt`, and removed dead repository/drawable assets plus duplicate root/screenshot images.
- **Zero-Bleed Navigation & Crisp Drawer Blur**: Switched `MainScreen` (`CHAT` / `SETTINGS` / `UPDATES`) to `AnimatedContent` so inactive screens unmount cleanly without touch or accessibility bleed-through, and scoped navigation drawer blur exclusively to the underlying chat canvas so the drawer sheet stays razor-sharp.
- **Categorized Settings & Restored Engine Controls**: Reorganized `SettingsScreen` into a clean grouped Category Hub (`AI Engine & Servers`, `Language & Assistant`, `Memory & Connections`, `Remote Control & UI Automation`, `Plugins & Extensions`, `Updates, Setup & About`) with focused submenus, deep-linking from `ModelStatusSheet`, dynamic status subtitles, and full `AUTO` / `AICORE` / `LOCAL_HTTP` / opt-in `CLOUD_AI` + HTTP **MCP Servers** (`Test MCP`) controls.
- **Privacy-First Internet Warnings & In-App Flows**: Added explicit `ExternalAccessWarningDialog` confirmation prompts (showing exact destination hosts, Copy Link action, and per-category `"Don't show again"` checkbox restorable in **Settings → Memory & Connections**) before any app update check, startup update toggle, online release notes fetch, plugin update check, remote MCP test, APK download, or external URL; added `InAppLegalDocumentDialog` and bundled Open-Source Licenses viewer inside `AboutActivity`; made response reporting preview/copy in-app first, kept `translate_text` on-device without leaving the app, and wired internet/external-app confirmation gates across `MainScreen` and `AssistantOverlayActivity`.
- **Chat QoL & Resource Hygiene**: Added one-tap **Stop generating** (`MainScreen` & `AssistantOverlayActivity`), floating **Jump to bottom** pill with non-fighting scroll behavior, **Edit & reuse prompt** buttons on user message bubbles, haptic feedback across navigation/toggles, and pruned unused string keys (`45`), `widget_oneui_assistant.xml`, and orphaned image assets from `docs/`.
- **Foldable, Widget & Localization Polish**: Added `enableSplit = false` for AAB language packs (`app/build.gradle.kts`), created `app/proguard-rules.pro` and cloud-backup exclusion rules (`backup_rules.xml`, `data_extraction_rules.xml`), localized Home/Cover widgets and `UpdateScreen` / `GemmaAssistantSheet` / `AboutActivity` across `en`, `nl`, `de`, `ru`, and `zh`, fixed `100%` XML formatting literals, and verified responsive scrolling on Samsung Galaxy Z Flip7 (`SM-F766B`).
- **Documentation & Verification**: Added [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), updated [PLAY_STORE_GUIDE.md](PLAY_STORE_GUIDE.md), [PLUGINS.md](PLUGINS.md), [PRIVACY_POLICY.md](PRIVACY_POLICY.md), and website docs, and passed all unit tests, Android Lint (`0` errors), release builds, and on-device Compose instrumentation tests.

## v1.5.0
- **One UI-Style Software Update Screen**: Dedicated **Software update** screen with One UI loading spinner, smooth animated transitions, official update banner, full release notes, in-app APK download with live progress bar, **Install now** (`Install unknown apps` permission check), **Install later / Download later**, **Delete download**, **Ignore this update**, and **Reinstall current version** (plus banner & current release notes when up to date)
- **Kairo Icon Message Menu & Tooltip**: Moved Copy, Read aloud, Share, Regenerate, Think harder, and **Report response** (copies prompt + response and opens `contact@damanmikey.me`) onto the Kairo sparkle icon with a first-time dismissible tooltip
- **Web Remote Control (LAN) & UI Automation**: Added embedded local HTTP/1.1 Web Remote Control server (`0.0.0.0:8765`) with optional PIN lock, plus optional `KairoAccessibilityService` (`ui_read_screen`, `ui_tap`, `ui_swipe`, `ui_global_action`)
- **Plugin Categories, Signing Verification & In-App Updates**: Grouped plugins into **Themes**, **Language Packs**, and **Addons**; added `Official Signed`, `Open Source` (`Source Code ↗` button), and `Non-open-source` warning badges + confirmation dialog for closed-source themes/addons (exempting language packs); added one-tap in-app plugin updates and developer signing docs in `PLUGINS.md`
- **Web Search Fix**: Fixed `web_search` using Bing Search RSS as primary with DuckDuckGo Instant Answer and Wikipedia Search API fallbacks
- **One UI Theme & Legal Polish**: Restored the default 4-point Kairo sparkle icon in One UI theme, audited against `thatjoshguy67/twidget`, and updated `PRIVACY_POLICY.md`, `TERMS_OF_SERVICE.md`, and website docs

## v1.3.0
- **Standalone Plugin System (`com.kairo.agent.PLUGIN`)**: Installable, non-launchable extension APKs for Themes, Language Packs, and Tools (see `PLUGINS.md`)
- **One UI Design Theme Plugin (`:oneui-theme-plugin`)**: Live OLED black + `#0381FE` One UI Blue + `oneui-icons` squircle theme (credits: `tribalfs/oneui-design` & `thatjoshguy67/oneui-icons`) with reload confirmation
- **Chinese Language Pack Plugin (`:chinese-lang-plugin`)**: Reference standalone language pack APK adding Simplified Chinese (`zh`) UI & AI response support with instant activation
- **Expanded SoC Allowlist + AICore Developer Tip**: Added Snapdragon 8 Gen 3+, Exynos 2400/2500/2600+, Tensor G3–G6+, and MediaTek Dimensity 9300–9500+, plus Developer Options AICore setup guidance
- **Popup Fullscreen Fix**: Fixed negative-padding crash (`GemmaAssistantSheet`) and wired the fullscreen button directly to open the active chat in the full app
- **Settings & Post-Update UX**: Restored **Re-run Setup Wizard** in full-screen `SettingsScreen` and fixed the post-update **What's New** changelog dialog

## v1.2.3
- Converted Settings into its own full-screen `SettingsScreen` instead of a cluttered bottom-sheet popup
- Decluttered the `Kairo • Powered by Gemma 4` sheet to focus on model/engine selection and Preferred Language (moving Updates & Release Notes to Settings)
- Completed translations across Setup, Home, Quick Actions, Settings, and Dialogs (`en`, `nl`, `de`, `ru`)
- Added Gemini-style spring+scale popup entrance animation and animated AI thinking/typing border on the chat input bar

## v1.2.2
- Fixed App UI language switching (`LocaleHelper` + `attachBaseContext` + `LocaleManager` on `MainActivity` & `AssistantOverlayActivity` with automatic activity recreate)
- Added confirmation popup when choosing an app language to sync it with the AI model's preferred response language

## v1.2.1
- Full translations across Setup, Home, Drawer, Settings, Example Prompts, and Dialogs (`English`, `Nederlands`, `Deutsch`, `Русский`)
- Added confirmation popup asking if the selected app language should also be used for AI model replies
- Added prominent **Incognito active** banner with one-tap Exit whenever an Incognito chat is active
- Removed text label next to the **Think Harder** icon button for a cleaner action bar

## v1.2.0
- Added **Response Version Switcher** (`‹ 1/2 ›`) when regenerating responses instead of starting a new turn
- Added **Multi-Agent Collaboration** mode in Settings (splits complex prompts across Planner & Synthesizer agents, off by default for thermal safety)
- Fixed popup-to-fullscreen crash and added **exact chat handoff** from overlay into the main app (`OverlayHandoffHolder`)
- Made **dangerous action confirmation** user-friendly (plain English summary instead of raw JSON/code)
- Moved **Incognito Chat** directly next to New Chat (24h auto-expire, no memory, no personal context)
- Added **Multi-Language Support** (`English`, `Nederlands`, `Deutsch`, `Русский`) in `strings.xml`, Setup, Settings, and AI system prompt
- Added automatic **What's New** changelog dialog after app updates

## v1.1.9
- Added **Chess Coach** mode (`AgentPersona.CHESS`) for Chess.com screen/overlay analysis
- Added **`/` and `@` tool autocomplete & forced tool override** in chat input (e.g., `@weather`, `/python`, `@find_local_image`)
- Added **live device temperature & Thermal Guard** indicator while AI is running
- Added confirmation dialog before **Clear All Chats**
- Fixed multi-turn **session-based chat history** (`ChatHistoryStore` now appends turns to the active chat session instead of creating separate chats per message)
- Upgraded Setup final screen with **moving gradient sparkle animation**, **"Ready?"** button, and a **multi-step Interactive App Tour** (with example prompts, Skip, and "Ready? Try it yourself now!")

## v1.1.8
- Fixed fullscreen button crash in floating overlay (`AssistantOverlayActivity`)
- Added `find_local_image` tool so Kairo can find local photos/screenshots and attach them directly in chat
- Added confirmation dialog before deleting chats
- Fixed Release Notes version filter to show only the selected version's notes (excluding older versions)
- Added **Incognito Context** mode in Settings (skips saving session to local chat history)
- Wired `search_ephemeral_memory` tool to the 7-day rolling local clipboard & screen memory

## v1.1.7
- Full Markdown rendering in Release Notes & chat (`#`/`##`/`###` headings, bullet lists, inline code, bold)
- Added **Micro-Agent Router** (intent splitting) and **Self-Healing Retry Loop** in `AgentRunner`
- Added **Ephemeral Clipboard & Screen Memory** (7-day rolling local store)
- Added **HardwareGuard** for thermal and battery-aware execution
- Added **Exynos 2500+** (`S5E9955`, `EXYNOS 2600`) to the SoC allowlist

## v1.1.6
- Fixed dual launcher icon by removing `LAUNCHER` intent-filter from `LaunchOverlayActivity` and setting `singleTask` on `MainActivity`
- Added Snapdragon 8 Elite+ & Tensor G5+ SoC allowlist check in Setup with explicit "Bypass & Continue Anyway" option for incompatible devices
- Added required Privacy Policy agreement on the first Setup screen
- Added per-letter Twidget-style `StaggeredBlurText` animation on Setup welcome
- Added version filter chips to Release Notes (rendered in Markdown)
- Added live drag-progress blur and smooth scrolling across all `ModalBottomSheet` menus
- Added `BackHandler` in active chats to start a new chat
- Added "Support Project (PayPal)" button in Settings and credited `thatjoshguy67` for Twidget/One UI widget inspiration

## v1.1.5 (2026-11-25)
### Added & Fixed
- **Fixed Chat-to-Home Shared Sparkle Transition**: Preserved exiting turn bounds during `AnimatedContent` transition so the sparkle icon smoothly glides back to the center on New Chat.
- **Twidget-Style `BlurIntoText` & Full Setup Redesign**: Added blur-into-sharp text reveals across onboarding & home greetings, with a clean Twidget-inspired `"Welcome to Kairo"` + pill `"Get started"` welcome page.
- **Official Samsung One UI Widget Hook**: Added `theming-meta` (`meta_998_sesl_app`) and `com.sec.android.appwidget.widgetinfo` (`widget_supported_cell_size_info.xml`) to Home and Cover-Screen widgets.
- **Fixed Main App Microphone**: Reset `SpeechRecognizer` cleanly on errors, pause WakeWordService during mic taps, surface voice error toasts, and fall back to `RecognizerIntent` when needed.
- **Live Drag-Progress Sheet Blur**: Bottom sheets (including `Kairo • Powered by Gemma 4`) now reduce background blur smoothly in real time as you drag them down.
- **Settings Hub & Dangerous Tool Confirmation**: Moved Memory & Connections into Settings (accessible from the bottom-right drawer gear icon next to `Kairo • by DaManMikey`), updated Model Selector to reflect active Cloud AI, and added a 2nd confirmation dialog before dangerous tool calls (`call_person`, `send_whatsapp`, `send_email`, `run_shell_command`, etc.).

## v1.1.4 (2026-11-25)
### Added & Improved
- **One UI-Inspired Intro & Home Welcome Animations**: Added smooth staggered rise + fade-in animations (`CubicBezierEasing(0.117, 0.126, 0.312, 1.0)`), extended the final Setup Welcome screen to 3.4s, and refined the shared-element sparkle transition when returning to New Chat.
- **Cleaner Input Bar (Star Icon)**: Replaced `+` with a Star (`AutoAwesome`) icon that toggles both Modes (`Default`, `Roast`, `TL;DR`, `Dev Mode`, `Grammar / Reply`) and Quick Suggestions.
- **Kairo Pronunciation (`/kaj/roo/`) & Wake-Word**: Updated `WakeWordService` to recognize `/kaj/roo/` phonetic variants (`cairo`, `kyro`, `kai roo`, etc.) and documented pronunciation in Setup & Credits.
- **In-App-Only `web_search` & Empty-Response Fallbacks**: `web_search` never leaves the app to open a browser, and `AgentRunner` synthesizes clean fallbacks if the model returns empty output.
- **Memory Deduplication & Pinned Drawer Footer**: Normalized memory matching prevents duplicate facts, and `Kairo • by DaManMikey` stays pinned at the bottom of the drawer.
- **Expanded Health Connect Insights**: Added Active Calories, Hydration, Floors Climbed, and Resting Heart Rate (`main` edition).
- **Disable Cloud AI Label & GitHub Pages Site (`docs/`)**: Renamed the Cloud AI off-button to **"Disable Cloud AI"** and added a full GitHub Pages website (`docs/index.html`, `docs/privacy.html`, `docs/terms.html`, screenshots).

## v1.1.3 (2026-11-25)
### Added & Fixed
- **Fixed Chat Output Letter Clipping**: Moved rounded clipping onto the shine/stardust overlay layer so letters never get cut off at corners.
- **Fixed Swipe-Up to Open Full App**: Overlay swipe-up now reliably brings `MainActivity` to the foreground before closing the overlay.
- **In-App Web Search Results**: `web_search` now fetches live summaries/snippets in-app via DuckDuckGo & Wikipedia so Kairo answers directly inside chat.
- **Optional Cloud AI (Double Confirmation + Always-Off Switch)**: Added `CLOUD_AI` backend with a 2-step privacy warning confirmation, API key/endpoint config, and a persistent 1-tap **"Cloud AI • Tap to Off"** pill in the top bar.
- **MCP (Model Context Protocol) Support**: Added `McpClientManager` (`tools/list`, `tools/call`) and MCP server configuration + testing in Settings.
- **Scrollable Menus Everywhere**: Made the entire navigation drawer and all bottom sheets scrollable for foldable and compact displays.
- **Google Play `.lite` Package**: `google-play` branch now uses `com.kairo.agent.lite` (`applicationId` + `FileProvider`).

## v1.1.2 (2026-11-25)
### Added
- **Local Python Script Runner (`run_python_script`) & Exact Time (`get_current_time`)**: Kairo can now run local Python scripts (`math`, `datetime.now()`, variables, lists, `print(...)`) using `python3` when available on-device or its built-in sandboxed Python-subset evaluator, and confirm exact local time, date, weekday, and timezone.

## v1.1.1 (2026-11-25)
### Added & Improved
- **Star/Dust Typing Particles & Response Shine Sweep**: Added `StarDustParticles` drifting while Kairo streams and a diagonal `ResponseShineSweep` light effect when a response finishes.
- **Floating Overlay Blur & Edge-to-Edge Fullscreen**: Added Android 12+ background blur (`blurBehindRadius`) behind the overlay plus smooth bezel-to-bezel fullscreen expansion with animated glowing border.
- **In-App Live Weather & New Tools**: `get_weather` now fetches live temperature, humidity, wind, and conditions in-app via Open-Meteo (with GPS or city lookup), alongside `calculate_or_convert`, `get_storage_and_memory`, `translate_text`, and `set_ringer_mode`.
- **Expanded Health Connect Insights**: Added Sleep, Distance, Total Calories Burned, Average Heart Rate, and Exercise Sessions (in the GitHub full edition).
- **Prominent Permission Disclosures**: Added clear disclosure popups before every permission request in both Setup and Connections.

## v1.1.0 (2026-11-25)
### Added & Fixed
- **Isolated Floating Overlay Task**: Separated `LaunchOverlayActivity` and `AssistantOverlayActivity` into their own `com.kairo.agent.overlay` `taskAffinity` (`singleInstance`, `excludeFromRecents`) so launching the overlay opens only the floating popup without bringing the full Kairo app behind it.
- **Location Permission & `get_current_location`**: Added optional foreground location support (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`) so Kairo can answer local weather, nearby places, and current city/address queries 100% on-device.
- **Animated On-Device Privacy & Prominent Disclosures**: Added an animated `OnDevicePrivacyBanner` in Setup plus prominent in-app disclosure dialogs before requesting Microphone, Location, or Contacts.
- **Rebranded Repository Links**: Updated update checker, in-app source links, and documentation to `https://github.com/DaDevMikey/Kairo`.
- **Google Play Branch (`google-play`)**: Added a dedicated Play-Store-compliant branch with `ACTION_DIAL` (no `CALL_PHONE`), no Health Connect, no `WRITE_SETTINGS`, and no shell/root power mode.

## v1.0.9 (2026-11-24)
### Added & Improved
- **Home Screen & Cover-Screen Widgets**: Added `Kairo Quick Ask` (4×1 resizable home widget with Ask, Voice, and Chat actions) and `Kairo Cover Screen` (compact 2×1 foldable cover-screen & lock-screen widget with direct Voice/Ask overlay launch).
- **Split-Screen Multitasking & More App Connections**: Added `open_split_screen` (launch one or two apps side-by-side), `media_control` (play/pause/next/previous/stop), `open_spotify`, `send_whatsapp`, `open_maps_search`, and `search_play_store`.
- **Smooth Synced Menu Blur**: Background blur now animates out smoothly in sync when bottom sheets or menus close instead of snapping off afterward.
- **Detailed Setup Permission Info**: Added clear explanations to every permission and connection card in Onboarding Setup so users know exactly what each capability enables.

## v1.0.8 (2026-11-24)
### Fixed & Improved
- **AICore Model Discovery & Selection**: Upgraded ML Kit GenAI Prompt API to `1.0.0-beta5` and added automatic discovery across **Stable** and **Preview** (**Fast** & **Full**) AICore models.
- **Preview Model Support (`[Preview, CPU]` / Developer Preview)**: `Auto (Best Available)` now automatically falls back to `Preview • Full` / `Preview • Fast` when Stable Feature 636 isn't provisioned on a device, and lets you pick any available AICore model directly from the model sheet or onboarding setup.
- **Clearer `ErrorCode 606` Diagnostics**: Shows an actionable prompt to switch AICore Model profiles or use Local HTTP if an AICore feature isn't provisioned.

## v1.0.7 (2026-11-24)
### Fixed & Improved
- **User-Only Memory**: Tightened `<memory>` rules and filtering so Kairo only remembers facts about you—never its own responses or device status outputs.
- **Final Setup Welcome Screen**: Added a final animated `"Welcome, <Name> • Let's get started"` screen with the Kairo sparkle that transitions seamlessly into chat.
- **Settings & Nerd Stats**: Added a dedicated **Settings & Nerd Stats** sheet in the drawer and a **Live Nerd Stats** toggle in the model sheet.
- **Real-Time Swipe & Response Blur**: Background blur now tracks your drawer swipe progress (`currentOffset`) in real time with zero delay, and responses animate in with a blur-to-sharp reveal.
- **More Easter Eggs & Greetings**: Added unique rotating start-page greetings, logo tap (5/10/15x) and long-press Easter eggs, a 45-second `"You still there? 👀"` idle Easter egg, plus `/ping`, `/matrix`, and `/coffee` chat commands.
- **Public & Play Store Readiness**: Updated `PRIVACY_POLICY.md` and `TERMS_OF_SERVICE.md` for `com.kairo.agent`.

## v1.0.6 (2026-11-24)
### Added
- **Shared-Element Logo Transition**: The centered Kairo sparkle now smoothly flies and morphs from the center of the screen directly to next to Kairo's response when you send your first message.
- **Reactive Multi-Orb Aurora Background & Frosted Blur**: Added `ReactiveAuroraBackground` with blurred glowing orbs that react live to voice amplitude and generation, plus animated background blur when drawers or sheets open.
- **Upgraded Setup Flow**: Frosted glass setup cards, animated step headlines, a **Personalize** step (saves your name to Memory), and example prompt chips right after completing setup.
- **Permission Fixes**: Fixed Health Connect `Granted` status detection via `HealthConnectClient.permissionController.getGrantedPermissions()`, and declared `WRITE_SETTINGS` in `AndroidManifest.xml` so System Brightness can be toggled.

## v1.0.5 (2026-11-24)
### Added
- **First-Run Onboarding Flow**: Setup & compatibility checks, backend configuration, and permissions now run cleanly before entering the app for the first time, rather than cluttering the main menus.
- **Live GitHub Release Notes & Exciting Update Card**: Release notes are fetched directly from GitHub Releases, and available updates appear in a highlighted release card with version diff and release notes.
- **Enhanced Connections & Permissions**: Live granted/missing status for Microphone, Contacts, Direct Calling, Notification Catch-Up, Health Connect, and System Brightness.
- **New Tools**: Added `get_weather`, `open_clock`, and `create_note`.
- **Easter Eggs**: Tap the center sparkle 5+ times or try `/about` / `konami` in chat.

## v1.0.4 (2026-11-24)
- Selectable text (`SelectionContainer`) and formatted ```` ```code blocks``` ```` with language headers and one-tap copy.

## v1.0.3 (2026-11-24)
- Migrated package to `com.kairo.agent`, multi-turn conversation memory, proactive `<memory>` saving, call/text/image sending, local model endpoint support, Root/Shell Power Mode, audio-reactive glow, personas, nerd stats, and Notification Catch-Up.
