package com.bitse.geotreasure.feature.uiworkpack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A2/A3 契约单测：页面映射、四态恢复规则、提交防重、业务忙抑制。 */
class A2AccountContractTest {

    // ---- 账号状态 → 页面映射（D1 六态）----

    @Test
    fun `phase to page mapping`() {
        assertEquals(AccountPage.BOOTSTRAP, AccountPageRouter.pageFor(AccountWorkpackPhase.INITIALIZING))
        assertEquals(AccountPage.BUSINESS, AccountPageRouter.pageFor(AccountWorkpackPhase.VALID_ONLINE))
        assertEquals(AccountPage.BUSINESS_READONLY, AccountPageRouter.pageFor(AccountWorkpackPhase.OFFLINE_READONLY))
        assertEquals(AccountPage.LOCKED, AccountPageRouter.pageFor(AccountWorkpackPhase.LOCKED))
        assertEquals(AccountPage.LOGOUT_LOCK, AccountPageRouter.pageFor(AccountWorkpackPhase.LOGOUT_PENDING))
        assertEquals(AccountPage.LOGIN, AccountPageRouter.pageFor(AccountWorkpackPhase.INVALID_RELOGIN))
    }

    @Test
    fun `locked and logout pending never map to login page`() {
        // 未收到服务端终态绝不显示登录页
        assertNotEquals(AccountPage.LOGIN, AccountPageRouter.pageFor(AccountWorkpackPhase.LOGOUT_PENDING))
        // 主动锁定进锁定页，不提供只读
        assertNotEquals(AccountPage.BUSINESS_READONLY, AccountPageRouter.pageFor(AccountWorkpackPhase.LOCKED))
    }

    // ---- 生命周期 key：账号 + 会话代次 ----

    @Test
    fun `lifecycle key includes account and session`() {
        val a = AccountUiModel("u1", 1, AccountWorkpackPhase.VALID_ONLINE)
        val b = a.copy(sessionVersion = 2)
        val c = a.copy(accountId = "u2")
        assertNotEquals(a.lifecycleKey, b.lifecycleKey)
        assertNotEquals(a.lifecycleKey, c.lifecycleKey)
        assertEquals("u1#1", a.lifecycleKey)
    }

    // ---- 模块四态：错误 ≠ 空、未恢复不当作零 ----

    @Test
    fun `count hidden while loading or error`() {
        val loading = ModuleRecoveryState(RecoveryModule.MAP_PROGRESS, ModuleLoadPhase.LOADING, itemCount = 0)
        val error = ModuleRecoveryState(RecoveryModule.MAP_PROGRESS, ModuleLoadPhase.ERROR_RETRY, itemCount = 0)
        assertFalse(RecoveryRules.mayShowCount(loading))
        assertFalse(RecoveryRules.mayShowCount(error))
        assertTrue(RecoveryRules.mayShowCount(ModuleRecoveryState(RecoveryModule.MAP_PROGRESS, ModuleLoadPhase.EMPTY, itemCount = 0)))
        assertTrue(RecoveryRules.mayShowCount(ModuleRecoveryState(RecoveryModule.MAP_PROGRESS, ModuleLoadPhase.READY, itemCount = 5)))
    }

    @Test
    fun `error and empty are visually distinct`() {
        assertTrue(RecoveryRules.visuallyDistinct(ModuleLoadPhase.ERROR_RETRY, ModuleLoadPhase.EMPTY))
        assertFalse(RecoveryRules.visuallyDistinct(ModuleLoadPhase.EMPTY, ModuleLoadPhase.EMPTY))
        // 错误态标记 isError，供 UI 上色
        assertTrue(ModuleLoadPhase.ERROR_RETRY.isError)
        assertFalse(ModuleLoadPhase.EMPTY.isError)
    }

    // ---- 提交防重 ----

    @Test
    fun `submit guard blocks while submitting or blank fields`() {
        assertFalse(SubmitGuard.canSubmit(isSubmitting = true, "user", "password-123"))
        assertFalse(SubmitGuard.canSubmit(isSubmitting = false, "", "password-123"))
        assertFalse(SubmitGuard.canSubmit(isSubmitting = false, "user", "  "))
        assertTrue(SubmitGuard.canSubmit(isSubmitting = false, "user", "password-123"))
    }

    @Test
    fun `submit guard follows username and password format requirements`() {
        assertFalse(SubmitGuard.canSubmit(isSubmitting = false, "ab", "password-123"))
        assertFalse(SubmitGuard.canSubmit(isSubmitting = false, "a".repeat(21), "password-123"))
        assertFalse(SubmitGuard.canSubmit(isSubmitting = false, "campus-player", "password-123"))
        assertFalse(SubmitGuard.canSubmit(isSubmitting = false, "campus_player", "password-123"))
        assertFalse(SubmitGuard.canSubmit(isSubmitting = false, "用户123", "password-123"))
        assertFalse(SubmitGuard.canSubmit(isSubmitting = false, "campus123", "1234567"))
        assertFalse(SubmitGuard.canSubmit(isSubmitting = false, "campus123", "x".repeat(65)))
        assertTrue(SubmitGuard.canSubmit(isSubmitting = false, "123", "password-123"))
        assertTrue(SubmitGuard.canSubmit(isSubmitting = false, "1234567890", "password-123"))
        assertTrue(SubmitGuard.canSubmit(isSubmitting = false, "Campus", "password-123"))
        assertTrue(SubmitGuard.canSubmit(isSubmitting = false, "Zym123", "password-123"))
        assertTrue(SubmitGuard.canSubmit(isSubmitting = false, "abc", "12345678"))
    }

    @Test
    fun `login keeps legacy username compatibility`() {
        assertTrue(
            SubmitGuard.canSubmit(
                isSubmitting = false,
                username = "legacy_user",
                password = "password-123",
                isRegister = false,
            ),
        )
    }

    @Test
    fun `account business status removes internal session wording`() {
        assertEquals("已登录", AccountWorkpackPhase.VALID_ONLINE.label)
        assertEquals("离线只读", AccountWorkpackPhase.OFFLINE_READONLY.label)
    }

    // ---- mock 状态源：不写死业务成功，可切任意态 ----

    @Test
    fun `mock source can enter invalid and back`() {
        val src = MockAccountStateSource()
        assertEquals(AccountWorkpackPhase.INITIALIZING, src.state.value.phase)
        src.setPhase(AccountWorkpackPhase.INVALID_RELOGIN, invalidReason = "replaced")
        assertEquals(AccountWorkpackPhase.INVALID_RELOGIN, src.state.value.phase)
        assertEquals("replaced", src.state.value.invalidReason)
        src.switchAccount("u9")
        assertEquals("u9", src.state.value.accountId)
        assertEquals(1, src.state.value.sessionVersion)
    }

    // ---- A3：业务忙抑制矩阵 ----

    @Test
    fun `gate animation suppressed when busy`() {
        BusinessActivityKind.entries
            .filter { it != BusinessActivityKind.NONE }
            .forEach { kind ->
                assertTrue(
                    "kind=$kind 应抑制",
                    LifecycleRules.shouldSuppressGateAnimation(BusinessBusyState(kind, isMapForeground = true)),
                )
            }
        assertFalse(
            LifecycleRules.shouldSuppressGateAnimation(
                BusinessBusyState(BusinessActivityKind.NONE, isMapForeground = true),
            ),
        )
    }

    @Test
    fun `gate animation suppressed when map not foreground`() {
        assertTrue(
            LifecycleRules.shouldSuppressGateAnimation(
                BusinessBusyState(BusinessActivityKind.NONE, isMapForeground = false),
            ),
        )
    }
}
