<p align="center">
  <img src="docs/kairo_logo_512.png" alt="Kairo Logo" width="128" height="128" style="border-radius: 28px;" />
</p>

<h1 align="center">Kairo — On-Device AI Agent for Android</h1>

<p align="center">
  <b>Fast, Private &amp; Offline Intelligence Powered by Google Gemma 4 via Android AICore</b>
</p>

<p align="center">
  <a href="https://github.com/DaDevMikey/Kairo/releases/latest"><img src="https://img.shields.io/github/v/release/DaDevMikey/Kairo?style=flat-square&amp;color=4285F4" alt="Release" /></a>
  <a href="https://t.me/kairoassistant"><img src="https://img.shields.io/badge/Telegram-Group%20%26%20Community-2CA5E0?style=flat-square&amp;logo=telegram" alt="Telegram" /></a>
  <a href="https://damanmikey.me/"><img src="https://img.shields.io/badge/Creator-DaManMikey-34A853?style=flat-square" alt="Creator" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-FBBC05?style=flat-square" alt="License" /></a>
</p>

---

**Kairo** (`com.kairo.agent`) is an open-source, privacy-first AI agent built natively for Android. Powered by **Gemma 4** via **Android AICore** (`com.google.mlkit:genai-prompt`), Kairo streams reasoning and multimodal vision answers locally on your device without sending your chats to external servers.

