package com.damanmikey.kairo.powerpack

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

internal data class ReleaseApkAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long = 0L
)

internal data class GitHubReleaseSummary(
    val tagName: String,
    val title: String,
    val htmlUrl: String,
    val publishedDate: String,
    val body: String,
    val powerPackVersion: String?,
    val powerPackApkUrl: String?,
    val kairoApkUrl: String?,
    val apkAssets: List<ReleaseApkAsset>,
    val hasNewerPowerPack: Boolean
)

/**
 * Fetches GitHub release metadata & Power Pack APK download links cleanly off the main thread.
 */
internal object GitHubReleaseClient {
    const val DEFAULT_REPO = "DaDevMikey/Kairo"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/DaDevMikey/Kairo/releases/latest"
    const val RELEASES_HTML_URL = "https://github.com/DaDevMikey/Kairo/releases/latest"
    const val SOURCE_URL = "https://github.com/DaDevMikey/Kairo/tree/power-pack-plugin"
    const val POWER_PACK_APK_NAME = "Kairo-Power-Pack-Plugin.apk"

    private val REPO_SLUG_REGEX = Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$""")
    private val POWER_PACK_VERSION_REGEX = Regex(
        """Power\s*Pack[^v\n]*v([0-9]+\.[0-9]+(?:\.[0-9]+)?)""",
        RegexOption.IGNORE_CASE
    )

    fun isValidRepoSlug(slug: String): Boolean = REPO_SLUG_REGEX.matches(slug.trim())

    fun fetchLatestRelease(
        repoSlug: String = DEFAULT_REPO,
        currentVersion: String = "1.0.0",
        timeoutMs: Int = 4_000
    ): Result<GitHubReleaseSummary> = runCatching {
        require(isValidRepoSlug(repoSlug)) { "Invalid GitHub repository '$repoSlug'." }
        val apiUrl = "https://api.github.com/repos/${repoSlug.trim()}/releases/latest"
        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Kairo-PowerPack/$currentVersion")
        }
        try {
            val code = conn.responseCode
            if (code == 403 || code == 429) {
                fetchLatestReleaseWebFallback(repoSlug.trim(), currentVersion, timeoutMs)
                    ?.let { return@runCatching it }
                error("GitHub API rate-limited (HTTP $code).")
            }
            if (code == 404) {
                error("No published GitHub release found yet for $repoSlug ($RELEASES_HTML_URL).")
            }
            if (code !in 200..299) {
                error("GitHub API returned HTTP $code.")
            }
            val raw = conn.inputStream.bufferedReader().use { it.readText() }
            parseLatestReleaseJson(raw, currentVersion)
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchLatestReleaseWebFallback(
        repoSlug: String,
        currentVersion: String,
        timeoutMs: Int
    ): GitHubReleaseSummary? = runCatching {
        val latestUrl = "https://github.com/$repoSlug/releases/latest"
        val redirectConn = (URL(latestUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "Kairo-PowerPack/$currentVersion")
        }
        val location = try {
            redirectConn.getHeaderField("Location").orEmpty()
        } finally {
            redirectConn.disconnect()
        }
        val tagName = location.substringAfterLast("/").trim()
            .takeIf { it.isNotBlank() && !it.equals("releases", ignoreCase = true) }
            ?: return@runCatching null

        val assetsUrl = "https://github.com/$repoSlug/releases/expanded_assets/$tagName"
        val assetsConn = (URL(assetsUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "Kairo-PowerPack/$currentVersion")
        }
        val assetsHtml = try {
            if (assetsConn.responseCode !in 200..299) "" else assetsConn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            assetsConn.disconnect()
        }

        val apkRegex = Regex("""href="(/$repoSlug/releases/download/[^"]+\.apk)"""", RegexOption.IGNORE_CASE)
        val apkAssets = apkRegex.findAll(assetsHtml).map { match ->
            val downloadUrl = "https://github.com${match.groupValues[1]}"
            ReleaseApkAsset(name = downloadUrl.substringAfterLast("/"), downloadUrl = downloadUrl)
        }.distinctBy { it.downloadUrl }.toList()

        val powerPackAsset = apkAssets.firstOrNull { asset ->
            val lower = asset.name.lowercase()
            lower.contains("power") && (lower.contains("pack") || lower.contains("powerpack"))
        }
        val kairoAsset = apkAssets.firstOrNull { asset ->
            asset.name.startsWith("Kairo-v", ignoreCase = true) && !asset.name.contains("plugin", ignoreCase = true)
        } ?: apkAssets.firstOrNull { !it.name.contains("plugin", ignoreCase = true) }

        val declaredVer = if (powerPackAsset != null) {
            tagName.removePrefix("v").removePrefix("V").takeIf { it.isNotBlank() }
        } else null
        GitHubReleaseSummary(
            tagName = tagName,
            title = "Kairo $tagName",
            htmlUrl = "https://github.com/$repoSlug/releases/tag/$tagName",
            publishedDate = "",
            body = "",
            powerPackVersion = declaredVer,
            powerPackApkUrl = powerPackAsset?.downloadUrl,
            kairoApkUrl = kairoAsset?.downloadUrl,
            apkAssets = apkAssets,
            hasNewerPowerPack = declaredVer?.let { isNewerSemver(latest = it, current = currentVersion) } ?: false
        )
    }.getOrNull()

    fun parseLatestReleaseJson(rawJson: String, currentVersion: String): GitHubReleaseSummary {
        val root = SimpleJson.parseObject(rawJson)
        val tagName = root.string("tag_name").orEmpty().trim().ifEmpty { "latest" }
        val title = root.string("name")?.trim().orEmpty().ifEmpty { tagName }
        val htmlUrl = root.string("html_url")?.trim().orEmpty().ifEmpty { RELEASES_HTML_URL }
        val publishedDate = root.string("published_at").orEmpty().take(10)
        val body = root.string("body").orEmpty().trim()

        val apkAssets = root.array("assets").mapNotNull { item ->
            val obj = item as? JsonObjectMap ?: return@mapNotNull null
            val name = obj.string("name")?.trim().orEmpty()
            val url = obj.string("browser_download_url")?.trim().orEmpty()
            val size = obj.int("size")?.toLong()?.coerceAtLeast(0L) ?: 0L
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotEmpty()) {
                ReleaseApkAsset(name = name, downloadUrl = url, sizeBytes = size)
            } else {
                null
            }
        }

        val powerPackAsset = apkAssets.firstOrNull { asset ->
            val lower = asset.name.lowercase()
            lower.contains("power") && (lower.contains("pack") || lower.contains("powerpack"))
        }
        val kairoAsset = apkAssets.firstOrNull { asset ->
            asset.name.startsWith("Kairo-v", ignoreCase = true) && !asset.name.contains("plugin", ignoreCase = true)
        } ?: apkAssets.firstOrNull { !it.name.contains("plugin", ignoreCase = true) }

        val declaredPowerPackVersion = POWER_PACK_VERSION_REGEX.find(body)?.groupValues?.getOrNull(1)
            ?.takeIf { it.isNotBlank() }
            ?: if (powerPackAsset != null) tagName.removePrefix("v").removePrefix("V").takeIf { it.isNotBlank() } else null
        val hasNewer = declaredPowerPackVersion?.let { isNewerSemver(latest = it, current = currentVersion) }
            ?: false

        return GitHubReleaseSummary(
            tagName = tagName,
            title = title,
            htmlUrl = htmlUrl,
            publishedDate = publishedDate,
            body = body,
            powerPackVersion = declaredPowerPackVersion,
            powerPackApkUrl = powerPackAsset?.downloadUrl,
            kairoApkUrl = kairoAsset?.downloadUrl,
            apkAssets = apkAssets,
            hasNewerPowerPack = hasNewer
        )
    }

    fun formatReleaseToolOutput(release: GitHubReleaseSummary, includeNotes: Boolean = true): String = buildString {
        appendLine("Latest GitHub Release: ${release.title} (${release.tagName})")
        if (release.publishedDate.isNotBlank()) {
            appendLine("Published: ${release.publishedDate}")
        }
        appendLine("Release Page: ${release.htmlUrl}")
        release.powerPackApkUrl?.let { appendLine("Power Pack APK: $it") }
        release.kairoApkUrl?.let { appendLine("Kairo APK: $it") }
        if (release.apkAssets.isNotEmpty()) {
            appendLine("All APK Downloads:")
            release.apkAssets.forEach { asset ->
                appendLine("- ${asset.name}: ${asset.downloadUrl}")
            }
        }
        if (includeNotes && release.body.isNotBlank()) {
            appendLine()
            appendLine("Release Notes:")
            append(release.body.take(1_200))
        }
    }.trim()

    fun downloadApk(
        apkUrl: String,
        cacheDir: File,
        currentVersion: String = "1.0.0",
        fileName: String = POWER_PACK_APK_NAME,
        onProgress: (Int) -> Unit = {}
    ): Result<File> = runCatching {
        val updatesDir = File(cacheDir, "updates").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetFile = File(updatesDir, safeName)
        val tempFile = File(updatesDir, "$safeName.part")

        val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Kairo-PowerPack/$currentVersion")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Download failed (HTTP $code)")
            }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            onProgress(((downloaded * 100L) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            targetFile
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            throw t
        } finally {
            conn.disconnect()
        }
    }

    fun isNewerSemver(latest: String, current: String): Boolean {
        val latestParts = parseSemverParts(latest)
        val currentParts = parseSemverParts(current)
        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun parseSemverParts(version: String): List<Int> =
        version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }
}
