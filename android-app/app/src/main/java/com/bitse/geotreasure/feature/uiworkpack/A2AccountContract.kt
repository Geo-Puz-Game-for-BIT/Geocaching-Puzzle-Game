package com.bitse.geotreasure.feature.uiworkpack

/**
 * A2 账号与恢复界面 · 契约与纯逻辑（A_UI与交互工作包 2026-11-24）。
 *
 * D1 统一账号状态接口尚未实现：本文件按 D1 交付描述定义 A 侧只读镜像
 * （AccountWorkpackPhase），由 MockAccountStateSource 提供演示状态。
 * D 落地后直接把真实 AccountState 映射到同一 Phase，UI 不改。
 */

/**
 * D1 六类账号权限状态（A 侧镜像）：
 * 有效在线 / 暂时网络服务异常（仍归有效在线提示）/ 未验证只读 /
 * 主动锁定 / 退出待确认 / 明确失效需重新登录。
 */
enum class AccountWorkpackPhase(val label: String) {
    /** 初始化中：尚未取得任何账号状态。 */
    INITIALIZING("初始化中"),

    /** 已登录且联网验证通过：可发受保护请求。 */
    VALID_ONLINE("已登录"),

    /** 离线未验证只读：仅本人可校验缓存只读，受保护操作置灰。 */
    OFFLINE_READONLY("离线只读"),

    /** 主动锁定：进锁定页，不提供只读（A 回执第 8 条）。 */
    LOCKED("主动锁定"),

    /** 退出待确认：锁定遮罩页 + 重试，未收到服务端终态绝不显示登录页。 */
    LOGOUT_PENDING("退出待确认"),

    /** 明确失效：一次性提示后进登录页，由 D 终态驱动。 */
    INVALID_RELOGIN("已失效 · 重新登录"),
}

/** 账号上下文镜像（D1：accountId / sessionVersion / 失效原因）。 */
data class AccountUiModel(
    val accountId: String,
    val sessionVersion: Int,
    val phase: AccountWorkpackPhase,
    val invalidReason: String? = null,
    val pendingLogoutHint: String? = null,
) {
    /** 生命周期 key：账号 + 会话代次（A 回执配套需求 2：账号 keyed 重建）。 */
    val lifecycleKey: String get() = "$accountId#$sessionVersion"
}

/** 账号状态 → 页面映射表（纯函数，单测覆盖）。 */
enum class AccountPage(val label: String) {
    /** 初始化：最小进度指示，不渲染任何业务页面。 */
    BOOTSTRAP("初始化"),

    /** 有效在线：正常业务页面（宿主导航承载，演示页仅示意）。 */
    BUSINESS("业务页面"),

    /** 离线未验证只读：业务页面 + 常驻离线横幅，受保护操作置灰。 */
    BUSINESS_READONLY("业务页面（离线只读）"),

    /** 主动锁定：全屏锁定页（凭据解锁动作按 D 统一约定）。 */
    LOCKED("锁定页"),

    /** 退出待确认：全屏锁定遮罩 + 重试；不进登录页。 */
    LOGOUT_LOCK("退出遮罩"),

    /** 明确失效：登录页（一次性提示失效原因）。 */
    LOGIN("登录页"),
}

object AccountPageRouter {
    fun pageFor(phase: AccountWorkpackPhase): AccountPage = when (phase) {
        AccountWorkpackPhase.INITIALIZING -> AccountPage.BOOTSTRAP
        AccountWorkpackPhase.VALID_ONLINE -> AccountPage.BUSINESS
        AccountWorkpackPhase.OFFLINE_READONLY -> AccountPage.BUSINESS_READONLY
        AccountWorkpackPhase.LOCKED -> AccountPage.LOCKED
        AccountWorkpackPhase.LOGOUT_PENDING -> AccountPage.LOGOUT_LOCK
        AccountWorkpackPhase.INVALID_RELOGIN -> AccountPage.LOGIN
    }
}

/**
 * 数据模块四态（A 回执第 7 条硬规范）：加载 / 真空 / 错误重试 / 成功。
 * 错误态与空态视觉必须可区分；模块失败不变零、不注销、不清其他模块。
 */
enum class ModuleLoadPhase(val label: String, val isError: Boolean) {
    LOADING("恢复中", false),
    EMPTY("暂无记录", false),
    ERROR_RETRY("加载失败", true),
    READY("已加载", false),
}

