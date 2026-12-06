package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.account.*
import com.bitse.geotreasure.core.map.*

/** Application navigation host projection; no debug identity or independent authentication state. */
class MapHostCoordinator(val bridge:MapExperienceBridge) {
    private var foreground=true
    private var visible=false
    private var busy=false
    private var largeCard=false
    fun account(state:AccountSessionState) {
        val readable=state.accountId!=null && state.cacheAccess==CacheAccess.READ_OWN && state.lockState==LockState.UNLOCKED &&
            state.lifecycle in setOf(AccountLifecycle.VALID_ONLINE,AccountLifecycle.UNVALIDATED_OFFLINE,AccountLifecycle.TRANSIENT_UNAVAILABLE)
        val previous=bridge.state.value.account
        val mapped=bridge.acceptIdentity(MapIdentityContext(state.accountId,state.identityGeneration,readable,state.permissionGeneration)) ?: return
        if(previous!=mapped)largeCard=false
        publishEnvironment()
    }
    fun environment(foreground:Boolean,mapVisible:Boolean,businessBusy:Boolean) {
        this.foreground=foreground;visible=mapVisible;busy=businessBusy;publishEnvironment()
    }
    fun card(open:Boolean) {largeCard=open;publishEnvironment()}
    private fun publishEnvironment() = bridge.dispatch(MapExperienceAction.Environment(foreground,visible,busy,largeCard))
}
