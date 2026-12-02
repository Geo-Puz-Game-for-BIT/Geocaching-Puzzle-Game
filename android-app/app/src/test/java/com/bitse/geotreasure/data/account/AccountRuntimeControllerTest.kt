package com.bitse.geotreasure.data.account

import com.bitse.geotreasure.core.account.AccountLifecycle
import com.bitse.geotreasure.core.account.AccountStateStore
import com.bitse.geotreasure.data.remote.AccountAuthResult
import com.bitse.geotreasure.data.remote.AccountCurrentSession
import com.bitse.geotreasure.data.remote.AccountSessionDto
import com.bitse.geotreasure.data.remote.AccountUserDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRuntimeControllerTest {
    private val user = AccountUserDto("usr_1", "campus_player", "USER")
    private val session = AccountSessionDto("ses_1", "2026-12-02T08:00:00Z")

    private class FakeGateway : AccountGateway {
        var registerResult: AccountAuthResult? = null
        var loginResult: AccountAuthResult? = null
        var sessionResult: AccountCurrentSession? = null
        var logoutError: Throwable? = null
        var logoutCalls = 0

        override fun register(username: String, password: String): AccountAuthResult =
            requireNotNull(registerResult)

        override fun login(username: String, password: String): AccountAuthResult =
            requireNotNull(loginResult)

        override fun session(token: String): AccountCurrentSession =
            requireNotNull(sessionResult)

        override fun logout(token: String) {
            logoutCalls++
            logoutError?.let { throw it }
        }
    }

    private class MemoryCredentials : AccountCredentialStore {
        var value: StoredAccountCredentials? = null
        var cleared = 0

        override suspend fun read(): StoredAccountCredentials? = value

        override suspend fun write(value: StoredAccountCredentials) {
            this.value = value
        }

        override suspend fun clear() {
            cleared++
            value = null
        }
    }

    private fun controller(gateway: FakeGateway, credentials: MemoryCredentials): AccountRuntimeController =
        AccountRuntimeController(
            gateway = gateway,
            credentials = credentials,
            stateStore = AccountStateStore(),
        )

    @Test
    fun register_establishesOnlineSessionAndPersistsToken() = runBlocking {
        val gateway = FakeGateway().apply {
            registerResult = AccountAuthResult("token_register", session, user)
        }
        val credentials = MemoryCredentials()
        val controller = controller(gateway, credentials)

        controller.register("campus_player", "password-123")

        assertEquals(AccountLifecycle.VALID_ONLINE, controller.accountState.value.lifecycle)
        assertEquals("usr_1", controller.currentIdentity()?.accountId)
        assertEquals("token_register", controller.currentAuth()?.token)
        assertEquals("token_register", credentials.value?.token)
        assertEquals("usr_1", credentials.value?.accountId)
    }

    @Test
    fun login_replacesPersistedCredentials() = runBlocking {
        val gateway = FakeGateway().apply {
            loginResult = AccountAuthResult("token_login", session, user)
        }
        val credentials = MemoryCredentials().apply {
            value = StoredAccountCredentials("old", "usr_old", "ses_old", 2)
        }
        val controller = controller(gateway, credentials)

        controller.login("campus_player", "password-123")

        assertEquals("token_login", controller.currentAuth()?.token)
        assertEquals("token_login", credentials.value?.token)
    }

    @Test
    fun restore_validatesStoredTokenAndRestoresOnlineIdentity() = runBlocking {
        val gateway = FakeGateway().apply {
            sessionResult = AccountCurrentSession(session, user)
        }
        val credentials = MemoryCredentials().apply {
            value = StoredAccountCredentials("stored_token", "usr_1", "ses_1", 3)
        }
        val controller = controller(gateway, credentials)

        controller.restoreSession()

        assertEquals(AccountLifecycle.VALID_ONLINE, controller.accountState.value.lifecycle)
        assertEquals("stored_token", controller.currentAuth()?.token)
    }

    @Test
    fun logout_locksThenClearsCredentialsAfterRemoteConfirmation() = runBlocking {
        val gateway = FakeGateway().apply {
            loginResult = AccountAuthResult("token_login", session, user)
        }
        val credentials = MemoryCredentials()
        val controller = controller(gateway, credentials)
        controller.login("campus_player", "password-123")

        controller.logout()

        assertEquals(1, gateway.logoutCalls)
        assertEquals(AccountLifecycle.SIGNED_OUT, controller.accountState.value.lifecycle)
        assertNull(controller.currentAuth())
        assertNull(credentials.value)
        assertTrue(credentials.cleared > 0)
    }
}
