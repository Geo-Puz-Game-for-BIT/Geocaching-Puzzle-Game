package com.bitse.geotreasure.core.map

import com.bitse.geotreasure.core.model.*
import kotlinx.datetime.Instant
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class MapAccountAdapterTest {
    private fun layout(): CampusMapLayout {
        val json=System.getProperty("pinji.transit.review")?.let { File(it).readText() }
            ?: javaClass.getResource("/transit.review.json")!!.readText()
        return CampusTransitReviewLoader.forReview(json)
    }
    @Test fun `C demo identity generation zero maps into both B modules`() {
        val adapter=MapAccountAdapter()
        val mapped=adapter.accept(MapIdentityContext("demo",0,true))!!
        assertEquals(1L,mapped.generation)
        val controller=MapExperienceController(layout())
        val state=controller.reduce(MapExperienceState(),MapExperienceAction.Account(mapped),Instant.fromEpochMilliseconds(0))
        val progress=MapProgressSession();progress.useAccount(mapped)
        assertEquals(mapped,state.account);assertEquals(mapped,progress.state.account)
        assertEquals(mapped,adapter.accept(MapIdentityContext("demo",0,true)))
    }
    @Test fun `lock unlock at same identity generation invalidates restores positions timers and completion`() {
        val adapter=MapAccountAdapter();val controller=MapExperienceController(layout());val progress=MapProgressSession()
        val identity=MapIdentityContext("a",0,true)
        val first=adapter.accept(identity)!!
        progress.useAccount(first);val oldRequest=progress.beginRestore()
        val now=Instant.fromEpochMilliseconds(0)
        val initial=controller.reduce(MapExperienceState(),MapExperienceAction.Account(first),now)
        val locked=adapter.accept(identity.copy(canReadMap=false))!!
        progress.useAccount(locked)
        val cleared=controller.reduce(initial,MapExperienceAction.Account(locked),now)
        assertFalse(cleared.account.canReadMap);assertNull(cleared.camera);assertNull(cleared.reliableLocation)
        val unlocked=adapter.accept(identity)!!
        progress.useAccount(unlocked)
        val state=controller.reduce(cleared,MapExperienceAction.Account(unlocked),now)
        assertTrue(unlocked.generation>locked.generation)
        assertFalse(progress.restored(oldRequest,MapExplorationSnapshot(emptyList(),emptySet(),"old")))
        assertFalse(progress.failed(oldRequest,"late error"))
        assertFalse(progress.completion(first,MapRestoreStatus.READY,setOf("old")))
        assertFalse(progress.sight(first,GeoPoint(39.73,116.17)))
        assertEquals(state,controller.reduce(state,MapExperienceAction.Position(LocationSample(GeoPoint(39.73,116.17),5f,now),first.generation),now))
        assertEquals(state,controller.reduce(state,MapExperienceAction.Tick(MapCommandId(first.generation,0)),now))
        assertEquals(state,controller.reduce(state,MapExperienceAction.AnimationFinished(MapCommandId(first.generation,0)),now))
    }
    @Test fun `account switch advances mapping and stale identity cannot replace it`() {
        val adapter=MapAccountAdapter()
        val a=adapter.accept(MapIdentityContext("a",0,true))!!
        assertNull(adapter.accept(MapIdentityContext("b",0,true)))
        val b=adapter.accept(MapIdentityContext("b",1,true))!!
        assertTrue(b.generation>a.generation)
        assertNull(adapter.accept(MapIdentityContext("a",0,true)))
        assertEquals(b,adapter.accept(MapIdentityContext("b",1,true)))
    }
    @Test fun `snapshot mapping rejects missing owner revision or unsupported fields instead of zero`() {
        val a=MapAccountContext("a",1,true)
        val input=MapSnapshotInput("a",MapSnapshotSource.ACCOUNT_LOCAL_CONFIRMED,null,null,null)
        assertNull(MapSnapshotMapping.confirmed(a,input))
        assertNull(MapSnapshotMapping.confirmed(a,input.copy(exploredCenters=emptyList(),discoveredLandmarkIds=emptySet())))
        val known=input.copy(exploredCenters=emptyList(),discoveredLandmarkIds=emptySet(),revision="local:7")
        assertEquals(emptySet<String>(),MapSnapshotMapping.confirmed(a,known)!!.discoveredLandmarkIds)
        assertNull(MapSnapshotMapping.confirmed(a,known.copy(accountId="b")))
        assertNull(MapSnapshotMapping.confirmed(a.copy(canReadMap=false),known))
    }
}
