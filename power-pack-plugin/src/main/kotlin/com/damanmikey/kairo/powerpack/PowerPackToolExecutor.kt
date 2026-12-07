package com.damanmikey.kairo.powerpack

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri

internal data class ToolExecutionResult(
    val success: Boolean,
    val summary: String,
    val output: String
)

/**
 * Abstraction over Android device/system operations so tool dispatch and scope enforcement
 * can be thoroughly unit tested on the JVM.
 */
internal interface PowerPackPlatformBridge {
    fun runShell(command: String, preferRoot: Boolean?): ProcessExecutionResult
    fun runPython(script: String): ProcessExecutionResult
    fun setBrightness(percent: Int?, autoMode: Boolean): ToolExecutionResult
    fun uiRead(maxItems: Int): ToolExecutionResult
    fun uiTap(text: String?, x: Float?, y: Float?): ToolExecutionResult
    fun uiSwipe(direction: String): ToolExecutionResult
    fun uiGlobal(action: String): ToolExecutionResult
    fun checkReleases(repoSlug: String, includeNotes: Boolean): ToolExecutionResult
}

internal class PowerPackToolExecutor(
    private val bridge: PowerPackPlatformBridge
) {
    fun execute(
        rawToolName: String,
        rawArgsJson: String,
        grantedScopes: Collection<String>
    ): ToolExecutionResult {
        val parsed = PowerPackToolParser.parse(rawToolName, rawArgsJson).getOrElse { err ->
            return ToolExecutionResult(
                success = false,
                summary = "Invalid tool request",
                output = err.message ?: "Invalid tool request."
            )
        }

        val missing = PowerPackToolParser.missingScopes(parsed.tool, grantedScopes)
        if (missing.isNotEmpty()) {
            val list = missing.joinToString(", ")
            return ToolExecutionResult(
                success = false,
                summary = "Missing permission scope: $list",
                output = "Kairo Power Pack tool '${parsed.tool.wireName}' requires granted scope(s): $list. Enable them in Kairo → Settings → Plugins & Extensions."
            )
        }

        return when (parsed) {
            is ParsedToolCall.Shell -> bridge.runShell(parsed.command, parsed.preferRoot).toToolResult()
            is ParsedToolCall.Python -> bridge.runPython(parsed.script).toToolResult()
            is ParsedToolCall.Brightness -> bridge.setBrightness(parsed.percent, parsed.autoMode)
            is ParsedToolCall.UiRead -> bridge.uiRead(parsed.maxItems)
            is ParsedToolCall.UiTap -> bridge.uiTap(parsed.text, parsed.x, parsed.y)
            is ParsedToolCall.UiSwipe -> bridge.uiSwipe(parsed.direction)
            is ParsedToolCall.UiGlobal -> bridge.uiGlobal(parsed.action)
            is ParsedToolCall.ReleaseCheck -> bridge.checkReleases(parsed.repoSlug, parsed.includeNotes)
        }
    }

    private fun ProcessExecutionResult.toToolResult(): ToolExecutionResult =
        ToolExecutionResult(success = success, summary = summary, output = output)
}

