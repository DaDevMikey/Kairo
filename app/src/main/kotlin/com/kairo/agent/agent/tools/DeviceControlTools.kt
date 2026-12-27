package com.kairo.agent.agent.tools

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.health.connect.client.HealthConnectClient
import com.kairo.agent.agent.AgentActionResult
import com.kairo.agent.service.KairoAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun launchIntentOrFail(
    context: Context,
    intent: Intent,
    successMessage: String
): AgentActionResult {
    return if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
        AgentActionResult(executed = true, summary = successMessage, resultData = successMessage, success = true)
    } else {
        AgentActionResult(executed = true, summary = "No app available to handle this action", resultData = "No app available", success = false)
    }
}

/**
 * Handles hardware status, device controls, app launching, split-screen, UI automation, and optional shell commands.
 */
internal class DeviceControlTools(private val context: Context) {

    fun currentTimeString(): String =
        SimpleDateFormat("EEE, MMM d yyyy HH:mm", Locale.getDefault()).format(Date())

    fun batteryContextString(): String {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return "Battery unknown"
        val level = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return "Battery $level% (${if (manager.isCharging) "charging" else "on battery"})"
    }

    fun getDeviceStatus(): AgentActionResult {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val network = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Connected via Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Connected via Cellular"
            else -> "Connected"
        }
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mediaPct = audio?.let {
            val max = it.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            (it.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / max
        } ?: 0
        val details = "Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}); Time: ${currentTimeString()}; ${batteryContextString()}; Network: $network; Media volume: $mediaPct%."
        return AgentActionResult(executed = true, summary = "Checked device status", resultData = details, success = true)
    }

    fun getStorageAndMemory(): AgentActionResult {
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val availRamGb = mi.availMem / (1024.0 * 1024.0 * 1024.0)
        val totalRamGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
        val summary = "Storage: ${"%.1f".format(Locale.US, freeGb)}/${"%.1f".format(Locale.US, totalGb)} GB free • RAM: ${"%.1f".format(Locale.US, availRamGb)}/${"%.1f".format(Locale.US, totalRamGb)} GB free"
        return AgentActionResult(executed = true, summary = "Checked storage & RAM", resultData = summary, success = true)
    }

