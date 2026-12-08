package com.bitse.geotreasure.core.model

import com.bitse.geotreasure.core.account.AccountIdentity
import org.junit.Assert.*
import org.junit.Test

class CampusCompletionTest {
    private val owner = AccountIdentity("account-a", 1)
    private val required = LiangxiangTreasureCatalog.landmarks.map { it.id }.toSet()

    @Test fun `eleven tasks do not complete mission`() {
        assertEquals(12, required.size)
        assertFalse(campusCompletionState(owner, required.drop(1).toSet(), false).isComplete)
    }
    @Test fun `wrong ids and duplicates cannot replace missing tasks`() {
        val wrong = required.drop(1).toSet() + "unknown"
        assertEquals(12, wrong.size)
        assertFalse(campusCompletionState(owner, wrong, false).isComplete)
        assertFalse(campusCompletionState(owner, List(12) { required.first() }.toSet(), false).isComplete)
    }
    @Test fun `all task ids unlock map and request congratulations`() {
        val result = campusCompletionState(owner, required, false)
        assertTrue(result.isComplete); assertTrue(result.celebrationPending)
        assertEquals(owner, result.identity)
    }
    @Test fun `acknowledged completion stays unlocked without a repeated popup`() {
        val restored = campusCompletionState(owner, required, true)
        assertTrue(restored.isComplete); assertFalse(restored.celebrationPending)
    }
    @Test fun `empty target or missing account never completes mission`() {
        assertFalse(campusCompletionState(owner, emptySet(), false, emptySet()).isComplete)
        assertFalse(campusCompletionState(null, required, false).isComplete)
    }
    @Test fun `account change cannot use a previous owners state`() {
        val old = campusCompletionState(owner, required, false)
        val other = AccountIdentity("account-b", 2)
        val current = campusCompletionState(other, emptySet(), false)
        assertFalse(current.isComplete); assertNotEquals(old.identity, current.identity)
    }
    @Test fun `loading a partial map catalog cannot shrink fixed mission requirements`() {
        val zone = LiangxiangTreasureCatalog.landmarks.filter { it.campusZone == CampusZone.NORTH }.map { it.id }.toSet()
        assertEquals(4, zone.size)
        assertFalse(campusCompletionState(owner, zone, false).isComplete)
    }
    @Test fun `blank account cannot unlock even if legacy ids exist`() {
        assertFalse(campusCompletionState(AccountIdentity("", 0), required, false).isComplete)
    }
    @Test fun `acknowledgement flag alone cannot grant completion`() {
        val state = campusCompletionState(owner, emptySet(), true)
        assertFalse(state.isComplete); assertFalse(state.celebrationPending)
    }
    @Test fun `old extra ids do not prevent finishing the current mission`() {
        assertTrue(campusCompletionState(owner, required + "old-mission-point", false).isComplete)
    }
}
