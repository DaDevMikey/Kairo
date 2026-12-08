package com.damanmikey.kairo.powerpack

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Companion AccessibilityService packaged in Power Pack so Google Play Kairo users
 * can opt in to UI reading and touch/navigation automation without Play policy conflicts.
 */
class PowerAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Inspection happens on demand via rootInActiveWindow; no passive logging.
    }

    override fun onInterrupt() {
        // Nothing to release.
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun readScreenElements(maxItems: Int = 45): String {
        val root = runCatching { rootInActiveWindow }.getOrNull()
            ?: return "No active window accessible."
        val items = mutableListOf<String>()
        collectNodes(root, items, maxItems.coerceIn(1, 120))
        return if (items.isEmpty()) {
            "Screen has no readable text or interactive elements."
        } else {
            items.joinToString("\n")
        }
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        maxItems: Int
    ) {
        if (node == null || out.size >= maxItems) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val label = text.ifEmpty { desc }
        if (label.isNotEmpty() || node.isClickable) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val cx = rect.centerX()
            val cy = rect.centerY()
            val kind = if (node.isClickable) "clickable" else "text"
            if (label.isNotEmpty()) {
                out.add("[$kind @ $cx,$cy] $label")
            } else if (!rect.isEmpty) {
                val viewId = node.viewIdResourceName?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                if (viewId != null) {
                    out.add("[clickable @ $cx,$cy] #$viewId")
                }
            }
        }
        for (i in 0 until node.childCount) {
            collectNodes(node.getChild(i), out, maxItems)
            if (out.size >= maxItems) break
        }
    }

    fun tapByText(query: String): Boolean {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val clean = query.trim()
        if (clean.isEmpty()) return false
        val target = findNodeByText(root, clean) ?: return false
        var clickable: AccessibilityNodeInfo? = target
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val rect = Rect()
        target.getBoundsInScreen(rect)
        return if (!rect.isEmpty) {
            tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
        } else {
            false
        }
    }

    private fun findNodeByText(node: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (text.contains(query, ignoreCase = true) || desc.contains(query, ignoreCase = true)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findNodeByText(node.getChild(i), query)
            if (found != null) return found
        }
        return null
    }

    fun tapCoordinates(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        return dispatchAndAwaitGesture(gesture)
    }

    fun swipeDirection(direction: String): Boolean {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val (sx, sy, ex, ey) = when (direction.trim().lowercase()) {
            "up" -> listOf(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.25f)
            "down" -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.75f)
            "left" -> listOf(w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f)
            "right" -> listOf(w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f)
            else -> return false
        }
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 260L))
            .build()
        return dispatchAndAwaitGesture(gesture)
    }

    private fun dispatchAndAwaitGesture(gesture: GestureDescription): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return dispatchGesture(gesture, null, null)
        }
        val latch = CountDownLatch(1)
        val completed = AtomicBoolean(false)
        val callback = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                completed.set(true)
                latch.countDown()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                completed.set(false)
                latch.countDown()
            }
        }
        val dispatched = dispatchGesture(gesture, callback, Handler(Looper.getMainLooper()))
        if (!dispatched) return false
        latch.await(1_500, TimeUnit.MILLISECONDS)
        return completed.get()
    }

    fun performGlobal(action: String): Boolean {
        val code = when (action.trim().lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> return false
        }
        return performGlobalAction(code)
    }

    companion object {
        @Volatile
        var instance: PowerAccessibilityService? = null

        fun isEnabled(context: Context? = null): Boolean {
            if (instance != null) return true
            if (context == null) return false
            return isDeclaredInSecureSettings(context)
        }

        fun isDeclaredInSecureSettings(context: Context): Boolean = runCatching {
            val enabled = Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
                0
            ) == 1
            if (!enabled) return@runCatching false
            val raw = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            val expected = ComponentName(context, PowerAccessibilityService::class.java)
            raw.split(':')
                .mapNotNull { ComponentName.unflattenFromString(it.trim()) }
                .any { it == expected }
        }.getOrDefault(false)
    }
}
