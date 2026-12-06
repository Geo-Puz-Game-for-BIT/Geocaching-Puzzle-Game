package com.bitse.geotreasure.data.account

import com.bitse.geotreasure.core.account.AccountAuth
import com.bitse.geotreasure.core.account.AccountContext
import com.bitse.geotreasure.core.account.AccountIdentity
import com.bitse.geotreasure.core.account.AccountSession
import com.bitse.geotreasure.core.account.AccountStateSessionBridge
import com.bitse.geotreasure.core.account.AccountStateStore
import com.bitse.geotreasure.core.account.InvalidationReason
import com.bitse.geotreasure.data.remote.AccountApiException
import com.bitse.geotreasure.data.remote.AccountAuthResult
import com.bitse.geotreasure.data.remote.AccountCurrentSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface AccountGateway {
    fun register(username: String, password: String): AccountAuthResult
    fun login(username: String, password: String): AccountAuthResult
    fun session(token: String): AccountCurrentSession
    fun logout(token: String)
}

data class StoredAccountCredentials(
    val token: String,
    val accountId: String,
    val sessionId: String,
    val identityGeneration: Long,
    val username: String? = null,
)

interface AccountCredentialStore {
    suspend fun read(): StoredAccountCredentials?
    suspend fun write(value: StoredAccountCredentials)
    suspend fun clear()
}

data class AccountOperationState(
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Runtime owner for D account state, token, and HTTP mutations.
 *
 * UI observes [accountState] and [operation], while all consumers keep using
 * the single [AccountSession] contract.
 */
class AccountRuntimeController(
    private val gateway: AccountGateway,
    private val credentials: AccountCredentialStore,
    private val stateStore: AccountStateStore = AccountStateStore(),
) : AccountSession {
    @Volatile
    private var token: String? = null

    private val sessionBridge = AccountStateSessionBridge(stateStore) { token }
    private val mutableOperation = MutableStateFlow(AccountOperationState())
    private val mutableUsername = MutableStateFlow<String?>(null)

    val accountState: StateFlow<com.bitse.geotreasure.core.account.AccountSessionState> =
        stateStore.state
    val operation: StateFlow<AccountOperationState> = mutableOperation.asStateFlow()
    val username: StateFlow<String?> = mutableUsername.asStateFlow()

    override val context: StateFlow<AccountContext> = sessionBridge.context

    override fun currentAuth(): AccountAuth? = sessionBridge.currentAuth()

    override fun currentIdentity(): AccountIdentity? = sessionBridge.currentIdentity()

    suspend fun register(username: String, password: String) {
        submit { gateway.register(username, password) }
    }

    suspend fun login(username: String, password: String) {
        submit { gateway.login(username, password) }
    }

    suspend fun restoreSession() {
        val stored = credentials.read()
        if (stored == null) {
            mutableUsername.value = null
            return
        }
        token = stored.token
        mutableUsername.value = stored.username
        try {
            val current = withContext(Dispatchers.IO) {
                gateway.session(stored.token)
            }
            completeAuthentication(
                token = stored.token,
                accountId = current.user.id,
                sessionId = current.session.id,
                username = current.user.username,
            )
        } catch (error: AccountApiException) {
            if (error.isExplicitSessionInvalidation()) {
                stateStore.onExplicitInvalidation(error.toInvalidationReason())
                token = null
                mutableUsername.value = null
                credentials.clear()
            } else {
                stateStore.onOfflineStartup(stored.accountId, stored.sessionId)
            }
        }
    }

    suspend fun logout() {
        val activeToken = token ?: return
        val pendingRemoteLogout = accountState.value.lifecycle ==
            com.bitse.geotreasure.core.account.AccountLifecycle.LOCKED_PENDING_REMOTE_LOGOUT
        if (!pendingRemoteLogout && !stateStore.beginLogout()) return
        mutableOperation.value = AccountOperationState(isSubmitting = true)
        try {
            withContext(Dispatchers.IO) {
                gateway.logout(activeToken)
            }
            stateStore.confirmRemoteLogout()
            stateStore.clearCompletedLogout()
            token = null
            mutableUsername.value = null
            credentials.clear()
            mutableOperation.value = AccountOperationState()
        } catch (error: Throwable) {
            mutableOperation.value = AccountOperationState(
                isSubmitting = false,
                errorMessage = error.message ?: "退出请求未确认，请重试",
            )
        }
    }

    private suspend fun submit(call: () -> AccountAuthResult) {
        mutableOperation.value = AccountOperationState(isSubmitting = true)
        try {
            val result = withContext(Dispatchers.IO) {
                call()
            }
            completeAuthentication(
                token = result.token,
                accountId = result.user.id,
                sessionId = result.session.id,
                username = result.user.username,
            )
            mutableOperation.value = AccountOperationState()
        } catch (error: Throwable) {
            mutableOperation.value = AccountOperationState(
                isSubmitting = false,
                errorMessage = error.toUserMessage(),
            )
        }
    }

    private suspend fun completeAuthentication(
        token: String,
        accountId: String,
        sessionId: String,
        username: String,
    ) {
        this.token = token
        mutableUsername.value = username
        stateStore.onAuthenticated(accountId, sessionId)
        val state = stateStore.state.value
        credentials.write(
            StoredAccountCredentials(
                token = token,
                accountId = accountId,
                sessionId = sessionId,
                identityGeneration = state.identityGeneration,
                username = username,
            ),
        )
    }

    private fun Throwable.toUserMessage(): String = when (this) {
        is AccountApiException -> message
        else -> message ?: "账号请求失败，请稍后重试"
    }

    private fun AccountApiException.isExplicitSessionInvalidation(): Boolean =
        code in setOf(
            "AUTH_SESSION_INVALID",
            "AUTH_SESSION_REPLACED",
            "AUTH_SESSION_LOGGED_OUT",
        )

    private fun AccountApiException.toInvalidationReason(): InvalidationReason = when (code) {
        "AUTH_SESSION_REPLACED" -> InvalidationReason.REPLACED
        "AUTH_SESSION_LOGGED_OUT" -> InvalidationReason.LOGGED_OUT
        else -> InvalidationReason.INVALID
    }
}
