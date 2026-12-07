package com.kairo.agent.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.kairo.agent.data.KairoPlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class PluginUpdateInfo(
    val packageName: String,
    val pluginName: String,
    val currentVersion: String,
    val latestVersion: String,
    val apkUrl: String,
    val releaseUrl: String
)

data class GitHubReleaseNote(
    val tagName: String,
    val title: String,
    val body: String,
    val publishedDate: String,
    val htmlUrl: String,
    val apkUrl: String?
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val releaseUrl: String,
        val apkUrl: String?,
        val releaseNotes: String
    ) : UpdateCheckResult

    data class UpToDate(
        val currentVersion: String,
        val latestNotes: String = ""
    ) : UpdateCheckResult

    data class Unavailable(val reason: String) : UpdateCheckResult
}

/**
 * Fetches releases and release notes directly from GitHub Releases.
 */
class UpdateChecker(private val context: Context) {

    fun currentVersionName(): String {
        return runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pkgInfo.versionName ?: "1.0"
        }.getOrElse { "1.0" }
    }

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val current = currentVersionName()
        runCatching {
            val conn = openGet(LATEST_RELEASE_API, current)
            val code = conn.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.Unavailable("No public release found yet (repo may be private).")
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Unavailable("GitHub returned HTTP $code")
            }

            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val parsed = parseReleaseJson(json)

            if (isNewerVersion(latest = parsed.tagName, current = current)) {
                UpdateCheckResult.UpdateAvailable(
                    currentVersion = current,
                    latestVersion = parsed.tagName,
                    releaseUrl = parsed.htmlUrl,
                    apkUrl = parsed.apkUrl,
                    releaseNotes = parsed.body
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersion = current, latestNotes = parsed.body)
            }
        }.getOrElse { error ->
            UpdateCheckResult.Unavailable(error.localizedMessage ?: "Update check failed")
        }
    }

    suspend fun fetchReleaseNotes(): Result<List<GitHubReleaseNote>> = withContext(Dispatchers.IO) {
        val current = currentVersionName()
        runCatching {
            val conn = openGet(RELEASES_LIST_API, current)
            val code = conn.responseCode
            if (code !in 200..299) {
                error(if (code == 404) "No public releases visible yet (repo may be private)." else "GitHub returned HTTP $code")
            }
            val array = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
            buildList {
                for (i in 0 until array.length()) {
                    add(parseReleaseJson(array.getJSONObject(i)))
                }
            }
        }
    }

    private fun openGet(url: String, currentVersion: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Kairo-Android/$currentVersion")
        }

    private fun parseReleaseJson(json: JSONObject): GitHubReleaseNote {
        val tagName = json.optString("tag_name").trim()
        val title = json.optString("name").ifBlank { tagName }
        val htmlUrl = json.optString("html_url").ifBlank { RELEASES_PAGE_URL }
        val body = json.optString("body").trim()
        val published = json.optString("published_at").take(10)

        var apkUrl: String? = null
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            val apkAssets = buildList {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        add(name to asset.optString("browser_download_url"))
                    }
                }
            }
            apkUrl = (
                apkAssets.firstOrNull { (name, _) ->
                    name.startsWith("Kairo-v", ignoreCase = true) && !name.contains("plugin", ignoreCase = true)
                }
                    ?: apkAssets.firstOrNull { (name, _) -> !name.contains("plugin", ignoreCase = true) }
                    ?: apkAssets.firstOrNull()
                )?.second
        }

        return GitHubReleaseNote(
            tagName = tagName,
            title = title,
            body = body,
            publishedDate = published,
            htmlUrl = htmlUrl,
            apkUrl = apkUrl
        )
    }

    suspend fun checkPluginUpdates(plugins: List<KairoPlugin>): List<PluginUpdateInfo> = withContext(Dispatchers.IO) {
        if (plugins.isEmpty()) return@withContext emptyList()
        val current = currentVersionName()
        val officialReleaseJson = runCatching {
            val conn = openGet(LATEST_RELEASE_API, current)
            if (conn.responseCode in 200..299) {
                JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            } else null
        }.getOrNull()

        plugins.mapNotNull { plugin ->
            if (!plugin.updateUrl.isNullOrBlank()) {
                checkCustomPluginUpdate(plugin, current)
            } else if (officialReleaseJson != null) {
                checkOfficialPluginUpdate(plugin, officialReleaseJson)
            } else null
        }
    }

    private fun checkOfficialPluginUpdate(plugin: KairoPlugin, releaseJson: JSONObject): PluginUpdateInfo? {
        val assetPrefix = when (plugin.packageName) {
            "com.kairo.plugin.oneui" -> "Kairo-OneUI-Theme-Plugin"
            "com.kairo.plugin.zh", "com.kairo.plugin.lang.zh" -> "Kairo-Chinese-Lang-Plugin"
            else -> return null
        }
        val assets = releaseJson.optJSONArray("assets") ?: return null
        var apkUrl: String? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            if (name.startsWith(assetPrefix, ignoreCase = true) && name.endsWith(".apk", ignoreCase = true)) {
                apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                break
            }
        }
        if (apkUrl == null) return null

        val body = releaseJson.optString("body")
        val releaseTag = releaseJson.optString("tag_name").ifBlank { "1.0.0" }
        val htmlUrl = releaseJson.optString("html_url").ifBlank { RELEASES_PAGE_URL }

        val pluginVersionRegex = when (plugin.packageName) {
            "com.kairo.plugin.oneui" -> Regex("""One\s*UI[^v\n]*v([0-9]+\.[0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
            "com.kairo.plugin.zh", "com.kairo.plugin.lang.zh" -> Regex("""Chinese[^v\n]*v([0-9]+\.[0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
            else -> null
        }
        val latestVersion = pluginVersionRegex?.find(body)?.groupValues?.getOrNull(1)
            ?: releaseTag.removePrefix("v").removePrefix("V")

        return if (isNewerVersion(latest = latestVersion, current = plugin.versionName)) {
            PluginUpdateInfo(
                packageName = plugin.packageName,
                pluginName = plugin.name,
                currentVersion = plugin.versionName,
                latestVersion = latestVersion,
                apkUrl = apkUrl,
                releaseUrl = htmlUrl
            )
        } else null
    }

    private fun checkCustomPluginUpdate(plugin: KairoPlugin, appVersion: String): PluginUpdateInfo? = runCatching {
        val url = plugin.updateUrl ?: return@runCatching null
        val conn = openGet(url, appVersion)
        if (conn.responseCode !in 200..299) return@runCatching null
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val latest = json.optString("tag_name").ifBlank { json.optString("version") }.trim()
        if (latest.isBlank()) return@runCatching null

        var apkUrl = json.optString("apkUrl").ifBlank { json.optString("apk_url") }.trim()
        if (apkUrl.isBlank()) {
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        break
                    }
                }
            }
        }
        if (apkUrl.isBlank()) return@runCatching null
        val releaseUrl = json.optString("html_url").ifBlank { url }
        if (isNewerVersion(latest = latest, current = plugin.versionName)) {
            PluginUpdateInfo(
                packageName = plugin.packageName,
                pluginName = plugin.name,
                currentVersion = plugin.versionName,
                latestVersion = latest.removePrefix("v").removePrefix("V"),
                apkUrl = apkUrl,
                releaseUrl = releaseUrl
            )
        } else null
    }.getOrNull()

    suspend fun downloadApkFile(
        apkUrl: String,
        fileName: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val targetFile = File(updatesDir, safeName)
            val tempFile = File(updatesDir, "$safeName.part")

            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12000
                readTimeout = 20000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Kairo-Android/${currentVersionName()}")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("Download failed (HTTP $code)")
                }
                val totalBytes = conn.contentLengthLong
                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, totalBytes)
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
    }

    fun launchApkInstaller(targetFile: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
    }

    suspend fun downloadAndInstallApk(
        apkUrl: String,
        fileName: String,
        onProgress: (Int) -> Unit = {}
    ): Result<Unit> {
        val fileRes = downloadApkFile(apkUrl, fileName) { downloaded, total ->
            if (total > 0) {
                onProgress(((downloaded * 100L) / total).toInt().coerceIn(0, 100))
            }
        }
        return fileRes.fold(
            onSuccess = { file ->
                withContext(Dispatchers.Main) {
                    launchApkInstaller(file)
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    internal fun isNewerVersion(latest: String, current: String): Boolean =
        isNewerSemver(latest, current)

    companion object {
        const val LATEST_RELEASE_API = "https://api.github.com/repos/DaDevMikey/Kairo/releases/latest"
        const val RELEASES_LIST_API = "https://api.github.com/repos/DaDevMikey/Kairo/releases?per_page=8"
        const val RELEASES_PAGE_URL = "https://github.com/DaDevMikey/Kairo/releases"
    }
}

internal fun isNewerSemver(latest: String, current: String): Boolean {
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
    version.trim().removePrefix("v").removePrefix("V")
        .substringBefore('-')
        .split('.')
        .map { it.toIntOrNull() ?: 0 }
