package com.bitse.geotreasure.feature.uiworkpack

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PersonPinCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitse.geotreasure.core.ui.theme.AppText
import com.bitse.geotreasure.core.ui.theme.HairLine
import com.bitse.geotreasure.core.ui.theme.OnPrimaryContainer
import com.bitse.geotreasure.core.ui.theme.OnSurface
import com.bitse.geotreasure.core.ui.theme.OnSurfaceVariant
import com.bitse.geotreasure.core.ui.theme.Primary
import com.bitse.geotreasure.core.ui.theme.PrimaryContainer
import com.bitse.geotreasure.core.ui.theme.Radius
import com.bitse.geotreasure.core.ui.theme.Surface as BrandSurface
import com.bitse.geotreasure.core.ui.theme.WarningContainer
import com.bitse.geotreasure.core.ui.theme.OnWarningContainer

/**
 * A1 控件集：三视野切换、跟随态指示、预览横幅、门入口引导。
 * 视觉规范沿用现有主题 token；点击区域 ≥48dp；文字与形状不只依赖颜色。
 */

private val MODE_ICONS = mapOf(
    MapViewMode.GLOBAL to Icons.Rounded.Map,
    MapViewMode.CAMPUS to Icons.Rounded.LocationOn,
    MapViewMode.FOLLOW to Icons.Rounded.MyLocation,
)

/** 三视野切换器：三个主要视野（预览不占位，作为校区视图附加状态）。 */
@Composable
fun ViewModeSwitcher(
    selected: MapViewMode,
    onSelect: (MapViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = Radius.button,
        color = BrandSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, HairLine),
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MapViewMode.entries.forEach { mode ->
                val isSel = mode == selected
                Row(
                    modifier = Modifier
                        .widthIn(min = 84.dp)
                        .heightIn(min = 48.dp)
                        .clipClick {
                            if (!isSel) onSelect(mode)
                        }
                        .background(
                            if (isSel) PrimaryContainer else Color.Transparent,
                            Radius.button,
                        )
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        MODE_ICONS.getValue(mode),
                        contentDescription = null,
                        tint = if (isSel) OnPrimaryContainer else OnSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        mode.label,
                        style = AppText.small.copy(fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium),
                        color = if (isSel) OnPrimaryContainer else OnSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 跟随内状态条：跟随中 / 暂时查看 + 「回到我」。 */
@Composable
fun FollowPhaseChip(
    phase: FollowPhase,
    onResumeFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(shape = Radius.button, color = BrandSurface, border = androidx.compose.foundation.BorderStroke(1.dp, HairLine)) {
            Row(
                Modifier.padding(horizontal = 12.dp).heightIn(min = 40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(
                            if (phase == FollowPhase.FOLLOWING) Primary else Color(0xFFB08900),
                            CircleShape,
                        ),
                )
                Text(
                    phase.label,
                    style = AppText.small.copy(fontWeight = FontWeight.Bold),
                    color = OnSurface,
                )
                // 形状/文字冗余：不只用颜色区分两态
                Text(
                    if (phase == FollowPhase.FOLLOWING) "（持续追踪）" else "（已暂停追踪）",
                    style = AppText.caption,
                    color = OnSurfaceVariant,
                )
            }
        }
        if (phase == FollowPhase.TEMP_VIEW) {
            Surface(
                shape = Radius.button,
                color = Primary,
                contentColor = Color.White,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Row(
                    Modifier.clickable { onResumeFollow() }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("回到我", style = AppText.small.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}

/** 预览横幅：常驻、标注「非当前位置」、附「回到当前位置」。 */
@Composable
fun CampusPreviewBanner(
    state: CampusPreviewState,
    onExitPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(WarningContainer, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            Icons.Rounded.FlipToBack,
            contentDescription = null,
            tint = OnWarningContainer,
            modifier = Modifier.size(18.dp),
        )
        Text(
            state.bannerText,
            style = AppText.small.copy(fontWeight = FontWeight.Bold),
            color = OnWarningContainer,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = OnWarningContainer.copy(alpha = 0.10f),
            contentColor = OnWarningContainer,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(
                "回到当前位置",
                style = AppText.small.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.clickable { onExitPreview() }.padding(horizontal = 12.dp, vertical = 12.dp),
            )
        }
    }
}

/**
 * 门入口引导（按 G01 统一样式；显隐独立于地标 reveal 逻辑）：
 * - 常态：门口拱门轮廓 + 名称小字 + 柔和亮光；
 * - 靠近：亮光增强 + 「前往X校区」短文字 + 箭头（13sp 起试）；
 * - 定位不稳定：只显示「定位不稳定，正在确认」，不伪装流畅。
 */
@Composable
fun GateGuideMarker(
    state: GateGuideState,
    onOpenCard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val near = state.level == GateGuideLevel.NEAR
    val glow by animateFloatAsState(
        targetValue = if (near) 0.55f else 0.22f,
        animationSpec = tween(durationMillis = ViewTransition.GATE_FEEDBACK_B.durationMs),
        label = "gateGlow",
    )
    Column(
        modifier = modifier.widthIn(min = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state.positionUncertain && near) {
            Surface(shape = RoundedCornerShape(10.dp), color = BrandSurface, border = androidx.compose.foundation.BorderStroke(1.dp, HairLine)) {
                Text(
                    "定位不稳定，正在确认",
                    style = AppText.caption,
                    color = OnSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        // 门口亮光（柔和光晕，靠近增强）
        Box(
            Modifier
                .size(if (near) 44.dp else 30.dp)
                .alpha(glow)
                .background(Color(0xFFFFF3C4), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // 拱门轮廓（形状与地标水滴区分；描边图形不只靠颜色）
            Box(
                Modifier
                    .size(22.dp)
                    .border(
                        width = if (near) 3.dp else 2.dp,
                        brush = androidx.compose.ui.graphics.SolidColor(if (near) Primary else OnSurfaceVariant),
                        shape = RoundedCornerShape(topStart = 11.dp, topEnd = 11.dp),
                    ),
            )
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (near) PrimaryContainer else BrandSurface,
            border = androidx.compose.foundation.BorderStroke(1.dp, HairLine),
            modifier = Modifier.heightIn(min = GATE_TOUCH_TARGET_DP.dp),
        ) {
            Column(
                Modifier.clickable { onOpenCard() }.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    state.gateName,
                    style = AppText.caption.copy(fontWeight = FontWeight.Bold),
                    color = OnSurface,
                    textAlign = TextAlign.Center,
                )
                if (near) {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "前往${state.targetCampusLabel}",
                            fontSize = GATE_GUIDE_TEXT_SP.sp,
                            fontWeight = FontWeight.Bold,
                            color = OnPrimaryContainer,
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "通行方向箭头",
                            tint = OnPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 轻量门详情卡入口说明（复用底部卡片范式由宿主页面承载；此处只做示意行）。 */
@Composable
fun GateCardSummary(
    state: GateGuideState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = BrandSurface,
        contentColor = OnSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, HairLine),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${state.gateName} · 连接${state.targetCampusLabel}",
                    style = AppText.body.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                Text("关闭", style = AppText.small, color = Primary, modifier = Modifier.clickable { onClose() }.padding(8.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "正常通过无需确认；卡片关闭不影响定位与真实过门判断。若长时间未自动切换，可在此查看定位状态说明。",
                style = AppText.caption,
                color = OnSurfaceVariant,
            )
        }
    }
}

private fun Modifier.clipClick(onClick: () -> Unit): Modifier =
    this.then(
        Modifier.clickable(onClick = onClick),
    )
