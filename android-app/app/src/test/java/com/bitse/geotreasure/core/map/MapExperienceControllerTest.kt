package com.bitse.geotreasure.core.map

import com.bitse.geotreasure.core.location.offsetPoint
import com.bitse.geotreasure.core.model.*
import kotlinx.datetime.Instant
import org.junit.Assert.*
import org.junit.Test

class MapExperienceControllerTest {
    @Test fun `recovery in another campus refits campus camera without inventing a gate event`() {
        var s=mode(initial(),CampusMapViewMode.CAMPUS_OVERVIEW)
        s=fix(s,70.0,50)
        s=fix(s,71.0,51)
        assertEquals(CampusZone.EAST,s.roomFlow.room)
        assertNotNull(s.camera)
        assertEquals(CameraSource.RECOVERY,s.camera!!.source)
        assertEquals(layout.outlineFor(CampusZone.EAST),s.camera!!.clipOutline)
        assertNull(s.gateAnimation)
        val overview=fix(fix(initial(),70.0,50),71.0,51)
        assertEquals(CampusMapViewMode.OVERVIEW,overview.viewMode)
    }
    @Test fun `camera-only fixes allow idle return without waiting for gate precision`() {
        var s=act(MapExperienceState(),MapExperienceAction.Account(account),0)
        for(key in listOf("all","north","east","south"))s=act(s,MapExperienceAction.Resource(key,MapResourceStatus.READY),0)
        s=fix(s,-48.0,1,52f)
        s=mode(s,CampusMapViewMode.FOLLOW_USER,1)
        s=act(s,MapExperienceAction.Gesture,1)
        val deadline=s.idleDeadlineMillis
        for(t in 2..13)s=fix(s,-48.0,t,52f)
        assertEquals(deadline,s.idleDeadlineMillis)
        s=act(s,MapExperienceAction.Tick(MapCommandId(s.account.generation,s.revision)),13)
        assertFalse(s.gesturePaused)
        assertEquals(CameraSource.IDLE_RETURN,s.camera!!.source)
        assertFalse(s.locationUsable)
    }
    @Test fun `approximate location can center camera without confirming a campus or crossing`() {
        var s=act(MapExperienceState(),MapExperienceAction.Account(account),0)
        for(key in listOf("all","north","east","south"))s=act(s,MapExperienceAction.Resource(key,MapResourceStatus.READY),0)
        s=fix(s,-48.0,3,52f)
        assertNull(s.roomFlow.room)
        assertFalse(s.locationUsable)
        assertNotNull(s.cameraLocation)
        s=mode(s,CampusMapViewMode.FOLLOW_USER,3)
        assertNotNull(s.camera)
        assertEquals(s.cameraLocation!!.point,s.camera!!.center)
        assertNull(s.roomFlow.armedDoorId)
        assertNull(s.gateAnimation)
    }
    private val origin = GeoPoint(39.73, 116.17)
    private fun point(x: Double, y: Double = 50.0) = offsetPoint(origin, LocalOffsetMeters(x, y))
    private fun rect(l: Double, b: Double, r: Double, t: Double) = listOf(point(l,b),point(r,b),point(r,t),point(l,t))
    private val layout = CampusMapLayout(rect(-110.0,-130.0,130.0,110.0), "all", listOf(
        CampusMapRoom(CampusZone.NORTH, rect(-100.0,0.0,0.0,100.0),"north"),
        CampusMapRoom(CampusZone.EAST, rect(20.0,0.0,120.0,100.0),"east"),
        CampusMapRoom(CampusZone.SOUTH, rect(-100.0,-120.0,120.0,-20.0),"south")),
        listOf(CampusMapDoor("gate",CampusZone.NORTH,rect(-15.0,40.0,0.0,60.0),CampusZone.EAST,rect(20.0,40.0,35.0,60.0),rect(-15.0,40.0,35.0,60.0))))
    private val controller = MapExperienceController(layout)
    private val account = MapAccountContext("a",1,true)
    private fun time(t: Int) = Instant.fromEpochMilliseconds(t * 1000L)
    private fun act(s: MapExperienceState, a: MapExperienceAction, t: Int) = controller.reduce(s,a,time(t))
    private fun fix(s: MapExperienceState, x: Double, t: Int, accuracy: Float = 20f) = act(s,MapExperienceAction.Position(LocationSample(point(x),accuracy,time(t)),s.account.generation),t)
    private fun initial(): MapExperienceState {
        var s=act(MapExperienceState(),MapExperienceAction.Account(account),0)
        for(key in listOf("all","north","east","south")) s=act(s,MapExperienceAction.Resource(key,MapResourceStatus.READY),0)
        s=fix(s,-50.0,0);s=fix(s,-48.0,1)
        return s
    }
    private fun mode(s: MapExperienceState, m: CampusMapViewMode, t: Int = 1, preview: CampusZone? = null) = act(s,MapExperienceAction.SelectView(m,preview),t)
    private fun cross(s: MapExperienceState): MapExperienceState {
        var next=fix(s,-8.0,2);next=fix(next,10.0,3);next=fix(next,28.0,4);return fix(next,30.0,5)
    }

