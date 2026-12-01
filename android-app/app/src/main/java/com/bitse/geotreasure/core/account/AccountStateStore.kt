package com.bitse.geotreasure.core.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 单一账号状态源。UI 只读 [state]，网络层通过 [beginRequest] 冻结请求世代。
 */
class AccountStateStore(initialState: AccountSessionState = AccountSessionState()) {
    private val mutableState = MutableStateFlow(initialState)

    val state: StateFlow<AccountSessionState> = mutableState.asStateFlow()

    @Synchronized
    fun beginSignIn(): Boolean {
        if (isLogoutLocked()) return false
        val epoch = nextEpoch()

        mutableState.value = AccountSessionState(
            lifecycle = AccountLifecycle.SIGNING_IN,
            identityGeneration = nextIdentityGeneration(),
            permissionGeneration = epoch,
            sessionEpoch = epoch,
        )
        return true
    }

    @Synchronized
    fun onAuthenticated(accountId: String, sessionId: String): Boolean {
        if (accountId.isBlank() || sessionId.isBlank() || isLogoutLocked()) return false
        val epoch = nextEpoch()

        mutableState.value = AccountSessionState(
            lifecycle = AccountLifecycle.VALID_ONLINE,
            accountId = accountId,
            sessionId = sessionId,
            identityGeneration = nextIdentityGeneration(),
            permissionGeneration = epoch,
            sessionEpoch = epoch,
            verification = Verification.VERIFIED,
            lockState = LockState.UNLOCKED,
            cacheAccess = CacheAccess.READ_OWN,
            protectedRequestAccess = ProtectedRequestAccess.ALLOWED,
        )
        return true
    }

    @Synchronized
    fun onOfflineStartup(accountId: String, sessionId: String): Boolean {
        if (accountId.isBlank() || sessionId.isBlank() || isLogoutLocked()) return false
        val epoch = nextEpoch()

        mutableState.value = AccountSessionState(
            lifecycle = AccountLifecycle.UNVALIDATED_OFFLINE,
            accountId = accountId,
            sessionId = sessionId,
            identityGeneration = nextIdentityGeneration(),
            permissionGeneration = epoch,
            sessionEpoch = epoch,
            verification = Verification.UNVERIFIED,
            lockState = LockState.UNLOCKED,
            cacheAccess = CacheAccess.READ_OWN,
            protectedRequestAccess = ProtectedRequestAccess.DENIED,
        )
        return true
    }

    @Synchronized
    fun onSessionValidated(sessionId: String): Boolean {
        val current = mutableState.value
        if (
            current.accountId == null ||
            current.sessionId != sessionId ||
            current.lifecycle == AccountLifecycle.SESSION_INVALID ||
            isLogoutLocked()
        ) {
            return false
        }
        val epoch = nextEpoch()

        mutableState.value = current.copy(
            lifecycle = AccountLifecycle.VALID_ONLINE,
            permissionGeneration = epoch,
            sessionEpoch = epoch,
            verification = Verification.VERIFIED,
            cacheAccess = CacheAccess.READ_OWN,
            protectedRequestAccess = ProtectedRequestAccess.ALLOWED,
            invalidationReason = InvalidationReason.NONE,
        )
        return true
    }

    @Synchronized
    fun onTransientFailure(): Boolean {
        val current = mutableState.value
        if (
            current.accountId == null ||
            current.lifecycle == AccountLifecycle.SIGNED_OUT ||
            current.lifecycle == AccountLifecycle.SESSION_INVALID ||
            isLogoutLocked()
        ) {
            return false
        }
        val epoch = nextEpoch()

        mutableState.value = current.copy(
            lifecycle = AccountLifecycle.TRANSIENT_UNAVAILABLE,
            permissionGeneration = epoch,
            sessionEpoch = epoch,
            verification = Verification.FAILED_TRANSIENT,
            cacheAccess = CacheAccess.READ_OWN,
            protectedRequestAccess = ProtectedRequestAccess.RETRYABLE,
            invalidationReason = InvalidationReason.NONE,
        )
        return true
    }

