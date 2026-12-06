package com.bitse.geotreasure.core.map

import com.bitse.geotreasure.core.location.offsetPoint
import com.bitse.geotreasure.core.model.*
import kotlinx.datetime.Instant
import org.junit.Assert.*
import org.junit.Test

class CampusTransitFlowTest {
    private val origin=GeoPoint(39.73,116.17)
    private fun p(x:Double,y:Double)=offsetPoint(origin,LocalOffsetMeters(x,y))
    private fun box(l:Double,b:Double,r:Double,t:Double)=listOf(p(l,b),p(r,b),p(r,t),p(l,t))
    private val passage=CampusPassage("internal",listOf(box(-15.0,-10.0,35.0,110.0)),listOf(
        CampusPortal("n-middle",CampusZone.NORTH,box(-15.0,40.0,0.0,60.0)),
        CampusPortal("n-top",CampusZone.NORTH,box(-15.0,85.0,0.0,100.0)),
        CampusPortal("e-bottom",CampusZone.EAST,box(20.0,0.0,35.0,15.0)),
        CampusPortal("e-top",CampusZone.EAST,box(20.0,85.0,35.0,100.0))))
    private val layout=CampusMapLayout(box(-110.0,-130.0,130.0,120.0),"all",listOf(
        CampusMapRoom(CampusZone.NORTH,box(-100.0,0.0,0.0,110.0),"n"),
        CampusMapRoom(CampusZone.EAST,box(20.0,0.0,120.0,110.0),"e"),
        CampusMapRoom(CampusZone.SOUTH,box(-100.0,-120.0,120.0,-20.0),"s")),emptyList(),listOf(passage))
    private fun fix(s:CampusMapState,x:Double,y:Double,t:Int,accuracy:Float=10f):CampusMapUpdate {
        val time=Instant.fromEpochMilliseconds(t*1000L)
        return CampusTransitFlow.update(s,LocationSample(p(x,y),accuracy,time),time,layout)
    }
    @Test fun `entry through middle gate may exit top gate with stable event identity`() {
        var s=fix(CampusMapState(room=CampusZone.NORTH),-8.0,50.0,0).state
        s=fix(s,10.0,50.0,2).state;s=fix(s,10.0,75.0,5).state
        s=fix(s,28.0,90.0,8).state
        assertEquals(CampusZone.NORTH,s.room);assertEquals(1,s.candidateFixes)
        val result=fix(s,29.0,92.0,9)
        assertEquals(CampusZone.EAST,result.state.room)
        assertEquals("n-middle",result.transition!!.doorId)
        assertEquals("e-top",result.transition!!.exitDoorId)
        assertEquals("internal",result.transition!!.passageId)
        assertNull(fix(result.state,29.0,92.0,10).transition)
    }
    @Test fun `same campus exit or foldback does not animate a campus change`() {
        var s=fix(CampusMapState(room=CampusZone.NORTH),-8.0,50.0,0).state
        s=fix(s,10.0,50.0,2).state
        val folded=fix(s,-8.0,50.0,4)
        assertNull(folded.transition);assertNull(folded.state.journey)
        s=fix(s,10.0,75.0,5).state;s=fix(s,-8.0,90.0,8).state
        val same=fix(s,-7.0,92.0,9)
        assertEquals(CampusZone.NORTH,same.state.room);assertNull(same.transition);assertNull(same.state.journey)
    }
    @Test fun `leave corridor invalidates journey rather than teleporting to a remote exit`() {
        var s=fix(CampusMapState(room=CampusZone.NORTH),-8.0,50.0,0).state
        s=fix(s,10.0,50.0,2).state
        s=fix(s,60.0,50.0,7).state
        assertNull(s.journey)
        s=fix(s,28.0,90.0,12).state
        val result=fix(s,29.0,92.0,13)
        assertEquals(CampusZone.NORTH,result.state.room);assertNull(result.transition)
    }
    @Test fun `duplicate weak stale and long missing fixes cannot complete passage`() {
        var s=fix(CampusMapState(room=CampusZone.NORTH),-8.0,50.0,0).state
        s=fix(s,10.0,50.0,2).state;s=fix(s,28.0,90.0,8).state
        assertEquals(s,fix(s,28.0,90.0,8).state)
        assertNull(fix(s,29.0,92.0,9,90f).state.journey)
        assertNull(fix(s,29.0,92.0,30).state.journey)
    }

    @Test fun `disconnected road polygons cannot be enabled as one passage`() {
        assertThrows(IllegalArgumentException::class.java) {
            passage.copy(outlines=listOf(box(-15.0,0.0,35.0,60.0),box(-15.0,80.0,35.0,110.0)))
        }
    }

    @Test fun `external passage can connect east entrance to actual south exit`() {
        val external=CampusPassage("external",listOf(box(-15.0,-40.0,35.0,110.0)),passage.portals+
            CampusPortal("south",CampusZone.SOUTH,box(0.0,-35.0,15.0,-20.0)))
        val config=layout.copy(passages=listOf(external))
        var s=CampusMapState(room=CampusZone.EAST)
        var event:CampusDoorTransition?=null
        for((i,xy) in listOf(28.0 to 8.0,10.0 to 0.0,8.0 to -15.0,8.0 to -25.0,9.0 to -28.0).withIndex()) {
            val time=Instant.fromEpochMilliseconds(i*3000L)
            val update=CampusTransitFlow.update(s,LocationSample(p(xy.first,xy.second),10f,time),time,config)
            s=update.state;event=update.transition
        }
        assertEquals(CampusZone.SOUTH,s.room);assertEquals("external",event!!.passageId);assertEquals("south",event!!.exitDoorId)
    }
}
