// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.map

import android.location.Location
import android.os.SystemClock
import com.amap.api.maps.LocationSource
import com.bitse.geotreasure.core.model.LocationSample

internal class AmapRenderLocationSource : LocationSource {
    private var listener: LocationSource.OnLocationChangedListener? = null
    private var latestSample: LocationSample? = null

    override fun activate(listener: LocationSource.OnLocationChangedListener) {
        this.listener = listener
        latestSample?.let(::dispatch)
    }

    override fun deactivate() {
        listener = null
    }

    fun update(sample: LocationSample?) {
        latestSample = sample
        sample?.let(::dispatch)
    }

    private fun dispatch(sample: LocationSample) {
        listener?.onLocationChanged(
            Location(PROVIDER_NAME).apply {
                latitude = sample.point.latitude
                longitude = sample.point.longitude
                accuracy = sample.accuracyMeters
                time = sample.capturedAt.toEpochMilliseconds()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            },
        )
    }

    companion object {
        private const val PROVIDER_NAME = "geotreasure"
    }
}
