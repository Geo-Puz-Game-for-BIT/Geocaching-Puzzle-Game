package com.bitse.geotreasure.core.map

import java.io.File
import com.bitse.geotreasure.core.model.*
import com.bitse.geotreasure.core.location.offsetPoint
import org.junit.Assert.*
import org.junit.Test
import com.google.gson.JsonParser
import kotlinx.datetime.Instant

class CampusTransitReviewLoaderTest {
    private fun json(): String = System.getProperty("pinji.transit.review")?.let { File(it).readText() }
        ?: javaClass.getResource("/transit.review.json")!!.readText()
    @Test fun `real revised draft loads shared internal and external networks with separate flyover`() {
        val layout=CampusTransitReviewLoader.forReview(json())
        assertEquals(2,layout.passages.size)
        assertEquals(6,layout.passages.first { it.id=="internal" }.portals.size)
        assertEquals(3,layout.passages.first { it.id=="external" }.portals.size)
        assertEquals("flyover_north_south",layout.doors.single().id)
        assertEquals(3.0,layout.passages.first { it.id=="external" }.portals.first { it.id=="door_east:EAST" }.minInteriorDepthMeters,0.0)
    }
    @Test fun `review loader rejects WGS and cannot silently verify a candidate`() {
        assertThrows(IllegalArgumentException::class.java) { CampusTransitReviewLoader.forReview(json().replace("GCJ02","WGS84")) }
        assertThrows(IllegalArgumentException::class.java) { CampusTransitReviewLoader.forReview(json().replace("\"fieldVerified\": false","\"fieldVerified\": true")) }
    }
    @Test fun `boundary line alone does not meet interior confirmation depth`() {
        val origin=GeoPoint(39.73,116.17)
        fun p(x:Double,y:Double)=offsetPoint(origin,LocalOffsetMeters(x,y))
        fun box(l:Double,b:Double,r:Double,t:Double)=listOf(p(l,b),p(r,b),p(r,t),p(l,t))
        val side=box(-10.0,20.0,0.0,40.0)
        val portal=CampusPortal("entry",CampusZone.NORTH,side,3.0)
        val layout=CampusMapLayout(box(-100.0,-100.0,100.0,100.0),"all",listOf(
            CampusMapRoom(CampusZone.NORTH,box(-50.0,0.0,0.0,80.0),"n"),
            CampusMapRoom(CampusZone.EAST,box(20.0,0.0,80.0,80.0),"e"),
            CampusMapRoom(CampusZone.SOUTH,box(-50.0,-80.0,80.0,-20.0),"s")),emptyList())
        assertFalse(portal.matches(p(-.2,30.0),layout))
        assertTrue(portal.matches(p(-5.0,30.0),layout))
    }

    @Test fun `geometry replays on actual revised map reach another internal exit and both external destinations`() {
        val config=CampusTransitReviewLoader.forReview(json())
        val raw=System.getProperty("pinji.transit.review")?.let { File(File(it).parentFile,"geometry-replays.json").readText() }
            ?: javaClass.getResource("/geometry-replays.json")!!.readText()
        for(element in JsonParser.parseString(raw).asJsonArray) {
            val r=element.asJsonObject
            var state=CampusMapState(room=CampusZone.valueOf(r.get("origin").asString))
            val events=mutableListOf<CampusDoorTransition>()
            for((i,value) in r.getAsJsonArray("points").withIndex()) {
                val p=value.asJsonObject
                val now=Instant.fromEpochMilliseconds(i*2000L)
                val sample=LocationSample(GeoPoint(p.get("latitude").asDouble,p.get("longitude").asDouble),5f,now)
                val update=CampusTransitFlow.update(state,sample,now,config)
                state=update.state;update.transition?.let { events.add(it) }
            }
            assertEquals(r.get("exit").asString,1,events.size)
            assertEquals(r.get("exit").asString,events.single().exitDoorId)
            assertEquals(CampusZone.valueOf(r.get("target").asString),state.room)
        }
    }
}
