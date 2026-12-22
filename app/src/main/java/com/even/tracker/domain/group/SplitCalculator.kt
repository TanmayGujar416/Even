package com.even.tracker.domain.group

import com.even.tracker.data.db.SettlementEntity
import com.even.tracker.data.db.SplitEntity
import com.even.tracker.data.db.SplitStatus
import kotlin.math.abs

/**
 * Pure-Kotlin exact integer-paise split calculator.
 * Guarantees: sum of computed shares ALWAYS equals [totalPaise] with zero lost paise.
 */
object SplitCalculator {

    fun splitEqual(
        totalPaise: Long,
        memberIds: List<Long>,
        excludedMemberIds: Set<Long> = emptySet(),
    ): Map<Long, Long> {
        val active = memberIds.filterNot { it in excludedMemberIds }
        require(active.isNotEmpty()) { "At least one member must participate in the split." }
        val base = totalPaise / active.size
        val remainder = totalPaise % active.size
        return active.mapIndexed { index, memberId ->
            memberId to (base + if (index < remainder) 1L else 0L)
        }.toMap()
    }

    fun splitPercent(
        totalPaise: Long,
        percentByMemberId: Map<Long, Double>,
    ): Map<Long, Long> {
        require(percentByMemberId.isNotEmpty()) { "At least one member required." }
        val percentSum = percentByMemberId.values.sum()
        require(abs(percentSum - 100.0) <= 0.01) { "Percentages must sum to 100% (got $percentSum%)." }

        val entries = percentByMemberId.entries.toList()
        val shares = LinkedHashMap<Long, Long>()
        var assigned = 0L
        entries.forEachIndexed { index, (memberId, pct) ->
            val share = if (index == entries.lastIndex) {
                totalPaise - assigned
            } else {
                Math.round(totalPaise * (pct / 100.0))
            }
            shares[memberId] = share
            assigned += share
        }
        return shares
    }

    fun splitExact(
        totalPaise: Long,
        exactPaiseByMemberId: Map<Long, Long>,
    ): Map<Long, Long> {
        val sum = exactPaiseByMemberId.values.sum()
        require(sum == totalPaise) { "Exact shares ($sum) must equal total ($totalPaise)." }
        return LinkedHashMap(exactPaiseByMemberId)
    }

    fun splitByShares(
        totalPaise: Long,
        sharesByMemberId: Map<Long, Int>,
    ): Map<Long, Long> {
        val positive = sharesByMemberId.filterValues { it > 0 }
        require(positive.isNotEmpty()) { "At least one member must have positive shares." }
        val totalShares = positive.values.sum().toLong()
        val entries = positive.entries.toList()
        val result = LinkedHashMap<Long, Long>()
        var assigned = 0L
        entries.forEachIndexed { index, (memberId, weight) ->
            val share = if (index == entries.lastIndex) {
                totalPaise - assigned
            } else {
                (totalPaise * weight) / totalShares
            }
            result[memberId] = share
            assigned += share
        }
        return result
    }

    /**
     * Computes each member's net balance in a group (positive = others owe them, negative = they owe).
     * Excludes [SplitStatus.EXCLUDED] and [SplitStatus.DISPUTED] splits so disputes update totals live.
     */
    fun computeMemberNetBalances(
        splits: List<SplitEntity>,
        settlements: List<SettlementEntity> = emptyList(),
    ): Map<Long, Long> {
        val nets = mutableMapOf<Long, Long>()

        for (split in splits) {
            if (split.status != SplitStatus.OWED) continue
            if (split.memberId == split.paidByMemberId) continue
            // Debtor owes payer split.sharePaise.
            nets[split.paidByMemberId] = (nets[split.paidByMemberId] ?: 0L) + split.sharePaise
            nets[split.memberId] = (nets[split.memberId] ?: 0L) - split.sharePaise
        }

        for (settlement in settlements) {
            nets[settlement.fromMemberId] = (nets[settlement.fromMemberId] ?: 0L) + settlement.amountPaise
            nets[settlement.toMemberId] = (nets[settlement.toMemberId] ?: 0L) - settlement.amountPaise
        }

        return nets
    }
}
