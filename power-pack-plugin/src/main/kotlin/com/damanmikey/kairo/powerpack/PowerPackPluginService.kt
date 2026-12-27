package com.damanmikey.kairo.powerpack

import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Bound Messenger IPC service discovered by Kairo via `com.kairo.agent.PLUGIN`.
 * Verifies `msg.sendingUid` belongs to `com.kairo.agent` or `com.kairo.agent.lite` and
 * runs all shell, Python, accessibility, and GitHub network tools off the main thread.
 */
class PowerPackPluginService : Service() {

    private lateinit var ipcThread: HandlerThread
    private lateinit var workerPool: ExecutorService
    private lateinit var messenger: Messenger
    private lateinit var executor: PowerPackToolExecutor

    override fun onCreate() {
        super.onCreate()
        executor = PowerPackToolExecutor(AndroidPowerPackBridge(applicationContext))
        workerPool = Executors.newFixedThreadPool(4)
        ipcThread = HandlerThread("PowerPackIpcLooper").apply { start() }
        val handler = Handler(ipcThread.looper) { msg ->
            when (msg.what) {
                PowerPackProtocol.MSG_EXECUTE_TOOL -> {
                    handleExecuteMessage(msg)
                    true
                }
                PowerPackProtocol.MSG_GET_SETTINGS_SCHEMA -> {
                    handleGetSettingsSchema(msg)
                    true
                }
                PowerPackProtocol.MSG_RUN_SETTING_ACTION -> {
                    handleRunSettingAction(msg)
                    true
                }
                else -> false
            }
        }
        messenger = Messenger(handler)
    }

    override fun onBind(intent: Intent?): IBinder? = messenger.binder

    override fun onDestroy() {
        workerPool.shutdownNow()
        ipcThread.quitSafely()
        super.onDestroy()
    }

    private fun handleExecuteMessage(msg: Message) {
        val replyTo = msg.replyTo ?: return
        val sendingUid = msg.sendingUid
        // Copy Bundle primitives synchronously before Handler recycles `msg`.
        val data = msg.data
        val toolName = data?.getString(PowerPackProtocol.EXTRA_TOOL_NAME).orEmpty()
        val argsJson = data?.getString(PowerPackProtocol.EXTRA_ARGS_JSON).orEmpty()
        val grantedScopes = data?.getStringArrayList(PowerPackProtocol.EXTRA_GRANTED_SCOPES)
            ?.toList()
            ?: emptyList()

        workerPool.execute {
            val result = when (val caller = CallerVerifier.verifyUid(sendingUid) { uid ->
                packageManager.getPackagesForUid(uid)
            }) {
                is CallerCheckResult.Denied -> ToolExecutionResult(
                    success = false,
                    summary = "Unauthorized IPC caller",
                    output = caller.reason
                )
                is CallerCheckResult.Allowed -> {
                    val blockedReason = checkToolToggleDisabled(toolName)
                    if (blockedReason != null) {
                        ToolExecutionResult(
                            success = false,
                            summary = "Disabled in Power Pack settings",
                            output = blockedReason
                        )
                    } else {
                        executor.execute(
                            rawToolName = toolName,
                            rawArgsJson = argsJson,
                            grantedScopes = grantedScopes
                        )
                    }
                }
            }
            sendReply(replyTo, result)
        }
    }

    private fun sendReply(replyTo: Messenger, result: ToolExecutionResult) {
        val reply = Message.obtain(null, PowerPackProtocol.MSG_TOOL_RESULT).apply {
            data = Bundle().apply {
                putBoolean(PowerPackProtocol.EXTRA_RESULT_SUCCESS, result.success)
                putString(PowerPackProtocol.EXTRA_RESULT_SUMMARY, result.summary)
                putString(PowerPackProtocol.EXTRA_RESULT_OUTPUT, result.output)
                result.openSettingsAction?.let { putString(PowerPackProtocol.EXTRA_OPEN_SETTINGS_ACTION, it) }
                result.openSettingsUri?.let { putString(PowerPackProtocol.EXTRA_OPEN_SETTINGS_URI, it) }
            }
        }
        runCatching { replyTo.send(reply) }
    }

    private fun handleGetSettingsSchema(msg: Message) {
        val replyTo = msg.replyTo ?: return
        val sendingUid = msg.sendingUid
        workerPool.execute {
            val caller = CallerVerifier.verifyUid(sendingUid) { uid ->
                packageManager.getPackagesForUid(uid)
            }
            if (caller is CallerCheckResult.Denied) {
                sendSettingsReply(replyTo, PowerPackProtocol.MSG_SETTINGS_SCHEMA, false, caller.reason, "[]")
            } else {
                sendSettingsReply(replyTo, PowerPackProtocol.MSG_SETTINGS_SCHEMA, true, "", buildSettingsSchemaJson())
            }
        }
    }

