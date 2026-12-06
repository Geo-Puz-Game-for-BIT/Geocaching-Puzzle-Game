package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.Landmark

/** Projection metadata owns the anchor, not the caller's potentially different landmark subset. */
internal fun fogRenderAnchor(landmarks: List<Landmark>, projected: GeoPoint?, explicit: GeoPoint?): GeoPoint =
    explicit ?: projected ?: fogAnchorPoint(landmarks)
