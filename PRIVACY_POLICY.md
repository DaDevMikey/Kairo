# Privacy Policy — Kairo (On-Device AI Agent)

**Effective Date:** December 6, 2026

**Kairo** (`com.kairo.agent` / `com.kairo.agent.lite`), created by **DaManMikey** ([damanmikey.me](https://damanmikey.me/)), is designed as a **100% local, on-device AI agent by default**. Your privacy is fundamental to how the app works.

---

## 1. Local Processing by Default
- **On-Device AI Inference:** By default (`AUTO` / `AICORE` or `LOCAL_HTTP`), all text prompts, photos, and screen context are processed locally on your device via **Gemma 4 / Android AICore** (`com.google.mlkit:genai-prompt`) or your own configured local HTTP endpoint. Nothing is uploaded to developer-operated servers.
- **Voice & Audio:** Speech recognition and text-to-speech use Android's system services (`SpeechRecognizer` and `TextToSpeech`). Kairo does not record, store, or upload raw audio files.
- **Screen Context:** When invoked as your Default Digital Assistant, `AssistStructure` text and screenshots are held ephemerally in memory only for your active request.

---

## 2. Local Storage & Cloud Backup Exclusion
- **Private App Storage:** Conversation history (`recent_chats.json`), saved user memories (`kairo_vector_memory.db`), the legacy memory migration file (`gemma_memory.json`), ephemeral 7-day screen/clipboard snippets (`kairo_ephemeral_memory.xml`), and settings (`kairo_settings.xml`) stay strictly inside private app storage (`filesDir` / `databases` / `shared_prefs`).
- **Backup Excluded:** Android `backup_rules.xml` and `data_extraction_rules.xml` explicitly exclude chats, memories, API keys, and app settings from cloud auto-backup and device-to-device restore. You can clear chats or memories at any time inside Kairo.

---

## 3. Permissions & Optional Features
- Kairo only uses Android permissions (`RECORD_AUDIO`, `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`, `READ_CONTACTS`, `CALL_PHONE`, `SET_ALARM`, `WRITE_SETTINGS`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS`, `REQUEST_INSTALL_PACKAGES`, Health Connect `READ_*`, `BIND_NOTIFICATION_LISTENER_SERVICE`, and optional `BIND_ACCESSIBILITY_SERVICE`) to execute features you explicitly invoke.
- **Health Connect:** Available in both GitHub and Google Play editions when explicitly granted by you; reads fitness, heart rate, sleep, and hydration data strictly locally in memory for on-device health summaries and never uploads health records.
- **Google Play Edition:** Google Play builds omit restricted permissions and services such as `REQUEST_INSTALL_PACKAGES`, `BIND_ACCESSIBILITY_SERVICE`, `CALL_PHONE`, `WRITE_SETTINGS`, `FOREGROUND_SERVICE_DATA_SYNC`, LAN Web Remote, and Root/Shell execution. Instead, users may optionally install the open-source **Kairo Power Pack** companion plugin (`com.damanmikey.kairo.powerpack`) externally and approve per-plugin scopes inside Kairo.
- **ML Kit GenAI (AICore):** When using Google's `com.google.mlkit:genai-prompt` SDK, Google Play Services / AICore may process standard SDK diagnostics and app-interaction telemetry under Google's terms.
- **Web Remote Control (LAN):** Disabled by default in GitHub builds. When enabled, runs a local HTTP/1.1 server on your Wi-Fi network (`0.0.0.0:8765`) with optional PIN lock; no data leaves your local network.
- **Zero Trackers:** Kairo contains **no third-party analytics, no ads, and no tracking SDKs**.

---

## 4. Optional User-Initiated Network Requests
- **Opt-In Cloud AI:** Disabled by default. Enabling `CLOUD_AI` requires explicit **double confirmation** in **Settings → AI Engine & Servers** and shows a persistent red indicator bar while active. When enabled, prompts and attachments are sent only to the endpoint you configure under that provider's privacy terms.
- **MCP Servers:** Optional HTTP JSON-RPC MCP tool servers are contacted only when you manually add their URLs and trigger discovery or tool calls.
- **Updates, Web Search & Weather:** Checking for app or plugin updates (`autoCheckPluginUpdates` is disabled by default and requires explicit opt-in) calls `api.github.com` (or a plugin's declared `update_url`). On Google Play builds, in-app APK downloading is disabled and plugin updates open GitHub in your browser. Calling `web_search` or `get_weather` sends only your query/coordinates to Open-Meteo / Bing / DuckDuckGo / Wikipedia to retrieve live results.
