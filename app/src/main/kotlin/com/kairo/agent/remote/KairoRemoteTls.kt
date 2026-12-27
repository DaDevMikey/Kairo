package com.kairo.agent.remote

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.X509KeyManager
import javax.security.auth.x500.X500Principal

internal object KairoRemoteTls {
    private const val ANDROID_KEY_STORE = "AndroidKeyStore"
    private const val IDENTITY_ALIAS = "kairo_remote_tls_identity_v1"
    private const val CERTIFICATE_LIFETIME_MILLIS = 10 * 365L * 24 * 60 * 60 * 1000
    private val allowedCipherSuites = setOf(
        "TLS_AES_128_GCM_SHA256",
        "TLS_AES_256_GCM_SHA384",
        "TLS_CHACHA20_POLY1305_SHA256",
        "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
        "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
        "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256"
    )
    private val identityLock = Any()

    fun createServerSocket(port: Int): SSLServerSocket {
        val identity = loadOrCreateIdentity()
        val context = SSLContext.getInstance("TLS").apply {
            init(arrayOf<KeyManager>(IdentityKeyManager(identity)), null, SecureRandom())
        }
        return (context.serverSocketFactory.createServerSocket(port) as SSLServerSocket).apply {
            useClientMode = false
            enabledProtocols = supportedProtocols
                .filter { it == "TLSv1.3" || it == "TLSv1.2" }
                .toTypedArray()
            enabledCipherSuites = supportedCipherSuites
                .filter { it in allowedCipherSuites }
                .toTypedArray()
            check(enabledProtocols.isNotEmpty() && enabledCipherSuites.isNotEmpty()) {
                "No supported secure TLS configuration is available"
            }
        }
    }

    fun certificateFingerprint(): String {
        val certificate = loadOrCreateIdentity().certificateChain.first()
        return MessageDigest.getInstance("SHA-256")
            .digest(certificate.encoded)
            .joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
    }

    private fun loadOrCreateIdentity(): TlsIdentity = synchronized(identityLock) {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        if (!keyStore.containsAlias(IDENTITY_ALIAS)) {
            generateIdentity()
            keyStore.load(null)
        }

        val existing = readIdentity(keyStore)
        if (existing != null) return@synchronized existing

        runCatching { keyStore.deleteEntry(IDENTITY_ALIAS) }
        generateIdentity()
        keyStore.load(null)
        readIdentity(keyStore) ?: error("Kairo Remote TLS identity is unavailable after regeneration")
    }

    private fun readIdentity(keyStore: KeyStore): TlsIdentity? = runCatching {
        val privateKey = keyStore.getKey(IDENTITY_ALIAS, null) as? PrivateKey ?: return null
        val chain: Array<X509Certificate> = keyStore.getCertificateChain(IDENTITY_ALIAS)
            ?.mapNotNull { it as? X509Certificate }
            ?.toTypedArray()
            ?: emptyArray()
        if (chain.isEmpty()) return null
        chain.first().checkValidity()
        chain.first().verify(chain.first().publicKey)
        TlsIdentity(privateKey, chain)
    }.getOrNull()

    private fun generateIdentity() {
        val now = System.currentTimeMillis()
        val serial = BigInteger(160, SecureRandom()).setBit(159)
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEY_STORE)
        generator.initialize(
            KeyGenParameterSpec.Builder(
                IDENTITY_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(
                    KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384,
                    KeyProperties.DIGEST_SHA512,
                    KeyProperties.DIGEST_NONE
                )
                .setCertificateSubject(X500Principal("CN=Kairo Remote Control"))
                .setCertificateSerialNumber(serial)
                .setCertificateNotBefore(Date(now - 24 * 60 * 60 * 1000L))
                .setCertificateNotAfter(Date(now + CERTIFICATE_LIFETIME_MILLIS))
                .setUserAuthenticationRequired(false)
                .build()
        )
        generator.generateKeyPair()
    }

    private data class TlsIdentity(
        val privateKey: PrivateKey,
        val certificateChain: Array<X509Certificate>
    )

    private class IdentityKeyManager(
        private val identity: TlsIdentity
    ) : X509KeyManager {
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null

        override fun chooseClientAlias(
            keyType: Array<out String>?,
            issuers: Array<out Principal>?,
            socket: Socket?
        ): String? = null

        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? =
            if (supports(keyType)) arrayOf(IDENTITY_ALIAS) else null

        override fun chooseServerAlias(
            keyType: String?,
            issuers: Array<out Principal>?,
            socket: Socket?
        ): String? = if (supports(keyType)) IDENTITY_ALIAS else null

        override fun getCertificateChain(alias: String?): Array<X509Certificate>? =
            if (alias == IDENTITY_ALIAS) identity.certificateChain.copyOf() else null

        override fun getPrivateKey(alias: String?): PrivateKey? =
            if (alias == IDENTITY_ALIAS) identity.privateKey else null

        private fun supports(keyType: String?): Boolean =
            keyType == null || keyType.startsWith("EC", ignoreCase = true)
    }
}
