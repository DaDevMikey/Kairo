package com.damanmikey.kairo.powerpack

/**
 * Wire contract matching Kairo's `PluginToolBridge` and typed argument/scope parsing for Power Pack tools.
 */
internal object PowerPackProtocol {
    const val MSG_EXECUTE_TOOL = 1001
    const val MSG_TOOL_RESULT = 1002
    const val MSG_GET_SETTINGS_SCHEMA = 1003
    const val MSG_SETTINGS_SCHEMA = 1004
    const val MSG_RUN_SETTING_ACTION = 1005
    const val MSG_SETTING_ACTION_RESULT = 1006

    const val EXTRA_TOOL_NAME = "tool"
    const val EXTRA_ARGS_JSON = "args_json"
    const val EXTRA_GRANTED_SCOPES = "granted_scopes"

    const val EXTRA_SETTINGS_JSON = "settings_json"
    const val EXTRA_SETTING_KEY = "setting_key"
    const val EXTRA_SETTING_CHECKED = "setting_checked"

    const val EXTRA_RESULT_SUCCESS = "success"
    const val EXTRA_RESULT_SUMMARY = "summary"
    const val EXTRA_RESULT_OUTPUT = "output"
    const val EXTRA_OPEN_SETTINGS_ACTION = "open_settings_action"
    const val EXTRA_OPEN_SETTINGS_URI = "open_settings_uri"

    const val SCOPE_READ_DEVICE = "read_device"
    const val SCOPE_INTERNET = "internet"
    const val SCOPE_UI_ACTIONS = "ui_actions"

    val VALID_SWIPE_DIRECTIONS: Set<String> = setOf("up", "down", "left", "right")
    val VALID_GLOBAL_ACTIONS: Set<String> = setOf("back", "home", "recents", "notifications", "quick_settings")
}

internal enum class PowerPackTool(
    val wireName: String,
    val requiredScopes: Set<String>,
    val title: String,
    val description: String,
    val argsSchemaHint: String
) {
    POWER_SHELL(
        wireName = "power_shell",
        requiredScopes = setOf(PowerPackProtocol.SCOPE_UI_ACTIONS),
        title = "Shell & Root Runner",
        description = "Run sh or su shell command (4s timeout)",
        argsSchemaHint = "{\"command\":\"string\"}"
    ),
    POWER_PYTHON(
        wireName = "power_python",
        requiredScopes = setOf(PowerPackProtocol.SCOPE_READ_DEVICE),
        title = "Native Python 3",
        description = "Run native Termux/system python3 script (4s timeout)",
        argsSchemaHint = "{\"script\":\"python code\"}"
    ),
    POWER_BRIGHTNESS(
        wireName = "power_brightness",
        requiredScopes = setOf(PowerPackProtocol.SCOPE_UI_ACTIONS),
        title = "Screen Brightness",
        description = "Adjust screen brightness 5-100% via WRITE_SETTINGS",
        argsSchemaHint = "{\"percent\":50}"
    ),
    POWER_UI_READ(
        wireName = "power_ui_read",
        requiredScopes = setOf(PowerPackProtocol.SCOPE_READ_DEVICE),
        title = "Read Screen UI",
        description = "Read visible text and clickable elements on screen",
        argsSchemaHint = "{}"
    ),
    POWER_UI_TAP(
        wireName = "power_ui_tap",
        requiredScopes = setOf(PowerPackProtocol.SCOPE_UI_ACTIONS),
        title = "Tap UI Element",
        description = "Tap UI element by text or coordinates",
        argsSchemaHint = "{\"text\":\"button text\",\"x\":0,\"y\":0}"
    ),
    POWER_UI_SWIPE(
        wireName = "power_ui_swipe",
        requiredScopes = setOf(PowerPackProtocol.SCOPE_UI_ACTIONS),
        title = "Swipe Screen",
        description = "Swipe current screen (up|down|left|right)",
        argsSchemaHint = "{\"direction\":\"up|down|left|right\"}"
    ),
    POWER_UI_GLOBAL(
        wireName = "power_ui_global",
        requiredScopes = setOf(PowerPackProtocol.SCOPE_UI_ACTIONS),
        title = "Global Navigation",
        description = "Perform global navigation action (back|home|recents|notifications|quick_settings)",
        argsSchemaHint = "{\"action\":\"back|home|recents|notifications|quick_settings\"}"
    ),
    POWER_RELEASE_CHECK(
        wireName = "power_release_check",
        requiredScopes = setOf(PowerPackProtocol.SCOPE_INTERNET),
        title = "GitHub Release Check",
        description = "Fetch latest GitHub release and direct APK/release links",
        argsSchemaHint = "{}"
    );

    companion object {
        fun resolve(rawToolName: String): PowerPackTool? {
            val clean = rawToolName.trim().lowercase().removePrefix("plugin_")
            return entries.firstOrNull { it.wireName == clean }
        }
    }
}

