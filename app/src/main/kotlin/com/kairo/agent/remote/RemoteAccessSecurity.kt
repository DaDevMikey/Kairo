package com.kairo.agent.remote

import com.kairo.agent.data.isUsableRemoteControlCredential
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

internal const val MAX_REMOTE_REQUEST_BODY_BYTES = 256 * 1024L

internal enum class RemoteBodyReadStatus {
    COMPLETE,
    INVALID_LENGTH,
    TOO_LARGE,
    INCOMPLETE
}

internal data class RemoteBodyReadResult(
    val status: RemoteBodyReadStatus,
    val body: String = ""
)

internal fun readRemoteRequestBody(input: InputStream, contentLength: Long): RemoteBodyReadResult {
    if (contentLength < 0L) return RemoteBodyReadResult(RemoteBodyReadStatus.INVALID_LENGTH)
    if (contentLength > MAX_REMOTE_REQUEST_BODY_BYTES) {
        return RemoteBodyReadResult(RemoteBodyReadStatus.TOO_LARGE)
    }
    if (contentLength == 0L) return RemoteBodyReadResult(RemoteBodyReadStatus.COMPLETE)

    val body = ByteArray(contentLength.toInt())
    var readTotal = 0
    while (readTotal < body.size) {
        val read = input.read(body, readTotal, body.size - readTotal)
        if (read <= 0) return RemoteBodyReadResult(RemoteBodyReadStatus.INCOMPLETE)
        readTotal += read
    }
    return RemoteBodyReadResult(
        status = RemoteBodyReadStatus.COMPLETE,
        body = String(body, StandardCharsets.UTF_8)
    )
}

internal enum class RemoteSessionIssueStatus {
    ISSUED,
    INVALID_CREDENTIAL,
    RATE_LIMITED,
    CREDENTIAL_UNAVAILABLE
}

internal data class RemoteSessionIssue(
    val status: RemoteSessionIssueStatus,
    val token: String? = null,
    val expiresInSeconds: Long = 0L
)

internal enum class RemoteSessionAuthorization {
    AUTHORIZED,
    INVALID,
    EXPIRED,
    REAUTHENTICATION_REQUIRED,
    CREDENTIAL_UNAVAILABLE
}

