package com.bitse.geotreasure.core.map

/** Authoritative identity/permission observation supplied by D's single session stream.
 * identityGeneration may start at zero and only needs to advance at an identity boundary.
 */
data class MapIdentityContext(val accountId: String?, val identityGeneration: Long, val canReadMap: Boolean, val permissionGeneration: Long = 0)

/** A projection of D's context, not an authentication store.
 * One instance per map/session host, shared by the camera and progress modules.
 * Only call from the serialized authoritative session stream, NEVER from old async callbacks.
 */
class MapAccountAdapter {
    private var source: MapIdentityContext? = null
    private var epoch = 0L
    private var mapped: MapAccountContext? = null

    fun accept(context: MapIdentityContext): MapAccountContext? {
        require(context.identityGeneration >= 0)
        require(context.permissionGeneration >= 0)
        require(context.accountId == null || context.accountId.isNotBlank())
        val previous = source
        // Drop stale identities, rather than throwing into the UI collector.
        if (previous != null && context.identityGeneration < previous.identityGeneration) return null
        if (previous != null && context.identityGeneration == previous.identityGeneration && context.accountId != previous.accountId) return null
        if (previous != null && context.identityGeneration == previous.identityGeneration && context.permissionGeneration < previous.permissionGeneration) return null
        if (previous == context) return mapped
        check(epoch < Long.MAX_VALUE)
        epoch++
        source = context
        return MapAccountContext(context.accountId, epoch, context.canReadMap).also { mapped = it }
    }
}
