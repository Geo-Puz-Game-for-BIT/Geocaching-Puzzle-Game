package com.bitse.geotreasure.core.map

import android.content.Context
import android.view.MotionEvent
import com.amap.api.maps.MapView

/** Intercept before the SDK handles a drag/fling, while forwarding genuine taps to markers. */
class BoundedMapView(context: Context) : MapView(context) {
    var handleBoundedTouch: ((MotionEvent) -> Boolean)? = null
    private var childCancelled = false
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) childCancelled = false
        val handled = handleBoundedTouch?.invoke(event) == true
        if (handled) {
            if (!childCancelled) {
                val cancel = MotionEvent.obtain(event)
                cancel.action = MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
                childCancelled = true
            }
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }
        return super.dispatchTouchEvent(event)
    }
}
