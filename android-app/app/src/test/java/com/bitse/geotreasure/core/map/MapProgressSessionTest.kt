package com.bitse.geotreasure.core.map

import org.junit.Assert.*
import org.junit.Test

class MapProgressSessionTest {
    private val a=MapAccountContext("a",1,true)
    private val snapshot=MapExplorationSnapshot(emptyList(),setOf("lmk"),"s1")
    @Test fun `unrestored and failed progress are unknown instead of zero`() {
        val session=MapProgressSession();session.useAccount(a)
        assertNull(session.state.exploration)
        val token=session.beginRestore();session.failed(token,"offline")
        assertNull(session.state.exploration);assertEquals(MapRestoreStatus.FAILED,session.state.status)
    }
    @Test fun `out of order retry and old account successes or failures cannot mutate current state`() {
        val session=MapProgressSession();session.useAccount(a)
        val old=session.beginRestore();val current=session.beginRestore()
        assertFalse(session.restored(old,snapshot));assertFalse(session.failed(old,"late"))
        assertTrue(session.restored(current,snapshot))
        assertFalse(session.restored(current,snapshot))
        session.useAccount(MapAccountContext("b",2,true))
        assertNull(session.state.exploration);assertFalse(session.failed(current,"late"))
        assertFalse(session.completion(a,MapRestoreStatus.READY,setOf("x")))
    }
    @Test fun `completion and exploration restore independently and retry failure preserves known snapshot`() {
        val session=MapProgressSession();session.useAccount(a)
        session.restored(session.beginRestore(),snapshot)
        session.completion(a,MapRestoreStatus.READY,setOf("done"))
        session.failed(session.beginRestore(),"retry failed")
        assertEquals(snapshot,session.state.exploration);assertEquals(setOf("done"),session.state.completedLandmarkIds)
        session.useAccount(MapAccountContext("a",2,false))
        assertNull(session.state.exploration);assertNull(session.state.completedLandmarkIds)
    }
}
