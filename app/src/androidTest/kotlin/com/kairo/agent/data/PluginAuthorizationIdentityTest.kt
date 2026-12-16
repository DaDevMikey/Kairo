package com.kairo.agent.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PluginAuthorizationIdentityTest {
    private lateinit var context: Context
    private lateinit var plugin: KairoPlugin

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        plugin = KairoPlugin(
            packageName = context.packageName,
            name = "Authorization fixture",
            description = "",
            type = "addon",
            signingSha256 = requireNotNull(
                PluginManager.getPackageSigningSha256(context.packageManager, context.packageName)
            ),
            firstInstallTime = packageInfo.firstInstallTime,
            requestedScopes = setOf(PluginScope.INTERNET)
        )
        PluginManager.clearPluginAuthorization(context, plugin.packageName)
    }

    @After
    fun tearDown() {
        PluginManager.clearPluginAuthorization(context, plugin.packageName)
    }

    @Test
    fun sameInstalledIdentityRetainsEnablementAndScopesAcrossVersionChanges() {
        PluginManager.setPluginEnabled(context, plugin, true)
        PluginManager.setPluginScopeGranted(context, plugin, PluginScope.INTERNET, true)

        val upgradedPlugin = plugin.copy(versionName = "2.0.0", versionCode = 2L)
        assertTrue(PluginManager.isPluginEnabled(context, upgradedPlugin))
        assertTrue(PluginManager.isPluginScopeGranted(context, upgradedPlugin, PluginScope.INTERNET))
    }

    @Test
    fun differentStoredSignerRevokesEnablementAndScopes() {
        seedAuthorization(
            signer = "00:11:22:33",
            firstInstallTime = plugin.firstInstallTime
        )

        assertFalse(PluginManager.isPluginEnabled(context, plugin))
        assertFalse(PluginManager.isPluginScopeGranted(context, plugin, PluginScope.INTERNET))
    }

    @Test
    fun differentStoredInstallationRevokesSameSignerTrust() {
        seedAuthorization(
            signer = requireNotNull(plugin.signingSha256),
            firstInstallTime = plugin.firstInstallTime - 1L
        )

        assertFalse(PluginManager.isPluginEnabled(context, plugin))
        assertFalse(PluginManager.isPluginScopeGranted(context, plugin, PluginScope.INTERNET))
    }

    @Test
    fun legacyPackageOnlyTrustFailsClosedWithoutSignerBinding() {
        context.getSharedPreferences(PluginManager.PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled_lang_${plugin.packageName}", true)
            .putBoolean("scope_${plugin.packageName}_${PluginScope.INTERNET.key}", true)
            .apply()

        assertFalse(PluginManager.isPluginEnabled(context, plugin))
        assertFalse(PluginManager.isPluginScopeGranted(context, plugin, PluginScope.INTERNET))
    }

    private fun seedAuthorization(signer: String, firstInstallTime: Long) {
        context.getSharedPreferences(PluginManager.PREFS, Context.MODE_PRIVATE).edit()
            .putString("authorized_signer_${plugin.packageName}", signer)
            .putLong("authorized_install_${plugin.packageName}", firstInstallTime)
            .putBoolean("enabled_lang_${plugin.packageName}", true)
            .putBoolean("scope_${plugin.packageName}_${PluginScope.INTERNET.key}", true)
            .apply()
    }
}
