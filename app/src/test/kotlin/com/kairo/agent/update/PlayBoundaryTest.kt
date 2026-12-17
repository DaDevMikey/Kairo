package com.kairo.agent.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayBoundaryTest {
    @Test
    fun `play edition disables internal APK downloads and installs`() {
        assertFalse(AppEdition.allowInAppApkDownload)
        assertFalse(UpdateChecker.ALLOW_IN_APP_APK_DOWNLOAD)
    }

    @Test
    fun `play manifest omits restricted permissions and blocked services`() {
        val manifest = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).first { it.isFile }.readText()

        val forbiddenMarkers = listOf(
            "REQUEST_INSTALL_PACKAGES",
            "CALL_PHONE",
            "WRITE_SETTINGS",
            "FOREGROUND_SERVICE_DATA_SYNC",
            "FOREGROUND_SERVICE_MICROPHONE",
            "FOREGROUND_SERVICE",
            "WakeWordService",
            "BIND_ACCESSIBILITY_SERVICE",
            "KairoAccessibilityService",
            "KairoRemoteService"
        )
        forbiddenMarkers.forEach { marker ->
            assertFalse("Play manifest must not contain $marker", manifest.contains(marker))
        }
        assertTrue(manifest.contains("com.kairo.agent.PLUGIN"))
    }
}
