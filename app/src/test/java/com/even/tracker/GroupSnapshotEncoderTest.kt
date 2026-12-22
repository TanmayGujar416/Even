package com.even.tracker

import com.even.tracker.data.db.GroupEntity
import com.even.tracker.data.db.GroupMemberEntity
import com.even.tracker.data.db.ParticipantType
import com.even.tracker.domain.group.GroupSnapshotEncoder
import com.even.tracker.domain.group.OfflineOnlyGroupSync
import com.even.tracker.domain.group.SimplifiedTransfer
import com.even.tracker.domain.group.SyncResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupSnapshotEncoderTest {

    @Test
    fun encodesCompactVersionedJsonAndReadableShareText() {
        val group = GroupEntity(id = 1L, name = "Flat 302", groupToken = "grp_abc123")
        val members = listOf(
            GroupMemberEntity(id = 1L, groupId = 1L, displayName = "You", participantType = ParticipantType.SELF),
            GroupMemberEntity(id = 2L, groupId = 1L, displayName = "Rahul", participantType = ParticipantType.EXTERNAL),
        )
        val snapshot = GroupSnapshotEncoder.buildSnapshot(
            group = group,
            members = members,
            simplifiedTransfers = listOf(SimplifiedTransfer(2L, 1L, 40_000L)),
            nowMs = 1_766_300_000_000L,
        )

        val json = GroupSnapshotEncoder.encodeJson(snapshot)
        assertTrue(json.contains("\"v\":1"))
        assertTrue(json.contains("\"g\":\"Flat 302\""))
        assertTrue(json.contains("\"paise\":40000"))

        val text = GroupSnapshotEncoder.formatShareText(snapshot)
        assertTrue(text.contains("Rahul → You: ₹400"))
    }

    @Test
    fun offlineSyncPort_returnsOfflineOnlyWithoutNetwork() = runTest {
        assertEquals(SyncResult.OfflineOnly, OfflineOnlyGroupSync.pushSnapshot(1L, "{}"))
        assertNull(OfflineOnlyGroupSync.fetchSnapshot("grp_abc123"))
        assertNull(OfflineOnlyGroupSync.getShareUrl("grp_abc123"))
    }
}
