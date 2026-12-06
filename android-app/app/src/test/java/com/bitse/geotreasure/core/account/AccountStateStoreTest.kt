package com.bitse.geotreasure.core.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountStateStoreTest {
    @Test
    fun networkFailureKeepsSessionAndAllowsOwnCache() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")

        store.onTransientFailure()

        assertEquals(AccountLifecycle.TRANSIENT_UNAVAILABLE, store.state.value.lifecycle)
        assertEquals(Verification.FAILED_TRANSIENT, store.state.value.verification)
        assertEquals(CacheAccess.READ_OWN, store.state.value.cacheAccess)
        assertEquals(ProtectedRequestAccess.RETRYABLE, store.state.value.protectedRequestAccess)
        assertEquals(InvalidationReason.NONE, store.state.value.invalidationReason)
    }

    @Test
    fun explicitReplacementDisablesCacheAndProtectedRequests() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")

        val changed = store.onExplicitInvalidation(InvalidationReason.REPLACED)
        val duplicate = store.onExplicitInvalidation(InvalidationReason.LOGGED_OUT)

        assertTrue(changed)
        assertFalse(duplicate)
        assertEquals(AccountLifecycle.SESSION_INVALID, store.state.value.lifecycle)
        assertEquals(CacheAccess.NONE, store.state.value.cacheAccess)
        assertEquals(ProtectedRequestAccess.DENIED, store.state.value.protectedRequestAccess)
        assertEquals(InvalidationReason.REPLACED, store.state.value.invalidationReason)
    }

    @Test
    fun staleRequestContextIsRejectedAfterAccountChange() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")
        val oldContext = store.beginRequest()

        store.onAuthenticated("usr_b", "ses_b")

        assertTrue(oldContext != null)
        assertFalse(store.isCurrent(requireNotNull(oldContext)))
        assertEquals("usr_b", store.state.value.accountId)
    }

    @Test
    fun activeLogoutStaysLockedUntilRemoteConfirmation() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")

        store.beginLogout()
        val acceptedDuringLock = store.onAuthenticated("usr_b", "ses_b")

        assertFalse(acceptedDuringLock)
        assertEquals(AccountLifecycle.LOCKED_PENDING_REMOTE_LOGOUT, store.state.value.lifecycle)
        assertEquals(LogoutPhase.LOCAL_LOCKED_REMOTE_PENDING, store.state.value.logoutPhase)
        assertEquals(CacheAccess.READ_OWN_RESULT, store.state.value.cacheAccess)
        assertEquals(ProtectedRequestAccess.DENIED, store.state.value.protectedRequestAccess)

        store.confirmRemoteLogout()

        assertEquals(AccountLifecycle.LOCKED_REMOTE_CONFIRMED, store.state.value.lifecycle)
        assertEquals(LogoutPhase.REMOTE_CONFIRMED, store.state.value.logoutPhase)
        assertEquals(CacheAccess.NONE, store.state.value.cacheAccess)
    }

    @Test
    fun unvalidatedOfflineSessionCanReadOwnCacheButCannotSendProtectedRequests() {
        val store = AccountStateStore()

        store.onOfflineStartup("usr_a", "ses_a")

        assertEquals(AccountLifecycle.UNVALIDATED_OFFLINE, store.state.value.lifecycle)
        assertEquals(Verification.UNVERIFIED, store.state.value.verification)
        assertEquals(CacheAccess.READ_OWN, store.state.value.cacheAccess)
        assertEquals(ProtectedRequestAccess.DENIED, store.state.value.protectedRequestAccess)
        assertNull(store.beginRequest())
    }

    @Test
    fun lateSessionValidationCannotReopenExplicitInvalidation() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")
        store.onExplicitInvalidation(InvalidationReason.REPLACED)

        val accepted = store.onSessionValidated("ses_a")

        assertFalse(accepted)
        assertEquals(AccountLifecycle.SESSION_INVALID, store.state.value.lifecycle)
        assertEquals(InvalidationReason.REPLACED, store.state.value.invalidationReason)
        assertEquals(ProtectedRequestAccess.DENIED, store.state.value.protectedRequestAccess)
        assertNull(store.beginRequest())
    }

    @Test
    fun validSessionValidationStillRecoversFromOfflineState() {
        val store = AccountStateStore()
        store.onOfflineStartup("usr_a", "ses_a")

        val accepted = store.onSessionValidated("ses_a")

        assertTrue(accepted)
        assertEquals(AccountLifecycle.VALID_ONLINE, store.state.value.lifecycle)
        assertEquals(ProtectedRequestAccess.ALLOWED, store.state.value.protectedRequestAccess)
    }

    @Test
    fun sameIdentityLockAdvancesPermissionButNotIdentityGeneration() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")
        val identityGeneration = store.state.value.identityGeneration
        val permissionGeneration = store.state.value.permissionGeneration

        store.beginLogout()

        assertEquals(identityGeneration, store.state.value.identityGeneration)
        assertTrue(store.state.value.permissionGeneration > permissionGeneration)
        assertTrue(store.state.value.sessionEpoch > permissionGeneration)
    }

    @Test
    fun completingLogoutAdvancesIdentityGenerationEvenWhenIdentityIsCleared() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")
        val identityGeneration = store.state.value.identityGeneration
        store.beginLogout()
        store.confirmRemoteLogout()

        store.clearCompletedLogout()

        assertNull(store.state.value.accountId)
        assertTrue(store.state.value.identityGeneration > identityGeneration)
        assertTrue(store.state.value.permissionGeneration > identityGeneration)
    }
}
