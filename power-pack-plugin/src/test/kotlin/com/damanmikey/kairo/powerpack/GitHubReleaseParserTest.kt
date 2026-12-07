package com.damanmikey.kairo.powerpack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseParserTest {

    @Test
    fun `extracts Power Pack APK link and version from GitHub latest release payload`() {
        val payload = """
            {
              "tag_name": "v1.6.0",
              "name": "Kairo v1.6.0",
              "html_url": "https://github.com/DaDevMikey/Kairo/releases/tag/v1.6.0",
              "published_at": "2026-12-07T12:00:00Z",
              "body": "Includes Kairo Power Pack v1.1.0 companion addon and widget blur upgrades.",
              "assets": [
                {
                  "name": "Kairo-v1.6.0.apk",
                  "size": 18000000,
                  "browser_download_url": "https://github.com/DaDevMikey/Kairo/releases/download/v1.6.0/Kairo-v1.6.0.apk"
                },
                {
                  "name": "Kairo-Power-Pack-Plugin.apk",
                  "size": 4500000,
                  "browser_download_url": "https://github.com/DaDevMikey/Kairo/releases/download/v1.6.0/Kairo-Power-Pack-Plugin.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseClient.parseLatestReleaseJson(payload, currentVersion = "1.0.0")
        assertEquals("v1.6.0", parsed.tagName)
        assertEquals("2026-12-07", parsed.publishedDate)
        assertEquals("1.1.0", parsed.powerPackVersion)
        assertTrue(parsed.hasNewerPowerPack)
        assertEquals(
            "https://github.com/DaDevMikey/Kairo/releases/download/v1.6.0/Kairo-Power-Pack-Plugin.apk",
            parsed.powerPackApkUrl
        )
        assertEquals(
            "https://github.com/DaDevMikey/Kairo/releases/download/v1.6.0/Kairo-v1.6.0.apk",
            parsed.kairoApkUrl
        )

        val formatted = GitHubReleaseClient.formatReleaseToolOutput(parsed, includeNotes = true)
        assertTrue(formatted.contains("Kairo-Power-Pack-Plugin.apk"))
        assertTrue(formatted.contains("https://github.com/DaDevMikey/Kairo/releases/tag/v1.6.0"))
    }

    @Test
    fun `semver comparison handles prefixes and equal or older releases`() {
        assertTrue(GitHubReleaseClient.isNewerSemver("v1.0.1", "1.0.0"))
        assertTrue(GitHubReleaseClient.isNewerSemver("1.2.0", "1.1.9"))
        assertFalse(GitHubReleaseClient.isNewerSemver("v1.0.0", "1.0.0"))
        assertFalse(GitHubReleaseClient.isNewerSemver("0.9.9", "1.0.0"))
    }
}
