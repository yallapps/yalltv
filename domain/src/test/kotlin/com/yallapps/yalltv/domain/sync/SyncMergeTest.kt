package com.yallapps.yalltv.domain.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeTest {

    private val consent = SyncConsent(enabled = true, scopes = setOf(SyncScope.FAVORITES, SyncScope.RESUME_POINTS))

    private fun fav(key: String, at: Long, device: String = "a", deleted: Boolean = false) =
        SyncChange(SyncScope.FAVORITES, key, if (deleted) null else "{}", at, deleted, device)

    @Test
    fun `newest version wins and ties are deterministic`() {
        assertEquals(20L, SyncMerge.winner(fav("k", 10), fav("k", 20)).updatedAtEpochMillis)
        assertTrue(SyncMerge.winner(fav("k", 10), fav("k", 10, deleted = true)).deleted) // deletion wins a tie
        assertEquals("b", SyncMerge.winner(fav("k", 10, "a"), fav("k", 10, "b")).deviceId)
        assertEquals("b", SyncMerge.winner(fav("k", 10, "b"), fav("k", 10, "a")).deviceId)
    }

    @Test
    fun `incoming keeps only newer consented remote versions`() {
        val local = listOf(fav("old", 10), fav("new", 50))
        val remote = listOf(
            fav("old", 30, "b", deleted = true), // newer tombstone: applied
            fav("new", 40, "b"), // older than local: ignored
            fav("fresh", 5, "b"), // unknown locally: applied
            SyncChange(SyncScope.PREFERENCES, "p", "{}", 99, deviceId = "b"), // no consent: ignored
        )
        assertEquals(listOf("old" to true, "fresh" to false), SyncMerge.incoming(local, remote, consent).map { it.key to it.deleted })
    }

    @Test
    fun `nothing moves without consent`() {
        val local = listOf(fav("k", 10))
        assertTrue(SyncMerge.outgoing(local, 0, SyncConsent()).isEmpty())
        assertTrue(SyncMerge.incoming(emptyList(), local, SyncConsent(enabled = false, scopes = SyncScope.entries.toSet())).isEmpty())
        assertEquals(1, SyncMerge.outgoing(local, 5, consent).size)
        assertTrue(SyncMerge.outgoing(local, 10, consent).isEmpty())
    }
}
