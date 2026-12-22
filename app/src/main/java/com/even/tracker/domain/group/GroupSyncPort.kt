package com.even.tracker.domain.group

sealed class SyncResult {
    data object OfflineOnly : SyncResult()
    data class Pushed(val shareUrl: String) : SyncResult()
    data class Failed(val reason: String) : SyncResult()
}

/**
 * Relay-ready synchronization port for groups and external participants.
 *
 * - Phase 4 default: [OfflineOnlyGroupSync] (zero backend, zero INTERNET permission).
 * - Optional future Tier 2 relay adapter: implement this interface to publish encrypted
 *   group-only snapshots for no-login web viewers (iPhone/Android browsers + Web Push PWA).
 */
interface GroupSyncPort {
    suspend fun pushSnapshot(groupId: Long, snapshotJson: String): SyncResult
    suspend fun fetchSnapshot(groupToken: String): String?
    suspend fun getShareUrl(groupToken: String): String?
}

object OfflineOnlyGroupSync : GroupSyncPort {
    override suspend fun pushSnapshot(groupId: Long, snapshotJson: String): SyncResult =
        SyncResult.OfflineOnly

    override suspend fun fetchSnapshot(groupToken: String): String? = null

    override suspend fun getShareUrl(groupToken: String): String? = null
}