    private fun handleRunSettingAction(msg: Message) {
        val replyTo = msg.replyTo ?: return
        val sendingUid = msg.sendingUid
        val key = msg.data?.getString(PowerPackProtocol.EXTRA_SETTING_KEY).orEmpty()
        val checked = msg.data?.getBoolean(PowerPackProtocol.EXTRA_SETTING_CHECKED, true) ?: true
        workerPool.execute {
            val caller = CallerVerifier.verifyUid(sendingUid) { uid ->
                packageManager.getPackagesForUid(uid)
            }
            if (caller is CallerCheckResult.Denied) {
                sendSettingsReply(replyTo, PowerPackProtocol.MSG_SETTING_ACTION_RESULT, false, caller.reason, "[]")
                return@execute
            }
            val outcome = executeSettingAction(key, checked)
            sendSettingsReply(
                replyTo = replyTo,
                what = PowerPackProtocol.MSG_SETTING_ACTION_RESULT,
                success = outcome.success,
                summary = outcome.summary,
                settingsJson = buildSettingsSchemaJson(),
                openSettingsAction = outcome.openSettingsAction,
                openSettingsUri = outcome.openSettingsUri
            )
        }
    }

    private fun prefs() = applicationContext.getSharedPreferences("power_pack_prefs", MODE_PRIVATE)

    private fun isFeatureEnabled(key: String): Boolean = prefs().getBoolean(key, true)

    private fun setFeatureEnabled(key: String, enabled: Boolean) {
        prefs().edit().putBoolean(key, enabled).apply()
    }

    private fun checkToolToggleDisabled(rawToolName: String): String? {
        val clean = rawToolName.trim().lowercase().removePrefix("plugin_")
        return when {
            clean == "power_brightness" && !isFeatureEnabled("toggle_write_settings") ->
                "Modify System Settings is toggled off in Power Pack settings."
            clean.startsWith("power_ui_") && !isFeatureEnabled("toggle_accessibility") ->
                "Power Pack Accessibility is toggled off in Power Pack settings."
            else -> null
        }
    }

    private data class SettingActionOutcome(
        val success: Boolean,
        val summary: String,
        val openSettingsAction: String? = null,
        val openSettingsUri: String? = null
    )

    private fun executeSettingAction(key: String, checked: Boolean): SettingActionOutcome = when (key) {
        "toggle_write_settings" -> {
            setFeatureEnabled(key, checked)
            if (checked && !Settings.System.canWrite(applicationContext)) {
                SettingActionOutcome(
                    success = true,
                    summary = "Opening Modify System Settings",
                    openSettingsAction = Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    openSettingsUri = "package:$packageName"
                )
            } else {
                SettingActionOutcome(
                    success = true,
                    summary = if (checked) "Modify System Settings enabled" else "Modify System Settings disabled in Power Pack"
                )
            }
        }
        "toggle_accessibility" -> {
            setFeatureEnabled(key, checked)
            if (checked && !PowerAccessibilityService.isEnabled(applicationContext)) {
                SettingActionOutcome(
                    success = true,
                    summary = "Opening Accessibility Settings",
                    openSettingsAction = Settings.ACTION_ACCESSIBILITY_SETTINGS
                )
            } else {
                SettingActionOutcome(
                    success = true,
                    summary = if (checked) "Power Pack Accessibility enabled" else "Power Pack Accessibility disabled in Power Pack"
                )
            }
        }
        "toggle_unknown_sources" -> {
            setFeatureEnabled(key, checked)
            if (checked && !packageManager.canRequestPackageInstalls()) {
                SettingActionOutcome(
                    success = true,
                    summary = "Opening Install Unknown Apps",
                    openSettingsAction = Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    openSettingsUri = "package:$packageName"
                )
            } else {
                SettingActionOutcome(
                    success = true,
                    summary = if (checked) "Install Unknown Apps enabled" else "Install Unknown Apps disabled in Power Pack"
                )
            }
        }
        "check_release" -> {
            val currentVer = runCatching {
                packageManager.getPackageInfo(packageName, 0).versionName ?: "1.8.0"
            }.getOrDefault("1.8.0")
            GitHubReleaseClient.fetchLatestRelease(currentVersion = currentVer).fold(
                onSuccess = { rel ->
                    val latestPlugin = rel.powerPackVersion
                    val msg = when {
                        rel.hasNewerPowerPack && latestPlugin != null ->
                            "Power Pack v$latestPlugin available (installed v$currentVer)"
                        latestPlugin != null ->
                            "Power Pack is up to date (v$currentVer)"
                        else ->
                            "Power Pack plugin APK not found in latest release"
                    }
                    SettingActionOutcome(true, msg)
                },
                onFailure = { err -> SettingActionOutcome(false, err.message ?: "GitHub release check failed") }
            )
        }
        "shizuku_connect" -> {
            when (ShizukuBridge.status()) {
                ShizukuStatus.READY -> SettingActionOutcome(true, "Shizuku connected (UID ${ShizukuBridge.getUid() ?: "?"})")
                ShizukuStatus.NEEDS_PERMISSION -> {
                    ShizukuBridge.requestPermission()
                    SettingActionOutcome(true, "Requested Shizuku permission — approve in popup")
                }
                ShizukuStatus.UNAVAILABLE -> SettingActionOutcome(false, "Shizuku is not running on device")
            }
        }
        "refresh_status" -> SettingActionOutcome(true, "Environment status refreshed")
        else -> SettingActionOutcome(false, "Unknown setting action: $key")
    }

