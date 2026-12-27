package com.kairo.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kairo.agent.data.LocaleHelper
import com.kairo.agent.ui.components.ExternalAccessKind
import com.kairo.agent.ui.components.ExternalAccessRequest
import com.kairo.agent.ui.components.ExternalAccessWarningDialog
import com.kairo.agent.ui.components.GemmASparkleIcon
import com.kairo.agent.ui.components.InAppLegalDoc
import com.kairo.agent.ui.components.InAppLegalDocumentDialog
import com.kairo.agent.ui.components.KairoAlertDialog as AlertDialog
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.ReactiveAuroraBackground
import com.kairo.agent.ui.components.kairoCornerShape
import com.kairo.agent.ui.components.requestExternalAccessOrRun
import com.kairo.agent.ui.theme.GemmATheme
import com.kairo.agent.ui.theme.LocalKairoPalette
import com.kairo.agent.ui.theme.LocalSesl9Enabled
import com.kairo.agent.ui.theme.oneUiSurfaceRim

// Proudly made in the Netherlands 🇳🇱
class AboutActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.6.0"
        }.getOrDefault("1.6.0")

        setContent {
            GemmATheme(darkTheme = true) {
                AboutScreen(
                    versionName = versionName,
                    onBack = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutScreen(
    versionName: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalKairoPalette.current
    val oneUi = LocalSesl9Enabled.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val accentColor = palette.accent
    val cardBorder = MaterialTheme.colorScheme.outlineVariant
    val cardBg = palette.surface.copy(alpha = if (oneUi) 0.96f else 0.88f)
    val textPrimary = MaterialTheme.colorScheme.onSurface
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val cardShape = kairoCornerShape(22.dp)
    var activeLegalDoc by remember { mutableStateOf<InAppLegalDoc?>(null) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var pendingExternalAccess by remember { mutableStateOf<ExternalAccessRequest?>(null) }

    fun openUrl(url: String) {
        requestExternalAccessOrRun(
            context,
            ExternalAccessRequest(
                kind = ExternalAccessKind.EXTERNAL_LINK,
                urlOrHost = url,
                onConfirm = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                }
            )
        ) { pendingExternalAccess = it }
    }

    if (showLicensesDialog) {
        val bundledLicenses = remember(context) {
            listOf(
                "licenses/twidget.txt",
                "licenses/oneui-icons.txt",
                "licenses/oneui-design.txt",
                "licenses/apache-2.0-libraries.txt"
            ).joinToString("\n\n────────────────────\n\n") { asset ->
                runCatching {
                    context.assets.open(asset).bufferedReader().use { it.readText().trim() }
                }.getOrDefault(asset)
            }
        }
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            containerColor = palette.surface,
            titleContentColor = textPrimary,
            textContentColor = textSecondary,
            icon = { Icon(Icons.Default.Description, contentDescription = null, tint = accentColor, modifier = Modifier.size(26.dp)) },
            title = { Text(stringResource(R.string.about_licenses_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = bundledLicenses,
                        color = textPrimary,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showLicensesDialog = false }) {
                    Text(stringResource(R.string.got_it))
                }
            }
        )
    }

    activeLegalDoc?.let { doc ->
        InAppLegalDocumentDialog(
            doc = doc,
            onDismiss = { activeLegalDoc = null },
            onOpenOnline = ::openUrl
        )
    }

    pendingExternalAccess?.let { req ->
        ExternalAccessWarningDialog(
            request = req,
            onDismiss = { pendingExternalAccess = null }
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        if (!oneUi) {
            ReactiveAuroraBackground(isGenerating = false, isListening = false)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(if (oneUi) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier)
        ) {
            if (oneUi) {
                LargeTopAppBar(
                    title = { Text(stringResource(R.string.about_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = palette.bg,
                        scrolledContainerColor = palette.bg,
                        navigationIconContentColor = textPrimary,
                        titleContentColor = textPrimary
                    ),
                    scrollBehavior = scrollBehavior
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = textPrimary
                        )
                    }
                    Text(
                        text = stringResource(R.string.about_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = textPrimary
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = cardBg,
                    shape = cardShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, cardBorder, cardShape)
                        .oneUiSurfaceRim(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GemmASparkleIcon(size = 54.dp, isAnimating = true)
                        Text(
                            text = stringResource(R.string.about_app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary
                        )
                        Text(
                            text = stringResource(R.string.about_version, versionName),
                            style = MaterialTheme.typography.labelMedium,
                            color = accentColor
                        )
                        Text(
                            text = stringResource(R.string.proudly_made_nl),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = textPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.about_summary),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textSecondary
                        )
                    }
                }

                Surface(
                    color = cardBg,
                    shape = cardShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, cardBorder, cardShape)
                        .oneUiSurfaceRim(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.about_credits_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = textPrimary
                        )
                        CreditRow(
                            name = stringResource(R.string.about_credit_damanmikey),
                            role = stringResource(R.string.about_credit_damanmikey_role),
                            onClick = { openUrl("https://damanmikey.me/") }
                        )
                        CreditRow(
                            name = stringResource(R.string.about_credit_twidget),
                            role = stringResource(R.string.about_credit_twidget_role),
                            onClick = { openUrl("https://github.com/thatjoshguy67/twidget") }
                        )
                        CreditRow(
                            name = stringResource(R.string.about_credit_joshguy),
                            role = stringResource(R.string.about_credit_joshguy_role),
                            onClick = { openUrl("https://github.com/thatjoshguy67/oneui-icons") }
                        )
                        CreditRow(
                            name = stringResource(R.string.about_credit_tribalfs),
                            role = stringResource(R.string.about_credit_tribalfs_role),
                            onClick = { openUrl("https://github.com/tribalfs/oneui-design") }
                        )
                    }
                }

                Surface(
                    color = cardBg,
                    shape = cardShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, cardBorder, cardShape)
                        .oneUiSurfaceRim(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.about_links_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = textPrimary
                        )
                        AboutLinkRow(Icons.Default.Language, stringResource(R.string.about_link_website), stringResource(R.string.about_link_website_sub)) {
                            openUrl("https://kairo.mikeyslabs.xyz/")
                        }
                        AboutLinkRow(Icons.Default.Forum, stringResource(R.string.about_link_telegram), stringResource(R.string.about_link_telegram_sub)) {
                            openUrl("https://t.me/kairoassistant")
                        }
                        AboutLinkRow(Icons.Default.Code, stringResource(R.string.about_link_github), stringResource(R.string.about_link_github_sub)) {
                            openUrl("https://github.com/DaDevMikey/Kairo")
                        }
                        AboutLinkRow(Icons.Default.Download, stringResource(R.string.about_link_releases), stringResource(R.string.about_link_releases_sub)) {
                            openUrl("https://github.com/DaDevMikey/Kairo/releases")
                        }
                        AboutLinkRow(Icons.Default.Extension, stringResource(R.string.about_link_plugin_docs), stringResource(R.string.about_link_plugin_docs_sub)) {
                            openUrl("https://github.com/DaDevMikey/Kairo/blob/main/PLUGINS.md")
                        }
                        AboutLinkRow(Icons.Default.Policy, stringResource(R.string.about_link_privacy), stringResource(R.string.about_link_inapp_sub), isInApp = true) {
                            activeLegalDoc = InAppLegalDoc.PRIVACY_POLICY
                        }
                        AboutLinkRow(Icons.Default.Policy, stringResource(R.string.about_link_terms), stringResource(R.string.about_link_inapp_sub), isInApp = true) {
                            activeLegalDoc = InAppLegalDoc.TERMS_OF_SERVICE
                        }
                        AboutLinkRow(Icons.Default.Description, stringResource(R.string.about_link_licenses), stringResource(R.string.about_link_licenses_sub), isInApp = true) {
                            showLicensesDialog = true
                        }
                        AboutLinkRow(Icons.Default.Favorite, stringResource(R.string.about_link_support), stringResource(R.string.about_link_support_sub)) {
                            openUrl("https://paypal.me/DaManMikey")
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun CreditRow(name: String, role: String, onClick: () -> Unit) {
    val palette = LocalKairoPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
            Text(role, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AboutLinkRow(icon: ImageVector, title: String, subtitle: String, isInApp: Boolean = false, onClick: () -> Unit) {
    val palette = LocalKairoPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
        Icon(
            imageVector = if (isInApp) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(if (isInApp) 20.dp else 16.dp)
        )
    }
}
