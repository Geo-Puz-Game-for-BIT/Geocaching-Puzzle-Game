package com.bitse.geotreasure.navigation

sealed interface AppDestination {
    data object Map : AppDestination
    data class LandmarkDetail(val landmarkId: String) : AppDestination
    data class Camera(val landmarkId: String, val attemptId: String) : AppDestination
    data class CheckInResult(val checkInId: String, val landmarkId: String) : AppDestination
    data class Puzzle(val puzzleId: String) : AppDestination
    data object Records : AppDestination

    /** 账号中心（正式产品入口，2026-12-01：地图右上头像进入；登录/恢复/锁定正式 UI）。 */
    data object Account : AppDestination

    /** A 工作包演示页（仅 debug 构建入口可达，2026-11-24 A_UI与交互工作包）。 */
    data object Workpack : AppDestination
}

object AppRoutes {
    const val MAP = "map"
    const val LANDMARK_DETAIL = "landmarks/{landmarkId}"
    const val CAMERA = "camera/{landmarkId}/{attemptId}"
    const val CHECK_IN_RESULT = "checkins/{checkInId}/{landmarkId}/result"
    const val PUZZLE = "puzzles/{puzzleId}"
    const val RECORDS = "records"
    const val ACCOUNT = "account"
    const val WORKPACK = "workpack"

    fun landmarkDetail(landmarkId: String) = "landmarks/$landmarkId"
    fun camera(landmarkId: String, attemptId: String) = "camera/$landmarkId/$attemptId"
    fun checkInResult(checkInId: String, landmarkId: String) = "checkins/$checkInId/$landmarkId/result"
    fun puzzle(puzzleId: String) = "puzzles/$puzzleId"
}