internal class AndroidPowerPackBridge(
    private val context: Context
) : PowerPackPlatformBridge {

    override fun runShell(command: String, preferRoot: Boolean?): ProcessExecutionResult =
        ShellRunner.run(command = command, preferRoot = preferRoot)

    override fun runPython(script: String): ProcessExecutionResult =
        NativePythonRunner.run(script = script, cacheDir = context.cacheDir)

    override fun setBrightness(percent: Int?, autoMode: Boolean): ToolExecutionResult {
        if (!Settings.System.canWrite(context)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                "package:${context.packageName}".toUri()
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching { context.startActivity(intent) }.isSuccess
            return ToolExecutionResult(
                success = false,
                summary = "Modify System Settings permission needed",
                output = if (launched) {
                    "Opened Android Modify System Settings for Kairo Power Pack. Toggle 'Allow modify system settings' on, then retry."
                } else {
                    "Grant 'Modify system settings' inside Kairo Power Pack settings, then retry."
                }
            )
        }

        return runCatching {
            if (autoMode) {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                )
                ToolExecutionResult(
                    success = true,
                    summary = "Enabled adaptive brightness",
                    output = "Switched screen brightness mode to automatic."
                )
            } else {
                val clamped = (percent ?: 50).coerceIn(5, 100)
                val value = ((clamped * 255) / 100).coerceIn(1, 255)
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    value
                )
                ToolExecutionResult(
                    success = true,
                    summary = "Set brightness to $clamped%",
                    output = "Screen brightness set to $clamped% ($value/255)."
                )
            }
        }.getOrElse { err ->
            ToolExecutionResult(
                success = false,
                summary = "Brightness update failed",
                output = err.localizedMessage ?: "Failed to update screen brightness."
            )
        }
    }

    override fun uiRead(maxItems: Int): ToolExecutionResult {
        val svc = PowerAccessibilityService.instance ?: return accessibilityDisabledResult()
        val elements = svc.readScreenElements(maxItems)
        return ToolExecutionResult(
            success = true,
            summary = "Read active screen",
            output = elements
        )
    }

    override fun uiTap(text: String?, x: Float?, y: Float?): ToolExecutionResult {
        val svc = PowerAccessibilityService.instance ?: return accessibilityDisabledResult()
        val ok = when {
            !text.isNullOrBlank() -> svc.tapByText(text)
            x != null && y != null -> svc.tapCoordinates(x, y)
            else -> false
        }
        val target = if (!text.isNullOrBlank()) "\"$text\"" else "(${x?.toInt()}, ${y?.toInt()})"
        return ToolExecutionResult(
            success = ok,
            summary = if (ok) "Tapped $target" else "Could not tap $target",
            output = if (ok) "Successfully tapped $target." else "Element $target was not found or could not be tapped."
        )
    }

    override fun uiSwipe(direction: String): ToolExecutionResult {
        val svc = PowerAccessibilityService.instance ?: return accessibilityDisabledResult()
        val ok = svc.swipeDirection(direction)
        return ToolExecutionResult(
            success = ok,
            summary = if (ok) "Swiped $direction" else "Swipe failed ($direction)",
            output = if (ok) "Performed $direction swipe." else "Could not perform $direction swipe."
        )
    }

    override fun uiGlobal(action: String): ToolExecutionResult {
        val svc = PowerAccessibilityService.instance ?: return accessibilityDisabledResult()
        val ok = svc.performGlobal(action)
        return ToolExecutionResult(
            success = ok,
            summary = if (ok) "Performed $action" else "Global action failed ($action)",
            output = if (ok) "Performed global navigation action: $action." else "Failed to perform global action '$action'."
        )
    }

    override fun checkReleases(repoSlug: String, includeNotes: Boolean): ToolExecutionResult {
        val currentVersion = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
        return GitHubReleaseClient.fetchLatestRelease(repoSlug = repoSlug, currentVersion = currentVersion).fold(
            onSuccess = { release ->
                val link = release.powerPackApkUrl ?: release.htmlUrl
                ToolExecutionResult(
                    success = true,
                    summary = "Latest release: ${release.tagName}",
                    output = "${GitHubReleaseClient.formatReleaseToolOutput(release, includeNotes)}\n\nDirect Link: $link"
                )
            },
            onFailure = { err ->
                ToolExecutionResult(
                    success = false,
                    summary = "Release check unavailable",
                    output = "${err.localizedMessage ?: "Failed to fetch GitHub release."}\nReleases page: ${GitHubReleaseClient.RELEASES_HTML_URL}"
                )
            }
        )
    }

    private fun accessibilityDisabledResult(): ToolExecutionResult = ToolExecutionResult(
        success = false,
        summary = "Power Pack UI Automation disabled",
        output = "Enable 'Kairo Power Pack UI Automation' in Android Accessibility settings (or tap Open / Configure on Kairo Power Pack) first."
    )
}
