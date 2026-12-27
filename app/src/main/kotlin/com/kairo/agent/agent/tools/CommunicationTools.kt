package com.kairo.agent.agent.tools

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.kairo.agent.agent.AgentActionResult
import java.io.File
import java.io.FileOutputStream

/**
 * Handles contacts, calling/dialing, SMS, WhatsApp, email, calendar events, clipboard, sharing, and local image lookup.
 */
internal class CommunicationTools(private val context: Context) {

    fun readClipboardText(): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        return cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().take(600)
    }

    fun copyToClipboard(text: String): AgentActionResult {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return AgentActionResult(executed = true, summary = "Clipboard unavailable", resultData = "Clipboard unavailable", success = false)
        cm.setPrimaryClip(ClipData.newPlainText("Kairo", text))
        return AgentActionResult(executed = true, summary = "Copied to clipboard", resultData = "Copied text to clipboard.", success = true)
    }

    private fun resolveContactNumber(nameOrNumber: String): Pair<String, String>? {
        val clean = nameOrNumber.trim()
        if (clean.isEmpty()) return null
        if (clean.any { it.isDigit() } && clean.count { it.isDigit() } >= 3) {
            return clean to clean
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$clean%"),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val pIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val display = if (nIdx >= 0) cursor.getString(nIdx) else clean
                val number = if (pIdx >= 0) cursor.getString(pIdx) else ""
                if (number.isNotBlank()) return display to number
            }
        }
        return null
    }

    fun findContact(name: String): AgentActionResult {
        val clean = name.trim()
        if (clean.isEmpty()) return AgentActionResult(executed = true, summary = "No contact name provided", resultData = "No contact name provided", success = false)
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            val msg = "Contacts permission is not granted. Open Settings → Connections to grant Contacts access."
            return AgentActionResult(executed = true, summary = "Contacts permission needed", resultData = msg, success = false)
        }
        val matches = mutableListOf<String>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$clean%"),
            null
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && matches.size < 5) {
                val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) else ""
                val number = if (numIdx >= 0) cursor.getString(numIdx) else ""
                if (displayName.isNotBlank() && number.isNotBlank()) matches.add("$displayName: $number")
            }
        }
        val result = if (matches.isEmpty()) "No contacts found matching \"$clean\"." else "Matching contacts: ${matches.joinToString("; ")}"
        return AgentActionResult(executed = true, summary = "Looked up contact \"$clean\"", resultData = result, success = matches.isNotEmpty())
    }

    fun callPerson(target: String): AgentActionResult {
        val resolved = resolveContactNumber(target)
            ?: return AgentActionResult(
                executed = true,
                summary = "Could not find phone number for \"$target\"",
                resultData = "No phone number found for \"$target\" (grant Contacts permission or provide a phone number).",
                success = false
            )
        val (display, number) = resolved
        val hasCallPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(number)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val verb = if (hasCallPerm) "Calling" else "Opened dialer for"
        return launchIntentOrFail(context, intent, "$verb $display ($number)")
    }

    fun textPerson(target: String, message: String): AgentActionResult {
        val resolved = resolveContactNumber(target)
            ?: return AgentActionResult(
                executed = true,
                summary = "Could not find number for \"$target\"",
                resultData = "No phone number found for \"$target\" (grant Contacts permission or provide a phone number).",
                success = false
            )
        val (display, number) = resolved
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}")).apply {
            if (message.isNotBlank()) putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentOrFail(context, intent, "Opened SMS to $display")
    }

    fun sendWhatsApp(target: String, message: String): AgentActionResult {
        val resolved = resolveContactNumber(target)
        val digits = (resolved?.second ?: target).filter { it.isDigit() }
        val encodedMsg = Uri.encode(message)
        val url = if (digits.isNotEmpty()) "https://wa.me/$digits?text=$encodedMsg" else "https://wa.me/?text=$encodedMsg"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val label = resolved?.first ?: target.ifBlank { "WhatsApp" }
        return launchIntentOrFail(context, intent, "Prepared WhatsApp message to $label")
    }

    fun sendEmail(to: String, subject: String, body: String): AgentActionResult {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(to.trim())}")).apply {
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentOrFail(context, intent, "Opened email draft to $to")
    }

    fun createCalendarEvent(title: String, description: String): AgentActionResult {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            if (description.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, description)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentOrFail(context, intent, "Opened calendar event \"$title\"")
    }

    fun shareText(text: String): AgentActionResult {
        val chooser = Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            },
            "Share via Kairo"
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }.onFailure {
            return AgentActionResult(executed = true, summary = "Failed to open share sheet", resultData = it.localizedMessage ?: "No share handler available.", success = false)
        }
        return AgentActionResult(executed = true, summary = "Opened share sheet", resultData = "Opened share sheet.", success = true)
    }

    fun sendImageToPerson(attachedImage: Bitmap?, caption: String): AgentActionResult {
        if (attachedImage == null) {
            return AgentActionResult(
                executed = true,
                summary = "No image attached to send",
                resultData = "No image is currently attached. Attach an image first, then ask Kairo to send it.",
                success = false
            )
        }
        return runCatching {
            val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { runCatching { it.delete() } }
            val file = File(dir, "kairo_share_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                attachedImage.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Send image via Kairo").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            AgentActionResult(executed = true, summary = "Opened share sheet for image", resultData = "Opened Android share sheet with the attached image.", success = true)
        }.getOrElse { e ->
            AgentActionResult(executed = true, summary = "Failed to share image", resultData = e.localizedMessage ?: "Share failed", success = false)
        }
    }

    fun findLocalImage(query: String): AgentActionResult {
        return runCatching {
            val projection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.RELATIVE_PATH
                )
            } else {
                arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME
                )
            }
            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
            val qLower = query.trim().lowercase()
            var foundUri: Uri? = null
            var foundName = ""
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val pathCol = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else -1
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol).orEmpty()
                    val relPath = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                    val matches = qLower.isBlank() || qLower == "latest" || qLower == "recent" ||
                        name.lowercase().contains(qLower) || relPath.lowercase().contains(qLower)
                    if (matches) {
                        foundUri = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            id
                        )
                        foundName = name
                        break
                    }
                }
            }
            val uri = foundUri ?: return AgentActionResult(
                true, "find_local_image", "No matching local image found",
                "Could not find any local image matching '$query' (ensure Photos/Media permission is granted).", false
            )
            val scaled = com.kairo.agent.agent.ScreenContextHolder.decodeBitmapFromUri(context, uri, 1024)
                ?: return AgentActionResult(true, "find_local_image", "Failed to decode image", "Found $foundName but could not decode it.", false)
            AgentActionResult(
                executed = true,
                toolName = "find_local_image",
                summary = "Attached $foundName",
                resultData = "Found and attached local image: $foundName",
                success = true,
                attachedBitmap = scaled
            )
        }.getOrElse { err ->
            AgentActionResult(true, "find_local_image", "Image search failed", err.localizedMessage ?: "Permission denied or unavailable", false)
        }
    }
}
