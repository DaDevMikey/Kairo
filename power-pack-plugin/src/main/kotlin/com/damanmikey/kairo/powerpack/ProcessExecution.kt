package com.damanmikey.kairo.powerpack

import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal data class ProcessExecutionResult(
    val success: Boolean,
    val summary: String,
    val output: String,
    val timedOut: Boolean = false,
    val exitCode: Int? = null
)

/**
 * Shared bounded subprocess executor with asynchronous stream draining so hanging commands
 * terminate reliably at the 4s timeout instead of blocking on `readText()`.
 */
internal object BoundedProcessExecutor {
    const val DEFAULT_TIMEOUT_MS = 4_000L
    const val MAX_OUTPUT_CHARS = 4_000

    fun run(
        command: List<String>,
        label: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        environment: Map<String, String> = emptyMap()
    ): ProcessExecutionResult {
        return runCatching {
            val builder = ProcessBuilder(command).redirectErrorStream(true)
            if (environment.isNotEmpty()) {
                builder.environment().putAll(environment)
            }
            val process = builder.start()
            val captured = StringBuilder()
            val truncated = AtomicBoolean(false)
            val readerThread = Thread({
                drainStream(process.inputStream, captured, truncated)
            }, "PowerPack-ProcReader").apply {
                isDaemon = true
                start()
            }

            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                readerThread.join(250)
                val partial = captured.toString().trim()
                val suffix = if (partial.isNotEmpty()) "\n\nPartial output:\n$partial" else ""
                return ProcessExecutionResult(
                    success = false,
                    summary = "$label timed out (${timeoutMs / 1000}s)",
                    output = "$label timed out after ${timeoutMs}ms and was terminated.$suffix",
                    timedOut = true,
                    exitCode = null
                )
            }

            readerThread.join(500)
            val exitCode = process.exitValue()
            val body = captured.toString().trim().let {
                if (truncated.get()) "$it\n…(output truncated)" else it
            }.ifEmpty { "(no output)" }

            ProcessExecutionResult(
                success = exitCode == 0,
                summary = "$label (exit $exitCode)",
                output = "Exit $exitCode ($label):\n$body",
                timedOut = false,
                exitCode = exitCode
            )
        }.getOrElse { err ->
            ProcessExecutionResult(
                success = false,
                summary = "$label failed",
                output = err.localizedMessage ?: err.javaClass.simpleName
            )
        }
    }

    private fun drainStream(
        stream: InputStream,
        out: StringBuilder,
        truncated: AtomicBoolean
    ) {
        runCatching {
            stream.bufferedReader().use { reader ->
                val buf = CharArray(1024)
                while (true) {
                    val read = reader.read(buf)
                    if (read == -1) break
                    val remaining = MAX_OUTPUT_CHARS - out.length
                    if (remaining > 0) {
                        out.append(buf, 0, minOf(read, remaining))
                    }
                    if (out.length >= MAX_OUTPUT_CHARS && read > remaining) {
                        truncated.set(true)
                    }
                }
            }
        }
    }
}

internal object ShellRunner {
    private val SU_CANDIDATES = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/debug_ramdisk/su",
        "/vendor/bin/su",
        "/data/adb/ksu/bin/su",
        "/data/adb/ap/bin/su",
        "/data/adb/magisk/su"
    )

    @Volatile
    private var resolvedSuPath: String? = null

    @Volatile
    private var lastNegativeSuProbeMs: Long = 0L

    private const val NEGATIVE_SU_CACHE_TTL_MS = 15_000L

    fun isDirectRootUid(): Boolean = runCatching { android.os.Process.myUid() == 0 }.getOrDefault(false)

    private fun probeSuBinary(candidate: String): Boolean {
        if (candidate.contains('/') && !File(candidate).exists()) return false
        return runCatching {
            val probe = BoundedProcessExecutor.run(
                command = listOf(candidate, "-c", "id"),
                label = "Probe su",
                timeoutMs = 1_500L
            )
            probe.success && probe.output.contains("uid=0")
        }.getOrDefault(false)
    }

    fun hasSuBinary(suPaths: List<String> = SU_CANDIDATES): Boolean {
        if (isDirectRootUid()) return true
        resolvedSuPath?.let { cached ->
            if (probeSuBinary(cached)) return true
            resolvedSuPath = null
        }
        val nowMs = System.currentTimeMillis()
        if (lastNegativeSuProbeMs > 0L && nowMs - lastNegativeSuProbeMs < NEGATIVE_SU_CACHE_TTL_MS) {
            return false
        }
        val pathEnv = System.getenv("PATH").orEmpty()
        val pathCandidates = pathEnv.split(':')
            .filter { it.isNotBlank() }
            .map { "${it.trimEnd('/')}/su" }
        val allCandidates = (suPaths + pathCandidates + "su").distinct()
        for (candidate in allCandidates) {
            if (probeSuBinary(candidate)) {
                resolvedSuPath = candidate
                lastNegativeSuProbeMs = 0L
                return true
            }
        }
        lastNegativeSuProbeMs = nowMs
        return false
    }

    fun run(
        command: String,
        preferRoot: Boolean? = null,
        timeoutMs: Long = BoundedProcessExecutor.DEFAULT_TIMEOUT_MS,
        suPaths: List<String> = SU_CANDIDATES
    ): ProcessExecutionResult {
        val clean = command.trim()
        if (clean.isEmpty()) {
            return ProcessExecutionResult(false, "Empty shell command", "No shell command provided.")
        }
        val wantPrivileged = preferRoot != false
        if (wantPrivileged && isDirectRootUid()) {
            return BoundedProcessExecutor.run(
                command = listOf("sh", "-c", clean),
                label = "Ran uid0 shell command",
                timeoutMs = timeoutMs
            )
        }
        if (wantPrivileged && hasSuBinary(suPaths)) {
            val suBin = resolvedSuPath ?: "su"
            return BoundedProcessExecutor.run(
                command = listOf(suBin, "-c", clean),
                label = "Ran su command",
                timeoutMs = timeoutMs
            )
        }
        if (wantPrivileged && ShizukuBridge.isReady()) {
            return ShizukuBridge.runCommand(clean, timeoutMs = timeoutMs)
        }
        return BoundedProcessExecutor.run(
            command = listOf("sh", "-c", clean),
            label = "Ran sh command",
            timeoutMs = timeoutMs
        )
    }
}

