package com.kairo.agent.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.InflaterInputStream

data class AttachedDocumentContext(
    val fileName: String,
    val mimeType: String,
    val extractedText: String,
    val pageCount: Int = 1,
    val previewBitmap: Bitmap? = null
)

/**
 * Pure on-device extractor for Storage Access Framework documents (`.txt`, `.md`, `.csv`, `.json`, `.pdf`).
 * Reads PDF embedded/compressed text streams and renders first-page bitmap preview for visual/scanned PDFs.
 */
object LocalDocumentExtractor {
    private const val MAX_BYTES = 1_500_000
    private const val MAX_EXTRACTED_CHARS = 18_000
    private const val MAX_PDF_INFLATED_STREAM_BYTES = 1_000_000
    private const val MAX_PDF_INFLATED_DOCUMENT_BYTES = 2_000_000
    private const val MAX_PDF_INFLATE_RATIO = 100
    private const val MAX_PDF_FLATE_STREAMS = 128
    private const val PDF_INFLATE_BUFFER_BYTES = 8 * 1024

    fun extractFromUri(context: Context, uri: Uri, incognito: Boolean = false): AttachedDocumentContext? {
        val resolver = context.contentResolver
        val fileName = resolveFileName(context, uri)
        val mime = resolver.getType(uri) ?: guessMimeFromName(fileName)
        val rawBytes = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0
                while (total < MAX_BYTES) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    val keep = read.coerceAtMost(MAX_BYTES - total)
                    buffer.write(chunk, 0, keep)
                    total += keep
                }
                buffer.toByteArray()
            }
        }.getOrNull() ?: return null

        val isPdf = mime.equals("application/pdf", ignoreCase = true) ||
            fileName.endsWith(".pdf", ignoreCase = true)

        return if (isPdf) {
            val extracted = extractPdfText(rawBytes).take(MAX_EXTRACTED_CHARS)
            val (pages, previewBmp) = renderFirstPdfPage(context, uri)
            val normalizedText = extracted.ifBlank {
                "PDF document '$fileName' ($pages page(s)) attached with page 1 rendered visually for analysis."
            }
            if (!incognito) {
                EphemeralMemoryStore(context).addEntry(
                    text = normalizedText.take(900),
                    source = "doc:$fileName"
                )
            }
            AttachedDocumentContext(
                fileName = fileName,
                mimeType = "application/pdf",
                extractedText = normalizedText,
                pageCount = pages,
                previewBitmap = previewBmp
            )
        } else {
            val decoded = rawBytes.toString(Charsets.UTF_8)
                .replace("\u0000", "")
                .trim()
                .take(MAX_EXTRACTED_CHARS)
            if (decoded.isBlank()) return null
            if (!incognito) {
                EphemeralMemoryStore(context).addEntry(
                    text = decoded.take(900),
                    source = "doc:$fileName"
                )
            }
            AttachedDocumentContext(
                fileName = fileName,
                mimeType = mime,
                extractedText = decoded,
                pageCount = 1,
                previewBitmap = null
            )
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "document" } ?: "document"
    }

    private fun guessMimeFromName(name: String): String = when {
        name.endsWith(".pdf", ignoreCase = true) -> "application/pdf"
        name.endsWith(".json", ignoreCase = true) -> "application/json"
        else -> "text/plain"
    }

    private fun renderFirstPdfPage(context: Context, uri: Uri): Pair<Int, Bitmap?> {
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount.coerceAtLeast(1)
                    val page = renderer.openPage(0)
                    page.use {
                        val maxSide = 1024f
                        val scale = minOf(maxSide / page.width.coerceAtLeast(1), maxSide / page.height.coerceAtLeast(1), 2f)
                        val w = (page.width * scale).toInt().coerceAtLeast(64)
                        val h = (page.height * scale).toInt().coerceAtLeast(64)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        count to bmp
                    }
                }
            } ?: (1 to null)
        }.getOrElse { 1 to null }
    }

    internal fun extractPdfText(pdfBytes: ByteArray): String {
        val rawLatin = String(pdfBytes, Charsets.ISO_8859_1)
        val collected = StringBuilder()
        val inflationBudget = PdfInflationBudget(MAX_PDF_INFLATED_DOCUMENT_BYTES)

        // Extract plain text blocks directly if uncompressed
        extractTjOperators(rawLatin, collected)

        // Inflate FlateDecode streams for modern compressed PDFs
        var cursor = 0
        var flateStreamCount = 0
        while (cursor < pdfBytes.size) {
            val streamIdx = indexOfAscii(pdfBytes, "stream", cursor)
            if (streamIdx < 0) break
            var dataStart = streamIdx + 6
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\n'.code.toByte()) dataStart++
            val endStreamIdx = indexOfAscii(pdfBytes, "endstream", dataStart)
            if (endStreamIdx < 0) break

            val headerWindowStart = (streamIdx - 220).coerceAtLeast(0)
            val headerWindow = String(pdfBytes, headerWindowStart, streamIdx - headerWindowStart, Charsets.ISO_8859_1)
            if (headerWindow.contains("FlateDecode")) {
                if (flateStreamCount >= MAX_PDF_FLATE_STREAMS) break
                flateStreamCount++
                try {
                    val inflated = inflatePdfStream(
                        pdfBytes = pdfBytes,
                        dataStart = dataStart,
                        dataEnd = endStreamIdx,
                        budget = inflationBudget
                    )
                    extractTjOperators(String(inflated, Charsets.ISO_8859_1), collected)
                } catch (_: PdfInflationLimitExceeded) {
                    break
                } catch (_: IOException) {
                    // Preserve the existing behavior of skipping malformed compressed streams.
                }
            }
            cursor = endStreamIdx + 9
            if (collected.length >= MAX_EXTRACTED_CHARS) break
        }
        return collected.toString().replace(Regex("""\s+"""), " ").trim()
    }

    private fun inflatePdfStream(
        pdfBytes: ByteArray,
        dataStart: Int,
        dataEnd: Int,
        budget: PdfInflationBudget
    ): ByteArray {
        val compressedBytes = dataEnd - dataStart
        val ratioLimit = compressedBytes.toLong() * MAX_PDF_INFLATE_RATIO
        val streamLimit = minOf(
            MAX_PDF_INFLATED_STREAM_BYTES.toLong(),
            budget.remainingBytes.toLong(),
            ratioLimit
        ).toInt()
        if (streamLimit <= 0) throw PdfInflationLimitExceeded()

        val output = ByteArrayOutputStream(minOf(PDF_INFLATE_BUFFER_BYTES, streamLimit))
        val chunk = ByteArray(PDF_INFLATE_BUFFER_BYTES)
        var streamBytes = 0
        InflaterInputStream(ByteArrayInputStream(pdfBytes, dataStart, compressedBytes)).use { input ->
            while (true) {
                val remaining = minOf(streamLimit - streamBytes, budget.remainingBytes)
                val read = input.read(chunk, 0, minOf(chunk.size, remaining + 1))
                if (read < 0) break
                if (read > remaining) throw PdfInflationLimitExceeded()
                output.write(chunk, 0, read)
                streamBytes += read
                budget.remainingBytes -= read
            }
        }
        return output.toByteArray()
    }

    private data class PdfInflationBudget(var remainingBytes: Int)

    private class PdfInflationLimitExceeded : IOException()

    private fun extractTjOperators(source: String, out: StringBuilder) {
        var i = 0
        val n = source.length
        while (i < n && out.length < MAX_EXTRACTED_CHARS) {
            when (source[i]) {
                '(' -> {
                    val end = findClosingParen(source, i + 1)
                    if (end > i) {
                        var after = end + 1
                        while (after < n && source[after].isWhitespace()) after++
                        if (after + 1 < n && source[after] == 'T' && source[after + 1] == 'j') {
                            val clean = unescapePdfLiteral(source.substring(i + 1, end))
                            if (clean.isNotBlank()) out.append(clean).append(' ')
                            i = after + 2
                            continue
                        }
                    }
                    i++
                }
                '[' -> {
                    val end = findClosingBracket(source, i + 1)
                    if (end > i) {
                        var after = end + 1
                        while (after < n && source[after].isWhitespace()) after++
                        if (after + 1 < n && source[after] == 'T' && source[after + 1] == 'J') {
                            var j = i + 1
                            while (j < end && out.length < MAX_EXTRACTED_CHARS) {
                                if (source[j] == '(') {
                                    val pEnd = findClosingParen(source, j + 1, end)
                                    if (pEnd > j) {
                                        out.append(unescapePdfLiteral(source.substring(j + 1, pEnd)))
                                        j = pEnd + 1
                                        continue
                                    }
                                }
                                j++
                            }
                            out.append(' ')
                            i = after + 2
                            continue
                        }
                    }
                    i++
                }
                else -> i++
            }
        }
    }

    private fun findClosingParen(source: String, start: Int, limit: Int = source.length): Int {
        var i = start
        while (i < limit) {
            when (source[i]) {
                '\\' -> i += 2
                ')' -> return i
                else -> i++
            }
        }
        return -1
    }

    private fun findClosingBracket(source: String, start: Int): Int {
        var i = start
        val n = source.length
        while (i < n) {
            when (source[i]) {
                '(' -> {
                    val pEnd = findClosingParen(source, i + 1)
                    i = if (pEnd > i) pEnd + 1 else i + 1
                }
                ']' -> return i
                else -> i++
            }
        }
        return -1
    }

    private fun unescapePdfLiteral(text: String): String = text
        .replace("\\n", "\n")
        .replace("\\r", " ")
        .replace("\\t", " ")
        .replace("\\(", "(")
        .replace("\\)", ")")
        .replace("\\\\", "\\")
        .filter { it == '\n' || it.code in 32..126 || it.code >= 160 }

    private fun indexOfAscii(haystack: ByteArray, needle: String, start: Int): Int {
        val nb = needle.toByteArray(Charsets.US_ASCII)
        outer@ for (i in start..(haystack.size - nb.size)) {
            for (j in nb.indices) {
                if (haystack[i + j] != nb[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
