// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.amap.api.maps.model.BitmapDescriptor
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.bitse.geotreasure.R
import kotlin.math.roundToInt

/** Rasterize our arrow once per map instance; the SDK owns its position and device rotation. */
internal object PlayerLocationIcon {
    private const val SIZE_DP = 18f

    fun create(context: Context): BitmapDescriptor {
        val sizePx = (SIZE_DP * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
        val drawable = requireNotNull(ContextCompat.getDrawable(context, R.drawable.ic_player_location))
        val bitmap = createBitmap(sizePx, sizePx).apply {
            // The size already includes density. Do not scale the pixels a second time.
            density = Bitmap.DENSITY_NONE
        }
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(Canvas(bitmap))
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }
}
