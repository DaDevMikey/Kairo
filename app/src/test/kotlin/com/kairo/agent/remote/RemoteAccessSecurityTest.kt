package com.kairo.agent.remote

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteAccessSecurityTest {
    private val credential = "C".repeat(32)

    @Test
    fun boundedBodyIsFullyConsumed() {
        val result = readRemoteRequestBody(ByteArrayInputStream("payload".toByteArray()), 7L)

        assertEquals(RemoteBodyReadStatus.COMPLETE, result.status)
        assertEquals("payload", result.body)
    }

    @Test
    fun oversizedAndIncompleteBodiesFailClosed() {
        val oversized = readRemoteRequestBody(ByteArrayInputStream(byteArrayOf()), MAX_REMOTE_REQUEST_BODY_BYTES + 1L)
        val incomplete = readRemoteRequestBody(ByteArrayInputStream("short".toByteArray()), 20L)

        assertEquals(RemoteBodyReadStatus.TOO_LARGE, oversized.status)
        assertEquals(RemoteBodyReadStatus.INCOMPLETE, incomplete.status)
    }

    @Test
    fun missingCredentialsFailClosed() {
        val authenticator = RemoteSessionAuthenticator(elapsedRealtimeMs = { 1_000L })

        assertEquals(
            RemoteSessionIssueStatus.CREDENTIAL_UNAVAILABLE,
            authenticator.issueSession("192.0.2.1", "", "").status
        )
        assertEquals(
            RemoteSessionAuthorization.INVALID,
            authenticator.authorize("", credential, requireFreshAuthorization = false)
        )
    }

    @Test
    fun credentialIssuesShortLivedBearerSession() {
        var now = 1_000L
        val authenticator = RemoteSessionAuthenticator(elapsedRealtimeMs = { now })

        val issue = authenticator.issueSession("192.0.2.1", credential, credential)
        val token = requireNotNull(issue.token)

        assertEquals(RemoteSessionIssueStatus.ISSUED, issue.status)
        assertEquals(
            RemoteSessionAuthorization.AUTHORIZED,
            authenticator.authorize("Bearer $token", credential, requireFreshAuthorization = true)
        )

        now += 60_000L
        assertEquals(
            RemoteSessionAuthorization.REAUTHENTICATION_REQUIRED,
            authenticator.authorize("Bearer $token", credential, requireFreshAuthorization = true)
        )
        assertEquals(
            RemoteSessionAuthorization.AUTHORIZED,
            authenticator.authorize("Bearer $token", credential, requireFreshAuthorization = false)
        )

        now += 240_000L
        assertEquals(
            RemoteSessionAuthorization.EXPIRED,
            authenticator.authorize("Bearer $token", credential, requireFreshAuthorization = false)
        )
    }

    @Test
    fun rateLimitBlocksCorrectCredential() {
        var now = 5_000L
        val authenticator = RemoteSessionAuthenticator(elapsedRealtimeMs = { now })

        repeat(4) {
            assertEquals(
                RemoteSessionIssueStatus.INVALID_CREDENTIAL,
                authenticator.issueSession("192.0.2.2", "wrong-$it", credential).status
            )
        }
        assertEquals(
            RemoteSessionIssueStatus.RATE_LIMITED,
            authenticator.issueSession("192.0.2.2", "wrong-final", credential).status
        )
        assertEquals(
            RemoteSessionIssueStatus.RATE_LIMITED,
            authenticator.issueSession("192.0.2.2", credential, credential).status
        )

        now += 60_000L
        assertEquals(
            RemoteSessionIssueStatus.ISSUED,
            authenticator.issueSession("192.0.2.2", credential, credential).status
        )
    }

    @Test
    fun credentialRotationRevokesExistingSession() {
        val authenticator = RemoteSessionAuthenticator(elapsedRealtimeMs = { 1_000L })
        val token = requireNotNull(authenticator.issueSession("192.0.2.3", credential, credential).token)
        val rotatedCredential = "N".repeat(32)

        assertEquals(
            RemoteSessionAuthorization.INVALID,
            authenticator.authorize("Bearer $token", rotatedCredential, requireFreshAuthorization = false)
        )
    }
}
