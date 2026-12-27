package com.kairo.agent.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginManagerTrustTest {

    private val releaseCertWithColons =
        "2F:DF:FE:72:C3:4E:C9:A3:D5:AF:E4:66:C4:88:C8:05:23:AB:BE:69:16:6F:FA:94:56:BD:D3:48:DF:A0:79:68"
    private val playAppSigningCert =
        "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99"
    private val untrustedCert =
        "11:22:33:44:55:66:77:88:99:00:11:22:33:44:55:66:77:88:99:00:11:22:33:44:55:66:77:88:99:00:11:22"

    @Test
    fun playHostTrustsOfficialPowerPackSignedByReleaseCert() {
        assertTrue(
            PluginManager.isOfficialPluginSignature(
                packageName = "com.damanmikey.kairo.powerpack",
                pluginSha256 = releaseCertWithColons,
                hostSha256 = playAppSigningCert
            )
        )
    }

    @Test
    fun playHostTrustsOfficialPluginIgnoringColonsAndCase() {
        assertTrue(
            PluginManager.isOfficialPluginSignature(
                packageName = "com.kairo.plugin.oneui",
                pluginSha256 = releaseCertWithColons.replace(":", "").lowercase(),
                hostSha256 = playAppSigningCert
            )
        )
    }

    @Test
    fun rejectsOfficialPackageWithUntrustedSigner() {
        assertFalse(
            PluginManager.isOfficialPluginSignature(
                packageName = "com.damanmikey.kairo.powerpack",
                pluginSha256 = untrustedCert,
                hostSha256 = playAppSigningCert
            )
        )
    }

    @Test
    fun rejectsUnknownPackageEvenWithReleaseCert() {
        assertFalse(
            PluginManager.isOfficialPluginSignature(
                packageName = "com.evil.spoof",
                pluginSha256 = releaseCertWithColons,
                hostSha256 = playAppSigningCert
            )
        )
    }

    @Test
    fun stillTrustsMatchingHostSignature() {
        assertTrue(
            PluginManager.isOfficialPluginSignature(
                packageName = "com.custom.localplugin",
                pluginSha256 = untrustedCert,
                hostSha256 = untrustedCert
            )
        )
    }
}
