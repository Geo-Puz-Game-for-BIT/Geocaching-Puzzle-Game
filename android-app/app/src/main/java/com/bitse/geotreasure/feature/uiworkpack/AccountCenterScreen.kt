package com.bitse.geotreasure.feature.uiworkpack

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bitse.geotreasure.BuildConfig
import com.bitse.geotreasure.core.account.AccountLifecycle
import com.bitse.geotreasure.core.account.AccountSessionState
import com.bitse.geotreasure.core.ui.components.AppButton
import com.bitse.geotreasure.core.ui.components.AppButtonStyle
import com.bitse.geotreasure.core.ui.theme.OnSurface
import com.bitse.geotreasure.core.ui.theme.OnSurfaceVariant
import com.bitse.geotreasure.core.ui.theme.Primary
import com.bitse.geotreasure.core.ui.theme.Surface as BrandSurface
import com.bitse.geotreasure.data.account.AccountOperationState
import com.bitse.geotreasure.data.account.AccountRuntimeController
import kotlinx.coroutines.launch

/**
 * 账号中心（正式产品入口，2026-12-01；2026-12-02 真机反馈补齐正式产品结构）：
 * 地图右上头像进入，承载 A2 的状态→页面映射（AccountPageRouter）。
 * 在线/只读态页面：账号名片 + 探索记录（我的记录）+ 通用（设置·即将开放 / 关于·版本）
 * + 退出登录；mock 默认「未登录」→ 登录/注册页（登录/注册提交的校验归 D1/D2，mock 提交
 * 成功后进在线态）；状态源仍为 [MockAccountStateSource]（D1 未交付前的约定 mock）：
 * D 落地后仅需把真实 AccountState 映射到 [AccountWorkpackPhase]，本页 UI 不改。
 * 登录页 / 锁定页 / 退出待确认遮罩 / 离线只读横幅均为正式 UI（不再是 debug 演示件）。
 */
@Composable
fun AccountCenterScreen(
    controller: AccountRuntimeController,
    onBack: () -> Unit,
    onOpenRecords: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profileState by controller.accountState.collectAsState()
    val operation by controller.operation.collectAsState()
    val account = profileState.toUiModel(operation)
    val scope = rememberCoroutineScope()

    Box(modifier = modifier.fillMaxSize().background(BrandSurface)) {
        when (AccountPageRouter.pageFor(account.phase)) {
            AccountPage.BOOTSTRAP -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("正在初始化账号…", style = MaterialTheme.typography.bodyMedium, color = OnSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "初始化完成前不渲染任何业务页面",
                        style = AppTextDefaults.caption,
                        color = OnSurfaceVariant,
                    )
                }
            }

            AccountPage.LOGIN -> {
                LoginRegisterWorkpackScreen(
                    invalidReason = account.invalidReason,
                    externalSubmitting = operation.isSubmitting,
                    externalError = operation.errorMessage,
                    onSubmitCredentials = { username, password, isRegister ->
                        scope.launch {
                            if (isRegister) {
                                controller.register(username, password)
                            } else {
                                controller.login(username, password)
                            }
                        }
                    },
                    showDemoHelpers = false,
                )
            }

            AccountPage.BUSINESS, AccountPage.BUSINESS_READONLY -> AccountCenterContent(
                accountId = account.accountId,
                sessionVersion = account.sessionVersion,
                readonly = account.phase == AccountWorkpackPhase.OFFLINE_READONLY,
                onBack = onBack,
                onOpenRecords = onOpenRecords,
                onLogout = { scope.launch { controller.logout() } },
            )

            AccountPage.LOCKED -> AccountLockedScreen(
                phase = account.phase,
                hint = null,
                onRetryUnlock = { scope.launch { controller.logout() } },
            )

            AccountPage.LOGOUT_LOCK -> AccountLockedScreen(
                phase = account.phase,
                hint = account.pendingLogoutHint ?: "退出请求未完成 · 可重试；未收到服务端终态前不显示登录页",
                onRetryUnlock = { scope.launch { controller.logout() } },
            )
        }
    }
}

