# Kairo Power Pack Plugin

Standalone open-source Companion Addon APK (`com.damanmikey.kairo.powerpack`) that unlocks GitHub-edition power tools for Kairo (including Google Play builds) over verified `Messenger` IPC (`com.kairo.agent.PLUGIN`).

## Unlocked Tools

| Tool | Scope | Behavior |
| :--- | :--- | :--- |
| `power_shell` | `ui_actions` | Runs `sh` / `su` commands with a 4s timeout |
| `power_python` | `read_device` | Runs native Termux/system `python3` scripts with a 4s timeout |
| `power_brightness` | `ui_actions` | Adjusts screen brightness (`WRITE_SETTINGS`, opens permission screen if missing) |
| `power_ui_read` | `read_device` | Reads active screen nodes via `PowerAccessibilityService` |
| `power_ui_tap` | `ui_actions` | Taps by text or `(x, y)` coordinates via `PowerAccessibilityService` |
| `power_ui_swipe` | `ui_actions` | Swipes (`up`, `down`, `left`, `right`) via `PowerAccessibilityService` |
| `power_ui_global` | `ui_actions` | Global actions (`back`, `home`, `recents`, `notifications`, `quick_settings`) |
| `power_release_check` | `internet` | Fetches latest GitHub release & direct APK/release links |

## Security

- `PowerPackPluginService` verifies `msg.sendingUid` belongs strictly to `com.kairo.agent` or `com.kairo.agent.lite` before running any tool.
- Every tool checks the `granted_scopes` passed by Kairo against its required scope (`read_device`, `internet`, `ui_actions`).
- Shell, Python, network, and UI automation dispatch on background threads (never the main thread).

## Build & Test

```bash
./gradlew :power-pack-plugin:testDebugUnitTest :power-pack-plugin:assembleRelease --no-daemon
```
