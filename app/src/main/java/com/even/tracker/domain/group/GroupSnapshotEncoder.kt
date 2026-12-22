package com.even.tracker.domain.group

import com.even.tracker.data.db.GroupEntity
import com.even.tracker.data.db.GroupMemberEntity
import com.even.tracker.domain.Money

data class GroupSnapshotTransfer(
    val fromName: String,
    val toName: String,
    val amountPaise: Long,
)

data class GroupSnapshot(
    val version: Int = SCHEMA_VERSION,
    val groupName: String,
    val groupToken: String,
    val generatedAtMs: Long,
    val transfers: List<GroupSnapshotTransfer>,
) {
    companion object {
        const val SCHEMA_VERSION = 1
    }
}

/**
 * Encodes ONLY a group's simplified settlements into a compact, offline-safe payload
 * suitable for QR codes, WhatsApp shares, or future relay upload.
 *
 * Privacy guarantee: never includes private personal transactions or bank balances.
 */
object GroupSnapshotEncoder {

    fun buildSnapshot(
        group: GroupEntity,
        members: List<GroupMemberEntity>,
        simplifiedTransfers: List<SimplifiedTransfer>,
        nowMs: Long,
    ): GroupSnapshot {
        val nameById = members.associate { it.id to it.displayName }
        val transferDtos = simplifiedTransfers.map { t ->
            GroupSnapshotTransfer(
                fromName = nameById[t.fromMemberId] ?: "Member",
                toName = nameById[t.toMemberId] ?: "Member",
                amountPaise = t.amountPaise,
            )
        }
        return GroupSnapshot(
            groupName = group.name,
            groupToken = group.groupToken,
            generatedAtMs = nowMs,
            transfers = transferDtos,
        )
    }

    /**
     * Compact JSON representation (zero external JSON library dependency).
     */
    fun encodeJson(snapshot: GroupSnapshot): String {
        val transfersJson = snapshot.transfers.joinToString(",") { t ->
            """{"from":"${escape(t.fromName)}","to":"${escape(t.toName)}","paise":${t.amountPaise}}"""
        }
        return """{"v":${snapshot.version},"g":"${escape(snapshot.groupName)}","t":"${escape(snapshot.groupToken)}","at":${snapshot.generatedAtMs},"settle":[$transfersJson]}"""
    }

    /**
     * Human-readable standalone summary for sharing with external / iPhone friends.
     */
    fun formatShareText(snapshot: GroupSnapshot): String = buildString {
        appendLine("${snapshot.groupName} — settle summary")
        if (snapshot.transfers.isEmpty()) {
            append("All settled up!")
        } else {
            snapshot.transfers.forEach { t ->
                appendLine("• ${t.fromName} → ${t.toName}: ${Money(t.amountPaise).formatInr()}")
            }
        }
    }.trim()

    private fun escape(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")
}
