package com.even.tracker.domain.group

data class SimplifiedTransfer(
    val fromMemberId: Long,
    val toMemberId: Long,
    val amountPaise: Long,
)

/**
 * Greedy min-cash-flow debt simplifier in exact integer paise.
 * Example: A owes B ₹400, B owes C ₹400 -> simplifies to 1 transfer: A pays C ₹400.
 */
object DebtSimplifier {

    fun simplify(netBalancesByMemberId: Map<Long, Long>): List<SimplifiedTransfer> {
        val debtors = netBalancesByMemberId
            .filterValues { it < 0L }
            .map { (id, net) -> id to -net }
            .sortedByDescending { it.second }
            .toMutableList()

        val creditors = netBalancesByMemberId
            .filterValues { it > 0L }
            .map { (id, net) -> id to net }
            .sortedByDescending { it.second }
            .toMutableList()

        val transfers = mutableListOf<SimplifiedTransfer>()
        var dIdx = 0
        var cIdx = 0

        while (dIdx < debtors.size && cIdx < creditors.size) {
            val (debtorId, debt) = debtors[dIdx]
            val (creditorId, credit) = creditors[cIdx]
            val settle = minOf(debt, credit)

            if (settle > 0L) {
                transfers += SimplifiedTransfer(
                    fromMemberId = debtorId,
                    toMemberId = creditorId,
                    amountPaise = settle,
                )
            }

            val remDebt = debt - settle
            val remCredit = credit - settle
            if (remDebt == 0L) dIdx++ else debtors[dIdx] = debtorId to remDebt
            if (remCredit == 0L) cIdx++ else creditors[cIdx] = creditorId to remCredit
        }

        return transfers
    }
}