- 🌐 **Website:** [kairo.mikeyslabs.xyz](https://kairo.mikeyslabs.xyz/) • [damanmikey.me](https://damanmikey.me/)
- 📥 **Direct APK Download:** [kairo.mikeyslabs.xyz/download](https://kairo.mikeyslabs.xyz/download/)
- 🧪 **Google Play Closed Test (Testers Wanted!):** [Join on Android](https://play.google.com/store/apps/details?id=com.kairo.agent.play) • [Join on Web](https://play.google.com/apps/testing/com.kairo.agent.play)
- 💬 **Community & Support:** [t.me/kairoassistant](https://t.me/kairoassistant)
- 🧩 **Documentation:** [Architecture Guide](docs/ARCHITECTURE.md) • [Plugin SDK Guide](PLUGINS.md) • [One UI Integration](docs/oneui-integration.md)
- 🔒 **Legal:** [Privacy Policy](PRIVACY_POLICY.md) • [Terms of Service](TERMS_OF_SERVICE.md)

> [!NOTE]
> **Looking for Google Play Closed Testers!** Help us unlock Kairo's public Google Play release (`com.kairo.agent.play`). Opt in via [Web](https://play.google.com/apps/testing/com.kairo.agent.play) or [Android](https://play.google.com/store/apps/details?id=com.kairo.agent.play) (message your Play Store email in [t.me/kairoassistant](https://t.me/kairoassistant) if you need to be added to the tester list) and keep the app installed for 14 days!

---

## 📱 Screenshots

### Themes & Languages
| English (One UI Theme) | English (Base Theme) | Dutch / Nederlands (Base Theme) |
| :---: | :---: | :---: |
| <img src="docs/screenshots/kairo_english_oneui.png" width="220" /> | <img src="docs/screenshots/kairo_english_base.png" width="220" /> | <img src="docs/screenshots/kairo_dutch_base.png" width="220" /> |

### System Features
| Assistant Overlay | Navigation Drawer | Model & Engine Picker |
| :---: | :---: | :---: |
| <img src="docs/screenshots/kairo_overlay.png" width="220" /> | <img src="docs/screenshots/kairo_drawer.png" width="220" /> | <img src="docs/screenshots/kairo_models.png" width="220" /> |

---

## ✨ Key Features

- **100% Local On-Device Gemma 4**: Real-time streaming answers and vision understanding (`ImagePart`) via Android AICore (`Auto`, `Stable Full/Fast`, `Preview Full/Fast`), plus configurable Local HTTP endpoints (`llama.cpp` / `Ollama`), MCP HTTP tool servers, and strictly opt-in Cloud AI (with double privacy confirmation).
- **System Digital Assistant, Flex Mode & Cover Screen Support**: Native `VoiceInteractionService` + `ACTION_ASSIST` overlay with swipe-to-fullscreen handoff, `"Ask about screen"`, mini-mode pill collapse, home/cover-screen blur widgets, Jetpack WindowManager horizontal hinge Flex-Mode split (`androidx.window`), and ChatGPT-style typing haptic pulses.
- **Custom Slash Macros, Local PDF QA & Private Export**: Create reusable local `/macro` command templates, attach local `.pdf` / `.txt` / `.md` / `.csv` / `.json` documents (with on-device `FlateDecode` text extraction + `PdfRenderer` page-1 vision fallback), and export chats or memories cleanly to Markdown (`.md`) or JSON (`.json`) via Android Storage Access Framework without storage permissions.
- **Modular Android Tool Calling**: Type naturally or force tools with `/` or `@` (e.g., `@weather`, `/run_python_script`, `@get_health_summary`, `@call_person`) across Health Connect, Contacts, Phone/SMS/WhatsApp, Alarms/Timers, Calendar, Flashlight, Split-Screen multitasking, Google Maps, YouTube, media playback, and web search.
- **Standalone APK Plugin System (`com.kairo.agent.PLUGIN`)**: Categorized Themes, Language Packs, and Addons with signature verification, open-source badges, dynamic per-plugin permission scopes (`PluginScope`), live `kairo.plugin.tools_json` IPC execution (`PluginToolBridge`), `kairo.plugin.config_activity` launcher, and opt-in remote/background plugin updates. Includes `:oneui-theme-plugin` (SESL9 / One UI Sans / `oneui-icons`), `:chinese-lang-plugin`, and `:power-pack-plugin` (`com.damanmikey.kairo.powerpack` companion addon unlocking shell/Python/brightness/UI automation for Play & GitHub builds).
- **LAN Web Remote & Accessibility Automation**: Optional local Wi-Fi browser dashboard with optional PIN lock, plus optional `KairoAccessibilityService` for on-device UI automation.
- **5 Built-in Languages + Runtime Switcher**: English, Nederlands, Deutsch, Русский, and 中文 (bundled or via Language Pack plugin).

---

## 🎨 Logo & Avatar Assets

- **1024×1024 Logo:** [`docs/kairo_logo_1024.png`](docs/kairo_logo_1024.png)
- **512×512 Icon:** [`docs/kairo_logo_512.png`](docs/kairo_logo_512.png)
- **Circular Avatars:** [`docs/kairo_avatar_circle.png`](docs/kairo_avatar_circle.png) • [`docs/kairo_avatar_512.png`](docs/kairo_avatar_512.png)

---

## 🛠️ Building & Developing

### Requirements
- **Android SDK**: `compileSdk = 37`, `targetSdk = 36`, `minSdk = 26`
- **Gradle / AGP / Kotlin**: Gradle `9.8.0`, AGP `9.4.1`, Kotlin `2.3.20`
- **JDK**: JDK 25+ for running Gradle (SESL9 bytecode compatibility); Kotlin/Java compilation targets JVM 17
- **GitHub Packages Access**: Required to resolve `sesl.*` artifacts from `https://maven.pkg.github.com/tribalfs/*`. Provide `GH_PACKAGES_USER` and `GH_PACKAGES_TOKEN` environment variables (or configure `~/.config/kairo/github.properties`).
- **Device**: Android 8.0+ (AICore on-device inference requires an AICore-supported chipset such as Snapdragon 8 Gen 3+ / 8 Elite, Tensor G3+, or recent Exynos/Dimensity flagships; Local HTTP and Cloud AI modes work on any device).

### Build & Test Commands

```bash
# Run unit tests & lint
./gradlew testDebugUnitTest lintDebug --no-daemon

# Debug build
./gradlew assembleDebug --no-daemon

# Release build (uses keystore.properties if present, else debug key)
./gradlew :app:assembleRelease :oneui-theme-plugin:assembleRelease :chinese-lang-plugin:assembleRelease :power-pack-plugin:assembleRelease --no-daemon

# Connected device instrumentation tests
./gradlew connectedDebugAndroidTest --no-daemon
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the full folder layout, package responsibilities, and Z Flip7 debugging guide.

---

## 👥 Community & Credits

- **Creator & Lead Developer:** [DaManMikey](https://damanmikey.me/)
- **Theme & Widget Contributions:** [ThatJoshGuy](https://github.com/thatjoshguy67)
- **One UI SESL Design System:** [tribalfs](https://github.com/tribalfs)
- **Community Group:** [t.me/kairoassistant](https://t.me/kairoassistant)

---

## 📄 License

Licensed under the [MIT License](LICENSE).
