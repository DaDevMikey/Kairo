package com.damanmikey.kairo.powerpack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProcessAndExecutorTest {

    @Test
    fun `shell runner executes command and enforces timeout cleanly`() {
        assertEquals(4_000L, BoundedProcessExecutor.DEFAULT_TIMEOUT_MS)

        val ok = ShellRunner.run("echo power_pack_ok", preferRoot = false)
        assertTrue(ok.success)
        assertEquals(0, ok.exitCode)
        assertTrue(ok.output.contains("power_pack_ok"))

        val fail = ShellRunner.run("exit 5", preferRoot = false)
        assertFalse(fail.success)
        assertEquals(5, fail.exitCode)

        val timedOut = ShellRunner.run("sleep 5", preferRoot = false, timeoutMs = 250L)
        assertFalse(timedOut.success)
        assertTrue(timedOut.timedOut)
    }

    @Test
    fun `native python runner fails cleanly when binary missing and runs when available`() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "power_pack_test_py")
        val missing = NativePythonRunner.run(
            script = "print(1 + 1)",
            cacheDir = tempDir,
            candidates = listOf("/nonexistent/bin/python3")
        )
        assertFalse(missing.success)
        assertTrue(missing.output.contains("No executable native python3 binary found"))

        if (NativePythonRunner.findPythonBinary() != null) {
            val real = NativePythonRunner.run("print(6 * 7)", cacheDir = tempDir)
            assertTrue(real.success)
            assertTrue(real.output.contains("42"))
        }
    }

    @Test
    fun `tool executor blocks missing scopes and routes authorized calls to platform bridge`() {
        val calls = mutableListOf<String>()
        val fakeBridge = object : PowerPackPlatformBridge {
            override fun runShell(command: String, preferRoot: Boolean?): ProcessExecutionResult {
                calls.add("shell:$command")
                return ProcessExecutionResult(true, "Ran sh", "ok", exitCode = 0)
            }

            override fun runPython(script: String): ProcessExecutionResult {
                calls.add("python:$script")
                return ProcessExecutionResult(true, "Ran py", "42", exitCode = 0)
            }

            override fun setBrightness(percent: Int?, autoMode: Boolean): ToolExecutionResult {
                calls.add("brightness:$percent:$autoMode")
                return ToolExecutionResult(true, "Brightness $percent%", "done")
            }

            override fun uiRead(maxItems: Int): ToolExecutionResult {
                calls.add("ui_read:$maxItems")
                return ToolExecutionResult(true, "Read", "[text] OK")
            }

            override fun uiTap(text: String?, x: Float?, y: Float?): ToolExecutionResult {
                calls.add("ui_tap:$text:$x:$y")
                return ToolExecutionResult(true, "Tapped", "done")
            }

            override fun uiSwipe(direction: String): ToolExecutionResult {
                calls.add("ui_swipe:$direction")
                return ToolExecutionResult(true, "Swiped", "done")
            }

            override fun uiGlobal(action: String): ToolExecutionResult {
                calls.add("ui_global:$action")
                return ToolExecutionResult(true, "Global", "done")
            }

            override fun checkReleases(repoSlug: String, includeNotes: Boolean): ToolExecutionResult {
                calls.add("release:$repoSlug:$includeNotes")
                return ToolExecutionResult(true, "Latest", "https://github.com/DaDevMikey/Kairo/releases/latest")
            }
        }

        val executor = PowerPackToolExecutor(fakeBridge)

        // Missing internet scope should block power_release_check before touching bridge
        val blocked = executor.execute("power_release_check", "{}", listOf("read_device", "ui_actions"))
        assertFalse(blocked.success)
        assertTrue(blocked.summary.contains("internet"))
        assertTrue(calls.isEmpty())

        // Granted scopes dispatch cleanly
        val allScopes = listOf("read_device", "internet", "ui_actions")
        assertTrue(executor.execute("power_brightness", """{"percent":85}""", allScopes).success)
        assertTrue(executor.execute("power_ui_tap", """{"text":"Save"}""", allScopes).success)
        assertTrue(executor.execute("power_release_check", "{}", allScopes).success)
        assertEquals(
            listOf("brightness:85:false", "ui_tap:Save:null:null", "release:DaDevMikey/Kairo:true"),
            calls
        )
    }
}
