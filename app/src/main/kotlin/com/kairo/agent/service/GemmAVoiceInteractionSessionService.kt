package com.kairo.agent.service

import android.app.assist.AssistStructure
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.kairo.agent.AssistantOverlayActivity
import com.kairo.agent.agent.ScreenContextHolder
import java.util.UUID

/**
 * Captures on-screen text and screenshot when Kairo is invoked as the system assistant,
 * then launches the translucent Kairo overlay.
 */
class GemmAVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return object : VoiceInteractionSession(this) {
            private val mainHandler = Handler(Looper.getMainLooper())
            private var sessionId: String? = null
            private var capturedScreenshot: Bitmap? = null
            private var extractedScreenText: String? = null
            private var assistHandled = false
            private var screenshotHandled = false
            private var pendingShowFlags: Int? = null
            private var overlayLaunched = false
            private val launchFallback = Runnable { launchOverlay(force = true) }

            override fun onShow(args: Bundle?, showFlags: Int) {
                super.onShow(args, showFlags)
                mainHandler.removeCallbacks(launchFallback)
                sessionId?.let(ScreenContextHolder::discardSession)
                val newSessionId = UUID.randomUUID().toString()
                sessionId = newSessionId
                ScreenContextHolder.beginSession(newSessionId)
                capturedScreenshot = null
                extractedScreenText = null
                assistHandled = false
                screenshotHandled = false
                overlayLaunched = false
                pendingShowFlags = showFlags
                mainHandler.postDelayed(launchFallback, CAPTURE_FALLBACK_TIMEOUT_MS)
                launchOverlay(force = false)
            }

            override fun onHide() {
                mainHandler.removeCallbacks(launchFallback)
                if (!overlayLaunched) {
                    sessionId?.let(ScreenContextHolder::discardSession)
                }
                super.onHide()
            }

            override fun onHandleAssist(state: AssistState) {
                super.onHandleAssist(state)
                extractedScreenText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    state.assistStructure
                        ?.let { extractTextFromStructure(it) }
                        ?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
                assistHandled = true
                launchOverlay(force = false)
            }

            override fun onHandleScreenshot(screenshot: Bitmap?) {
                super.onHandleScreenshot(screenshot)
                capturedScreenshot = screenshot?.let { ScreenContextHolder.scaleDownIfNeeded(it) }
                screenshotHandled = true
                launchOverlay(force = false)
            }

            private fun launchOverlay(force: Boolean) {
                val showFlags = pendingShowFlags ?: return
                val activeId = sessionId ?: return
                if (overlayLaunched) return
                if (!force) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        (showFlags and VoiceInteractionSession.SHOW_WITH_ASSIST) != 0 &&
                        !assistHandled
                    ) return
                    if ((showFlags and VoiceInteractionSession.SHOW_WITH_SCREENSHOT) != 0 &&
                        !screenshotHandled
                    ) return
                }

                mainHandler.removeCallbacks(launchFallback)
                overlayLaunched = true
                val completed = ScreenContextHolder.completeSession(
                    sessionId = activeId,
                    screenshot = capturedScreenshot,
                    screenText = extractedScreenText
                )
                if (!completed) {
                    hide()
                    return
                }

                val intent = Intent(context, AssistantOverlayActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(AssistantOverlayActivity.EXTRA_ASSIST_SESSION_ID, activeId)
                }
                runCatching { context.startActivity(intent) }
                hide()
            }
        }
    }

    private fun extractTextFromStructure(structure: AssistStructure): String {
        val lines = LinkedHashSet<String>()
        for (i in 0 until structure.windowNodeCount) {
            val root = structure.getWindowNodeAt(i).rootViewNode ?: continue
            collectNodeText(root, lines)
        }
        return lines.joinToString("\n").take(3000)
    }

    private fun collectNodeText(node: AssistStructure.ViewNode, out: MutableSet<String>) {
        if (out.size >= 120) return
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(out::add)
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(out::add)
        for (i in 0 until node.childCount) {
            collectNodeText(node.getChildAt(i), out)
        }
    }

    private companion object {
        const val CAPTURE_FALLBACK_TIMEOUT_MS = 800L
    }
}