internal object NativePythonRunner {
    private val TERMUX_BIN = listOf("", "data", "data", "com.termux", "files", "usr", "bin", "python3")
        .joinToString(File.separator)
    private val TERMUX_USER0_BIN = listOf("", "data", "user", "0", "com.termux", "files", "usr", "bin", "python3")
        .joinToString(File.separator)

    val DEFAULT_CANDIDATES = listOf(
        TERMUX_BIN,
        TERMUX_USER0_BIN,
        "/data/local/tmp/python3",
        "/system/bin/python3",
        "/system/xbin/python3",
        "/vendor/bin/python3",
        "/usr/bin/python3",
        "/usr/local/bin/python3",
        "python3"
    )

    fun findPythonBinary(candidates: List<String> = DEFAULT_CANDIDATES): String? {
        return candidates.firstOrNull { candidate ->
            if (candidate == "python3") {
                resolveOnPath("python3") != null
            } else {
                File(candidate).let { it.exists() && it.canExecute() }
            }
        }?.let { found ->
            if (found == "python3") resolveOnPath("python3") ?: "python3" else found
        }
    }

    private fun resolveOnPath(binary: String): String? = runCatching {
        val pathEnv = System.getenv("PATH").orEmpty()
        pathEnv.split(File.pathSeparatorChar)
            .filter { it.isNotBlank() }
            .map { File(it, binary) }
            .firstOrNull { it.exists() && it.canExecute() }
            ?.absolutePath
    }.getOrNull()

    fun run(
        script: String,
        cacheDir: File,
        timeoutMs: Long = BoundedProcessExecutor.DEFAULT_TIMEOUT_MS,
        candidates: List<String> = DEFAULT_CANDIDATES
    ): ProcessExecutionResult {
        val clean = script.trim()
        if (clean.isEmpty()) {
            return ProcessExecutionResult(false, "Empty Python script", "No Python script provided.")
        }
        val pythonBin = findPythonBinary(candidates)
            ?: return ProcessExecutionResult(
                success = false,
                summary = "Native python3 not found",
                output = "No executable native python3 binary found (checked Termux and system paths). Install Termux or a system python3 binary; note Android SELinux isolates private app directories on unrooted devices."
            )

        if (!cacheDir.exists()) cacheDir.mkdirs()
        val tempFile = File.createTempFile("power_pack_", ".py", cacheDir)
        return try {
            tempFile.writeText(clean)
            val env = buildTermuxEnv(pythonBin)
            BoundedProcessExecutor.run(
                command = listOf(pythonBin, tempFile.absolutePath),
                label = "Ran native python3",
                timeoutMs = timeoutMs,
                environment = env
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun buildTermuxEnv(pythonBin: String): Map<String, String> {
        if (!pythonBin.contains("com.termux")) return emptyMap()
        val usrDir = File(pythonBin).parentFile?.parentFile ?: return emptyMap()
        val libDir = File(usrDir, "lib")
        return buildMap {
            put("PYTHONHOME", usrDir.absolutePath)
            if (libDir.exists()) {
                val existing = System.getenv("LD_LIBRARY_PATH")
                put(
                    "LD_LIBRARY_PATH",
                    if (existing.isNullOrBlank()) libDir.absolutePath else "${libDir.absolutePath}:$existing"
                )
            }
        }
    }
}
