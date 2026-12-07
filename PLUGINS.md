# Kairo Plugin & Extension SDK Guide

Kairo discovers **standalone, non-launchable Android APK plugins** automatically via `PackageManager` (`com.kairo.agent.PLUGIN`), without cluttering the user's app launcher.

---

## How Discovery Works

Any APK can declare an exported `<service>` with the `com.kairo.agent.PLUGIN` `<intent-filter>` and metadata tags:

```xml
<intent-filter>
    <action android:name="com.kairo.agent.PLUGIN" />
</intent-filter>
```

No `MAIN` or `LAUNCHER` activity is required. Kairo queries plugins via `PackageManager.queryIntentServices` (`PluginManager.kt`) and groups them into three categories (`PluginCategory`):

| `kairo.plugin.type` | Category | Purpose | Closed-source warning |
| :--- | :--- | :--- | :--- |
| `theme` | Themes | Palette, corner radius, icon pack, optional SESL9 gate | Yes (unless open source / official signed) |
| `language` | Language Packs | Adds UI/AI language entry via `lang_code` | Exempt |
| `addon` (or legacy `tool`) | Addons | Declares custom tool metadata & capability hints | Yes (unless open source / official signed) |

---

## Plugin Types & Reference Examples

### 1. Language Pack Plugin ([`chinese-lang-plugin/`](chinese-lang-plugin/))
Package: `com.kairo.plugin.zh`

```xml
<service
    android:name=".ChineseLangPluginService"
    android:exported="true"
    android:label="中文语言包 (Chinese)">
    <intent-filter>
        <action android:name="com.kairo.agent.PLUGIN" />
    </intent-filter>
    <meta-data android:name="kairo.plugin.type" android:value="language" />
    <meta-data android:name="kairo.plugin.name" android:value="中文语言包 (Chinese)" />
    <meta-data android:name="kairo.plugin.description" android:value="Adds Simplified Chinese (zh) UI and AI response language support to Kairo" />
    <meta-data android:name="kairo.plugin.lang_code" android:value="zh" />
    <meta-data android:name="kairo.plugin.open_source" android:value="true" />
    <meta-data android:name="kairo.plugin.source_url" android:value="https://github.com/DaDevMikey/Kairo" />
</service>
```

When enabled in **Settings → Plugins & Extensions**, Kairo prompts to switch UI & AI response language immediately and updates `AppLanguagePickerRow` reactively.

### 2. Theme Plugin ([`oneui-theme-plugin/`](oneui-theme-plugin/))
Package: `com.kairo.plugin.oneui`

```xml
<meta-data android:name="kairo.plugin.type" android:value="theme" />
<meta-data android:name="kairo.plugin.name" android:value="One UI Design Theme" />
<meta-data android:name="kairo.plugin.description" android:value="..." />
<meta-data android:name="kairo.plugin.accent_color" android:value="#387AFF" />
<meta-data android:name="kairo.plugin.bg_color" android:value="#010102" />
<meta-data android:name="kairo.plugin.surface_color" android:value="#17171A" />
<meta-data android:name="kairo.plugin.icon_pack" android:value="oneui-icons" />
<meta-data android:name="kairo.plugin.corner_dp" android:value="26" />
<meta-data android:name="kairo.plugin.ui_engine" android:value="sesl9" />
```

> **Note:** Native SESL9 controls (`kairo.plugin.ui_engine=sesl9`) only activate for Kairo's trusted One UI plugin (`com.kairo.plugin.oneui` with `type="theme"`). Third-party theme APKs safely apply colors, `corner_dp`, and icon pack tokens without altering View hierarchies. See [One UI integration notes](docs/oneui-integration.md).

### 3. Addon / Feature Plugin (`addon`)

Addons can register one tool via legacy keys (`kairo.plugin.tool_name` / `kairo.plugin.tool_desc`) or multiple structured tools via `kairo.plugin.tools_json`, declare required runtime permission scopes via `kairo.plugin.permissions`, and handle execution over a bound Android `Messenger` service:

```xml
<meta-data android:name="kairo.plugin.type" android:value="addon" />
<meta-data android:name="kairo.plugin.name" android:value="My Custom Addon" />
<meta-data android:name="kairo.plugin.description" android:value="Adds custom capabilities to Kairo" />
<meta-data
    android:name="kairo.plugin.tools_json"
    android:value='[{"name":"my_tool","desc":"Runs custom logic","args":"{query}"}]' />
<meta-data android:name="kairo.plugin.permissions" android:value="read_device,internet" />
<meta-data android:name="kairo.plugin.open_source" android:value="true" />
<meta-data android:name="kairo.plugin.source_url" android:value="https://github.com/yourname/your-plugin" />
<meta-data android:name="kairo.plugin.update_url" android:value="https://api.github.com/repos/yourname/your-plugin/releases/latest" />
<meta-data android:name="kairo.plugin.config_activity" android:value="com.yourname.yourplugin.SettingsActivity" />
```

