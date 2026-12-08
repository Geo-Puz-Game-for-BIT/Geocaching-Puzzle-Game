// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.map

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.bitse.geotreasure.core.model.CampusZone
import com.bitse.geotreasure.core.model.GeoPoint

/** Explicit review-only loader. Calling this does not enable a production map or verify coordinates. */
object CampusTransitReviewLoader {
    fun forReview(json: String): CampusMapLayout {
        require(json.length <= 2_000_000)
        val root = JsonParser.parseString(json).asJsonObject
        require(root.get("schemaVersion").asString == "pinji-transit-review/1")
        require(root.get("coordinateSystem").asString == "GCJ02")
        require(!root.get("fieldVerified").asBoolean) { "Review loader expects an unverified candidate; production activation is a separate contract" }
        fun points(obj: JsonObject, key: String): List<GeoPoint> = obj.getAsJsonArray(key).map {
            val p = it.asJsonObject
            GeoPoint(p.get("latitude").asDouble, p.get("longitude").asDouble)
        }.also { validateOutline(it) }
        fun zone(obj: JsonObject, key: String) = CampusZone.valueOf(obj.get(key).asString)
        val rooms = root.getAsJsonArray("rooms").map { element ->
            val r=element.asJsonObject
            CampusMapRoom(zone(r,"zone"),points(r,"outline"),r.get("vectorAssetKey").asString)
        }
        val doors = root.getAsJsonArray("doors").map { element ->
            val d=element.asJsonObject
            CampusMapDoor(d.get("id").asString,zone(d,"firstZone"),points(d,"firstSide"),zone(d,"secondZone"),points(d,"secondSide"),points(d,"transitOutline"))
        }
        val passages=root.getAsJsonArray("passages").map { element ->
            val p=element.asJsonObject
            val outlines=p.getAsJsonArray("outlines").map { array ->
                array.asJsonArray.map { pt -> val v=pt.asJsonObject; GeoPoint(v.get("latitude").asDouble,v.get("longitude").asDouble) }
            }
            val portals=p.getAsJsonArray("portals").map { port -> val v=port.asJsonObject
                CampusPortal(v.get("id").asString,zone(v,"zone"),points(v,"side"),v.get("minInteriorDepthMeters").asDouble)
            }
            CampusPassage(p.get("id").asString,outlines,portals)
        }
        return CampusMapLayout(points(root,"schoolOutline"),root.get("overviewAssetKey").asString,rooms,doors,passages)
    }
}
