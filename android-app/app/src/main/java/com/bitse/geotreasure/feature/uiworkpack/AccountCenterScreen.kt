package com.bitse.geotreasure.feature.uiworkpack

import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bitse.geotreasure.core.ui.components.AppButton
import com.bitse.geotreasure.core.ui.components.AppButtonStyle
import com.bitse.geotreasure.core.ui.components.BannerBar
import com.bitse.geotreasure.core.ui.components.BannerTone
import com.bitse.geotreasure.core.ui.theme.OnSurface
import com.bitse.geotreasure.core.ui.theme.OnSurfaceVariant
import com.bitse.geotreasure.core.ui.theme.Primary
import com.bitse.geotreasure.core.ui.theme.Surface as BrandSurface
import kotlinx.coroutines.delay

/**
 * 账号中心（正式产品入口，2026-12-01）：
 * 地图右上头像进入，承载 A2 的状态→页面映射（AccountPageRouter）。
 *
 * 状态源仍为 [MockAccountStateSource]（D1 未交付前的约定 mock，不写死业务成功）：
 * D 落地后仅需把真实 AccountState 映射到 [AccountWorkpackPhase]，本页 UI 不改。
 * 登录页 / 锁定页 / 退出待确认遮罩 / 离线只读横幅均为正式 UI（不再是 debug 演示件）。
 */
@Composable
fun AccountCenterScreen(
    onBack: () -> Unit,
    onOpenRecords: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = remember { MockAccountStateSource() }
    val account by source.state.collectAsState()

    // mock 状态源：初始化后进入「有效在线」（D1 交付后由真实状态驱动同一 Phase）
    LaunchedEffect(Unit) {
        delay(600)
        source.setPhase(AccountWorkpackPhase.VALID_ONLINE)
    }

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
                    onLoginSuccess = { source.setPhase(AccountWorkpackPhase.VALID_ONLINE) },
                )
            }

            AccountPage.BUSINESS, AccountPage.BUSINESS_READONLY -> AccountCenterContent(
                accountId = account.accountId,
                sessionVersion = account.sessionVersion,
                readonly = account.phase == AccountWorkpackPhase.OFFLINE_READONLY,
                onBack = onBack,
                onOpenRecords = onOpenRecords,
                onLogout = { source.setPhase(AccountWorkpackPhase.LOGOUT_PENDING) },
            )

            AccountPage.LOCKED -> AccountLockedScreen(
                phase = account.phase,
                hint = null,
                onRetryUnlock = { source.setPhase(AccountWorkpackPhase.VALID_ONLINE) },
            )

            AccountPage.LOGOUT_LOCK -> AccountLockedScreen(
                phase = account.phase,
                hint = account.pendingLogoutHint ?: "退出请求未完成 · 可重试；未收到服务端终态前不显示登录页",
                onRetryUnlock = { source.setPhase(AccountWorkpackPhase.VALID_ONLINE) },
            )
        }
    }
}

/** 有效在线 / 离线只读态的账号中心内容。 */
@Composable
private fun AccountCenterContent(
    accountId: String,
    sessionVersion: Int,
    readonly: Boolean,
    onBack: () -> Unit,
    onOpenRecords: () -> Unit,
    onLogout: () -> Unit,
) {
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

        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            if (readonly) {
                OfflineReadonlyBanner()
            }

            // 账号信息卡
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(Primary.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = Primary)
                }
                Spacer(Modifier.size(14.dp))
                Column {
                    Text(accountId, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = OnSurface)
                    Text(
                        "会话代次 $sessionVersion · ${if (readonly) "离线只读" else "有效在线"}",
                        style = AppTextDefaults.small,
                        color = OnSurfaceVariant,
                    )
                }
            }

            // 入口：我的记录
            AppButton(
                text = "我的记录（拼图碎片 / 打卡历史）",
                onClick = onOpenRecords,
                style = AppButtonStyle.Tonal,
                modifier = Modifier.fillMaxWidth(),
            )

            // 退出登录（A2：先「退出待确认」遮罩，未收到服务端终态绝不进登录页）
            AppButton(
                text = "退出登录",
                onClick = onLogout,
                style = AppButtonStyle.Text,
                modifier = Modifier.fillMaxWidth(),
            )

            if (readonly) {
                BannerBar(
                    text = "离线只读期间：打卡、拍照提交、刷新不可用；数据恢复模块将在回到在线后自动重试。",
                    tone = BannerTone.Info,
                    icon = Icons.Rounded.CloudOff,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** 本文件内的轻量文字样式引用（避免与 demo 文件互相依赖）。 */
private object AppTextDefaults {
    val small get() = com.bitse.geotreasure.core.ui.theme.AppText.small
    val caption get() = com.bitse.geotreasure.core.ui.theme.AppText.caption
}
