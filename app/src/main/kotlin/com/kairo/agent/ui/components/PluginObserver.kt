package com.kairo.agent.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kairo.agent.data.PluginManager

/**
 * Emits a monotonically increasing revision whenever plugin preferences, installed plugin APKs,
 * or lifecycle resume state changes so theme, language, Settings, and `/` chips stay in sync.
 */
@Composable
fun rememberPluginRevision(): Int {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var revision by remember(context) { mutableIntStateOf(0) }

    LifecycleResumeEffect(Unit) {
        revision++
        onPauseOrDispose { }
    }

    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(PluginManager.PREFS, Context.MODE_PRIVATE)
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            revision++
        }
        val packageReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val isFullIdentityTransition =
                    (intent.action == Intent.ACTION_PACKAGE_ADDED || intent.action == Intent.ACTION_PACKAGE_REMOVED) &&
                        !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                if (isFullIdentityTransition) {
                    intent.data?.schemeSpecificPart?.let { packageName ->
                        PluginManager.clearPluginAuthorization(context, packageName)
                    }
                }
                revision++
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        ContextCompat.registerReceiver(
            context,
            packageReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
            runCatching { context.unregisterReceiver(packageReceiver) }
        }
    }

    return revision
}
