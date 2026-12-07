package com.kairo.agent.agent

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import com.kairo.agent.data.KairoPlugin
import com.kairo.agent.data.PluginManager
import com.kairo.agent.data.PluginToolSpec
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Dynamic IPC tool registry & executor for standalone `com.kairo.agent.PLUGIN` Addon APKs.
 * Uses Android bound `Messenger` IPC (`MSG_EXECUTE_TOOL`) with explicit user-granted scopes.
 */
object PluginToolBridge {
    const val MSG_EXECUTE_TOOL = 1001
    const val MSG_TOOL_RESULT = 1002

    const val EXTRA_TOOL_NAME = "tool"
    const val EXTRA_ARGS_JSON = "args_json"
    const val EXTRA_GRANTED_SCOPES = "granted_scopes"

    const val EXTRA_RESULT_SUCCESS = "success"
    const val EXTRA_RESULT_SUMMARY = "summary"
    const val EXTRA_RESULT_OUTPUT = "output"

    private const val TIMEOUT_MS = 10_000L

    fun resolveRegisteredPluginTool(
        context: Context,
        toolName: String
    ): Pair<KairoPlugin, PluginToolSpec>? {
        val clean = toolName.trim().lowercase()
        val entries = PluginManager.getEnabledAddonTools(context)
        return entries.firstOrNull { (_, spec) -> spec.name.equals(clean, ignoreCase = true) }
            ?: entries.firstOrNull { (_, spec) -> "plugin_${spec.name}".equals(clean, ignoreCase = true) }
    }

    suspend fun invokePluginTool(
        context: Context,
        plugin: KairoPlugin,
        spec: PluginToolSpec,
        args: JSONObject
    ): AgentActionResult {
        val missingScopes = PluginManager.getMissingScopes(context, plugin)
        if (missingScopes.isNotEmpty()) {
            val missingList = missingScopes.joinToString(", ") { it.label }
            return AgentActionResult(
                executed = true,
                summary = "${plugin.name} requires permission: $missingList",
                resultData = "Plugin '${plugin.name}' does not have user permission for: $missingList. Grant it in Settings -> Plugins & Extensions.",
                success = false
            )
        }

        val serviceClass = plugin.serviceClassName
        if (serviceClass.isNullOrBlank()) {
            return AgentActionResult(
                executed = true,
                summary = "${plugin.name} has no exported tool service",
                resultData = "Plugin '${plugin.name}' declared '${spec.name}' without an exported service.",
                success = false
            )
        }

        val grantedKeys = ArrayList(PluginManager.getGrantedScopes(context, plugin).map { it.key })
        val appContext = context.applicationContext
        val bindIntent = Intent(PluginManager.ACTION_KAIRO_PLUGIN).apply {
            component = ComponentName(plugin.packageName, serviceClass)
        }

        val result = withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine<AgentActionResult> { cont ->
                var connection: ServiceConnection? = null
                fun finishOnce(res: AgentActionResult) {
                    connection?.let { conn -> runCatching { appContext.unbindService(conn) } }
                    if (cont.isActive) cont.resume(res)
                }

                val replyMessenger = Messenger(
                    Handler(Looper.getMainLooper()) { msg ->
                        if (msg.what == MSG_TOOL_RESULT) {
                            val data = msg.data
                            val ok = data.getBoolean(EXTRA_RESULT_SUCCESS, true)
                            val summary = data.getString(EXTRA_RESULT_SUMMARY)
                                ?.takeIf { it.isNotBlank() }
                                ?: "${plugin.name}: ${spec.name}"
                            val output = data.getString(EXTRA_RESULT_OUTPUT)
                                ?.takeIf { it.isNotBlank() }
                                ?: summary
                            finishOnce(AgentActionResult(executed = true, summary = summary, resultData = output, success = ok))
                            true
                        } else {
                            false
                        }
                    }
                )

                val conn = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        if (binder == null) {
                            finishOnce(
                                AgentActionResult(
                                    executed = true,
                                    summary = "${plugin.name} returned null binder",
                                    resultData = "Failed to connect to ${plugin.name}.",
                                    success = false
                                )
                            )
                            return
                        }
                        runCatching {
                            val serviceMessenger = Messenger(binder)
                            val requestMsg = Message.obtain(null, MSG_EXECUTE_TOOL).apply {
                                replyTo = replyMessenger
                                data = Bundle().apply {
                                    putString(EXTRA_TOOL_NAME, spec.name)
                                    putString(EXTRA_ARGS_JSON, args.toString())
                                    putStringArrayList(EXTRA_GRANTED_SCOPES, grantedKeys)
                                }
                            }
                            serviceMessenger.send(requestMsg)
                        }.onFailure { err ->
                            finishOnce(
                                AgentActionResult(
                                    executed = true,
                                    summary = "${plugin.name} IPC failed",
                                    resultData = err.localizedMessage ?: "IPC call failed",
                                    success = false
                                )
                            )
                        }
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        finishOnce(
                            AgentActionResult(
                                executed = true,
                                summary = "${plugin.name} disconnected",
                                resultData = "Plugin service disconnected unexpectedly.",
                                success = false
                            )
                        )
                    }

                    override fun onBindingDied(name: ComponentName?) {
                        finishOnce(
                            AgentActionResult(
                                executed = true,
                                summary = "${plugin.name} binding died",
                                resultData = "Plugin service connection died unexpectedly.",
                                success = false
                            )
                        )
                    }

                    override fun onNullBinding(name: ComponentName?) {
                        finishOnce(
                            AgentActionResult(
                                executed = true,
                                summary = "${plugin.name} returned null binder",
                                resultData = "${plugin.name} refused IPC binding.",
                                success = false
                            )
                        )
                    }
                }
                connection = conn
                cont.invokeOnCancellation {
                    runCatching { appContext.unbindService(conn) }
                }

                val bound = runCatching {
                    appContext.bindService(bindIntent, conn, buildPluginBindFlags())
                }.getOrDefault(false)
                if (!bound) {
                    finishOnce(
                        AgentActionResult(
                            executed = true,
                            summary = "Could not bind ${plugin.name}",
                            resultData = "Android denied binding to ${plugin.packageName}/$serviceClass.",
                            success = false
                        )
                    )
                }
            }
        }

        return result ?: AgentActionResult(
            executed = true,
            summary = "${plugin.name} timed out",
            resultData = "Plugin tool '${spec.name}' did not respond within ${TIMEOUT_MS / 1000}s.",
            success = false
        )
    }
}

@SuppressLint("InlinedApi")
internal fun buildPluginBindFlags(sdkInt: Int = Build.VERSION.SDK_INT): Int =
    if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        Context.BIND_AUTO_CREATE or Context.BIND_ALLOW_ACTIVITY_STARTS
    } else {
        Context.BIND_AUTO_CREATE
    }
