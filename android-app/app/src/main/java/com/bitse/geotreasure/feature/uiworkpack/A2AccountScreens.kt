package com.bitse.geotreasure.feature.uiworkpack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bitse.geotreasure.core.ui.components.AppButton
import com.bitse.geotreasure.core.ui.components.AppButtonStyle
import com.bitse.geotreasure.core.ui.components.BannerBar
import com.bitse.geotreasure.core.ui.components.BannerTone
import com.bitse.geotreasure.core.ui.components.BrandHeader
import com.bitse.geotreasure.core.ui.components.InfoNote
import com.bitse.geotreasure.core.ui.components.SkeletonBox
import com.bitse.geotreasure.core.ui.theme.AppText
import com.bitse.geotreasure.core.ui.theme.ErrorContainer
import com.bitse.geotreasure.core.ui.theme.ErrorRed
import com.bitse.geotreasure.core.ui.theme.HairLine
import com.bitse.geotreasure.core.ui.theme.OnErrorContainer
import com.bitse.geotreasure.core.ui.theme.OnSurface
import com.bitse.geotreasure.core.ui.theme.OnSurfaceVariant
import com.bitse.geotreasure.core.ui.theme.Primary
import com.bitse.geotreasure.core.ui.theme.Radius
import com.bitse.geotreasure.core.ui.theme.Surface as BrandSurface

/**
 * A2 界面集：登录/注册、分模块恢复、主动锁定、退出待确认遮罩。
 * 所有动作只发到上层回调；网络接口未实现，不写死为业务成功。
 */

// ---------------------------------------------------------------------------
// 登录 / 注册（防重、失败保留表单、成功进入数据恢复）
// ---------------------------------------------------------------------------

@Composable
fun LoginRegisterWorkpackScreen(
    invalidReason: String?,
    onLoginSuccess: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    externalSubmitting: Boolean = false,
    externalError: String? = null,
    onSubmitCredentials: ((String, String, Boolean) -> Unit)? = null,
    /** 工作包演示辅助件（模拟失败按钮 / 约定注记）；正式入口（账号中心）传 false。 */
    showDemoHelpers: Boolean = true,
) {
    var isRegister by rememberSaveable { mutableStateOf(false) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var localSubmitting by rememberSaveable { mutableStateOf(false) }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    val isSubmitting = if (onSubmitCredentials != null) externalSubmitting else localSubmitting
    val errorMessage = if (onSubmitCredentials != null) externalError else localError

    Column(modifier = modifier.fillMaxSize().background(BrandSurface)) {
        // 顶部头方框：与地图页完全一致的品牌头图（2026-12-02 真机反馈）
        BrandHeader(onProfileClick = {})

        // 表单区：占满剩余空间并垂直居中（2026-12-02 真机反馈：字段置于屏幕中央）
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 可交互小白猫（p5.js 预览设计）：标题上方横向小路 + 绿树 + 来回踱步小猫，
            // 点击弹三句随机气泡并播放慵懒猫叫；独立区域不与 BrandHeader 重叠。
            CatOnPath()
            Text(
                if (isRegister) "注册新账号" else "登录拼迹",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = OnSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "发现校园的另一面",
                style = AppText.tiny,
                color = OnSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
            )
            if (invalidReason != null) {
                BannerBar(
                    text = invalidReason,
                    tone = BannerTone.Error,
                    icon = Icons.Rounded.ErrorOutline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it; localError = null },
                label = { Text("用户名") },
                supportingText = if (isRegister) {
                    { Text("3-20 位，仅可包含字母和数字") }
                } else {
                    null
                },
                singleLine = true,
                enabled = !isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; localError = null },
                label = { Text("密码") },
                supportingText = if (isRegister) {
                    { Text("8-64 位") }
                } else {
                    null
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                enabled = !isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            )
            // 防重：提交中禁用；失败保留表单（不清空 username/password）
            val canSubmit = SubmitGuard.canSubmit(isSubmitting, username, password, isRegister)
            if (isSubmitting) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(Modifier.height(20.dp))
                    Text("提交中…（防重：按钮已禁用）", style = AppText.small, color = OnSurfaceVariant)
                }
            }
            if (errorMessage != null) {
                BannerBar(
                    text = errorMessage.orEmpty(),
                    tone = BannerTone.Error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
            }
            AppButton(
                text = if (isRegister) "注册并进入恢复" else "登录",
                enabled = canSubmit,
                onClick = {
                    localError = null
                    if (onSubmitCredentials != null) {
                        onSubmitCredentials(username.trim(), password, isRegister)
                    } else {
                        localSubmitting = true
                        localSubmitting = false
                        onLoginSuccess?.invoke()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
            )
            AppButton(
                text = if (isRegister) "已有账号？去登录" else "没有账号？去注册",
                style = AppButtonStyle.Text,
                onClick = {
                    isRegister = !isRegister
                    localError = null
                },
                modifier = Modifier.fillMaxWidth(),
            )
            // 失败保留表单演示：模拟一次失败，表单不清空（仅工作包演示页显示）
            if (showDemoHelpers) {
                OutlinedButton(
                    onClick = { localError = "模拟提交失败：网络错误。表单内容已保留，可直接重试。" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    Text("（演示）模拟提交失败")
                }
                InfoNote(
                    text = "网络失败不会清除本地 Token，也不会自行踢回登录页；是否失效由 D 的终态驱动。",
                    icon = Icons.Rounded.CloudOff,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            } else {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 分模块恢复页：三模块各自四态（加载 / 真空 / 错误重试 / 成功）
// ---------------------------------------------------------------------------

@Composable
fun RecoveryWorkpackScreen(
    moduleStates: List<ModuleRecoveryState>,
    onRetryModule: (RecoveryModule) -> Unit,
    onEnterMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BrandSurface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        Text("数据恢复", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = OnSurface)
        Text(
            "登录就绪即可进入地图；各模块独立恢复，失败单独重试，失败不当作零进度。",
            style = AppText.small,
            color = OnSurfaceVariant,
        )
        moduleStates.forEach { state ->
            ModuleStateCard(state = state, onRetry = { onRetryModule(state.module) })
        }
        InfoNote(
            text = "「恢复中 / 加载失败」绝不显示为 0 个碎片；错误态（红，含重试）与空态（灰，「暂无记录」）视觉可区分。",
            icon = Icons.Rounded.Inbox,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        AppButton(
            text = "进入地图（不等全部恢复）",
            onClick = onEnterMap,
            modifier = Modifier.padding(bottom = 16.dp).fillMaxWidth(),
        )
    }
}

@Composable
private fun ModuleStateCard(state: ModuleRecoveryState, onRetry: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = Radius.card,
        color = BrandSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, HairLine),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    state.module.label,
                    style = AppText.body.copy(fontWeight = FontWeight.Bold),
                    color = OnSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(state.phase.label, style = AppText.caption, color = phaseColor(state.phase))
            }
            when (state.phase) {
                ModuleLoadPhase.LOADING -> {
                    SkeletonBox(Modifier.fillMaxWidth().height(18.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.6f).height(18.dp))
                }
                ModuleLoadPhase.EMPTY -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Inbox, contentDescription = null, tint = OnSurfaceVariant, modifier = Modifier.height(16.dp))
                        Text("暂无记录（服务端确认真空）", style = AppText.small, color = OnSurfaceVariant)
                    }
                }
                ModuleLoadPhase.ERROR_RETRY -> {
                    // 错误态：红底横幅 + 重试按钮（与空态明确不同）
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(ErrorContainer, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = OnErrorContainer, modifier = Modifier.height(18.dp))
                        Text(
                            "加载失败${if (state.detail.isBlank()) "" else "：${state.detail}"}（未取得结果，不当作 0）",
                            style = AppText.small,
                            color = OnErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.height(18.dp))
                        Spacer(Modifier.padding(start = 6.dp))
                        Text("重试本模块")
                    }
                }
                ModuleLoadPhase.READY -> {
                    Text(
                        "已恢复${state.itemCount?.let { " · $it 条" } ?: ""}${if (state.detail.isBlank()) "" else " · ${state.detail}"}",
                        style = AppText.small,
                        color = Primary,
                    )
                }
            }
        }
    }
}

