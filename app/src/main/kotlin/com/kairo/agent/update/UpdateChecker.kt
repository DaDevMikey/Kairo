package com.kairo.agent.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.kairo.agent.data.KairoPlugin
import com.kairo.agent.data.PluginManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class PluginUpdateInfo(
    val packageName: String,
    val pluginName: String,
    val currentVersion: String,
    val latestVersion: String,
    val apkUrl: String? = null,
    val releaseUrl: String,
    val releaseNotes: String = ""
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

internal data class ApkUpdateIdentity(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val currentSigners: Set<String>,
    val signingHistory: Set<String>,
    val hasMultipleSigners: Boolean
)

internal enum class ApkUpdateValidationFailure(val userMessage: String) {
    INSTALLED_PACKAGE_MISMATCH("The installed package identity changed before the update could be verified."),
    ARCHIVE_PACKAGE_MISMATCH("The downloaded APK belongs to a different app."),
    VERSION_NAME_MISMATCH("The downloaded APK version does not match the advertised update."),
    VERSION_CODE_NOT_NEWER("The downloaded APK is not newer than the installed app."),
    MISSING_SIGNERS("The APK signing identity could not be verified."),
    SIGNER_MISMATCH("The downloaded APK was signed by an incompatible signer.")
}

internal fun validateApkUpdateIdentity(
    expectedPackageName: String,
    expectedVersionName: String,
    installed: ApkUpdateIdentity,
    archive: ApkUpdateIdentity
): ApkUpdateValidationFailure? {
    if (installed.packageName != expectedPackageName) {
        return ApkUpdateValidationFailure.INSTALLED_PACKAGE_MISMATCH
    }
    if (archive.packageName != expectedPackageName) {
        return ApkUpdateValidationFailure.ARCHIVE_PACKAGE_MISMATCH
    }

    val expectedVersion = expectedVersionName.trim().removePrefix("v").removePrefix("V")
    val archiveVersion = archive.versionName.trim().removePrefix("v").removePrefix("V")
    if (expectedVersion.isBlank() || archiveVersion != expectedVersion) {
        return ApkUpdateValidationFailure.VERSION_NAME_MISMATCH
    }
    if (archive.versionCode <= installed.versionCode) {
        return ApkUpdateValidationFailure.VERSION_CODE_NOT_NEWER
    }
    if (installed.currentSigners.isEmpty() || archive.currentSigners.isEmpty()) {
        return ApkUpdateValidationFailure.MISSING_SIGNERS
    }

    val compatibleSigner = if (installed.hasMultipleSigners || archive.hasMultipleSigners) {
        installed.hasMultipleSigners &&
            archive.hasMultipleSigners &&
            archive.currentSigners == installed.currentSigners
    } else {
        archive.signingHistory.containsAll(installed.currentSigners)
    }
    return if (compatibleSigner) null else ApkUpdateValidationFailure.SIGNER_MISMATCH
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
            val parsed = try {
                val code = conn.responseCode
                when {
                    code in 200..299 -> {
                        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        parseReleaseJson(json)
                    }
                    code == 403 || code == 429 -> {
                        fetchLatestReleaseWebFallback(current)
                            ?: return@withContext UpdateCheckResult.Unavailable("GitHub API rate-limited (HTTP $code)")
                    }
                    code == 404 -> {
                        return@withContext UpdateCheckResult.Unavailable("No public release found yet (repo may be private).")
                    }
                    else -> {
                        return@withContext UpdateCheckResult.Unavailable("GitHub returned HTTP $code")
                    }
                }
            } finally {
                conn.disconnect()
            }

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
            try {
                val code = conn.responseCode
                if (code in 200..299) {
                    val array = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                    buildList {
                        for (i in 0 until array.length()) {
                            add(parseReleaseJson(array.getJSONObject(i)))
                        }
                    }
                } else if (code == 403 || code == 429) {
                    fetchReleaseNotesAtomFallback(current).ifEmpty {
                        error("GitHub returned HTTP $code")
                    }
                } else {
                    error(if (code == 404) "No public releases visible yet (repo may be private)." else "GitHub returned HTTP $code")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun fetchLatestReleaseWebFallback(currentVersion: String): GitHubReleaseNote? = runCatching {
        val conn = (URL(LATEST_RELEASE_WEB).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "Kairo-Android/$currentVersion")
        }
        val location = try {
            conn.getHeaderField("Location").orEmpty()
        } finally {
            conn.disconnect()
        }
        val tagName = location.substringAfterLast("/").trim()
            .takeIf { it.isNotBlank() && !it.equals("releases", ignoreCase = true) }
            ?: return@runCatching null
        val assetsConn = (URL("$EXPANDED_ASSETS_WEB/$tagName").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "Kairo-Android/$currentVersion")
        }
        val assetsHtml = try {
            if (assetsConn.responseCode !in 200..299) "" else assetsConn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            assetsConn.disconnect()
        }
        val apkHrefs = Regex("""href="(/DaDevMikey/Kairo/releases/download/[^"]+\.apk)"""")
            .findAll(assetsHtml)
            .map { "https://github.com${it.groupValues[1]}" }
            .toList()
        val apkUrl = apkHrefs.firstOrNull { url ->
            val name = url.substringAfterLast("/")
            name.startsWith("Kairo-v", ignoreCase = true) && !name.contains("plugin", ignoreCase = true)
        } ?: apkHrefs.firstOrNull { !it.substringAfterLast("/").contains("plugin", ignoreCase = true) }
            ?: apkHrefs.firstOrNull()
        val atomMatch = fetchReleaseNotesAtomFallback(currentVersion).firstOrNull {
            it.tagName.equals(tagName, ignoreCase = true)
        }
        GitHubReleaseNote(
            tagName = tagName,
            title = atomMatch?.title ?: "Kairo $tagName",
            body = atomMatch?.body.orEmpty(),
            publishedDate = atomMatch?.publishedDate.orEmpty(),
            htmlUrl = "$RELEASES_PAGE_URL/tag/$tagName",
            apkUrl = apkUrl
        )
    }.getOrNull()

    private fun fetchLatestReleaseJsonWebFallback(currentVersion: String): JSONObject? = runCatching {
        val latest = fetchLatestReleaseWebFallback(currentVersion) ?: return@runCatching null
        val assetsConn = (URL("$EXPANDED_ASSETS_WEB/${latest.tagName}").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "Kairo-Android/$currentVersion")
        }
        val assetsHtml = try {
            if (assetsConn.responseCode !in 200..299) "" else assetsConn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            assetsConn.disconnect()
        }
        val assetsArray = JSONArray()
        Regex("""href="(/DaDevMikey/Kairo/releases/download/[^"]+\.apk)"""")
            .findAll(assetsHtml)
            .forEach { match ->
                val url = "https://github.com${match.groupValues[1]}"
                assetsArray.put(JSONObject().apply {
                    put("name", url.substringAfterLast("/"))
                    put("browser_download_url", url)
                })
            }
        JSONObject().apply {
            put("tag_name", latest.tagName)
            put("name", latest.title)
            put("html_url", latest.htmlUrl)
            put("body", latest.body)
            put("published_at", latest.publishedDate)
            put("assets", assetsArray)
        }
    }.getOrNull()

    private fun fetchReleaseNotesAtomFallback(currentVersion: String): List<GitHubReleaseNote> = runCatching {
        val atomConn = (URL(RELEASES_ATOM_WEB).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "Kairo-Android/$currentVersion")
        }
        val xml = try {
            if (atomConn.responseCode !in 200..299) return@runCatching emptyList()
            atomConn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            atomConn.disconnect()
        }
        Regex("""<entry>([\s\S]*?)</entry>""").findAll(xml).take(8).mapNotNull { entryMatch ->
            val block = entryMatch.groupValues[1]
            val href = Regex("""<link[^>]*href="([^"]+)"""").find(block)?.groupValues?.get(1).orEmpty()
            val tagName = href.substringAfterLast("/").trim()
            if (tagName.isBlank()) return@mapNotNull null
            val title = Regex("""<title[^>]*>(.*?)</title>""").find(block)?.groupValues?.get(1)
                ?.let(::decodeAtomText).orEmpty().ifBlank { tagName }
            val updated = Regex("""<updated>([^<]+)</updated>""").find(block)?.groupValues?.get(1)
                ?.take(10).orEmpty()
            val rawContent = Regex("""<content[^>]*>([\s\S]*?)</content>""").find(block)?.groupValues?.get(1).orEmpty()
            val body = decodeAtomText(rawContent)
                .replace(Regex("""<br\s*/?>|</p>|</li>|</h[1-6]>"""), "\n")
                .replace(Regex("""<li[^>]*>"""), "- ")
                .replace(Regex("""<[^>]+>"""), "")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
            GitHubReleaseNote(
                tagName = tagName,
                title = title,
                body = body,
                publishedDate = updated,
                htmlUrl = href.ifBlank { "$RELEASES_PAGE_URL/tag/$tagName" },
                apkUrl = null
            )
        }.toList()
    }.getOrDefault(emptyList())

    private fun decodeAtomText(raw: String): String =
        raw.replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")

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

    fun hasInstalledPlugins(): Boolean = PluginManager.discoverPlugins(context).isNotEmpty()

    fun notifyPluginUpdates(updates: List<PluginUpdateInfo>) {
        PluginUpdateNotifier.notifyIfPermitted(context, updates)
    }

    suspend fun checkInstalledPluginUpdates(): List<PluginUpdateInfo> {
        val installed = PluginManager.discoverPlugins(context)
        return checkPluginUpdates(installed)
    }

    suspend fun checkPluginUpdates(plugins: List<KairoPlugin>): List<PluginUpdateInfo> = withContext(Dispatchers.IO) {
        if (plugins.isEmpty()) return@withContext emptyList()
        val current = currentVersionName()
        val needsOfficialRelease = plugins.any {
            isOfficialPluginPackage(it.packageName) &&
                (it.updateUrl.isNullOrBlank() || isOfficialKairoUpdateUrl(it.updateUrl))
        }
        val officialReleaseJson = if (needsOfficialRelease) {
            runCatching {
                val conn = openGet(LATEST_RELEASE_API, current)
                try {
                    val code = conn.responseCode
                    when {
                        code in 200..299 -> JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        code == 403 || code == 429 -> fetchLatestReleaseJsonWebFallback(current)
                        else -> null
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull() ?: fetchLatestReleaseJsonWebFallback(current)
        } else null

        plugins.mapNotNull { plugin ->
            if (isOfficialPluginPackage(plugin.packageName) &&
                (plugin.updateUrl.isNullOrBlank() || isOfficialKairoUpdateUrl(plugin.updateUrl))
            ) {
                officialReleaseJson?.let {
                    parseOfficialPluginUpdate(
                        plugin = plugin,
                        releaseJson = it,
                        includeApkUrl = AppEdition.allowInAppApkDownload
                    )
                }
            } else if (!plugin.updateUrl.isNullOrBlank()) {
                checkCustomPluginUpdate(plugin, current)
            } else null
        }
    }

    private fun checkCustomPluginUpdate(plugin: KairoPlugin, appVersion: String): PluginUpdateInfo? = runCatching {
        val rawUrl = plugin.updateUrl ?: return@runCatching null
        val endpoint = resolvePluginUpdateEndpoint(rawUrl)
        val conn = openGet(endpoint, appVersion)
        val json = try {
            if (conn.responseCode !in 200..299) return@runCatching null
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
        parseCustomPluginUpdate(
            plugin = plugin,
            json = json,
            fallbackReleaseUrl = rawUrl,
            includeApkUrl = AppEdition.allowInAppApkDownload
        )
    }.getOrNull()

    suspend fun downloadApkFile(
        apkUrl: String,
        fileName: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!AppEdition.allowInAppApkDownload) {
            return@withContext Result.failure(
                UnsupportedOperationException("In-app APK downloads are disabled in this edition.")
            )
        }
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
                            currentCoroutineContext().ensureActive()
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

    private fun startApkInstallerIntent(targetFile: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
    }

    fun launchApkInstaller(
        targetFile: File,
        expectedPackageName: String,
        expectedVersionName: String
    ): Result<Unit> =
        if (!AppEdition.allowInAppApkDownload) {
            Result.failure(UnsupportedOperationException("In-app APK installation is disabled in this edition."))
        } else {
            runCatching {
                try {
                    verifyApkUpdate(targetFile, expectedPackageName, expectedVersionName)
                } catch (error: Throwable) {
                    runCatching { targetFile.delete() }
                    throw error
                }
                startApkInstallerIntent(targetFile)
            }
        }

    suspend fun downloadAndInstallApk(
        apkUrl: String,
        fileName: String,
        expectedPackageName: String,
        expectedVersionName: String,
        onProgress: (Int) -> Unit = {}
    ): Result<Unit> {
        if (!AppEdition.allowInAppApkDownload) {
            return Result.failure(UnsupportedOperationException("In-app APK downloads are disabled in this edition."))
        }
        val fileRes = downloadApkFile(apkUrl, fileName) { downloaded, total ->
            if (total > 0) {
                onProgress(((downloaded * 100L) / total).toInt().coerceIn(0, 100))
            }
        }
        return fileRes.fold(
            onSuccess = { file ->
                val verifyRes = withContext(Dispatchers.IO) {
                    runCatching {
                        try {
                            verifyApkUpdate(file, expectedPackageName, expectedVersionName)
                        } catch (error: Throwable) {
                            runCatching { file.delete() }
                            throw error
                        }
                    }
                }
                verifyRes.fold(
                    onSuccess = {
                        withContext(Dispatchers.Main) {
                            runCatching { startApkInstallerIntent(file) }
                        }
                    },
                    onFailure = { Result.failure(it) }
                )
            },
            onFailure = { Result.failure(it) }
        )
    }

    private fun verifyApkUpdate(
        targetFile: File,
        expectedPackageName: String,
        expectedVersionName: String
    ) {
        val installed = readInstalledApkIdentity(expectedPackageName)
        val archive = readArchiveApkIdentity(targetFile)
        val failure = validateApkUpdateIdentity(
            expectedPackageName = expectedPackageName,
            expectedVersionName = expectedVersionName,
            installed = installed,
            archive = archive
        )
        if (failure != null) {
            throw SecurityException(failure.userMessage)
        }
    }

    private fun readInstalledApkIdentity(packageName: String): ApkUpdateIdentity {
        val flags = signingInfoFlags()
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(flags.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, flags)
        }
        return packageInfo.toApkUpdateIdentity()
    }

    private fun readArchiveApkIdentity(targetFile: File): ApkUpdateIdentity {
        val flags = signingInfoFlags()
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageArchiveInfo(
                targetFile.absolutePath,
                PackageManager.PackageInfoFlags.of(flags.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(targetFile.absolutePath, flags)
        } ?: throw SecurityException("The downloaded file is not a valid APK.")
        return packageInfo.toApkUpdateIdentity()
    }

    private fun signingInfoFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    private fun PackageInfo.toApkUpdateIdentity(): ApkUpdateIdentity {
        val (currentSigners, signingHistory, hasMultipleSigners) =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = signingInfo
                    ?: throw SecurityException("The APK signing identity could not be read.")
                val current = info.apkContentsSigners.orEmpty()
                    .mapTo(mutableSetOf()) { signerSha256(it.toByteArray()) }
                val multiple = info.hasMultipleSigners()
                val history = if (multiple) {
                    current
                } else {
                    info.signingCertificateHistory.orEmpty()
                        .mapTo(mutableSetOf()) { signerSha256(it.toByteArray()) }
                        .ifEmpty { current }
                }
                Triple(current, history, multiple)
            } else {
                @Suppress("DEPRECATION")
                val current = signatures.orEmpty()
                    .mapTo(mutableSetOf()) { signerSha256(it.toByteArray()) }
                Triple(current, current, current.size > 1)
            }

        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            longVersionCode
        } else {
            @Suppress("DEPRECATION")
            versionCode.toLong()
        }
        return ApkUpdateIdentity(
            packageName = packageName,
            versionName = versionName.orEmpty(),
            versionCode = code,
            currentSigners = currentSigners,
            signingHistory = signingHistory,
            hasMultipleSigners = hasMultipleSigners
        )
    }

    private fun signerSha256(certificate: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(certificate)
            .joinToString("") { "%02X".format(it) }

    internal fun isNewerVersion(latest: String, current: String): Boolean =
        isNewerSemver(latest, current)

    companion object {
        /**
         * Single Play-compliance toggle backed by `BuildConfig.ALLOW_IN_APP_APK_DOWNLOAD`.
         * Flipping `ALLOW_IN_APP_APK_DOWNLOAD` to `false` in `app/build.gradle.kts` disables
         * internal APK downloads and routes plugin updates to GitHub release links or plugin activities.
         */
        val ALLOW_IN_APP_APK_DOWNLOAD: Boolean
            get() = AppEdition.allowInAppApkDownload

        const val LATEST_RELEASE_API = "https://api.github.com/repos/DaDevMikey/Kairo/releases/latest"
        const val RELEASES_LIST_API = "https://api.github.com/repos/DaDevMikey/Kairo/releases?per_page=8"
        const val LATEST_RELEASE_WEB = "https://github.com/DaDevMikey/Kairo/releases/latest"
        const val EXPANDED_ASSETS_WEB = "https://github.com/DaDevMikey/Kairo/releases/expanded_assets"
        const val RELEASES_ATOM_WEB = "https://github.com/DaDevMikey/Kairo/releases.atom"
        const val RELEASES_PAGE_URL = "https://github.com/DaDevMikey/Kairo/releases"
        const val PLUGIN_AUTO_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L
        const val PLUGIN_STARTUP_DEDUPE_MS = 60_000L
    }
}

private data class OfficialPluginReleaseSpec(
    val assetPrefix: String,
    val versionRegex: Regex
)

private val OFFICIAL_PLUGIN_SPECS = mapOf(
    "com.kairo.plugin.oneui" to OfficialPluginReleaseSpec(
        assetPrefix = "Kairo-OneUI-Theme-Plugin",
        versionRegex = Regex("""One\s*UI[^v\n]*v([0-9]+\.[0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
    ),
    "com.kairo.plugin.zh" to OfficialPluginReleaseSpec(
        assetPrefix = "Kairo-Chinese-Lang-Plugin",
        versionRegex = Regex("""Chinese[^v\n]*v([0-9]+\.[0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
    ),
    "com.kairo.plugin.lang.zh" to OfficialPluginReleaseSpec(
        assetPrefix = "Kairo-Chinese-Lang-Plugin",
        versionRegex = Regex("""Chinese[^v\n]*v([0-9]+\.[0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
    ),
    "com.damanmikey.kairo.powerpack" to OfficialPluginReleaseSpec(
        assetPrefix = "Kairo-Power-Pack-Plugin",
        versionRegex = Regex("""Power\s*Pack[^v\n]*v([0-9]+\.[0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
    )
)

internal fun isOfficialPluginPackage(packageName: String): Boolean =
    packageName in OFFICIAL_PLUGIN_SPECS

internal fun isOfficialKairoUpdateUrl(rawUrl: String?): Boolean {
    val clean = rawUrl?.trim()?.lowercase() ?: return false
    return clean.startsWith("https://api.github.com/repos/dadevmikey/kairo/") ||
        clean.startsWith("https://github.com/dadevmikey/kairo/releases")
}

internal fun resolvePluginUpdateEndpoint(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    val ghMatch = Regex("""^https?://github\.com/([^/]+)/([^/]+)/releases(?:/latest|/tag/[^/?#]+)?/?$""", RegexOption.IGNORE_CASE)
        .find(trimmed)
    return if (ghMatch != null) {
        val owner = ghMatch.groupValues[1]
        val repo = ghMatch.groupValues[2]
        "https://api.github.com/repos/$owner/$repo/releases/latest"
    } else {
        trimmed
    }
}

internal fun shouldRunBackgroundPluginCheck(
    autoCheckEnabled: Boolean,
    hasPlugins: Boolean,
    lastCheckMs: Long,
    nowMs: Long,
    minIntervalMs: Long
): Boolean {
    if (!autoCheckEnabled || !hasPlugins) return false
    if (lastCheckMs <= 0L) return true
    return (nowMs - lastCheckMs) >= minIntervalMs
}

internal fun parseOfficialPluginUpdate(
    plugin: KairoPlugin,
    releaseJson: JSONObject,
    includeApkUrl: Boolean = true
): PluginUpdateInfo? {
    val assets = releaseJson.optJSONArray("assets")
    val assetPairs = buildList {
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (name.isNotBlank() && url.isNotBlank()) {
                    add(name to url)
                }
            }
        }
    }
    return buildOfficialPluginUpdateInfo(
        plugin = plugin,
        body = releaseJson.optString("body").trim(),
        htmlUrl = releaseJson.optString("html_url").ifBlank { UpdateChecker.RELEASES_PAGE_URL },
        apkAssets = assetPairs,
        includeApkUrl = includeApkUrl
    )
}

internal fun buildOfficialPluginUpdateInfo(
    plugin: KairoPlugin,
    body: String,
    htmlUrl: String,
    apkAssets: List<Pair<String, String>>,
    includeApkUrl: Boolean = true
): PluginUpdateInfo? {
    val spec = OFFICIAL_PLUGIN_SPECS[plugin.packageName] ?: return null
    val matchedAsset = apkAssets.firstOrNull { (name, _) ->
        name.startsWith(spec.assetPrefix, ignoreCase = true) && name.endsWith(".apk", ignoreCase = true)
    }
    val matchedAssetName = matchedAsset?.first
    val matchedApkUrl = matchedAsset?.second

    val bodyVersion = spec.versionRegex.find(body)?.groupValues?.getOrNull(1)
    val assetVersion = Regex("""-v?([0-9]+\.[0-9]+(?:\.[0-9]+)?)\.apk$""", RegexOption.IGNORE_CASE)
        .find(matchedAssetName.orEmpty())
        ?.groupValues
        ?.getOrNull(1)

    val latestVersion = (bodyVersion ?: assetVersion)
        ?.trim()
        ?.removePrefix("v")
        ?.removePrefix("V")
        ?: return null

    return if (isNewerSemver(latest = latestVersion, current = plugin.versionName)) {
        PluginUpdateInfo(
            packageName = plugin.packageName,
            pluginName = plugin.name,
            currentVersion = plugin.versionName,
            latestVersion = latestVersion,
            apkUrl = if (includeApkUrl) matchedApkUrl else null,
            releaseUrl = htmlUrl.ifBlank { UpdateChecker.RELEASES_PAGE_URL },
            releaseNotes = body
        )
    } else {
        null
    }
}

internal fun parseCustomPluginUpdate(
    plugin: KairoPlugin,
    json: JSONObject,
    fallbackReleaseUrl: String,
    includeApkUrl: Boolean = true
): PluginUpdateInfo? {
    val latest = json.optString("tag_name")
        .ifBlank { json.optString("version") }
        .ifBlank { json.optString("latestVersion") }
        .trim()
    if (latest.isBlank()) return null

    var foundApkUrl = json.optString("apkUrl").ifBlank { json.optString("apk_url") }.trim()
    if (foundApkUrl.isBlank()) {
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            val apkAssets = buildList {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                        add(name to url)
                    }
                }
            }
            val pkgHint = plugin.packageName.substringAfterLast('.').lowercase()
            val nameHint = plugin.name.lowercase().replace(" ", "")
            foundApkUrl = (
                apkAssets.firstOrNull { (name, _) ->
                    val norm = name.lowercase().replace("-", "").replace("_", "")
                    (pkgHint.length >= 3 && norm.contains(pkgHint)) || (nameHint.length >= 3 && norm.contains(nameHint))
                } ?: apkAssets.firstOrNull()
                )?.second.orEmpty()
        }
    }

    val releaseUrl = json.optString("releaseUrl")
        .ifBlank { json.optString("release_url") }
        .ifBlank { json.optString("html_url") }
        .ifBlank { plugin.sourceUrl.orEmpty() }
        .ifBlank { fallbackReleaseUrl }
        .trim()
    if (releaseUrl.isBlank() && foundApkUrl.isBlank()) return null

    val cleanLatest = latest.removePrefix("v").removePrefix("V")
    val safeApkUrl = foundApkUrl.takeIf { it.startsWith("https://", ignoreCase = true) }
    return if (isNewerSemver(latest = cleanLatest, current = plugin.versionName)) {
        PluginUpdateInfo(
            packageName = plugin.packageName,
            pluginName = plugin.name,
            currentVersion = plugin.versionName,
            latestVersion = cleanLatest,
            apkUrl = if (includeApkUrl) safeApkUrl else null,
            releaseUrl = releaseUrl.ifBlank { safeApkUrl.orEmpty() },
            releaseNotes = json.optString("releaseNotes").ifBlank { json.optString("body") }.trim()
        )
    } else {
        null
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

/**
 * Tracks downloaded/opened update targets so every foreground resume verifies whether
 * the installed package version now matches the target release version.
 */
object PendingUpdateTracker {
    private const val PREFS_NAME = "kairo_pending_installs"
    private const val PREFIX_PENDING = "pending_"
    private const val PREFIX_LAST_INSTALLED = "last_installed_"

    fun recordPendingDownload(context: Context, packageName: String, targetVersion: String) {
        val clean = targetVersion.trim().removePrefix("v").removePrefix("V")
        if (packageName.isBlank() || clean.isBlank()) return
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(PREFIX_PENDING + packageName, clean)
            .apply()
    }

    fun getPendingDownloads(context: Context): Map<String, String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.all.entries
            .filter { (k, v) -> k.startsWith(PREFIX_PENDING) && v is String && v.isNotBlank() }
            .associate { (k, v) -> k.removePrefix(PREFIX_PENDING) to (v as String) }
    }

    fun getInstalledVersionName(context: Context, packageName: String): String? = runCatching {
        context.packageManager.getPackageInfo(packageName, 0).versionName
    }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }

    fun isInstalledAtLeast(context: Context, packageName: String, targetVersion: String): Boolean {
        val installed = getInstalledVersionName(context, packageName) ?: return false
        return !isNewerSemver(latest = targetVersion, current = installed)
    }

    fun markVerifiedInstalled(context: Context, packageName: String, installedVersion: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(PREFIX_PENDING + packageName)
            .putString(PREFIX_LAST_INSTALLED + packageName, installedVersion)
            .apply()
    }
}