    @Test fun `three preset intents preserve meaning and inset center`() {
        var s=initial()
        s=act(s,MapExperienceAction.DrawingArea(MapDrawingArea(1000.0,1000.0,bottomPx=200.0)),1)
        val overview=s.camera!!
        s=mode(s,CampusMapViewMode.CAMPUS_OVERVIEW);val campus=s.camera!!
        s=mode(s,CampusMapViewMode.FOLLOW_USER);val follow=s.camera!!
        assertTrue(overview.visibleHeightMeters>campus.visibleHeightMeters)
        assertTrue(campus.visibleHeightMeters>follow.visibleHeightMeters)
        assertEquals(.4,follow.anchorY,.0001)
        assertEquals(s.reliableLocation!!.point,follow.center)
        assertEquals(follow.center,controller.constrainFrame(follow,point(900.0)))
        assertTrue(contains(campus.clipOutline,controller.constrainFrame(campus,point(900.0))))
    }

    @Test fun `gesture pauses within follow and only current idle timer can resume`() {
        var s=mode(initial(),CampusMapViewMode.FOLLOW_USER)
        s=act(s,MapExperienceAction.Gesture,1)
        val stale=MapCommandId(s.account.generation,s.revision)
        assertNull(s.camera);assertTrue(s.gesturePaused)
        // Position callbacks must not reset the original idle deadline.
        for(t in 2..13) s=fix(s,-48.0,t)
        assertEquals(13_000L,s.idleDeadlineMillis)
        assertEquals(s,act(s,MapExperienceAction.Tick(stale),13))
        s=act(s,MapExperienceAction.Tick(MapCommandId(1,s.revision)),13)
        assertFalse(s.gesturePaused);assertEquals(CameraSource.IDLE_RETURN,s.camera!!.source)
    }

    @Test fun `overview and preview are never pulled back by idle`() {
        var s=mode(initial(),CampusMapViewMode.CAMPUS_OVERVIEW,preview=CampusZone.EAST)
        s=act(s,MapExperienceAction.Gesture,1)
        s=fix(s,-48.0,20)
        s=act(s,MapExperienceAction.Tick(MapCommandId(1,s.revision)),20)
        assertEquals(CampusZone.EAST,s.previewZone);assertEquals(CampusZone.NORTH,s.roomFlow.room)
        assertNull(s.idleDeadlineMillis)
    }

    @Test fun `pointer card background and stale location block idle and clear old animation`() {
        var s=mode(initial(),CampusMapViewMode.FOLLOW_USER)
        s=act(s,MapExperienceAction.Gesture,1)
        s=act(s,MapExperienceAction.Pointer(true),2)
        assertNull(s.idleDeadlineMillis)
        s=act(s,MapExperienceAction.Environment(false,false,true,true),3)
        s=act(s,MapExperienceAction.Tick(MapCommandId(1,s.revision)),30)
        assertFalse(s.locationUsable);assertNull(s.camera)
        assertTrue(controller.pauses(s).containsAll(setOf(FollowPause.BACKGROUND,FollowPause.BUSINESS_BUSY,FollowPause.LARGE_CARD,FollowPause.POINTER_DOWN)))
    }

    @Test fun `gate guidance uses own set and confirmed event cannot replay`() {
        var s=mode(initial(),CampusMapViewMode.FOLLOW_USER)
        s=fix(s,-8.0,2)
        assertEquals(setOf("gate"),s.gates.visibleDoorIds)
        assertEquals("gate",s.gates.guidingDoorId)
        assertNull(s.gateAnimation)
        s=fix(s,10.0,3);s=fix(s,28.0,4)
        val replay=fix(s,28.0,4);assertEquals(s,replay)
        s=fix(s,30.0,5)
        assertEquals(CampusZone.EAST,s.roomFlow.room)
        val event=s.gateAnimation!!
        assertEquals(CameraSource.GATE,s.camera!!.source)
        assertEquals(s,act(s,MapExperienceAction.AnimationFinished(MapCommandId(0,0)),5))
        s=act(s,MapExperienceAction.AnimationFinished(event.id),5)
        assertNull(s.gateAnimation)
        assertNull(fix(s,31.0,6).gateAnimation)
    }

