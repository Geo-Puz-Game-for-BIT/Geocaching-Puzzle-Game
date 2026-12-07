package com.bitse.geotreasure.feature.records

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwitchAccount
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bitse.geotreasure.app.ExplorationProgressStore
import com.bitse.geotreasure.core.model.CampusZone
import com.bitse.geotreasure.core.model.Landmark
import com.bitse.geotreasure.core.model.LiangxiangTreasureCatalog
import com.bitse.geotreasure.core.ui.components.AppTab
import com.bitse.geotreasure.core.ui.components.AppTabBar
import com.bitse.geotreasure.core.ui.components.LandmarkImage
import com.bitse.geotreasure.core.ui.theme.AppText
import com.bitse.geotreasure.core.ui.theme.ErrorRed
import com.bitse.geotreasure.core.ui.theme.OnSurface
import com.bitse.geotreasure.core.ui.theme.OnSurfaceVariant
import com.bitse.geotreasure.core.ui.theme.Primary
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import com.bitse.geotreasure.core.ui.theme.Radius
import com.bitse.geotreasure.core.ui.theme.RewardGold
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 片区进度行：一个 2×2 模块 = 一个校区片区 */
data class ZoneProgress(
    val zone: CampusZone,
    val label: String,
    val done: Int,
    val total: Int,
) {
    val complete: Boolean get() = done >= total
}

data class RecordsUiState(
    val completed: List<Landmark> = emptyList(),
    val zoneProgress: List<ZoneProgress> = emptyList(),
    /** 删除仅影响本页照片墙展示，不影响碎片与打卡记录（与原型文案一致） */
    val hiddenPhotoIds: Set<String> = emptySet(),
    val confirmDeleteId: String? = null,
) {
    val shards: Int get() = completed.size
    val doneMods: Int get() = zoneProgress.count { it.complete }
    val photos: List<Landmark> get() = completed.filter { it.id !in hiddenPhotoIds }
}

sealed interface RecordsAction {
    data class RequestDelete(val landmarkId: String) : RecordsAction
    data object ConfirmDelete : RecordsAction
    data object CancelDelete : RecordsAction
}

/** 片区标签：与原型 CN 映射一致（MP-A 南 / MP-B 北 / MP-C 东），顺序 南→北→东；P06 用全称 */
internal val ZONE_LABELS: List<Pair<CampusZone, String>> = listOf(
    CampusZone.SOUTH to "南校区",
    CampusZone.NORTH to "北校区",
    CampusZone.EAST to "东校区",
)

internal fun zoneProgressOf(completedIds: Set<String>): List<ZoneProgress> =
    ZONE_LABELS.map { (zone, label) ->
        val inZone = LiangxiangTreasureCatalog.landmarks.filter { it.campusZone == zone }
        ZoneProgress(
            zone = zone,
            label = label,
            done = inZone.count { it.id in completedIds },
            total = inZone.size,
        )
    }

class RecordsViewModel(progressStore: ExplorationProgressStore) : ViewModel() {
    private val mutableUiState = MutableStateFlow(RecordsUiState())
    val uiState: StateFlow<RecordsUiState> = mutableUiState.asStateFlow()

    init {
        viewModelScope.launch {
            progressStore.completedLandmarkIds.collect { ids ->
                val ordered = LiangxiangTreasureCatalog.landmarks.filter { it.id in ids }
                mutableUiState.update {
                    it.copy(completed = ordered, zoneProgress = zoneProgressOf(ids))
                }
            }
        }
    }

    fun onAction(action: RecordsAction) {
        when (action) {
            is RecordsAction.RequestDelete -> mutableUiState.update {
                it.copy(confirmDeleteId = action.landmarkId)
            }

            RecordsAction.ConfirmDelete -> mutableUiState.update {
                val target = it.confirmDeleteId ?: return@update it
                it.copy(hiddenPhotoIds = it.hiddenPhotoIds + target, confirmDeleteId = null)
            }

            RecordsAction.CancelDelete -> mutableUiState.update {
                it.copy(confirmDeleteId = null)
            }
        }
    }

    companion object {
        fun factory(progressStore: ExplorationProgressStore): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    RecordsViewModel(progressStore) as T
            }
    }
}

