package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.account.*
import com.bitse.geotreasure.core.map.*
import com.bitse.geotreasure.core.model.*
import com.google.gson.JsonParser
import kotlinx.datetime.Instant
import org.junit.Assert.*
import org.junit.Test

class MapHostCoordinatorTest {
    private var millis=0L
    private fun setup():MapHostCoordinator {
        val config=javaClass.getResource("/transit.review.json")!!.readText()
        return MapHostCoordinator(MapExperienceBridge(MapExperienceController(CampusTransitReviewLoader.forReview(config))) {Instant.fromEpochMilliseconds(millis)})
    }
    private fun ready(h:MapHostCoordinator) {
        for(k in listOf("school-overview","north","east","south")) h.bridge.dispatch(MapExperienceAction.Resource(k,MapResourceStatus.READY))
    }
    private fun online():AccountSessionState {
        val d=AccountStateStore();assertTrue(d.beginSignIn());d.onAuthenticated("account-a","session-a");return d.state.value
    }
    @Test fun `D authoritative state gates map in all builds and assets survive signed-out startup`() {
        val h=setup();h.account(AccountSessionState());ready(h)
        assertFalse(h.bridge.state.value.account.canReadMap)
        assertNull(h.bridge.state.value.camera)
        h.environment(true,true,false)
        val d=online();h.account(d)
        assertEquals("account-a",h.bridge.state.value.account.accountId)
        assertTrue(h.bridge.state.value.account.canReadMap)
        assertNotNull(h.bridge.state.value.camera)
        assertEquals(h.bridge.state.value.account,h.bridge.progressSession.state.account)
        val old=h.bridge.progressSession.beginRestore()
        h.account(d.copy(lifecycle=AccountLifecycle.LOCKED_PENDING_REMOTE_LOGOUT,lockState=LockState.LOCKED_PENDING_REMOTE_LOGOUT,
            cacheAccess=CacheAccess.NONE,permissionGeneration=d.permissionGeneration+1))
        assertFalse(h.bridge.state.value.account.canReadMap);assertNull(h.bridge.state.value.camera)
        assertFalse(h.bridge.progressSession.restored(old,MapExplorationSnapshot(emptyList(),emptySet(),"old")))
    }
    @Test fun `same readable permission new generation invalidates old commands and stale permissions are dropped`() {
        val h=setup();val d=online();h.account(d)
        val first=h.bridge.state.value.account
        h.account(d.copy(permissionGeneration=d.permissionGeneration+1))
        val current=h.bridge.state.value.account
        assertTrue(current.canReadMap);assertTrue(current.generation>first.generation)
        h.account(d)
        assertEquals(current,h.bridge.state.value.account)
        h.account(d.copy(lifecycle=AccountLifecycle.UNVALIDATED_OFFLINE,verification=Verification.UNVERIFIED,
            permissionGeneration=d.permissionGeneration+2,protectedRequestAccess=ProtectedRequestAccess.DENIED))
        assertTrue(h.bridge.state.value.account.canReadMap)
    }
    @Test fun `camera and upload owners keep busy until all owners clear and reject disposed callbacks`() {
        val store=MapBusinessActivityStore();val one=store.register();val two=store.register()
        store.update(one,BusinessActivity.UPLOADING);store.update(two,BusinessActivity.QUERYING)
        assertTrue(store.busy.value)
        store.remove(one);assertTrue(store.busy.value)
        store.update(two,BusinessActivity.IDLE);assertFalse(store.busy.value)
        assertFalse(store.update(one,BusinessActivity.UPLOADING));assertFalse(store.busy.value)
        store.update(two,BusinessActivity.UNKNOWN);assertTrue(store.busy.value)
        store.remove(two);assertFalse(store.busy.value)
    }
    @Test fun `crossing during real busy environment updates room but never queues camera or gate animation`() {
        val h=setup();h.account(online());ready(h);h.environment(true,true,false)
        val route=JsonParser.parseString(javaClass.getResource("/geometry-replays.json")!!.readText()).asJsonArray.first().asJsonObject
        val points=route.getAsJsonArray("points").map {val p=it.asJsonObject;GeoPoint(p.get("latitude").asDouble,p.get("longitude").asDouble)}
        fun fix(p:GeoPoint){h.bridge.dispatch(MapExperienceAction.Position(LocationSample(p,5f,Instant.fromEpochMilliseconds(millis)),h.bridge.state.value.account.generation));millis+=2000}
        fix(points.first());fix(points.first())
        h.bridge.selectView(com.bitse.geotreasure.feature.uiworkpack.MapViewMode.FOLLOW)
        val store=MapBusinessActivityStore();val owner=store.register();store.update(owner,BusinessActivity.UPLOADING)
        h.environment(true,false,store.busy.value)
        points.forEach {fix(it);assertNull(h.bridge.state.value.camera);assertNull(h.bridge.state.value.gateAnimation)}
        assertEquals(CampusZone.valueOf(route.get("target").asString),h.bridge.state.value.roomFlow.room)
        h.environment(true,true,store.busy.value);assertNull(h.bridge.state.value.camera)
        store.update(owner,BusinessActivity.IDLE);h.environment(true,true,store.busy.value)
        assertNotNull(h.bridge.state.value.camera);assertNull(h.bridge.state.value.gateAnimation)
        h.environment(false,true,false);assertNull(h.bridge.state.value.camera)
    }
}
