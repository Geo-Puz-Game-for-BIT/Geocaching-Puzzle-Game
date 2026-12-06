package com.bitse.geotreasure.feature.records

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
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
import androidx.compose.runtime.rememberUpdatedState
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * “我的”页头像：
 * - 未登录（accountId 为空）：沿用当前版本的首字母/"?" 头像，由调用方传入 [fallbackContent]。
 * - 已登录：默认深绿底 + 白色人形上半身（与地图页右上角 Icons.Outlined.Person 一致）。
 * - 点击头像：打开系统相册选图，选中后显示；仍是 52dp 正方形圆角框。
 *
 * 头像仅为当前账号的本地页面状态；不上传，不作为服务端头像持久化。
 */
@Composable
internal fun AvatarPicker(
    accountId: String,
    fallbackContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var avatarUri by rememberSaveable(accountId) { mutableStateOf<Uri?>(null) }
    var avatarBitmap by remember(accountId, avatarUri) { mutableStateOf<Bitmap?>(null) }
    val currentAccountId by rememberUpdatedState(accountId)
    var pickerOwner by remember { mutableStateOf<String?>(null) }

    // Downsample off the UI thread; loading a camera-sized original is unnecessary for 52dp.
    androidx.compose.runtime.LaunchedEffect(accountId, avatarUri) {
        val uri = avatarUri
        avatarBitmap = if (uri != null) {
            try {
                withContext(Dispatchers.IO) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                            val scale = minOf(1f, 256f / maxOf(info.size.width, info.size.height))
                            decoder.setTargetSize(
                                (info.size.width * scale).toInt().coerceAtLeast(1),
                                (info.size.height * scale).toInt().coerceAtLeast(1),
                            )
                        }
                    } else {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                        val options = BitmapFactory.Options().apply {
                            var sampleSize = 1
                            while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 256) sampleSize *= 2
                            inSampleSize = sampleSize
                        }
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        } else null
    }

    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && currentAccountId.isNotBlank() && pickerOwner == currentAccountId) avatarUri = uri
        pickerOwner = null
    }

    Box(
        modifier = modifier
            .size(52.dp)
            .clip(Radius.button)
            .background(Primary)
            .clickable(enabled = accountId.isNotBlank()) {
                pickerOwner = accountId
                pickLauncher.launch("image/*")
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            avatarBitmap != null -> Image(
                bitmap = avatarBitmap!!.asImageBitmap(),
                contentDescription = "我的头像（点击更换）",
                modifier = Modifier.size(52.dp),
                contentScale = ContentScale.Crop,
            )
            accountId.isNotBlank() -> Icon(
                Icons.Outlined.Person,
                contentDescription = "默认头像（点击更换）",
                tint = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.size(34.dp),
            )
            else -> fallbackContent()
        }
    }
}
