package com.damanmikey.kairo.powerpack

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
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
            if (msg.what == PowerPackProtocol.MSG_EXECUTE_TOOL) {
                handleExecuteMessage(msg)
                true
            } else {
                false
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
}
