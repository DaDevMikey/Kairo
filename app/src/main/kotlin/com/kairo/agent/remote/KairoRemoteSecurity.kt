package com.kairo.agent.remote

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

internal data class RemoteSession(
    val token: String,
    val expiresAtEpochMs: Long
)

internal class RemoteSessionManager(
    private val ttlMillis: Long = DEFAULT_SESSION_TTL_MILLIS,
    private val currentTimeMillis: () -> Long = { System.currentTimeMillis() },
    private val tokenFactory: () -> String = { newSessionToken() }
) {
    private data class SessionState(
        val expiresAtEpochMs: Long,
        val credentialDigest: ByteArray
    )

    private val sessions = ConcurrentHashMap<String, SessionState>()

    fun issue(credentialBinding: String): RemoteSession {
        val now = currentTimeMillis()
        sessions.entries.removeIf { it.value.expiresAtEpochMs <= now }

        val token = tokenFactory()
        val expiresAt = now + ttlMillis
        sessions[token] = SessionState(expiresAt, digest(credentialBinding))
        return RemoteSession(token, expiresAt)
    }

    fun isAuthorized(authorizationHeader: String, credentialBinding: String): Boolean {
        val separator = authorizationHeader.indexOf(' ')
        if (separator <= 0 || !authorizationHeader.substring(0, separator).equals("Bearer", ignoreCase = true)) {
            return false
        }
        val token = authorizationHeader.substring(separator + 1)
        if (token.isEmpty() || token.any { it.isWhitespace() }) return false

        val session = sessions[token] ?: return false
        val now = currentTimeMillis()
        if (session.expiresAtEpochMs <= now ||
            !MessageDigest.isEqual(session.credentialDigest, digest(credentialBinding))
        ) {
            sessions.remove(token, session)
            return false
        }
        return true
    }

    fun clear() {
        sessions.clear()
    }

    companion object {
        const val DEFAULT_SESSION_TTL_MILLIS = 15 * 60 * 1000L

        private fun newSessionToken(): String {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

        private fun digest(value: String): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    }
}

internal fun constantTimePinMatches(expected: String, supplied: String): Boolean =
    MessageDigest.isEqual(
        expected.toByteArray(Charsets.UTF_8),
        supplied.toByteArray(Charsets.UTF_8)
    )

internal fun buildSecureLocalUrl(host: String, port: Int): String = "https://$host:$port"