/**
 * P06 我的记录（原型 p06 对齐）：
 * 账号卡 / 三格统计 / 片区进度 / 打卡照片墙（3 列，私密角标 + 删除）/ 隐私提示 / 删除确认弹窗。
 * 照片 = 已完成打卡的地标实拍小图（真实进度推导，不预置演示照片）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordsScreen(
    viewModel: RecordsViewModel,
    /** 登录账号 id（来自 AccountSession 权威账号态）；空表示未登录，不得显示私人占位姓名。 */
    accountId: String = "",
    onBack: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenPuzzle: () -> Unit,
    /** 设置页动作：账号中心（切换/退出均在此完成）、开发者调试（跳地图展开调试面板）。 */
    onAccountCenter: () -> Unit = {},
    onOpenDebug: () -> Unit = {},
    /** 字体个性化：选项列表 / 当前选中 key / 选择回调（AppFontStore 提供）。 */
    fontOptions: List<com.bitse.geotreasure.core.ui.theme.AppFontOption> = emptyList(),
    currentFontKey: String = "",
    onSelectFont: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showSettings by remember { mutableStateOf(false) }
    var showFontPicker by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color(0xFFF8F7F2),
        topBar = {
            // P06 原型头栏：我的记录 18 Bold + 「<登录账号> · 已收 X/12 块碎片 · 照片 N 张」11.5
            com.bitse.geotreasure.core.ui.components.PageHeader(
                title = "我的记录",
                subtitle = "${accountId.ifBlank { "未登录" }} · 已收 ${state.shards}/12 块碎片 · 照片 ${state.photos.size} 张",
                onBack = onBack,
                actionIcon = Icons.Outlined.Settings,
                actionDescription = "设置",
                onAction = { showSettings = true },
            )
        },
        bottomBar = {
            // P06 原型：底部三 Tab 常驻，「我的」为选中态
            AppTabBar(
                current = AppTab.Records,
                shards = state.shards,
                onSelect = { tab ->
                    when (tab) {
                        AppTab.Explore -> onOpenMap()
                        AppTab.Puzzle -> onOpenPuzzle()
                        AppTab.Records -> Unit
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { AccountCard(accountId = accountId) }
            item {
                StatRow(
                    shards = state.shards,
                    doneMods = state.doneMods,
                    photoCount = state.photos.size,
                )
            }
            item { ZoneProgressCard(state.zoneProgress) }
            item {
                // P06 原型：照片区只有说明行「仅自己可见 · 共 N 张」，无大标题
                Text(
                    "仅自己可见 · 共 ${state.photos.size} 张",
                    style = AppText.body,
                    color = OnSurfaceVariant,
                )
            }
            if (state.photos.isEmpty()) {
                item { EmptyPhotos(onExplore = onOpenMap) }
            } else {
                val rows = state.photos.chunked(3)
                items(rows.size) { rowIndex ->
                    PhotoRow(
                        photos = rows[rowIndex],
                        onRequestDelete = { viewModel.onAction(RecordsAction.RequestDelete(it)) },
                    )
                }
            }
            item { PrivacyNote() }
        }
    }

    state.confirmDeleteId?.let { targetId ->
        val target = state.completed.firstOrNull { it.id == targetId }
        DeleteConfirmDialog(
            photoName = target?.name ?: "",
            onConfirm = { viewModel.onAction(RecordsAction.ConfirmDelete) },
            onDismiss = { viewModel.onAction(RecordsAction.CancelDelete) },
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("设置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SettingsItem(icon = Icons.Outlined.SwitchAccount, label = "账号中心") {
                        showSettings = false; onAccountCenter()
                    }
                    SettingsItem(icon = Icons.Outlined.Settings, label = "更换字体") {
                        showSettings = false; showFontPicker = true
                    }
                    SettingsItem(icon = Icons.Outlined.Build, label = "开发者调试") {
                        showSettings = false; onOpenDebug()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("关闭") } },
        )
    }

    // 更换字体：默认标准正楷（衬线），不随系统个性化字体改动；用户可自选三档。
    if (showFontPicker) {
        AlertDialog(
            onDismissRequest = { showFontPicker = false },
            title = { Text("更换字体") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    fontOptions.forEach { option ->
                        SettingsItem(
                            icon = Icons.Outlined.Settings,
                            label = option.label + if (option.key == currentFontKey) "（当前）" else "",
                        ) {
                            onSelectFont(option.key)
                            showFontPicker = false
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFontPicker = false }) { Text("关闭") } },
        )
    }
}

