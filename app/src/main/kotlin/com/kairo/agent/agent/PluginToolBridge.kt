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
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

data class PluginSettingItem(
    val key: String,
    val type: String, // "toggle", "action", "info"
    val title: String,
    val subtitle: String = "",
    val checked: Boolean = false
)

data class PluginSettingsActionResult(
    val success: Boolean,
    val summary: String,
    val items: List<PluginSettingItem> = emptyList()
)

/**
 * Binds a plugin invocation to the package signer and exact tool contract that was exposed to
 * the user/model. Re-discovery must produce the same identity before arguments may cross IPC.
 */
internal data class PluginToolAuthorization(
    val packageName: String,
    val signingSha256: String,
    val spec: PluginToolSpec
) {
    fun matches(plugin: KairoPlugin, candidate: PluginToolSpec): Boolean =
        packageName == plugin.packageName &&
            signingSha256.equals(plugin.signingSha256, ignoreCase = true) &&
            spec == candidate
}

/**
 * Dynamic IPC tool & inline-settings bridge for standalone `com.kairo.agent.PLUGIN` Addon APKs.
 * Uses Android bound `Messenger` IPC with explicit user-granted scopes.
 */
object PluginToolBridge {
    const val MSG_EXECUTE_TOOL = 1001
    const val MSG_TOOL_RESULT = 1002
    const val MSG_GET_SETTINGS_SCHEMA = 1003
    const val MSG_SETTINGS_SCHEMA = 1004
    const val MSG_RUN_SETTING_ACTION = 1005
    const val MSG_SETTING_ACTION_RESULT = 1006

    const val EXTRA_TOOL_NAME = "tool"
    const val EXTRA_ARGS_JSON = "args_json"
    const val EXTRA_GRANTED_SCOPES = "granted_scopes"

    const val EXTRA_SETTINGS_JSON = "settings_json"
    const val EXTRA_SETTING_KEY = "setting_key"
    const val EXTRA_SETTING_CHECKED = "setting_checked"

    const val EXTRA_RESULT_SUCCESS = "success"
    const val EXTRA_RESULT_SUMMARY = "summary"
    const val EXTRA_RESULT_OUTPUT = "output"

    private const val TIMEOUT_MS = 10_000L

    internal fun bindAuthorization(
        plugin: KairoPlugin,
        spec: PluginToolSpec
    ): PluginToolAuthorization? {
        val signer = plugin.signingSha256?.takeIf { it.isNotBlank() } ?: return null
        return PluginToolAuthorization(plugin.packageName, signer, spec)
    }

    fun resolveRegisteredPluginTool(
        context: Context,
        toolName: String
    ): Pair<KairoPlugin, PluginToolSpec>? {
        val clean = toolName.trim().lowercase()
        val entries = PluginManager.getEnabledAddonTools(context)
        return entries.firstOrNull { (_, spec) -> spec.name.equals(clean, ignoreCase = true) }
            ?: entries.firstOrNull { (_, spec) -> "plugin_${spec.name}".equals(clean, ignoreCase = true) }
    }

    internal suspend fun invokePluginTool(
        context: Context,
        plugin: KairoPlugin,
        spec: PluginToolSpec,
        args: JSONObject,
        authorization: PluginToolAuthorization?
    ): AgentActionResult {
        if (authorization?.matches(plugin, spec) != true) {
            return AgentActionResult(
                executed = true,
                summary = "${plugin.name} authorization expired",
                resultData = "Plugin identity or tool metadata changed. Select '${spec.name}' again before running it.",
                success = false
            )
        }

        if (!PluginManager.isPluginEnabled(context, plugin)) {
            return AgentActionResult(
                executed = true,
                summary = "${plugin.name} requires reauthorization",
                resultData = "Plugin '${plugin.name}' is no longer enabled for its current installed identity.",
                success = false
            )
        }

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

        val grantedKeys = ArrayList(PluginManager.getGrantedScopes(context, plugin).map { it.key })
        val payload = Bundle().apply {
            putString(EXTRA_TOOL_NAME, spec.name)
            putString(EXTRA_ARGS_JSON, args.toString())
            putStringArrayList(EXTRA_GRANTED_SCOPES, grantedKeys)
        }
        return sendIpcRequest(
            context = context,
            plugin = plugin,
            requestWhat = MSG_EXECUTE_TOOL,
            expectedReplyWhat = MSG_TOOL_RESULT,
            payload = payload,
            onReply = { data ->
                val ok = data.getBoolean(EXTRA_RESULT_SUCCESS, true)
                val summary = data.getString(EXTRA_RESULT_SUMMARY)?.takeIf { it.isNotBlank() }
                    ?: "${plugin.name}: ${spec.name}"
                val output = data.getString(EXTRA_RESULT_OUTPUT)?.takeIf { it.isNotBlank() }
                    ?: summary
                AgentActionResult(executed = true, summary = summary, resultData = output, success = ok)
            },
            onError = { shortMsg, detail ->
                AgentActionResult(executed = true, summary = shortMsg, resultData = detail, success = false)
            }
        )
    }

