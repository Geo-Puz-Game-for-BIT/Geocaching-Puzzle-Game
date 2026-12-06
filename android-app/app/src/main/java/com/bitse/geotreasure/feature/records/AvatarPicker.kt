package com.bitse.geotreasure.feature.records

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bitse.geotreasure.core.ui.theme.Primary
import com.bitse.geotreasure.core.ui.theme.Radius

/**
 * “我的”页头像：
 * - 未登录（accountId 为空）：沿用当前版本的首字母/"?" 头像，由调用方传入 [fallbackContent]。
 * - 已登录：默认深绿底 + 白色人形上半身（与地图页右上角 Icons.Outlined.Person 一致）。
 * - 点击头像：打开系统相册选图，选中后显示；仍是 52dp 正方形圆角框。
 *
 * 头像 uri 用 rememberSaveable 保存，页面切换/重组不丢；进程级持久化不在本任务范围。
 */
@Composable
internal fun AvatarPicker(
    loggedIn: Boolean,
    fallbackContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var avatarUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var avatarBitmap by remember(avatarUri) { mutableStateOf<Bitmap?>(null) }

    // 选中图片后解码为 Bitmap（无第三方图像库，用系统 ImageDecoder）
    androidx.compose.runtime.LaunchedEffect(avatarUri) {
        val uri = avatarUri
        avatarBitmap = if (uri != null) {
            try {
                @Suppress("DEPRECATION")
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
            } catch (_: Exception) {
                null
            }
        } else null
    }

    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) avatarUri = uri
    }

    Box(
        modifier = modifier
            .size(52.dp)
            .clip(Radius.button)
            .background(Primary)
            .clickable { pickLauncher.launch("image/*") },
        contentAlignment = Alignment.Center,
    ) {
        when {
            avatarBitmap != null -> Image(
                bitmap = avatarBitmap!!.asImageBitmap(),
                contentDescription = "我的头像（点击更换）",
                modifier = Modifier.size(52.dp),
                contentScale = ContentScale.Crop,
            )
            loggedIn -> Icon(
                Icons.Outlined.Person,
                contentDescription = "默认头像（点击更换）",
                tint = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.size(34.dp),
            )
            else -> fallbackContent()
        }
    }
}