@Composable
private fun SettingsItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), color = androidx.compose.ui.graphics.Color.Transparent) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = Primary, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge, color = OnSurface)
        }
    }
}

@Composable
private fun AccountCard(accountId: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = Radius.cardLarge,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE7E9DE)),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 头像：未登录沿用首字母/"?"；登录后默认深绿底白人形；点击进相册选图。
            AvatarPicker(
                loggedIn = accountId.isNotBlank(),
                fallbackContent = {
                    Text(
                        accountId.takeIf { it.isNotBlank() }?.first()?.uppercaseChar()?.toString() ?: "?",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                    )
                },
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    accountId.ifBlank { "未登录" },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                )
                Text("登录后显示账号资料", style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
            }
            IconButton(onClick = { /* 账号设置（原型为 toast 示意） */ }) {
                Icon(Icons.Outlined.Info, contentDescription = "账号信息", tint = OnSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatRow(shards: Int, doneMods: Int, photoCount: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatFact(Modifier.weight(1f), "$shards / 12", "已收集碎片")
        StatFact(Modifier.weight(1f), "$doneMods / 3", "片区完成")
        StatFact(Modifier.weight(1f), "$photoCount", "打卡照片")
    }
}

@Composable
private fun StatFact(modifier: Modifier, value: String, label: String) {
    // P06 原型：#FFFEFA 白卡，数值 13 Bold + 标签 10.5 #5D6962（无图标）
    Surface(
        modifier = modifier,
        shape = Radius.card,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE7E9DE)),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(label, style = AppText.caption, color = OnSurfaceVariant)
        }
    }
}

@Composable
private fun ZoneProgressCard(zoneProgress: List<ZoneProgress>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = Radius.card,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE7E9DE)),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            zoneProgress.forEach { zone ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        zone.label,
                        style = AppText.small,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(52.dp),
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(Radius.chip)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(zone.done.toFloat() / zone.total.coerceAtLeast(1))
                                .height(6.dp)
                                .clip(Radius.chip)
                                .background(if (zone.complete) RewardGold else Primary),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${zone.done}/${zone.total}",
                        style = AppText.caption,
                        color = OnSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoRow(
    photos: List<Landmark>,
    onRequestDelete: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.forEach { landmark ->
            PhotoCell(
                landmark = landmark,
                onRequestDelete = { onRequestDelete(landmark.id) },
                modifier = Modifier.weight(1f),
            )
        }
        // 补位，保证末行不足 3 张时仍然左对齐
        repeat(3 - photos.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun PhotoCell(
    landmark: Landmark,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(Radius.card)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        LandmarkImage(
            landmarkId = landmark.id,
            modifier = Modifier.fillMaxSize(),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp),
            shape = Radius.chip,
            color = Color(0xFF0A1210).copy(alpha = 0.62f),
            contentColor = Color.White,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(11.dp))
                Text("私密", style = AppText.caption)
            }
        }
        Surface(
            onClick = onRequestDelete,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(30.dp),
            shape = Radius.button,
            color = Color.White.copy(alpha = 0.94f),
            contentColor = ErrorRed,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Delete, contentDescription = "删除照片", modifier = Modifier.size(16.dp))
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.66f)),
                    ),
                )
                .padding(top = 14.dp, start = 7.dp, bottom = 5.dp),
        ) {
            Text(landmark.name, color = Color.White, style = AppText.caption, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun EmptyPhotos(onExplore: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = Radius.cardLarge,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE7E9DE)),
    ) {
        Column(
            modifier = Modifier.padding(26.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(Radius.cardLarge)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Image,
                    contentDescription = null,
                    tint = OnSurfaceVariant,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text("还没有打卡照片", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "完成一次打卡后，照片会出现在这里",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onExplore) {
                Icon(Icons.Outlined.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("去探索")
            }
        }
    }
}

@Composable
private fun PrivacyNote() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = Radius.button,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                "打卡照片默认仅自己可见。删除照片不会影响已获得的碎片和打卡记录。",
                style = AppText.small,
            )
        }
    }
}

@Composable
private fun DeleteConfirmDialog(
    photoName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除这张照片？") },
        text = {
            Text("「$photoName」的打卡照片将被移出照片墙。\n删除照片不会影响已获得的碎片和打卡记录。\n删除后无法恢复。")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ErrorRed,
                    contentColor = Color.White,
                ),
            ) {
                Text("删除")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
