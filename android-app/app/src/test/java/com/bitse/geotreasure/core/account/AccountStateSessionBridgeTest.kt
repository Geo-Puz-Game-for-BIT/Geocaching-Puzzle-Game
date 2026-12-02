package com.bitse.geotreasure.core.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountStateSessionBridgeTest {
    @Test
    fun onlineStateMapsToSignedInWithSharedGeneration() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")
        val bridge = AccountStateSessionBridge(store) { "token-a" }

        val identity = requireNotNull(bridge.currentIdentity())
        assertEquals("usr_a", identity.accountId)
        assertEquals(store.state.value.identityGeneration, identity.sessionGeneration)
        assertEquals(AccountState.SIGNED_IN, bridge.context.value.state)
        assertEquals("token-a", bridge.currentAuth()?.token)
    }

    @Test
    fun offlineStateKeepsIdentityButDisablesProtectedRequests() {
        val store = AccountStateStore()
        store.onOfflineStartup("usr_a", "ses_a")
        val bridge = AccountStateSessionBridge(store) { "token-a" }

        assertEquals(AccountState.OFFLINE, bridge.context.value.state)
        assertTrue(bridge.context.value.canReadCacheOffline)
        assertNull(bridge.currentAuth())
        assertEquals("usr_a", bridge.currentIdentity()?.accountId)
    }

    @Test
    fun replacementInvalidatesTheCContext() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")
        val bridge = AccountStateSessionBridge(store) { "token-a" }

        store.onExplicitInvalidation(InvalidationReason.REPLACED)

        assertEquals(AccountState.INVALIDATED, bridge.context.value.state)
        assertNull(bridge.currentAuth())
        assertTrue(bridge.context.value.isBlocked)
    }

    @Test
    fun logoutRemainsLockedUntilTheServiceTransitionIsCleared() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")
        val bridge = AccountStateSessionBridge(store) { "token-a" }

        store.beginLogout()
        assertEquals(AccountState.LOCKED, bridge.context.value.state)
        assertNull(bridge.currentAuth())

        store.confirmRemoteLogout()
        assertEquals(AccountState.LOCKED, bridge.context.value.state)

        store.clearCompletedLogout()
        assertEquals(AccountState.SIGNED_OUT, bridge.context.value.state)
        assertNull(bridge.currentIdentity())
    }

    @Test
    fun startSignInIsExposedWithoutAnIdentityOrToken() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")
        val bridge = AccountStateSessionBridge(store) { "token-a" }

        assertTrue(store.beginSignIn())

        assertEquals(AccountState.SIGNING_IN, bridge.context.value.state)
        assertNull(bridge.currentIdentity())
        assertNull(bridge.currentAuth())
    }

    @Test
    fun callbackGuardRejectsResponsesFromThePreviousGeneration() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")
        val bridge = AccountStateSessionBridge(store) { "token-a" }
        val oldIdentity = bridge.currentIdentity()

        store.onAuthenticated("usr_b", "ses_b")

        assertTrue(AccountCallbackGuard.isStale(oldIdentity, bridge.currentIdentity()))
        assertFalse(AccountCallbackGuard.isStale(null, bridge.currentIdentity()))
    }

    @Test
    fun lateSessionValidationDoesNotExposeTheOldTokenAgain() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_old")
        val bridge = AccountStateSessionBridge(store) { "token-old" }
        store.onExplicitInvalidation(InvalidationReason.REPLACED)

        store.onSessionValidated("ses_old")

        assertEquals(AccountState.INVALIDATED, bridge.context.value.state)
        assertNull(bridge.currentAuth())
        assertTrue(bridge.context.value.isBlocked)
    }

    @Test
    fun sameIdentityLockKeepsTheCCallbackGenerationStable() {
        val store = AccountStateStore()
        store.onAuthenticated("usr_a", "ses_a")
        val bridge = AccountStateSessionBridge(store) { "token-a" }
        val identityGeneration = requireNotNull(bridge.currentIdentity()).sessionGeneration

        store.beginLogout()

        assertEquals(identityGeneration, bridge.currentIdentity()?.sessionGeneration)
        assertEquals(AccountState.LOCKED, bridge.context.value.state)
        assertNull(bridge.currentAuth())
    }
}
