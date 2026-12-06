package com.bitse.geotreasure.core.map

import com.bitse.geotreasure.core.account.BusinessActivity
import com.bitse.geotreasure.core.account.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Owners are camera ViewModels, not pages: returning to map cannot hide an ongoing upload. */
class MapBusinessActivityStore {
    private var serial=0L
    private val activities=mutableMapOf<Long,BusinessActivity>()
    private val mutableBusy=MutableStateFlow(false)
    val busy=mutableBusy.asStateFlow()
    @Synchronized fun register():Long=(++serial).also {activities[it]=BusinessActivity.IDLE}
    @Synchronized fun update(owner:Long,activity:BusinessActivity):Boolean {
        if(owner !in activities)return false
        activities[owner]=activity;mutableBusy.value=activities.values.any {it.isActive()};return true
    }
    @Synchronized fun remove(owner:Long) {activities.remove(owner);mutableBusy.value=activities.values.any {it.isActive()}}
}
