package com.yallapps.yalltv.domain.sync

/**
 * Synchronisation architecture (not active in this version).
 *
 * Design rules, fixed here so that a future transport cannot break them:
 * - Opt-in only: [SyncConsent.enabled] is false by default and each [SyncScope] is chosen by the user.
 * - Sources, playlist URLs, Xtream credentials and the parental PIN are never synchronised:
 *   there is deliberately no scope for them.
 * - Items are identified by portable keys (source fingerprint + stable key), never by local row ids.
 * - Conflicts are resolved per item, last writer wins on [SyncChange.updatedAtEpochMillis];
 *   deletions travel as tombstones so they are not resurrected by an older copy.
 */
enum class SyncScope { PROFILES, FAVORITES, WATCH_HISTORY, RESUME_POINTS, PREFERENCES }

data class SyncConsent(val enabled: Boolean = false, val scopes: Set<SyncScope> = emptySet()) {
    fun allows(scope: SyncScope): Boolean = enabled && scope in scopes
}

/** One synchronisable item version. [payload] is an opaque, scope-specific JSON document. */
data class SyncChange(
    val scope: SyncScope,
    val key: String,
    val payload: String?,
    val updatedAtEpochMillis: Long,
    val deleted: Boolean = false,
    /** Breaks ties between devices writing at the same millisecond. */
    val deviceId: String,
) {
    init {
        require(deleted == (payload == null)) { "a tombstone has no payload and a live item always has one" }
    }
}

/** Server side of synchronisation; implemented by a future backend client. */
interface SyncTransport {
    suspend fun push(changes: List<SyncChange>): Boolean
    suspend fun pull(sinceEpochMillis: Long): List<SyncChange>
}

/** Deterministic merge used on both sides so that every device converges to the same state. */
object SyncMerge {

    /** Winner between two versions of the same item. */
    fun winner(a: SyncChange, b: SyncChange): SyncChange {
        require(a.scope == b.scope && a.key == b.key) { "different items" }
        return when {
            a.updatedAtEpochMillis != b.updatedAtEpochMillis -> if (a.updatedAtEpochMillis > b.updatedAtEpochMillis) a else b
            a.deleted != b.deleted -> if (a.deleted) a else b // same instant: deletion wins
            else -> if (a.deviceId >= b.deviceId) a else b
        }
    }

    /**
     * Merges [remote] into [local] (both keyed by scope + key) and returns the changes to apply
     * locally, ignoring scopes the user did not consent to.
     */
    fun incoming(local: Collection<SyncChange>, remote: Collection<SyncChange>, consent: SyncConsent): List<SyncChange> {
        val byKey = local.associateBy { it.scope to it.key }
        return remote
            .filter { consent.allows(it.scope) }
            .groupBy { it.scope to it.key }
            .mapNotNull { (id, versions) ->
                val newest = versions.reduce(::winner)
                val current = byKey[id]
                if (current == null || winner(current, newest) !== current) newest else null
            }
    }

    /** Local changes worth sending (consented scopes, newer than the last successful push). */
    fun outgoing(local: Collection<SyncChange>, lastPushEpochMillis: Long, consent: SyncConsent): List<SyncChange> =
        local.filter { consent.allows(it.scope) && it.updatedAtEpochMillis > lastPushEpochMillis }
}