internal class RemoteSessionAuthenticator(
    private val elapsedRealtimeMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val secureRandom: SecureRandom = SecureRandom()
) {
    private val lock = Any()
    private val sessions = mutableMapOf<String, RemoteSessionState>()
    private val authenticationFailures = mutableMapOf<String, RemoteAuthenticationFailure>()

    fun issueSession(
        clientAddress: String,
        providedCredential: String,
        requiredCredential: String
    ): RemoteSessionIssue = synchronized(lock) {
        val now = elapsedRealtimeMs()
        pruneExpiredSessions(now)

        val previousFailure = currentFailure(clientAddress, now)
        if (previousFailure?.blockedUntilMs?.let { it > now } == true) {
            return@synchronized RemoteSessionIssue(RemoteSessionIssueStatus.RATE_LIMITED)
        }
        if (!isUsableRemoteControlCredential(requiredCredential)) {
            return@synchronized RemoteSessionIssue(RemoteSessionIssueStatus.CREDENTIAL_UNAVAILABLE)
        }
        if (!constantTimeEquals(providedCredential, requiredCredential)) {
            val failure = previousFailure ?: RemoteAuthenticationFailure(windowStartedAtMs = now).also {
                authenticationFailures[clientAddress] = it
            }
            failure.failedAttempts += 1
            return@synchronized if (failure.failedAttempts >= MAX_AUTHENTICATION_FAILURES) {
                failure.blockedUntilMs = now + AUTHENTICATION_BLOCK_DURATION_MS
                RemoteSessionIssue(RemoteSessionIssueStatus.RATE_LIMITED)
            } else {
                RemoteSessionIssue(RemoteSessionIssueStatus.INVALID_CREDENTIAL)
            }
        }

        authenticationFailures.remove(clientAddress)
        val tokenBytes = ByteArray(SESSION_TOKEN_BYTES).also { secureRandom.nextBytes(it) }
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes)
        sessions[token] = RemoteSessionState(
            expiresAtMs = now + SESSION_LIFETIME_MS,
            freshlyAuthorizedUntilMs = now + FRESH_AUTHORIZATION_LIFETIME_MS,
            credentialDigest = credentialDigest(requiredCredential)
        )
        RemoteSessionIssue(
            status = RemoteSessionIssueStatus.ISSUED,
            token = token,
            expiresInSeconds = SESSION_LIFETIME_MS / 1_000L
        )
    }

    fun authorize(
        authorizationHeader: String,
        requiredCredential: String,
        requireFreshAuthorization: Boolean
    ): RemoteSessionAuthorization = synchronized(lock) {
        if (!isUsableRemoteControlCredential(requiredCredential)) {
            return@synchronized RemoteSessionAuthorization.CREDENTIAL_UNAVAILABLE
        }

        val token = parseBearerToken(authorizationHeader)
            ?: return@synchronized RemoteSessionAuthorization.INVALID
        val session = sessions[token]
            ?: return@synchronized RemoteSessionAuthorization.INVALID
        val now = elapsedRealtimeMs()
        if (session.expiresAtMs <= now) {
            sessions.remove(token)
            return@synchronized RemoteSessionAuthorization.EXPIRED
        }
        if (!MessageDigest.isEqual(session.credentialDigest, credentialDigest(requiredCredential))) {
            sessions.remove(token)
            return@synchronized RemoteSessionAuthorization.INVALID
        }
        if (requireFreshAuthorization && session.freshlyAuthorizedUntilMs <= now) {
            return@synchronized RemoteSessionAuthorization.REAUTHENTICATION_REQUIRED
        }
        RemoteSessionAuthorization.AUTHORIZED
    }

    fun clearSessions() = synchronized(lock) {
        sessions.clear()
        authenticationFailures.clear()
    }

    private fun currentFailure(clientAddress: String, now: Long): RemoteAuthenticationFailure? {
        val failure = authenticationFailures[clientAddress] ?: return null
        if (failure.blockedUntilMs != 0L && failure.blockedUntilMs <= now) {
            authenticationFailures.remove(clientAddress)
            return null
        }
        if (failure.blockedUntilMs == 0L && now - failure.windowStartedAtMs >= AUTHENTICATION_WINDOW_MS) {
            authenticationFailures.remove(clientAddress)
            return null
        }
        return failure
    }

    private fun pruneExpiredSessions(now: Long) {
        sessions.entries.removeAll { (_, session) -> session.expiresAtMs <= now }
    }

    private fun parseBearerToken(header: String): String? {
        val separator = header.indexOf(' ')
        if (separator <= 0 || !header.substring(0, separator).equals("Bearer", ignoreCase = true)) return null
        return header.substring(separator + 1).takeIf { token ->
            token.isNotEmpty() && token.length <= MAX_BEARER_TOKEN_LENGTH && token.none { it.isWhitespace() }
        }
    }

    private fun constantTimeEquals(first: String, second: String): Boolean = MessageDigest.isEqual(
        first.toByteArray(StandardCharsets.UTF_8),
        second.toByteArray(StandardCharsets.UTF_8)
    )

    private fun credentialDigest(credential: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(credential.toByteArray(StandardCharsets.UTF_8))

    private data class RemoteSessionState(
        val expiresAtMs: Long,
        val freshlyAuthorizedUntilMs: Long,
        val credentialDigest: ByteArray
    )

    private data class RemoteAuthenticationFailure(
        val windowStartedAtMs: Long,
        var failedAttempts: Int = 0,
        var blockedUntilMs: Long = 0L
    )

    private companion object {
        const val SESSION_TOKEN_BYTES = 32
        const val MAX_BEARER_TOKEN_LENGTH = 128
        const val SESSION_LIFETIME_MS = 5 * 60_000L
        const val FRESH_AUTHORIZATION_LIFETIME_MS = 60_000L
        const val MAX_AUTHENTICATION_FAILURES = 5
        const val AUTHENTICATION_WINDOW_MS = 60_000L
        const val AUTHENTICATION_BLOCK_DURATION_MS = 60_000L
    }
}
