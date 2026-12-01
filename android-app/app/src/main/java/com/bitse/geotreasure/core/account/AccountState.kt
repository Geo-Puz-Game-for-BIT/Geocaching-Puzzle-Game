package com.bitse.geotreasure.core.account

enum class AccountLifecycle {
    SIGNED_OUT,
    SIGNING_IN,
    VALID_ONLINE,
    UNVALIDATED_OFFLINE,
    TRANSIENT_UNAVAILABLE,
    SESSION_INVALID,
    LOCKED_PENDING_REMOTE_LOGOUT,
    LOCKED_REMOTE_CONFIRMED,
}

enum class Verification {
    UNVERIFIED,
    VERIFIED,
    FAILED_TRANSIENT,
    FAILED_TERMINAL,
}

enum class LockState {
    UNLOCKED,
    LOCKED_PENDING_REMOTE_LOGOUT,
    LOCKED_REMOTE_CONFIRMED,
}

enum class CacheAccess {
    NONE,
    READ_OWN,
    READ_OWN_RESULT,
}

enum class ProtectedRequestAccess {
    DENIED,
    ALLOWED,
    RETRYABLE,
}

enum class InvalidationReason {
    NONE,
    INVALID,
    REPLACED,
    LOGGED_OUT,
    DEMO_DISABLED,
}

enum class LogoutPhase {
    NOT_LOGGING_OUT,
    LOCAL_LOCKED_REMOTE_PENDING,
    REMOTE_CONFIRMED,
}

data class RequestContext(
    val accountId: String,
    val sessionEpoch: Long,
)

data class AccountSessionState(
    val lifecycle: AccountLifecycle = AccountLifecycle.SIGNED_OUT,
    val accountId: String? = null,
    val sessionId: String? = null,
    val identityGeneration: Long = 0,
    val permissionGeneration: Long = 0,
    val sessionEpoch: Long = 0,
    val verification: Verification = Verification.UNVERIFIED,
    val lockState: LockState = LockState.UNLOCKED,
    val cacheAccess: CacheAccess = CacheAccess.NONE,
    val protectedRequestAccess: ProtectedRequestAccess = ProtectedRequestAccess.DENIED,
    val invalidationReason: InvalidationReason = InvalidationReason.NONE,
    val logoutPhase: LogoutPhase = LogoutPhase.NOT_LOGGING_OUT,
)