    private fun buildSettingsSchemaJson(): String {
        val canWrite = Settings.System.canWrite(applicationContext)
        val accEnabled = PowerAccessibilityService.isEnabled(applicationContext)
        val canInstall = packageManager.canRequestPackageInstalls()
        val writeToggle = canWrite && isFeatureEnabled("toggle_write_settings")
        val accToggle = accEnabled && isFeatureEnabled("toggle_accessibility")
        val installToggle = canInstall && isFeatureEnabled("toggle_unknown_sources")
        val hasSu = ShellRunner.hasSuBinary()
        val isDirectUid0 = ShellRunner.isDirectRootUid()
        val shizukuStatus = ShizukuBridge.status()
        val shizukuLabel = when (shizukuStatus) {
            ShizukuStatus.READY -> "Ready (UID ${ShizukuBridge.getUid() ?: "?"})"
            ShizukuStatus.NEEDS_PERMISSION -> "Permission needed"
            ShizukuStatus.UNAVAILABLE -> "Not running"
        }
        val suLabel = when {
            isDirectUid0 -> "Working (uid 0)"
            hasSu -> "Working (su)"
            else -> "Not detected"
        }
        val pythonPath = NativePythonRunner.findPythonBinary()

        val arr = JSONArray()
        fun addItem(key: String, type: String, title: String, subtitle: String, checked: Boolean = false) {
            arr.put(
                JSONObject().apply {
                    put("key", key)
                    put("type", type)
                    put("title", title)
                    put("subtitle", subtitle)
                    put("checked", checked)
                }
            )
        }
        addItem(
            key = "toggle_write_settings",
            type = "toggle",
            title = "Modify System Settings",
            subtitle = when {
                writeToggle -> "Enabled — screen brightness control is active"
                canWrite -> "Disabled in Power Pack (OS permission granted)"
                else -> "Not granted — turn on to grant in System Settings"
            },
            checked = writeToggle
        )
        addItem(
            key = "toggle_accessibility",
            type = "toggle",
            title = "Power Pack Accessibility",
            subtitle = when {
                accToggle -> "Active — UI read/tap/swipe/global tools ready"
                accEnabled -> "Disabled in Power Pack (OS Accessibility active)"
                else -> "Inactive — turn on to enable in Accessibility Settings"
            },
            checked = accToggle
        )
        addItem(
            key = "toggle_unknown_sources",
            type = "toggle",
            title = "Install Unknown Apps",
            subtitle = when {
                installToggle -> "Allowed — can hand off downloaded APKs to Android installer"
                canInstall -> "Disabled in Power Pack (OS permission allowed)"
                else -> "Not allowed — turn on to allow APK update handoff"
            },
            checked = installToggle
        )
        addItem(
            key = "runtime_env",
            type = "info",
            title = "Shell, Root & Shizuku",
            subtitle = "su/root: $suLabel • Shizuku: $shizukuLabel\nPython: ${pythonPath ?: "not detected (install Termux/python3)"}"
        )
        addItem(
            key = "shizuku_connect",
            type = "action",
            title = "Shizuku Connection",
            subtitle = "Status: $shizukuLabel — tap to check or request permission"
        )
        addItem(
            key = "check_release",
            type = "action",
            title = "Check Latest Power Pack Release",
            subtitle = "Check GitHub for the latest Kairo Power Pack plugin version"
        )
        return arr.toString()
    }

    private fun sendSettingsReply(
        replyTo: Messenger,
        what: Int,
        success: Boolean,
        summary: String,
        settingsJson: String,
        openSettingsAction: String? = null,
        openSettingsUri: String? = null
    ) {
        val reply = Message.obtain(null, what).apply {
            data = Bundle().apply {
                putBoolean(PowerPackProtocol.EXTRA_RESULT_SUCCESS, success)
                putString(PowerPackProtocol.EXTRA_RESULT_SUMMARY, summary)
                putString(PowerPackProtocol.EXTRA_SETTINGS_JSON, settingsJson)
                openSettingsAction?.let { putString(PowerPackProtocol.EXTRA_OPEN_SETTINGS_ACTION, it) }
                openSettingsUri?.let { putString(PowerPackProtocol.EXTRA_OPEN_SETTINGS_URI, it) }
            }
        }
        runCatching { replyTo.send(reply) }
    }
}
