package com.damanmikey.kairo.powerpack

internal sealed interface CallerCheckResult {
    data class Allowed(val packageName: String) : CallerCheckResult
    data class Denied(val reason: String) : CallerCheckResult
}

/**
 * Verifies bound Messenger IPC callers belong strictly to Kairo (`com.kairo.agent` or `com.kairo.agent.lite`).
 */
internal object CallerVerifier {
    val ALLOWED_CALLER_PACKAGES: Set<String> = setOf(
        "com.kairo.agent",
        "com.kairo.agent.play",
        "com.kairo.agent.lite"
    )

    fun verifyUid(
        sendingUid: Int,
        packagesForUid: (Int) -> Array<String>?
    ): CallerCheckResult {
        if (sendingUid <= 0) {
            return CallerCheckResult.Denied("Missing or invalid caller UID ($sendingUid).")
        }
        val packages = runCatching { packagesForUid(sendingUid) }.getOrNull()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val matched = packages.firstOrNull { it in ALLOWED_CALLER_PACKAGES }
        return if (matched != null) {
            CallerCheckResult.Allowed(matched)
        } else if (packages.isEmpty()) {
            CallerCheckResult.Denied("Unauthorized caller UID $sendingUid (no matching Kairo package).")
        } else {
            CallerCheckResult.Denied("Unauthorized caller package(s): ${packages.joinToString(", ")}.")
        }
    }
}
