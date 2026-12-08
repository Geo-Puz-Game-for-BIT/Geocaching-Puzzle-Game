// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.map

import com.bitse.geotreasure.core.model.CampusZone
import com.bitse.geotreasure.core.model.GeoPoint

/** Typed boundary for map-calibrator's GCJ02 candidate JSON, NOT an automatic activation path.
 * The host's JSON adapter maps regions/doors into this DTO after schema checking.
 */
data class CampusCalibrationRegion(val id: String, val purpose: String, val zone: CampusZone?, val outline: List<GeoPoint>)
data class CampusCalibrationCandidate(
    val schemaVersion: String, val coordinateSystem: String,
    val regions: List<CampusCalibrationRegion>, val doors: List<CampusMapDoor>,
) {
    fun forReview(assetKeys: Map<CampusZone, String>, overviewAssetKey: String): CampusMapLayout {
        require(schemaVersion == "pinji-calibration-candidate/1")
        require(coordinateSystem == "GCJ02") { "WGS84 GeoJSON cannot be used as GCJ02 gate coordinates" }
        val school = regions.filter { it.purpose == "school" }
        require(school.size == 1) { "Exactly one school outline is required" }
        val campus = regions.filter { it.purpose == "campus" }
        require(campus.size == 3 && campus.mapNotNull { it.zone }.toSet() == CampusZone.entries.toSet())
        require(assetKeys.keys == CampusZone.entries.toSet())
        val layout = CampusMapLayout(school.single().outline, overviewAssetKey,
            campus.map { CampusMapRoom(it.zone!!, it.outline, assetKeys.getValue(it.zone)) }, doors)
        for (room in layout.rooms) require(room.outline.all { contains(layout.schoolOutline, it) }) { "Campus vertices must fall in school outline" }
        for (door in doors) {
            require(outlinesIntersect(door.firstSide, layout.outlineFor(door.firstZone))) { "First side does not touch its campus" }
            require(outlinesIntersect(door.secondSide, layout.outlineFor(door.secondZone))) { "Second side does not touch its campus" }
            require(outlinesIntersect(door.firstSide, door.transitOutline) && outlinesIntersect(door.secondSide, door.transitOutline)) { "Transit corridor must touch both side detection regions" }
        }
        return layout
    }
}