internal sealed interface ParsedToolCall {
    val tool: PowerPackTool

    data class Shell(val command: String, val preferRoot: Boolean? = null) : ParsedToolCall {
        override val tool = PowerPackTool.POWER_SHELL
    }

    data class Python(val script: String) : ParsedToolCall {
        override val tool = PowerPackTool.POWER_PYTHON
    }

    data class Brightness(val percent: Int?, val autoMode: Boolean = false) : ParsedToolCall {
        override val tool = PowerPackTool.POWER_BRIGHTNESS
    }

    data class UiRead(val maxItems: Int = 45) : ParsedToolCall {
        override val tool = PowerPackTool.POWER_UI_READ
    }

    data class UiTap(val text: String?, val x: Float?, val y: Float?) : ParsedToolCall {
        override val tool = PowerPackTool.POWER_UI_TAP
    }

    data class UiSwipe(val direction: String) : ParsedToolCall {
        override val tool = PowerPackTool.POWER_UI_SWIPE
    }

    data class UiGlobal(val action: String) : ParsedToolCall {
        override val tool = PowerPackTool.POWER_UI_GLOBAL
    }

    data class ReleaseCheck(
        val repoSlug: String = GitHubReleaseClient.DEFAULT_REPO,
        val includeNotes: Boolean = true
    ) : ParsedToolCall {
        override val tool = PowerPackTool.POWER_RELEASE_CHECK
    }
}

internal object PowerPackToolParser {
    fun missingScopes(tool: PowerPackTool, grantedScopes: Collection<String>): List<String> {
        val normalized = grantedScopes.map { it.trim().lowercase() }.toSet()
        return tool.requiredScopes.filter { it !in normalized }.sorted()
    }

    fun parse(rawToolName: String, rawArgsJson: String): Result<ParsedToolCall> = runCatching {
        val tool = PowerPackTool.resolve(rawToolName)
            ?: throw IllegalArgumentException("Unknown Power Pack tool: '$rawToolName'.")
        val args = SimpleJson.parseObject(rawArgsJson)
        when (tool) {
            PowerPackTool.POWER_SHELL -> parseShell(args)
            PowerPackTool.POWER_PYTHON -> parsePython(args)
            PowerPackTool.POWER_BRIGHTNESS -> parseBrightness(args)
            PowerPackTool.POWER_UI_READ -> parseUiRead(args)
            PowerPackTool.POWER_UI_TAP -> parseUiTap(args)
            PowerPackTool.POWER_UI_SWIPE -> parseUiSwipe(args)
            PowerPackTool.POWER_UI_GLOBAL -> parseUiGlobal(args)
            PowerPackTool.POWER_RELEASE_CHECK -> parseReleaseCheck(args)
        }
    }

