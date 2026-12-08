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
                is CallerCheckResult.Allowed -> executor.execute(
                    rawToolName = toolName,
                    rawArgsJson = argsJson,
                    grantedScopes = grantedScopes
                )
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
        workerPool.execute {
            val caller = CallerVerifier.verifyUid(sendingUid) { uid ->
                packageManager.getPackagesForUid(uid)
            }
            if (caller is CallerCheckResult.Denied) {
                sendSettingsReply(replyTo, PowerPackProtocol.MSG_SETTING_ACTION_RESULT, false, caller.reason, "[]")
                return@execute
            }
            val (ok, summary) = executeSettingAction(key)
            sendSettingsReply(replyTo, PowerPackProtocol.MSG_SETTING_ACTION_RESULT, ok, summary, buildSettingsSchemaJson())
        }
    }

    private fun executeSettingAction(key: String): Pair<Boolean, String> = when (key) {
        "open_write_settings" -> {
            val pkgIntent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val fallback = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val target = if (pkgIntent.resolveActivity(packageManager) != null) pkgIntent else fallback
            runCatching { startActivity(target) }
                .fold({ true to "Opened Modify System Settings" }, { false to "Could not open System Settings" })
        }
        "open_accessibility" -> {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(intent) }
                .fold({ true to "Opened Accessibility Settings" }, { false to "Could not open Accessibility Settings" })
        }
        "open_unknown_sources" -> {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(intent) }
                .fold({ true to "Opened Install Unknown Apps" }, { false to "Could not open Unknown Apps Settings" })
        }
        "check_release" -> {
            GitHubReleaseClient.fetchLatestRelease().fold(
                onSuccess = { rel -> true to "Latest: ${rel.tagName} (${rel.apkAssets.size} APKs)" },
                onFailure = { err -> false to (err.message ?: "GitHub release check failed") }
            )
        }
        "refresh_status" -> true to "Environment status refreshed"
        else -> false to "Unknown setting action: $key"
    }

    private fun buildSettingsSchemaJson(): String {
        val canWrite = Settings.System.canWrite(applicationContext)
        val accEnabled = PowerAccessibilityService.isEnabled(applicationContext)
        val canInstall = packageManager.canRequestPackageInstalls()
        val hasSu = ShellRunner.hasSuBinary()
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
            key = "open_write_settings",
            type = "action",
            title = "Modify System Settings",
            subtitle = if (canWrite) "Granted — screen brightness control is active" else "Not granted — required for power_brightness"
        )
        addItem(
            key = "open_accessibility",
            type = "action",
            title = "Power Pack Accessibility",
            subtitle = if (accEnabled) "Active — UI read/tap/swipe/global tools ready" else "Inactive — enable in Accessibility for UI automation"
        )
        addItem(
            key = "open_unknown_sources",
            type = "action",
            title = "Install Unknown Apps",
            subtitle = if (canInstall) "Allowed — can hand off downloaded APKs to Android installer" else "Not allowed — enable to install Kairo/plugin updates"
        )
        addItem(
            key = "runtime_env",
            type = "info",
            title = "Shell & Python 3 Runtime",
            subtitle = "Shell: ${if (hasSu) "su (root) + sh" else "sh (standard)"} • Python: ${pythonPath ?: "not detected (install Termux/python3)"}"
        )
        addItem(
            key = "check_release",
            type = "action",
            title = "Check Latest GitHub Release",
            subtitle = "Verify GitHub API reachability and latest Kairo release tag"
        )
        return arr.toString()
    }

    private fun sendSettingsReply(
        replyTo: Messenger,
        what: Int,
        success: Boolean,
        summary: String,
        settingsJson: String
    ) {
        val reply = Message.obtain(null, what).apply {
            data = Bundle().apply {
                putBoolean(PowerPackProtocol.EXTRA_RESULT_SUCCESS, success)
                putString(PowerPackProtocol.EXTRA_RESULT_SUMMARY, summary)
                putString(PowerPackProtocol.EXTRA_SETTINGS_JSON, settingsJson)
            }
        }
        runCatching { replyTo.send(reply) }
    }
}