/** 地图/探索/拼图照片三个恢复模块（G04 口径：地图进度/探索记录/拼图详情）。 */
enum class RecoveryModule(val label: String) {
    MAP_PROGRESS("地图进度"),
    EXPLORATION("探索记录"),
    PUZZLE("拼图与照片"),
}

data class ModuleRecoveryState(
    val module: RecoveryModule,
    val phase: ModuleLoadPhase,
    val detail: String = "",
    val itemCount: Int? = null,
)

object RecoveryRules {
    /** 「未恢复不当作零」：只有 READY/EMPTY 才允许展示计数，LOADING/ERROR 不展示。 */
    fun mayShowCount(state: ModuleRecoveryState): Boolean = when (state.phase) {
        ModuleLoadPhase.READY, ModuleLoadPhase.EMPTY -> true
        ModuleLoadPhase.LOADING, ModuleLoadPhase.ERROR_RETRY -> false
    }

    /** 空态与错误态必须可区分：空态 = 成功完成但真空；错误 = 未取得结果。 */
    fun visuallyDistinct(a: ModuleLoadPhase, b: ModuleLoadPhase): Boolean {
        if (a == b) return false
        val errorLike = setOf(ModuleLoadPhase.ERROR_RETRY)
        val emptyLike = setOf(ModuleLoadPhase.EMPTY)
        if (a in errorLike && b in emptyLike) return true
        if (b in errorLike && a in emptyLike) return true
        return true
    }

    /** 登录就绪不等待所有模块恢复：任一模块终态（READY/EMPTY）即可显示。 */
    fun canEnterWhileRecovering(states: List<ModuleRecoveryState>): Boolean = states.isNotEmpty()
}

/** 登录/注册提交防重纯逻辑（UI 层落地：提交中禁用按钮、失败保留表单）。 */
object SubmitGuard {
    const val USERNAME_HINT = "用户名：3-20 位英文字母或数字"
    const val PASSWORD_HINT = "密码：8-64 位，支持任意字符"
    fun isUsernameValid(username: String) = Regex("^[A-Za-z0-9]{3,20}$").matches(username.trim())
    fun isPasswordValid(password: String) = password.codePointCount(0,password.length) in 8..64

    private val REGISTRATION_USERNAME_PATTERN = Regex("^[A-Za-z0-9]{3,20}$")

    fun canSubmit(
        isSubmitting: Boolean,
        username: String,
        password: String,
        isRegister: Boolean = true,
    ): Boolean {
        if (isSubmitting) return false
        val normalizedUsername = username.trim()
        return if (isRegister) {
            REGISTRATION_USERNAME_PATTERN.matches(normalizedUsername) &&
                password.codePointCount(0, password.length) in 8..64
        } else {
            normalizedUsername.codePointCount(0, normalizedUsername.length) in 1..64 &&
                password.codePointCount(0, password.length) in 1..64
        }
    }
}

// ---------------------------------------------------------------------------
// Mock 状态源：B/C/D 未实现接口前的按约定 mock（不写死为业务成功）
// ---------------------------------------------------------------------------

/** 账号状态 mock 源：可手动切到任意 Phase；不模拟「登录必然成功」。 */
class MockAccountStateSource {
    private val _state = kotlinx.coroutines.flow.MutableStateFlow(
        AccountUiModel(
            accountId = "demo-user-01",
            sessionVersion = 3,
            phase = AccountWorkpackPhase.INITIALIZING,
        ),
    )
    val state: kotlinx.coroutines.flow.StateFlow<AccountUiModel> = _state

    fun setPhase(phase: AccountWorkpackPhase, invalidReason: String? = null) {
        _state.value = _state.value.copy(
            phase = phase,
            invalidReason = invalidReason ?: _state.value.invalidReason.takeIf { phase == AccountWorkpackPhase.INVALID_RELOGIN },
        )
    }

    fun bumpSession() {
        _state.value = _state.value.copy(sessionVersion = _state.value.sessionVersion + 1)
    }

    /** 模拟账号切换：换 accountId + 代次清零（用于 keyed 重建演示）。 */
    fun switchAccount(newId: String) {
        _state.value = AccountUiModel(
            accountId = newId,
            sessionVersion = 1,
            phase = AccountWorkpackPhase.INITIALIZING,
        )
    }
}
