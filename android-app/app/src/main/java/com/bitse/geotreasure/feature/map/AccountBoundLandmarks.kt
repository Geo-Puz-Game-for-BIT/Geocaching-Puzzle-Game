// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.account.AccountContext
import com.bitse.geotreasure.core.account.AccountState
import com.bitse.geotreasure.core.common.AppResult
import com.bitse.geotreasure.core.model.Landmark
import com.bitse.geotreasure.data.repository.LandmarkRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class LandmarkCatalogState(val landmarks: List<Landmark> = emptyList(), val loading: Boolean = false, val message: String? = null)

/** Serialized by the map host. No login decision here: consume the shared authoritative context. */
internal class AccountBoundLandmarks(private val repository: LandmarkRepository) {
    private var context: AccountContext? = null
    private var revision = 0L
    private val mutableState = MutableStateFlow(LandmarkCatalogState())
    val state = mutableState.asStateFlow()

    suspend fun useAccount(next: AccountContext) {
        if(next==context)return
        val previous=context
        context=next
        revision++
        if(previous?.identity!=next.identity || next.isBlocked || next.identity==null)mutableState.value=LandmarkCatalogState()
        if(next.canUseProtected)reload() else mutableState.value=mutableState.value.copy(loading=false,message=when {
            next.canReadCacheOffline -> "当前离线，显示本账号已加载的地标；联网后重试"
            next.isBlocked -> "账号已锁定或失效，请重新登录后加载地标"
            next.state==AccountState.SIGNING_IN -> "正在登录，成功后自动加载地标"
            else -> "请先登录，登录成功后会自动加载地标"
        })
    }

    suspend fun reload() {
        val captured=context ?: return
        if(!captured.canUseProtected)return
        val request=++revision
        mutableState.value=mutableState.value.copy(loading=true,message=null)
        val result=repository.listLandmarks(null,null)
        if(revision!=request || context!=captured)return
        mutableState.value=when(result) {
            is AppResult.Success -> LandmarkCatalogState(result.data,false,if(result.data.isEmpty())"服务端未返回可用地标，请联系管理员" else null)
            is AppResult.Failure -> mutableState.value.copy(loading=false,message="地标加载失败：${result.error.message}")
        }
    }
}