    private fun parseShell(args: JsonObjectMap): ParsedToolCall.Shell {
        val command = (args.string("command") ?: args.string("cmd")).orEmpty().trim()
        require(command.isNotEmpty()) { "Missing 'command' argument for power_shell." }
        val preferRoot = args.boolean("use_root") ?: args.boolean("root")
        return ParsedToolCall.Shell(command = command, preferRoot = preferRoot)
    }

    private fun parsePython(args: JsonObjectMap): ParsedToolCall.Python {
        val script = (args.string("script") ?: args.string("code")).orEmpty().trim()
        require(script.isNotEmpty()) { "Missing 'script' argument for power_python." }
        return ParsedToolCall.Python(script = script)
    }

    private fun parseBrightness(args: JsonObjectMap): ParsedToolCall.Brightness {
        val mode = args.string("mode")?.trim()?.lowercase()
        val autoMode = (args.boolean("auto") == true) || mode == "auto" || mode == "automatic"
        if (autoMode) {
            return ParsedToolCall.Brightness(percent = null, autoMode = true)
        }
        val rawPercent = args.int("percent")
            ?: args.int("brightness")
            ?: args.int("level")
            ?: throw IllegalArgumentException("Missing 'percent' (5-100) for power_brightness.")
        return ParsedToolCall.Brightness(percent = rawPercent.coerceIn(5, 100), autoMode = false)
    }

    private fun parseUiRead(args: JsonObjectMap): ParsedToolCall.UiRead {
        val maxItems = (args.int("max_items") ?: 45).coerceIn(1, 120)
        return ParsedToolCall.UiRead(maxItems = maxItems)
    }

    private fun parseUiTap(args: JsonObjectMap): ParsedToolCall.UiTap {
        val text = (args.string("text") ?: args.string("label"))?.trim()?.takeIf { it.isNotEmpty() }
        if (text != null) {
            return ParsedToolCall.UiTap(text = text, x = null, y = null)
        }
        val x = args.float("x")
        val y = args.float("y")
        require(x != null && y != null && x.isFinite() && y.isFinite() && x >= 0f && y >= 0f) {
            "Provide either non-empty 'text' or valid non-negative 'x' and 'y' coordinates for power_ui_tap."
        }
        return ParsedToolCall.UiTap(text = null, x = x, y = y)
    }

    private fun parseUiSwipe(args: JsonObjectMap): ParsedToolCall.UiSwipe {
        val direction = (args.string("direction") ?: args.string("dir")).orEmpty().trim().lowercase()
        require(direction in PowerPackProtocol.VALID_SWIPE_DIRECTIONS) {
            "Invalid swipe direction '$direction'. Use up, down, left, or right."
        }
        return ParsedToolCall.UiSwipe(direction = direction)
    }

    private fun parseUiGlobal(args: JsonObjectMap): ParsedToolCall.UiGlobal {
        val raw = (args.string("action") ?: args.string("name")).orEmpty().trim().lowercase()
        val normalized = when (raw) {
            "recent", "overview" -> "recents"
            "notification" -> "notifications"
            "quicksettings", "quick-settings" -> "quick_settings"
            else -> raw
        }
        require(normalized in PowerPackProtocol.VALID_GLOBAL_ACTIONS) {
            "Unknown global action '$raw'. Use back, home, recents, notifications, or quick_settings."
        }
        return ParsedToolCall.UiGlobal(action = normalized)
    }

    private fun parseReleaseCheck(args: JsonObjectMap): ParsedToolCall.ReleaseCheck {
        val repo = args.string("repo")?.trim()?.takeIf { it.isNotEmpty() } ?: GitHubReleaseClient.DEFAULT_REPO
        require(GitHubReleaseClient.isValidRepoSlug(repo)) {
            "Invalid GitHub repo slug '$repo'. Expected 'owner/repo'."
        }
        val includeNotes = args.boolean("include_notes") ?: true
        return ParsedToolCall.ReleaseCheck(repoSlug = repo, includeNotes = includeNotes)
    }
}