    @Synchronized
    fun onExplicitInvalidation(reason: InvalidationReason): Boolean {
        if (reason == InvalidationReason.NONE || isLogoutLocked()) return false

        val current = mutableState.value
        if (current.accountId == null) return false
        if (current.lifecycle == AccountLifecycle.SESSION_INVALID) return false
        val epoch = nextEpoch()

        mutableState.value = current.copy(
            lifecycle = AccountLifecycle.SESSION_INVALID,
            permissionGeneration = epoch,
            sessionEpoch = epoch,
            verification = Verification.FAILED_TERMINAL,
            lockState = LockState.UNLOCKED,
            cacheAccess = CacheAccess.NONE,
            protectedRequestAccess = ProtectedRequestAccess.DENIED,
            invalidationReason = reason,
            logoutPhase = LogoutPhase.NOT_LOGGING_OUT,
        )
        return true
    }

    @Synchronized
    fun beginLogout(): Boolean {
        val current = mutableState.value
        if (current.accountId == null || isLogoutLocked()) return false
        val epoch = nextEpoch()

        mutableState.value = current.copy(
            lifecycle = AccountLifecycle.LOCKED_PENDING_REMOTE_LOGOUT,
            permissionGeneration = epoch,
            sessionEpoch = epoch,
            lockState = LockState.LOCKED_PENDING_REMOTE_LOGOUT,
            cacheAccess = CacheAccess.READ_OWN_RESULT,
            protectedRequestAccess = ProtectedRequestAccess.DENIED,
            logoutPhase = LogoutPhase.LOCAL_LOCKED_REMOTE_PENDING,
        )
        return true
    }

    @Synchronized
    fun confirmRemoteLogout(): Boolean {
        val current = mutableState.value
        if (current.logoutPhase != LogoutPhase.LOCAL_LOCKED_REMOTE_PENDING) return false
        val epoch = nextEpoch()

        mutableState.value = current.copy(
            lifecycle = AccountLifecycle.LOCKED_REMOTE_CONFIRMED,
            permissionGeneration = epoch,
            sessionEpoch = epoch,
            verification = Verification.FAILED_TERMINAL,
            lockState = LockState.LOCKED_REMOTE_CONFIRMED,
            cacheAccess = CacheAccess.NONE,
            protectedRequestAccess = ProtectedRequestAccess.DENIED,
            logoutPhase = LogoutPhase.REMOTE_CONFIRMED,
        )
        return true
    }

    @Synchronized
    fun beginRequest(): RequestContext? {
        val current = mutableState.value
        if (
            current.accountId == null ||
            current.protectedRequestAccess != ProtectedRequestAccess.ALLOWED
        ) {
            return null
        }
        return RequestContext(
            accountId = current.accountId,
            sessionEpoch = current.sessionEpoch,
        )
    }

    fun isCurrent(context: RequestContext): Boolean {
        val current = mutableState.value
        return current.accountId == context.accountId && current.sessionEpoch == context.sessionEpoch
    }

    @Synchronized
    fun clearCompletedLogout(): Boolean {
        val current = mutableState.value
        if (current.logoutPhase != LogoutPhase.REMOTE_CONFIRMED) return false
        val epoch = nextEpoch()

        mutableState.value = AccountSessionState(
            identityGeneration = nextIdentityGeneration(),
            permissionGeneration = epoch,
            sessionEpoch = epoch,
        )
        return true
    }

    private fun isLogoutLocked(): Boolean =
        mutableState.value.logoutPhase != LogoutPhase.NOT_LOGGING_OUT

    private fun nextEpoch(): Long {
        val current = mutableState.value.sessionEpoch
        return if (current == Long.MAX_VALUE) Long.MAX_VALUE else current + 1
    }

    private fun nextIdentityGeneration(): Long {
        val current = mutableState.value.identityGeneration
        return if (current == Long.MAX_VALUE) Long.MAX_VALUE else current + 1
    }
}