    @Test fun `crossing while busy updates room but never queues a return animation`() {
        var s=mode(initial(),CampusMapViewMode.FOLLOW_USER)
        s=act(s,MapExperienceAction.Environment(true,false,true,false),1)
        s=cross(s)
        assertEquals(CampusZone.EAST,s.roomFlow.room);assertNull(s.gateAnimation);assertNull(s.camera)
        s=act(s,MapExperienceAction.Environment(true,true,false,false),5)
        assertNull(s.gateAnimation);assertNotNull(s.camera)
    }

    @Test fun `gate preserves global overview and explicit preview`() {
        val global=cross(initial())
        assertEquals(CampusMapViewMode.OVERVIEW,global.viewMode);assertNull(global.gateAnimation)
        val preview=cross(mode(initial(),CampusMapViewMode.CAMPUS_OVERVIEW,preview=CampusZone.SOUTH))
        assertEquals(CampusZone.SOUTH,preview.browsingZone);assertEquals(CampusZone.EAST,preview.roomFlow.room);assertNull(preview.gateAnimation)
    }

    @Test fun `long signal gap rebuilds room with two samples and no fabricated crossing`() {
        var s=initial();s=fix(s,70.0,50)
        assertEquals(CampusZone.NORTH,s.roomFlow.room)
        s=fix(s,71.0,51)
        assertEquals(CampusZone.EAST,s.roomFlow.room);assertFalse(s.recovering);assertNull(s.gateAnimation)
    }

    @Test fun `weak fix clears door candidate and impossible jump cannot cross`() {
        var s=fix(initial(),-8.0,2)
        s=fix(s,28.0,3,90f)
        assertNull(s.roomFlow.armedDoorId);assertFalse(s.locationUsable)
        s=fix(s,1000.0,4)
        assertEquals(CampusZone.NORTH,s.roomFlow.room);assertNull(s.gateAnimation);assertFalse(s.locationUsable)
    }

    @Test fun `outside position is not rendered as a real inside user and missing resource stops camera`() {
        var s=mode(initial(),CampusMapViewMode.FOLLOW_USER)
        s=fix(s,5.0,3)
        assertTrue(controller.pauses(s).contains(FollowPause.OUTSIDE));assertNull(s.camera)
        s=act(s,MapExperienceAction.Resource("north",MapResourceStatus.FAILED),3)
        assertNull(s.camera);assertTrue(controller.pauses(s).contains(FollowPause.RESOURCE))
    }

    @Test fun `account generation drops old positions timers and gate state`() {
        val old=mode(initial(),CampusMapViewMode.FOLLOW_USER)
        val next=act(old,MapExperienceAction.Account(MapAccountContext("b",2,true)),2)
        assertNull(next.reliableLocation);assertNull(next.roomFlow.room);assertNull(next.camera)
        assertEquals(next,act(next,MapExperienceAction.Position(LocationSample(point(-8.0),10f,time(3)),1),3))
    }

    @Test fun `same campus long gap still requires two fresh recovery samples`() {
        var s=fix(initial(),-50.0,50)
        assertTrue(s.recovering)
        s=fix(s,-48.0,51)
        assertFalse(s.recovering);assertNull(s.gateAnimation)
    }

    @Test fun `guidance hysteresis does not flicker at entry threshold`() {
        var s=fix(initial(),-49.0,2) // 34m from entry
        assertEquals("gate",s.gates.guidingDoorId)
        s=fix(s,-58.0,3) // 43m, retain until 50m
        assertEquals("gate",s.gates.guidingDoorId)
        s=fix(s,-70.0,4)
        assertNull(s.gates.guidingDoorId)
    }

    @Test fun `typed workbench candidate cannot mix WGS or incomplete campus boundaries`() {
        val regions=listOf(CampusCalibrationRegion("school","school",null,layout.schoolOutline)) +
            layout.rooms.map { CampusCalibrationRegion(it.zone.name,"campus",it.zone,it.outline) }
        val keys=layout.rooms.associate { it.zone to it.vectorAssetKey }
        val candidate=CampusCalibrationCandidate("pinji-calibration-candidate/1","GCJ02",regions,layout.doors)
        assertEquals(layout,candidate.forReview(keys,"all"))
        assertThrows(IllegalArgumentException::class.java) { candidate.copy(coordinateSystem="WGS84").forReview(keys,"all") }
        assertThrows(IllegalArgumentException::class.java) { candidate.copy(regions=regions.dropLast(1)).forReview(keys,"all") }
        assertThrows(IllegalArgumentException::class.java) { candidate.copy(doors=listOf(layout.doors.single().copy(transitOutline=rect(5.0,40.0,15.0,60.0)))).forReview(keys,"all") }
    }
}
