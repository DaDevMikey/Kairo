package com.kairo.agent.remote

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.security.auth.x500.X500Principal

internal object RemoteTls {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "kairo_remote_tls"
    private const val CERTIFICATE_VALIDITY_MS = 20L * 365L * 24L * 60L * 60L * 1_000L
    private val identityLock = Any()

    fun createServerSocket(port: Int): SSLServerSocket {
        val keyStore = loadKeyStoreWithIdentity()
        val keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(keyStore, null)
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(keyManagerFactory.keyManagers, null, SecureRandom())
        }
        return (sslContext.serverSocketFactory.createServerSocket(port) as SSLServerSocket).apply {
            needClientAuth = false
            val modernProtocols = supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }
            if (modernProtocols.isNotEmpty()) enabledProtocols = modernProtocols.toTypedArray()
        }
    }

    private fun loadKeyStoreWithIdentity(): KeyStore = synchronized(identityLock) {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) generateIdentity()
        KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
    }

    private fun generateIdentity() {
        val now = System.currentTimeMillis()
        val serialNumber = BigInteger(128, SecureRandom()).takeUnless { it == BigInteger.ZERO } ?: BigInteger.ONE
        val specification = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
        )
            .setKeySize(2_048)
            .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
            .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
            .setCertificateSubject(X500Principal("CN=Kairo Web Remote"))
            .setCertificateSerialNumber(serialNumber)
            .setCertificateNotBefore(Date(now - 24L * 60L * 60L * 1_000L))
            .setCertificateNotAfter(Date(now + CERTIFICATE_VALIDITY_MS))
            .setUserAuthenticationRequired(false)
            .build()

        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE_PROVIDER).apply {
            initialize(specification)
            generateKeyPair()
        }
    }
}
