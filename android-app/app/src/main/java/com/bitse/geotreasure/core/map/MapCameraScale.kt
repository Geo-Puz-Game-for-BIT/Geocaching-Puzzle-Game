// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.map

import kotlin.math.*

/** Web Mercator zoom, based on the unobscured map width (pixels, not dp). */
object MapCameraScale {
    /** Clamp a pinch before touching the map camera. */
    fun pinchZoom(current: Float, span: Double, previousSpan: Double, minZoom: Float, maxZoom: Float = 20f): Float {
        require(current.isFinite() && span.isFinite() && previousSpan.isFinite() && minZoom.isFinite() && maxZoom>=minZoom)
        if(span<=0 || previousSpan<=0)return current.coerceIn(minZoom,maxZoom)
        return (current+log2(span/previousSpan)).toFloat().coerceIn(minZoom,maxZoom)
    }
    /** Keep the usable viewport inside the task envelope, not merely its center.
     * At fit-school scale the envelope has no panning space; zooming in opens school-only panning.
     */
    fun browseCenter(intent: CameraIntent, proposed: com.bitse.geotreasure.core.model.GeoPoint,
        intentZoom: Float, currentZoom: Float): com.bitse.geotreasure.core.model.GeoPoint {
        val scale=2.0.pow((intentZoom-currentZoom).toDouble())
        return CampusMapFlow.clampViewport(intent.clipOutline,proposed,
            intent.visibleWidthMeters*scale,intent.visibleHeightMeters*scale).center
    }
    fun zoom(latitude: Double, visibleWidthMeters: Double, widthPx: Double): Float {
        require(latitude.isFinite() && visibleWidthMeters.isFinite() && visibleWidthMeters > 0 && widthPx.isFinite() && widthPx > 0)
        return log2(156543.033928 * cos(Math.toRadians(latitude.coerceIn(-85.0,85.0))) * widthPx / visibleWidthMeters).toFloat().coerceIn(3f,20f)
    }
}