    suspend fun fetchPluginSettings(
        context: Context,
        plugin: KairoPlugin
    ): PluginSettingsActionResult = sendIpcRequest(
        context = context,
        plugin = plugin,
        requestWhat = MSG_GET_SETTINGS_SCHEMA,
        expectedReplyWhat = MSG_SETTINGS_SCHEMA,
        payload = Bundle(),
        onReply = { data ->
            val ok = data.getBoolean(EXTRA_RESULT_SUCCESS, true)
            val summary = data.getString(EXTRA_RESULT_SUMMARY).orEmpty()
            val items = parseSettingsItemsJson(data.getString(EXTRA_SETTINGS_JSON))
            PluginSettingsActionResult(success = ok, summary = summary, items = items)
        },
        onError = { shortMsg, _ ->
            PluginSettingsActionResult(success = false, summary = shortMsg)
        }
    )

    suspend fun runPluginSettingAction(
        context: Context,
        plugin: KairoPlugin,
        key: String,
        checked: Boolean = false
    ): PluginSettingsActionResult {
        val payload = Bundle().apply {
            putString(EXTRA_SETTING_KEY, key)
            putBoolean(EXTRA_SETTING_CHECKED, checked)
        }
        return sendIpcRequest(
            context = context,
            plugin = plugin,
            requestWhat = MSG_RUN_SETTING_ACTION,
            expectedReplyWhat = MSG_SETTING_ACTION_RESULT,
            payload = payload,
            onReply = { data ->
                val ok = data.getBoolean(EXTRA_RESULT_SUCCESS, true)
                val summary = data.getString(EXTRA_RESULT_SUMMARY).orEmpty()
                val items = parseSettingsItemsJson(data.getString(EXTRA_SETTINGS_JSON))
                PluginSettingsActionResult(success = ok, summary = summary, items = items)
            },
            onError = { shortMsg, _ ->
                PluginSettingsActionResult(success = false, summary = shortMsg)
            }
        )
    }

    internal fun parseSettingsItemsJson(raw: String?): List<PluginSettingItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val key = obj.optString("key").trim()
                    val title = obj.optString("title").trim()
                    if (key.isNotEmpty() && title.isNotEmpty()) {
                        add(
                            PluginSettingItem(
                                key = key,
                                type = obj.optString("type").trim().ifBlank { "action" },
                                title = title,
                                subtitle = obj.optString("subtitle").trim(),
                                checked = obj.optBoolean("checked", false)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun <T> sendIpcRequest(
        context: Context,
        plugin: KairoPlugin,
        requestWhat: Int,
        expectedReplyWhat: Int,
        payload: Bundle,
        onReply: (Bundle) -> T,
        onError: (shortSummary: String, detail: String) -> T
    ): T {
        val serviceClass = plugin.serviceClassName
        if (serviceClass.isNullOrBlank()) {
            return onError(
                "${plugin.name} has no exported service",
                "Plugin '${plugin.name}' does not expose a bound service."
            )
        }

        val appContext = context.applicationContext
        val bindIntent = Intent(PluginManager.ACTION_KAIRO_PLUGIN).apply {
            component = ComponentName(plugin.packageName, serviceClass)
        }

        val result = withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine<T> { cont ->
                var connection: ServiceConnection? = null
                fun finishOnce(value: T) {
                    connection?.let { conn -> runCatching { appContext.unbindService(conn) } }
                    if (cont.isActive) cont.resume(value)
                }

                val replyMessenger = Messenger(
                    Handler(Looper.getMainLooper()) { msg ->
                        if (msg.what == expectedReplyWhat) {
                            finishOnce(onReply(msg.data ?: Bundle()))
                            true
                        } else {
                            false
                        }
                    }
                )

                val conn = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        if (requestWhat == MSG_EXECUTE_TOOL && !PluginManager.isPluginEnabled(appContext, plugin)) {
                            finishOnce(
                                onError(
                                    "${plugin.name} requires reauthorization",
                                    "Plugin '${plugin.name}' changed identity before IPC and was not invoked."
                                )
                            )
                            return
                        }
                        if (binder == null) {
                            finishOnce(onError("${plugin.name} returned null binder", "Failed to connect to ${plugin.name}."))
                            return
                        }
                        runCatching {
                            val serviceMessenger = Messenger(binder)
                            val requestMsg = Message.obtain(null, requestWhat).apply {
                                replyTo = replyMessenger
                                data = payload
                            }
                            serviceMessenger.send(requestMsg)
                        }.onFailure { err ->
                            finishOnce(onError("${plugin.name} IPC failed", err.localizedMessage ?: "IPC call failed"))
                        }
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        finishOnce(onError("${plugin.name} disconnected", "Plugin service disconnected unexpectedly."))
                    }

                    override fun onBindingDied(name: ComponentName?) {
                        finishOnce(onError("${plugin.name} binding died", "Plugin service binding died unexpectedly."))
                    }

                    override fun onNullBinding(name: ComponentName?) {
                        finishOnce(onError("${plugin.name} returned null binder", "${plugin.name} refused IPC binding."))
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
                    finishOnce(onError("Could not bind ${plugin.name}", "Android denied binding to ${plugin.packageName}/$serviceClass."))
                }
            }
        }

        return result ?: onError(
            "${plugin.name} timed out",
            "Plugin '${plugin.name}' did not respond within ${TIMEOUT_MS / 1000}s."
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
