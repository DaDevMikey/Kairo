package com.kairo.agent.agent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class ScreenContext(
    val sessionId: String,
    val screenshot: Bitmap?,
    val screenText: String?
) {
    val hasContent: Boolean
        get() = screenshot != null || !screenText.isNullOrBlank()
}

/**
 * Holds one finalized VoiceInteractionSession capture, plus helpers to decode user-selected images
 * into bounded Bitmaps for Gemma 4.
 */
object ScreenContextHolder {
    private var activeSessionId: String? = null
    private var finalizedContext: ScreenContext? = null

    @Synchronized
    fun beginSession(sessionId: String) {
        activeSessionId = sessionId
        finalizedContext = null
    }

    @Synchronized
    fun completeSession(sessionId: String, screenshot: Bitmap?, screenText: String?): Boolean {
        if (activeSessionId != sessionId || finalizedContext != null) return false
        finalizedContext = ScreenContext(sessionId, screenshot, screenText)
        return true
    }

    @Synchronized
    fun snapshot(sessionId: String): ScreenContext? {
        return finalizedContext?.takeIf { it.sessionId == sessionId }
    }

    @Synchronized
    fun consumeSession(sessionId: String): ScreenContext? {
        if (activeSessionId != sessionId) return null
        val context = finalizedContext
        activeSessionId = null
        finalizedContext = null
        return context
    }

    @Synchronized
    fun discardSession(sessionId: String) {
        if (activeSessionId == sessionId) {
            activeSessionId = null
            finalizedContext = null
        }
    }

    fun decodeBitmapFromUri(context: Context, uri: Uri, maxDimension: Int = 1024): Bitmap? {
        return runCatching {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxSide = maxOf(info.size.width, info.size.height)
                    if (maxSide > maxDimension) {
                        val scale = maxDimension.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            scaleDownIfNeeded(raw, maxDimension)
        }.getOrNull()
    }

    fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int = 1024): Bitmap {
        val software = if (bitmap.config != Bitmap.Config.ARGB_8888) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
        } else {
            bitmap
        }
        val maxSide = maxOf(software.width, software.height)
        if (maxSide <= maxDimension) return software
        val scale = maxDimension.toFloat() / maxSide.toFloat()
        return Bitmap.createScaledBitmap(
            software,
            (software.width * scale).toInt().coerceAtLeast(1),
            (software.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }
}
