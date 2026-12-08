package com.bitse.geotreasure.core.model

import com.bitse.geotreasure.core.account.AccountIdentity

// AI辅助：Codex协助实现固定任务集合的通关规则，独立于调试显示及当前目录加载数量。
const val CAMPUS_COMPLETION_VERSION = "liangxiang-12-v1"

data class CampusCompletionState(
    val identity: AccountIdentity? = null,
    val isComplete: Boolean = false,
    val celebrationPending: Boolean = false,
)

fun campusCompletionState(
    identity: AccountIdentity?,
    completed: Set<String>,
    acknowledged: Boolean,
    required: Set<String> = LiangxiangTreasureCatalog.landmarks.map { it.id }.toSet(),
): CampusCompletionState {
    val complete = identity?.accountId?.isNotBlank() == true && required.isNotEmpty() && completed.containsAll(required)
    return CampusCompletionState(identity, complete, complete && !acknowledged)
}