    fun findInstalledApps(query: String): AgentActionResult {
        val pm = context.packageManager
        val labels = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() }.distinct().sorted()
        val clean = query.trim()
        val matches = if (clean.isEmpty()) labels.take(15) else labels.filter { it.contains(clean, ignoreCase = true) }.take(15)
        val result = if (matches.isEmpty()) "No installed apps matched \"$clean\"." else "Installed matching apps: ${matches.joinToString(", ")}."
        return AgentActionResult(executed = true, summary = "Checked installed apps", resultData = result, success = true)
    }

    private fun resolveAppLaunchIntent(appName: String): Pair<String, Intent>? {
        val query = appName.trim()
        if (query.isEmpty()) return null
        val pm = context.packageManager
        val activities = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val matched = activities.firstOrNull { it.loadLabel(pm).toString().equals(query, ignoreCase = true) }
            ?: activities.firstOrNull { it.loadLabel(pm).toString().contains(query, ignoreCase = true) }
            ?: return null
        val launchIntent = pm.getLaunchIntentForPackage(matched.activityInfo.packageName) ?: return null
        return matched.loadLabel(pm).toString() to launchIntent
    }

    fun openApp(appName: String): AgentActionResult {
        val query = appName.trim()
        if (query.isEmpty()) return AgentActionResult(executed = true, summary = "No app name provided", resultData = "No app name provided", success = false)
        val (label, launchIntent) = resolveAppLaunchIntent(query)
            ?: return AgentActionResult(executed = true, summary = "App \"$query\" not found", resultData = "App \"$query\" was not found.", success = false)
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return AgentActionResult(executed = true, summary = "Opened $label", resultData = "Successfully launched $label.", success = true)
    }

    fun openSplitScreen(appName: String, secondAppName: String): AgentActionResult {
        val first = resolveAppLaunchIntent(appName)
            ?: return AgentActionResult(executed = true, summary = "App \"$appName\" not found", resultData = "Could not find app \"$appName\".", success = false)
        val second = if (secondAppName.isNotBlank()) resolveAppLaunchIntent(secondAppName) else null

        return runCatching {
            if (second != null) {
                first.second.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(first.second)
                second.second.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or
                        Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                )
                context.startActivity(second.second)
                AgentActionResult(
                    executed = true,
                    summary = "Opened ${first.first} + ${second.first} in split screen",
                    resultData = "Launched ${first.first} alongside ${second.first} using Android multi-window split flags.",
                    success = true
                )
            } else {
                first.second.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or
                        Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                )
                context.startActivity(first.second)
                AgentActionResult(
                    executed = true,
                    summary = "Opened ${first.first} in split screen",
                    resultData = "Launched ${first.first} in an adjacent split-screen window.",
                    success = true
                )
            }
        }.getOrElse { err ->
            AgentActionResult(executed = true, summary = "Split screen failed", resultData = err.localizedMessage ?: "Unable to launch split screen.", success = false)
        }
    }

    fun mediaControl(action: String): AgentActionResult {
        val keyCode = when (action.lowercase(Locale.ROOT).trim()) {
            "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AgentActionResult(executed = true, summary = "Audio service unavailable", resultData = "AudioManager unavailable", success = false)
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return AgentActionResult(executed = true, summary = "Media action: $action", resultData = "Dispatched media key ($action).", success = true)
    }

    fun setAlarm(hour: Int, minute: Int, label: String): AgentActionResult {
        if (hour !in 0..23 || minute !in 0..59) return AgentActionResult(executed = true, summary = "Invalid alarm time", resultData = "Invalid alarm time", success = false)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentOrFail(context, intent, "Alarm set for %02d:%02d".format(Locale.getDefault(), hour, minute))
    }

    fun setTimer(seconds: Int, label: String): AgentActionResult {
        if (seconds <= 0) return AgentActionResult(executed = true, summary = "Invalid timer duration", resultData = "Invalid timer duration", success = false)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentOrFail(context, intent, "Started ${seconds}s timer")
    }

    fun openClock(): AgentActionResult =
        launchIntentOrFail(context, Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "Opened Clock & Alarms")

    fun openSettings(setting: String): AgentActionResult {
        val action = when (setting.lowercase()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "audio", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "health" -> HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS
            "notifications" -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return launchIntentOrFail(context, Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "Opened ${setting.lowercase()} settings")
    }

    fun toggleFlashlight(enabled: Boolean): AgentActionResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return AgentActionResult(executed = true, summary = "Camera service unavailable", resultData = "Camera service unavailable", success = false)
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: return AgentActionResult(executed = true, summary = "No flashlight found", resultData = "No flashlight found", success = false)
        cm.setTorchMode(id, enabled)
        val msg = "Flashlight turned ${if (enabled) "on" else "off"}"
        return AgentActionResult(executed = true, summary = msg, resultData = msg, success = true)
    }

    fun setVolume(stream: String, percent: Int): AgentActionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AgentActionResult(executed = true, summary = "Audio service unavailable", resultData = "AudioManager unavailable", success = false)
        val streamType = when (stream.lowercase()) {
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            else -> AudioManager.STREAM_MUSIC
        }
        val clamped = percent.coerceIn(0, 100)
        val maxVol = am.getStreamMaxVolume(streamType)
        am.setStreamVolume(streamType, (maxVol * (clamped / 100f)).toInt().coerceIn(0, maxVol), AudioManager.FLAG_SHOW_UI)
        val msg = "Set ${stream.lowercase()} volume to $clamped%"
        return AgentActionResult(executed = true, summary = msg, resultData = msg, success = true)
    }

    fun setBrightness(percent: Int): AgentActionResult {
        val clamped = percent.coerceIn(5, 100)
        if (!Settings.System.canWrite(context)) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return AgentActionResult(
                executed = true,
                summary = "Modify System Settings permission needed",
                resultData = "Opened system settings so you can allow Kairo to adjust screen brightness.",
                success = false
            )
        }
        val value = (clamped * 255) / 100
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        return AgentActionResult(executed = true, summary = "Set brightness to $clamped%", resultData = "Screen brightness set to $clamped%.", success = true)
    }

    fun setRingerMode(mode: String): AgentActionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AgentActionResult(executed = true, summary = "Audio service unavailable", resultData = "AudioManager unavailable", success = false)
        return runCatching {
            val targetMode = when (mode.lowercase(Locale.ROOT).trim()) {
                "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
                "silent", "mute" -> AudioManager.RINGER_MODE_SILENT
                else -> AudioManager.RINGER_MODE_NORMAL
            }
            am.ringerMode = targetMode
            AgentActionResult(executed = true, summary = "Ringer set to $mode", resultData = "Set ringer mode to $mode.", success = true)
        }.getOrElse {
            launchIntentOrFail(context, Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "Opened Sound Settings (DND access needed for silent)")
        }
    }

    fun openCamera(): AgentActionResult =
        launchIntentOrFail(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "Opened Camera")

    fun uiReadScreen(): AgentActionResult {
        val svc = KairoAccessibilityService.instance
            ?: return AgentActionResult(executed = true, summary = "UI Automation disabled", resultData = "Enable Kairo UI Automation in Android Accessibility settings first.", success = false)
        return AgentActionResult(executed = true, summary = "Read active screen", resultData = svc.readScreenElements(), success = true)
    }

    fun uiTap(text: String, x: Float, y: Float): AgentActionResult {
        val svc = KairoAccessibilityService.instance
            ?: return AgentActionResult(executed = true, summary = "UI Automation disabled", resultData = "Enable Kairo UI Automation in Android Accessibility settings first.", success = false)
        val ok = when {
            text.isNotBlank() -> svc.tapByText(text)
            x >= 0f && y >= 0f -> svc.tapCoordinates(x, y)
            else -> false
        }
        val targetLabel = if (text.isNotBlank()) "\"$text\"" else "($x, $y)"
        return AgentActionResult(
            executed = true,
            summary = if (ok) "Tapped $targetLabel" else "Could not tap $targetLabel",
            resultData = if (ok) "Successfully tapped $targetLabel." else "Element $targetLabel was not found or could not be tapped.",
            success = ok
        )
    }

    fun uiSwipe(direction: String): AgentActionResult {
        val svc = KairoAccessibilityService.instance
            ?: return AgentActionResult(executed = true, summary = "UI Automation disabled", resultData = "Enable Kairo UI Automation in Android Accessibility settings first.", success = false)
        val ok = svc.swipeDirection(direction)
        return AgentActionResult(
            executed = true,
            summary = if (ok) "Swiped $direction" else "Invalid swipe direction: $direction",
            resultData = if (ok) "Swiped $direction." else "Use up, down, left, or right.",
            success = ok
        )
    }

    fun uiGlobalAction(action: String): AgentActionResult {
        val svc = KairoAccessibilityService.instance
            ?: return AgentActionResult(executed = true, summary = "UI Automation disabled", resultData = "Enable Kairo UI Automation in Android Accessibility settings first.", success = false)
        val ok = svc.performGlobal(action)
        return AgentActionResult(
            executed = true,
            summary = if (ok) "Performed $action" else "Unknown global action: $action",
            resultData = if (ok) "Performed global action: $action." else "Use back, home, recents, notifications, or quick_settings.",
            success = ok
        )
    }

    suspend fun runShellCommand(command: String, rootPowerMode: Boolean): AgentActionResult = withContext(Dispatchers.IO) {
        if (!rootPowerMode) {
            return@withContext AgentActionResult(
                executed = true,
                summary = "Power Mode is disabled",
                resultData = "Enable Root / Shell Power Mode in Settings → Agent & Performance to run shell commands.",
                success = false
            )
        }
        val clean = command.trim()
        if (clean.isEmpty()) {
            return@withContext AgentActionResult(executed = true, summary = "Empty shell command", resultData = "No command provided.", success = false)
        }
        runCatching {
            val useSu = arrayOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su").any { File(it).exists() }
            val cmdArray = if (useSu) arrayOf("su", "-c", clean) else arrayOf("sh", "-c", clean)
            val proc = ProcessBuilder(*cmdArray).redirectErrorStream(true).start()
            val outBuf = StringBuilder()
            try {
                val readerThread = Thread {
                    runCatching {
                        val buf = CharArray(1024)
                        proc.inputStream.bufferedReader().use { reader ->
                            while (outBuf.length < 16_384) {
                                val read = reader.read(buf)
                                if (read <= 0) break
                                val take = read.coerceAtMost(16_384 - outBuf.length)
                                outBuf.append(buf, 0, take)
                            }
                        }
                    }
                }.apply { isDaemon = true; start() }
                val finished = proc.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)
                if (!finished) {
                    proc.destroyForcibly()
                    return@runCatching AgentActionResult(
                        executed = true,
                        summary = "Shell command timed out",
                        resultData = "Timed out after 10s.\n${outBuf.toString().take(2000)}",
                        success = false
                    )
                }
                readerThread.join(500)
                val exit = proc.exitValue()
                AgentActionResult(
                    executed = true,
                    summary = "Ran shell command (exit $exit)",
                    resultData = "Exit $exit:\n${outBuf.toString().take(2000)}",
                    success = exit == 0
                )
            } finally {
                proc.destroyForcibly()
            }
        }.getOrElse { e ->
            AgentActionResult(executed = true, summary = "Shell error", resultData = e.localizedMessage ?: "Failed", success = false)
        }
    }
}
