package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.account.*
import com.bitse.geotreasure.core.common.*
import com.bitse.geotreasure.core.model.*
import com.bitse.geotreasure.data.repository.LandmarkRepository
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class AccountBoundLandmarksTest {
    private fun signedIn(id:String,gen:Long):AccountContext {
        val identity=AccountIdentity(id,gen)
        return AccountContext(identity,AccountState.SIGNED_IN,AccountAuth("test-token-$id",identity))
    }
    private class Repo:LandmarkRepository {
        var calls=0
        var fetch: suspend () -> AppResult<List<Landmark>> = { AppResult.Success(LiangxiangTreasureCatalog.landmarks) }
        override suspend fun listLandmarks(center:GeoPoint?,radiusMeters:Int?):AppResult<List<Landmark>> {calls++;return fetch()}
        override suspend fun getLandmark(landmarkId:String)=error("not used")
    }
    @Test fun `startup signed out then login loads all landmarks and debug uses loaded catalog`()=runBlocking {
        val repo=Repo();val loader=AccountBoundLandmarks(repo)
        loader.useAccount(AccountContext.SIGNED_OUT)
        assertEquals(0,repo.calls);assertTrue(loader.state.value.message!!.contains("登录"))
        loader.useAccount(signedIn("a",1))
        assertEquals(12,loader.state.value.landmarks.size)
        val ui=MapUiState(landmarks=loader.state.value.landmarks,debugEnabled=true,debugRevealAll=true)
        assertEquals(12,ui.visibleLandmarkIds.size)
        assertNotNull(ui.copy(selectedLandmarkId=ui.landmarks.first().id).selectedLandmark)
    }
    @Test fun `failure remains visible until explicit retry succeeds`()=runBlocking {
        val repo=Repo();repo.fetch={AppResult.Failure(AppError("NETWORK_ERROR","offline",true))}
        val loader=AccountBoundLandmarks(repo);loader.useAccount(signedIn("a",1))
        assertTrue(loader.state.value.message!!.contains("offline"))
        // Position updates are owned by MapViewModel and cannot mutate this separate failure state.
        assertTrue(loader.state.value.landmarks.isEmpty())
        repo.fetch={AppResult.Success(LiangxiangTreasureCatalog.landmarks)};loader.reload()
        assertNull(loader.state.value.message);assertEquals(12,loader.state.value.landmarks.size)
    }
    @Test fun `late old account response cannot refill catalog after logout`()=runBlocking {
        val repo=Repo();val started=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        repo.fetch={started.complete(Unit);withContext(NonCancellable){release.await()};AppResult.Success(LiangxiangTreasureCatalog.landmarks)}
        val loader=AccountBoundLandmarks(repo)
        val pending=launch {loader.useAccount(signedIn("a",1))};started.await()
        loader.useAccount(AccountContext.SIGNED_OUT)
        release.complete(Unit);pending.join()
        assertTrue(loader.state.value.landmarks.isEmpty());assertFalse(loader.state.value.loading)
    }
    @Test fun `account replacement clears old catalog and reloads for new session`()=runBlocking {
        val repo=Repo();val loader=AccountBoundLandmarks(repo)
        loader.useAccount(signedIn("a",1));assertEquals(12,loader.state.value.landmarks.size)
        repo.fetch={AppResult.Success(emptyList())};loader.useAccount(signedIn("b",2))
        assertEquals(2,repo.calls);assertTrue(loader.state.value.landmarks.isEmpty())
        assertTrue(loader.state.value.message!!.contains("未返回"))
    }
}
