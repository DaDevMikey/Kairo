package com.damanmikey.kairo.powerpack

import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal enum class ShizukuStatus {
    UNAVAILABLE,
    NEEDS_PERMISSION,
    READY
}

internal object ShizukuBridge {
    const val REQUEST_CODE = 4201

    fun status(): ShizukuStatus {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return ShizukuStatus.UNAVAILABLE
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return if (granted) ShizukuStatus.READY else ShizukuStatus.NEEDS_PERMISSION
    }

    fun isReady(): Boolean = status() == ShizukuStatus.READY

    fun getUid(): Int? = if (status() != ShizukuStatus.UNAVAILABLE) {
        runCatching { Shizuku.getUid() }.getOrNull()
    } else {
        null
    }

    fun requestPermission() {
        runCatching {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        }
    }

    fun runCommand(
        command: String,
        timeoutMs: Long = BoundedProcessExecutor.DEFAULT_TIMEOUT_MS
    ): ProcessExecutionResult {
        if (!isReady()) {
            return ProcessExecutionResult(false, "Shizuku not ready", "Shizuku permission is not granted or binder is unavailable.")
        }
        return runCatching {
            val binder = Shizuku.getBinder()
                ?: return ProcessExecutionResult(false, "Shizuku binder missing", "Shizuku binder is null.")
            val service = IShizukuService.Stub.asInterface(binder)
            val remote = service.newProcess(arrayOf("sh", "-c", command), null, null)

            val captured = StringBuilder()
            val truncated = AtomicBoolean(false)
            val readerThread = Thread({
                runCatching {
                    ParcelFileDescriptor.AutoCloseInputStream(remote.inputStream).bufferedReader().use { reader ->
                        val buf = CharArray(1024)
                        while (true) {
                            val read = reader.read(buf)
                            if (read == -1) break
                            val remaining = BoundedProcessExecutor.MAX_OUTPUT_CHARS - captured.length
                            if (remaining > 0) captured.append(buf, 0, minOf(read, remaining))
                            if (captured.length >= BoundedProcessExecutor.MAX_OUTPUT_CHARS && read > remaining) {
                                truncated.set(true)
                            }
                        }
                    }
                }
            }, "PowerPack-ShizukuReader").apply {
                isDaemon = true
                start()
            }

            val exitCodeHolder = AtomicInteger(-1)
            val waitThread = Thread({
                runCatching { exitCodeHolder.set(remote.waitFor()) }
            }, "PowerPack-ShizukuWait").apply {
                isDaemon = true
                start()
            }
            waitThread.join(timeoutMs)
            if (waitThread.isAlive) {
                runCatching { remote.destroy() }
                readerThread.join(250)
                val partial = captured.toString().trim()
                val suffix = if (partial.isNotEmpty()) "\n\nPartial output:\n$partial" else ""
                return ProcessExecutionResult(
                    success = false,
                    summary = "Shizuku command timed out (${timeoutMs / 1000}s)",
                    output = "Shizuku command timed out after ${timeoutMs}ms.$suffix",
                    timedOut = true,
                    exitCode = null
                )
            }

            readerThread.join(500)
            val exitCode = exitCodeHolder.get()
            val body = captured.toString().trim().let {
                if (truncated.get()) "$it\n…(output truncated)" else it
            }.ifEmpty { "(no output)" }

            ProcessExecutionResult(
                success = exitCode == 0,
                summary = "Ran Shizuku command (exit $exitCode)",
                output = "Exit $exitCode (shizuku):\n$body",
                timedOut = false,
                exitCode = exitCode
            )
        }.getOrElse { err ->
            ProcessExecutionResult(
                success = false,
                summary = "Shizuku command failed",
                output = err.localizedMessage ?: err.javaClass.simpleName
            )
        }
    }
}