### 4. Kairo Power Pack Companion Addon ([`power-pack-plugin/`](power-pack-plugin/))
Package: `com.damanmikey.kairo.powerpack` (distinct from `com.kairo.agent`, `com.kairo.plugin.oneui`, and `com.kairo.plugin.zh`).
- Designed as an open-source companion addon APK so Google Play Kairo users can still opt in to GitHub-edition power tools without Play policy conflicts inside Kairo itself.
- Declares `PowerPackPluginService` (`com.kairo.agent.PLUGIN`, `type="addon"`, `open_source="true"`, `permissions="read_device,internet,ui_actions"`, `config_activity="com.damanmikey.kairo.powerpack.PowerPackActivity"`) and verifies `msg.sendingUid` belongs to `com.kairo.agent` or `com.kairo.agent.lite`.
- Exposes 8 tools via `kairo.plugin.tools_json`: `power_shell`, `power_python`, `power_brightness`, `power_ui_read`, `power_ui_tap`, `power_ui_swipe`, `power_ui_global` (backed by `PowerAccessibilityService`), and `power_release_check`.
- Includes dark One-UI-matching `PowerPackActivity` (opened directly from Kairo's **Open / Configure** button) for granting `WRITE_SETTINGS` / Accessibility permissions and checking/downloading Power Pack updates.

#### Supported Permission Scopes (`kairo.plugin.permissions`)
Kairo enforces opt-in per-plugin scopes in **Settings → Plugins & Extensions** before invoking any addon tool:
- `read_device` — Device Status & Context
- `internet` — Outbound Internet Requests
- `files` — Shared Storage & Media
- `overlay` — Floating Overlay Display
- `ui_actions` — Open External Screens & Intents

#### Bound `Messenger` IPC Protocol (`PluginToolBridge`)
When an enabled addon declares tools (appearing in the `/` bar and Kairo's tool registry), Kairo binds to the plugin's exported `<service>` (`Context.BIND_AUTO_CREATE`, plus `Context.BIND_ALLOW_ACTIVITY_STARTS` on API 34+, 10s timeout):
1. Kairo sends `Message.what = 1001` (`MSG_EXECUTE_TOOL`) with `replyTo` set and `Bundle` extras:
   - `"tool"` (`String`): Normalized tool name
   - `"args_json"` (`String`): Serialized JSON arguments from Kairo
   - `"granted_scopes"` (`ArrayList<String>`): Active scope keys approved by the user
2. The addon replies to `msg.replyTo` with `Message.what = 1002` (`MSG_TOOL_RESULT`) and `Bundle` extras:
   - `"success"` (`Boolean`, default `true`)
   - `"summary"` (`String`): Short status pill summary shown in Kairo
   - `"output"` (`String`): Tool output fed back to the Kairo synthesizer

---

## Signing, Badges & In-App Updates

- **Official Signed**: Verified against Kairo's signing certificate digest (`PluginManager.kt`).
- **Open Source**: Declared via `kairo.plugin.open_source="true"` or a public `kairo.plugin.source_url` (shows **Source Code ↗** in Settings).
- **Non-open-source warning**: Shown for unsigned/closed-source Themes and Addons before enabling.
- **Configure / Launch Activity**: Addons and plugins can declare `kairo.plugin.config_activity` (with `PackageManager.getLaunchIntentForPackage` fallback) so Kairo **Settings → Plugins & Extensions** shows an **Open / Configure** button.
- **Updates**: Plugins can point `kairo.plugin.update_url` to a GitHub `/releases/latest` endpoint or a JSON object `{ "version": "...", "apkUrl": "...", "releaseUrl": "..." }`. Users can trigger manual checks or opt into background update notifications (`autoCheckPluginUpdates`). GitHub builds allow in-app APK downloads (`BuildConfig.ALLOW_IN_APP_APK_DOWNLOAD = true`); Google Play builds disable all internal APK downloads/installers and route updates cleanly to **Update on GitHub ↗** (behind `ExternalAccessWarningDialog`) or **Open Plugin ↗**.

### Signing a Plugin APK

1. Generate a private release keystore (never commit `.jks`/`.keystore` files):
   ```bash
   keytool -genkeypair -v -keystore my-plugin-release.jks -alias myplugin \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Wire `signingConfigs` in your plugin's `build.gradle.kts` via environment variables or local properties.
3. Verify the APK signature:
   ```bash
   apksigner verify --print-certs your-plugin-release.apk
   ```

---

## Building the Built-in Plugins

```bash
./gradlew :oneui-theme-plugin:assembleDebug :chinese-lang-plugin:assembleDebug :power-pack-plugin:assembleDebug --no-daemon
./gradlew :oneui-theme-plugin:assembleRelease :chinese-lang-plugin:assembleRelease :power-pack-plugin:assembleRelease --no-daemon
```
