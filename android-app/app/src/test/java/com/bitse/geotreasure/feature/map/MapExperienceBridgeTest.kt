package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.map.CampusMapViewMode
import com.bitse.geotreasure.core.map.MapExperienceAction
import com.bitse.geotreasure.core.map.MapExperienceController
import com.bitse.geotreasure.core.map.MapIdentityContext
import com.bitse.geotreasure.core.map.MapResourceStatus
import com.bitse.geotreasure.core.model.CampusZone
import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.LocationSample
import com.bitse.geotreasure.core.model.LocalOffsetMeters
import com.bitse.geotreasure.core.location.offsetPoint
import com.bitse.geotreasure.feature.uiworkpack.MapViewMode
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** B 地图经验接线桥契约（B《给A_地图界面接入回执》2026-12-01 + 代次协议 2026-12-01）。 */
class MapExperienceBridgeTest {

    private var t = 1_000L
    private val layout = debugCampusLayoutFromFences()
    private val bridge = MapExperienceBridge(MapExperienceController(layout)) { Instant.fromEpochMilliseconds(t) }

    private fun dispatch(vararg actions: MapExperienceAction) = actions.forEach(bridge::dispatch)

    private fun setupAccount(canReadMap: Boolean = true) {
        dispatch(
            MapExperienceAction.Account(bridge.accountAdapter.accept(MapIdentityContext("u1", 0, canReadMap))!!),
        )
        listOf("school-overview", "north", "east", "south").forEach { key ->
            dispatch(MapExperienceAction.Resource(key, MapResourceStatus.READY))
        }
    }

    private fun fix(point: GeoPoint) {
        dispatch(MapExperienceAction.Position(LocationSample(point, 10f, Instant.fromEpochMilliseconds(t)), bridge.state.value.account.generation))
    }

    @Test
    fun `view mode mapping covers all three view modes`() {
        assertEquals(CampusMapViewMode.OVERVIEW, MapViewMode.GLOBAL.toControllerMode())
        assertEquals(CampusMapViewMode.CAMPUS_OVERVIEW, MapViewMode.CAMPUS.toControllerMode())
        assertEquals(CampusMapViewMode.FOLLOW_USER, MapViewMode.FOLLOW.toControllerMode())
    }

    @Test
    fun `debug layout derived from calibrated fences has three rooms inside school outline`() {
        assertEquals(3, layout.rooms.size)
        assertEquals(setOf(CampusZone.NORTH, CampusZone.EAST, CampusZone.SOUTH), layout.rooms.map { it.zone }.toSet())
        layout.rooms.forEach { room ->
            room.outline.forEach { vertex ->
                assertTrue("校区顶点应落在全校围界内", com.bitse.geotreasure.core.map.contains(layout.schoolOutline, vertex))
            }
        }
        assertTrue(layout.roomAt(layout.rooms.first().outline.first()) != null)
        assertTrue(layout.doors.isEmpty())
    }

    @Test
    fun `account adapter is host unique and rejects same generation different account`() {
        assertNotNull(bridge.accountAdapter.accept(MapIdentityContext("u1", 0, true)))
        assertNull("同代次换 accountId → 过期身份，宿主丢弃", bridge.accountAdapter.accept(MapIdentityContext("u2", 0, true)))
        assertNotNull("身份代次推进 → 新映射", bridge.accountAdapter.accept(MapIdentityContext("u2", 1, true)))
    }

    @Test
    fun `select view issues revisioned camera intent`() {
        setupAccount()
        bridge.selectView(MapViewMode.GLOBAL)
        val intent = bridge.lastCameraIntent
        assertNotNull("全局视野选择应产生相机意图", intent)
        assertEquals(CampusMapViewMode.OVERVIEW, intent!!.mode)
        assertTrue(intent.id.revision > 0)
        assertEquals(bridge.state.value.account.generation, intent.id.accountGeneration)
    }

    @Test
    fun `large card suppresses camera issuance until closed`() {
        setupAccount()
        dispatch(MapExperienceAction.Environment(true, true, false, largeCard = true))
        bridge.selectView(MapViewMode.GLOBAL)
        assertNull("大卡片打开时不应下发相机", bridge.lastCameraIntent)
        dispatch(MapExperienceAction.Environment(true, true, false, largeCard = false))
        bridge.selectView(MapViewMode.GLOBAL)
        assertNotNull("卡片关闭后恢复相机下发", bridge.lastCameraIntent)
    }

    @Test
    fun `position with stale generation is ignored`() {
        setupAccount()
        val before = bridge.state.value
        dispatch(
            MapExperienceAction.Position(
                LocationSample(GeoPoint(39.734934, 116.170196), 10f, Instant.fromEpochMilliseconds(t)),
                generation = 99,
            ),
        )
        assertEquals("代次不匹配的位置应被拒收", before, bridge.state.value)
    }

    @Test
    fun `program camera path never feeds back as gesture`() {
        setupAccount()
        val northPoint = layout.outlineFor(CampusZone.NORTH).first()
        fix(northPoint)
        t += 1_000
        fix(northPoint)
        bridge.selectView(MapViewMode.FOLLOW)
        assertFalse("跟随选择本身不构成手势暂停", bridge.state.value.gesturePaused)
        assertNotNull("双定位收敛后跟随态应产生相机", bridge.lastCameraIntent)

        // 只派发 Position（定位回调驱动相机），绝不派发 Gesture
        t += 1_000
        fix(offsetPoint(northPoint, LocalOffsetMeters(5.0, 0.0)))
        assertFalse("程序相机路径绝不回传为 Gesture（B 回执第 2 条）", bridge.state.value.gesturePaused)
    }

    @Test
    fun `gesture pauses follow and tick resumes after idle`() {
        setupAccount()
        val northPoint = layout.outlineFor(CampusZone.NORTH).first()
        fix(northPoint)
        t += 1_000
        fix(northPoint)
        bridge.selectView(MapViewMode.FOLLOW)
        dispatch(MapExperienceAction.Gesture)
        assertTrue("用户手势应暂停跟随", bridge.state.value.gesturePaused)
        // 空闲 12s 内 Tick 不恢复
        t += 5_000
        val s = bridge.state.value
        dispatch(MapExperienceAction.Tick(com.bitse.geotreasure.core.map.MapCommandId(s.account.generation, s.revision)))
        assertTrue("空闲期内 Tick 不恢复跟随", bridge.state.value.gesturePaused)
        // 越过 idleMillis（12s）后 Tick 恢复：idle(12s) > 定位新鲜窗(5s)，宿主须持续喂新鲜定位；
        // 每 1s 一次 fix 保持位置不过期，越过 deadline 后 Tick 恢复跟随
        repeat(13) { sec ->
            t += 1_000
            fix(northPoint)
            if (sec == 12) {
                val s3 = bridge.state.value
                dispatch(MapExperienceAction.Tick(com.bitse.geotreasure.core.map.MapCommandId(s3.account.generation, s3.revision)))
            }
        }
        assertFalse("空闲超时后 Tick 应恢复跟随", bridge.state.value.gesturePaused)
    }
}