private fun AccountSessionState.toUiModel(operation: AccountOperationState): AccountUiModel {
    val phase = when (lifecycle) {
        AccountLifecycle.SIGNED_OUT,
        AccountLifecycle.SIGNING_IN,
        -> AccountWorkpackPhase.INVALID_RELOGIN
        AccountLifecycle.VALID_ONLINE -> AccountWorkpackPhase.VALID_ONLINE
        AccountLifecycle.UNVALIDATED_OFFLINE,
        AccountLifecycle.TRANSIENT_UNAVAILABLE,
        -> AccountWorkpackPhase.OFFLINE_READONLY
        AccountLifecycle.SESSION_INVALID -> AccountWorkpackPhase.INVALID_RELOGIN
        AccountLifecycle.LOCKED_PENDING_REMOTE_LOGOUT -> AccountWorkpackPhase.LOGOUT_PENDING
        AccountLifecycle.LOCKED_REMOTE_CONFIRMED -> AccountWorkpackPhase.LOCKED
    }
    val reason = when (invalidationReason) {
        com.bitse.geotreasure.core.account.InvalidationReason.REPLACED ->
            "账号已在其他设备登录，请重新登录"
        com.bitse.geotreasure.core.account.InvalidationReason.LOGGED_OUT ->
            "会话已退出，请重新登录"
        com.bitse.geotreasure.core.account.InvalidationReason.INVALID ->
            "登录状态已失效，请重新登录"
        else -> null
    }
    return AccountUiModel(
        accountId = accountId.orEmpty(),
        sessionVersion = identityGeneration.toInt(),
        phase = phase,
        invalidReason = reason ?: operation.errorMessage,
        pendingLogoutHint = operation.errorMessage,
    )
}

/** 有效在线 / 离线只读态的账号中心内容（2026-12-02 真机反馈：补齐正式产品结构）。 */
@Composable
private fun AccountCenterContent(
    accountId: String,
    sessionVersion: Int,
    readonly: Boolean,
    onBack: () -> Unit,
    onOpenRecords: () -> Unit,
    onLogout: () -> Unit,
) {
    var showAbout by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        // 顶栏：返回 + 标题
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Primary)
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回地图",
                    tint = Color.White,
                )
            }
            Text(
                "账号中心",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }

        // 账号名片
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(Primary.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = null,
                    tint = Primary,
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                accountId,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = OnSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (readonly) "离线只读 · 会话代次 $sessionVersion" else "有效在线 · 会话代次 $sessionVersion",
                style = AppTextDefaults.small,
                color = OnSurfaceVariant,
            )
        }

        Spacer(Modifier.height(20.dp))
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (readonly) {
                OfflineReadonlyBanner()
            }

            SectionLabel("探索记录")
            AccountMenuRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "我的记录",
                subtitle = "拼图碎片 · 打卡历史",
                onClick = onOpenRecords,
            )

            SectionLabel("通用")
            // “设置”已由“我的”页面提供，账号中心不再重复放置（真机反馈）。
            AccountMenuRow(
                icon = Icons.Rounded.Info,
                title = "关于",
                subtitle = "校园地标寻宝 ${BuildConfig.VERSION_NAME}" +
                    if (BuildConfig.DEBUG) "（调试版）" else "",
                onClick = { showAbout = true },
            )

            Spacer(Modifier.height(6.dp))
            // 退出登录（A2：先「退出待确认」遮罩，未收到服务端终态绝不进登录页）
            AppButton(
                text = "退出登录",
                onClick = onLogout,
                style = AppButtonStyle.Text,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) { Text("知道了") }
            },
            title = { Text("关于", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "校园地标寻宝 · 良乡校区",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnSurface,
                    )
                    Text(
                        "版本 ${BuildConfig.VERSION_NAME}" +
                            if (BuildConfig.DEBUG) "（debug 构建）" else "（release 构建）",
                        style = AppTextDefaults.small,
                        color = OnSurfaceVariant,
                    )
                    Text(
                        "账号与数据状态由 D 数据恢复模块接入后实时驱动，当前界面为 A2 工作包正式 UI。",
                        style = AppTextDefaults.small,
                        color = OnSurfaceVariant,
                    )
                }
            },
        )
    }
}

/** 分组小标题 */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = AppTextDefaults.caption,
        fontWeight = FontWeight.Bold,
        color = OnSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
    )
}

/** 账号中心菜单行（图标 + 标题 + 副标题 + 尾部角标/箭头） */
@Composable
private fun AccountMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailingLabel: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .clickable(enabled = enabled && onClick != null) { onClick?.invoke() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) Primary else OnSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) OnSurface else OnSurfaceVariant,
            )
            Text(subtitle, style = AppTextDefaults.small, color = OnSurfaceVariant)
        }
        if (trailingLabel != null) {
            Text(
                trailingLabel,
                style = AppTextDefaults.caption,
                color = OnSurfaceVariant,
                modifier = Modifier
                    .background(OnSurfaceVariant.copy(alpha = 0.12f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        } else if (onClick != null) {
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = OnSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 本文件内的轻量文字样式引用（避免与 demo 文件互相依赖）。 */
private object AppTextDefaults {
    val small @Composable get() = com.bitse.geotreasure.core.ui.theme.AppText.small
    val caption @Composable get() = com.bitse.geotreasure.core.ui.theme.AppText.caption
}
