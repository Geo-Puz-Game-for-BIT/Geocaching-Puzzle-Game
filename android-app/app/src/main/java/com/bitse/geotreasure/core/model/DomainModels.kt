package com.bitse.geotreasure.core.model

import kotlinx.datetime.Instant

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
)

data class LocalOffsetMeters(
    val eastMeters: Double,
    val northMeters: Double,
)

sealed interface CheckInArea

data class CircularCheckInArea(
    val radiusMeters: Double,
) : CheckInArea {
    init {
        require(radiusMeters > 0.0) { "Circle radius must be positive" }
    }
}

data class PolygonCheckInArea(
    val vertices: List<LocalOffsetMeters>,
) : CheckInArea {
    init {
        require(vertices.size >= 3) { "Polygon check-in area requires at least three vertices" }
    }
}

data class LocationSample(
    val point: GeoPoint,
    val accuracyMeters: Float,
    val capturedAt: Instant,
    val source: LocationSourceKind = LocationSourceKind.UNKNOWN,
    val elapsedRealtimeNanos: Long? = null,
    val submittedElapsedRealtimeNanos: Long? = null,
    /** Device course in degrees clockwise from true north; null when unavailable/stationary. */
    val bearingDegrees: Float? = null,
)

enum class LocationSourceKind {
    GPS,
    WIFI,
    CELL,
    NETWORK,
    CACHE,
    DEMO,
    UNKNOWN,
}

data class Landmark(
    val id: String,
    val name: String,
    val point: GeoPoint,
    val campusZone: CampusZone,
    val fragmentId: String,
    val pieceIndex: Int,
    val coordinateVerified: Boolean,
    val checkInArea: CheckInArea,
    val revealPoints: List<GeoPoint> = emptyList(),
    val difficulty: Int,
    val terrain: Int,
    val hint: String?,
)

enum class CampusZone {
    NORTH,
    EAST,
    SOUTH,
}

enum class PuzzleRevealMode {
    GRID,
    FOG_OF_WAR,
}

data class PuzzleFragmentDefinition(
    val id: String,
    val landmarkId: String,
    val title: String,
    val pieceIndex: Int,
)

data class PuzzleSectionDefinition(
    val id: String,
    val campusZone: CampusZone,
    val rows: Int,
    val columns: Int,
    val fragments: List<PuzzleFragmentDefinition>,
)

data class PuzzleDefinition(
    val id: String,
    val title: String,
    val defaultRevealMode: PuzzleRevealMode,
    val sections: List<PuzzleSectionDefinition>,
) {
    val fragmentCount: Int
        get() = sections.sumOf { it.fragments.size }
}

data class CheckInDraft(
    val id: String,
    val landmarkId: String,
    val localPhoto: LocalPhotoRef?,
    val uploadedPhotoId: String? = null,
    val challengeId: String? = null,
    val challengeExpiresAt: Instant? = null,
    val frozenLocation: LocationSample? = null,
    val uploadState: UploadState,
    val createdAt: Instant,
    val updatedAt: Instant,
    /**
     * 本次 attempt 是否已发出过至少一次提交请求。
     * 持久化用于恢复「已发送」事实：明确失败的 FAILED（已发送）重拍须换新 attemptId，
     * 而照片上传失败的 FAILED（未发送）可同一 attempt 重试。
     */
    val requestSent: Boolean = false,
)

data class LocalPhotoRef(
    val absolutePath: String,
    val mimeType: String,
    val sizeBytes: Long,
)

data class CheckInChallenge(
    val id: String,
    val landmarkId: String,
    val expiresAt: Instant,
)

data class FragmentGrant(
    val fragmentId: String,
    val puzzleId: String,
    val pieceIndex: Int,
    val grantedAt: Instant,
)

data class CheckInReceipt(
    val checkInId: String,
    val status: CheckInStatus,
    val fragmentGrant: FragmentGrant,
)

data class PuzzlePlacement(
    val fragmentId: String,
    val slotIndex: Int?,
    val offsetX: Float,
    val offsetY: Float,
    val updatedAt: Instant,
)

enum class UploadState {
    EMPTY,
    CAPTURED,
    UPLOADING,
    UPLOADED,
    FAILED,
    /** 提交结果未知（网络中断/服务端 5xx/查询故障）：保留照片与冻结内容，仅可同 key 重试。 */
    UNKNOWN,
    CONFIRMED,
}

enum class CheckInStatus {
    COMPLETED,
    ALREADY_COMPLETED,
}

data class UploadedPhoto(
    val photoId: String,
    val objectKey: String,
    val uploadedAt: Instant,
)

data class PhotoDeletionResult(
    val photoId: String,
    val storageCleanupPending: Boolean,
    val deleteAfter: Instant,
)

data class SubmitCheckInRequest(
    val landmarkId: String,
    val challengeId: String,
    val photoId: String,
    val location: LocationSample,
)

data class MapRenderState(
    val userLocation: LocationSample?,
    val landmarks: List<Landmark>,
    val selectedLandmarkId: String?,
    val exploredCenters: List<GeoPoint> = emptyList(),
    val liveScoutCenter: GeoPoint? = null,
    /** Live player course in degrees clockwise from north; drives the new arrow icon rotation. */
    val playerBearingDegrees: Float? = null,
    val revealedLandmarkIds: Set<String> = emptySet(),
    val visibleLandmarkIds: Set<String> = emptySet(),
    val completedLandmarkIds: Set<String> = emptySet(),
    val debugRevealAll: Boolean = false,
    val debugShowScoutRange: Boolean = false,
    val debugDraggableLandmarkId: String? = null,
)

sealed interface MapEvent {
    data class LandmarkSelected(val landmarkId: String) : MapEvent
    data class LandmarkMoved(val landmarkId: String, val point: GeoPoint) : MapEvent

    data class CameraMoved(val center: GeoPoint) : MapEvent
}

data class PuzzleSlot(
    val index: Int,
    val centerX: Float,
    val centerY: Float,
)

data class PuzzleState(
    val puzzleId: String,
    val ownedFragmentIds: Set<String>,
    val placements: List<PuzzlePlacement>,
    val completed: Boolean,
)

const val MAX_PHOTO_BYTES = 5_242_880L
