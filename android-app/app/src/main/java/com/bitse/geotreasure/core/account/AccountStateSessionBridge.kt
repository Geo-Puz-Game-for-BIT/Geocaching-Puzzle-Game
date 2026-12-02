package com.bitse.geotreasure.core.account

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Maps D's single account state machine onto C's [AccountSession] contract.
 *
 * The raw token stays in the D auth controller and is supplied lazily. It is
 * exposed only while protected requests are allowed.
 */
class AccountStateSessionBridge(
    private val store: AccountStateStore,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
    private val tokenProvider: () -> String?,
) : AccountSession {
    private val mutableContext = MutableStateFlow(store.state.value.toAccountContext())
    override val context: StateFlow<AccountContext> = mutableContext.asStateFlow()

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            store.state.collect { state ->
                mutableContext.value = state.toAccountContext()
            }
        }
    }

    override fun currentAuth(): AccountAuth? {
        val state = store.state.value
        val accountId = state.accountId ?: return null
        if (state.protectedRequestAccess != ProtectedRequestAccess.ALLOWED) return null
        val token = tokenProvider()?.takeIf { it.isNotBlank() } ?: return null
        return AccountAuth(
            token = token,
            identity = AccountIdentity(accountId, state.identityGeneration),
        )
    }

    override fun currentIdentity(): AccountIdentity? {
        val state = store.state.value
        return state.accountId?.let { AccountIdentity(it, state.identityGeneration) }
    }

    private fun AccountSessionState.toAccountContext(): AccountContext {
        val identity = accountId?.let { AccountIdentity(it, identityGeneration) }
        val mappedState = when (lifecycle) {
            AccountLifecycle.SIGNED_OUT -> AccountState.SIGNED_OUT
            AccountLifecycle.SIGNING_IN -> AccountState.SIGNING_IN
            AccountLifecycle.VALID_ONLINE -> AccountState.SIGNED_IN
            AccountLifecycle.UNVALIDATED_OFFLINE,
            AccountLifecycle.TRANSIENT_UNAVAILABLE,
            -> AccountState.OFFLINE
            AccountLifecycle.SESSION_INVALID -> AccountState.INVALIDATED
            AccountLifecycle.LOCKED_PENDING_REMOTE_LOGOUT,
            AccountLifecycle.LOCKED_REMOTE_CONFIRMED,
            -> AccountState.LOCKED
        }
        val auth = if (
            mappedState == AccountState.SIGNED_IN &&
            identity != null &&
            protectedRequestAccess == ProtectedRequestAccess.ALLOWED
        ) {
            tokenProvider()?.takeIf { it.isNotBlank() }?.let { AccountAuth(it, identity) }
        } else {
            null
        }
        return AccountContext(
            identity = identity,
            state = mappedState,
            auth = auth,
        )
    }
}
