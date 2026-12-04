package com.bitse.geotreasure.feature.uiworkpack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A1 契约单测：动效选段、门引导滞回、稳定门选择、单调性、回中门控。 */
class A1ViewModeContractTest {

    // ---- 候选动效：同场景只播一段，减少动态效果直接切换 ----

    @Test
    fun `pickFor view switch uses single segment`() {
        val t = ViewTransition.pickFor(TransitionScene.VIEW_MODE_SWITCH, reduceMotion = false)
        assertEquals(ViewTransition.CAMPUS_TO_FOLLOW, t)
    }

    @Test
    fun `pickFor gate feedback uses B segment not A`() {
        val t = ViewTransition.pickFor(TransitionScene.GATE_CROSS_FEEDBACK, reduceMotion = false)
        assertEquals(ViewTransition.GATE_FEEDBACK_B, t)
        assertTrue(t!!.durationMs in 250..350)
    }

    @Test
    fun `reduce motion returns null for direct switch`() {
        TransitionScene.entries.forEach { scene ->
            assertNull(ViewTransition.pickFor(scene, reduceMotion = true))
        }
    }

    // ---- 门引导滞回：进入 35m / 退出 50m ----

    @Test
    fun `enter near only below 35m`() {
        assertFalse(GateGuideHysteresis.evaluate(36.0, currentlyNear = false))
        assertTrue(GateGuideHysteresis.evaluate(34.0, currentlyNear = false))
        assertFalse(GateGuideHysteresis.evaluate(35.0, currentlyNear = false))
    }

    @Test
    fun `exit near only beyond 50m`() {
        // 已在靠近态：50m 内保持（滞回带 35–50m 不闪现）
        assertTrue(GateGuideHysteresis.evaluate(49.0, currentlyNear = true))
        assertTrue(GateGuideHysteresis.evaluate(40.0, currentlyNear = true))
        assertFalse(GateGuideHysteresis.evaluate(51.0, currentlyNear = true))
        // 滞回带内从常态不会进入
        assertFalse(GateGuideHysteresis.evaluate(45.0, currentlyNear = false))
    }

    @Test
    fun `stable gate picks nearest among same level`() {
        val far = GateGuideState("g1", "北门", "北校区", GateGuideLevel.NORMAL)
        val nearA = GateGuideState("g2", "东门A", "东校区", GateGuideLevel.NEAR)
        val nearB = GateGuideState("g3", "东门B", "东校区", GateGuideLevel.NEAR)
        val picked = GateGuideHysteresis.pickStableGate(
            candidates = listOf(far, nearB, nearA),
            distances = mapOf("g1" to 30.0, "g2" to 40.0, "g3" to 20.0),
        )
        assertEquals("g3", picked?.gateId)
    }

    @Test
    fun `stable gate ignores candidates without distance`() {
        val a = GateGuideState("g2", "东门A", "东校区", GateGuideLevel.NEAR)
        val picked = GateGuideHysteresis.pickStableGate(listOf(a), distances = emptyMap())
        assertNull(picked)
    }

    // ---- 视野单调性：全局 > 校区 > 跟随 ----

    @Test
    fun `view mode span monotonic`() {
        assertTrue(ViewModeOrder.isMonotonic(listOf(MapViewMode.GLOBAL, MapViewMode.CAMPUS, MapViewMode.FOLLOW)))
        assertFalse(ViewModeOrder.isMonotonic(listOf(MapViewMode.FOLLOW, MapViewMode.CAMPUS, MapViewMode.GLOBAL)))
    }

    // ---- 预览横幅文案：必须标注非当前位置 ----

    @Test
    fun `preview banner marks non-current location`() {
        val preview = CampusPreviewState("东校区", isCurrentLocationCampus = false)
        assertTrue(preview.bannerText.contains("非当前位置"))
        assertTrue(preview.bannerText.contains("东校区"))
    }

    // ---- 自动回中门控（计时本体归 B）----

    @Test
    fun `auto recenter blocked by any reason`() {
        assertTrue(LifecycleRules.canAutoRecenter(AutoRecenterBlocker.NONE))
        AutoRecenterBlocker.entries.filter { it != AutoRecenterBlocker.NONE }.forEach {
            assertFalse(LifecycleRules.canAutoRecenter(it))
        }
    }

    @Test
    fun `stale callback generation rejected`() {
        assertTrue(LifecycleRules.isStaleCallback(callbackGeneration = 1, currentGeneration = 2))
        assertFalse(LifecycleRules.isStaleCallback(callbackGeneration = 2, currentGeneration = 2))
    }
}