private fun phaseColor(phase: ModuleLoadPhase): Color = when (phase) {
    ModuleLoadPhase.READY -> Primary
    ModuleLoadPhase.ERROR_RETRY -> ErrorRed
    ModuleLoadPhase.EMPTY -> OnSurfaceVariant
    ModuleLoadPhase.LOADING -> OnSurfaceVariant
}

// ---------------------------------------------------------------------------
// 主动锁定页 / 退出待确认遮罩
// ---------------------------------------------------------------------------

@Composable
fun AccountLockedScreen(
    phase: AccountWorkpackPhase,
    hint: String?,
    onRetryUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLogoutPending = phase == AccountWorkpackPhase.LOGOUT_PENDING
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BrandSurface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Rounded.Lock,
            contentDescription = null,
            tint = OnSurfaceVariant,
            modifier = Modifier.height(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            if (isLogoutPending) "正在退出…" else "账号已锁定",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = OnSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            hint ?: if (isLogoutPending) {
                "退出请求未收到服务端终态，已保持锁定并保留待处理信息；未显示登录页。"
            } else {
                "按 D 的统一约定解锁；不提供离线密码解锁。"
            },
            style = AppText.small,
            color = OnSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(20.dp))
        AppButton(text = "重试", onClick = onRetryUnlock, modifier = Modifier.fillMaxWidth())
        if (isLogoutPending) {
            Spacer(Modifier.height(8.dp))
            Text(
                "重试与联网重试均不保存密码；远端待确认期间不开放新账号登录。",
                style = AppText.caption,
                color = OnSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 离线只读横幅（业务页面顶部常驻；受保护操作置灰由宿主消费）
// ---------------------------------------------------------------------------

@Composable
fun OfflineReadonlyBanner(modifier: Modifier = Modifier) {
    BannerBar(
        text = "离线 · 未完成账号验证：仅可查看本人缓存（只读）。打卡、拍照提交、刷新不可用。",
        tone = BannerTone.Warn,
        icon = Icons.Rounded.CloudOff,
        modifier = modifier,
    )
}
