package com.even.tracker.domain.wow

import com.even.tracker.domain.Money

data class ReceiptLineItem(
    val id: Int,
    val name: String,
    val amountPaise: Long,
    val isTaxOrFee: Boolean = false,
)

data class ParsedReceipt(
    val items: List<ReceiptLineItem>,
    val taxPaise: Long,
    val subtotalPaise: Long,
    val totalPaise: Long,
)

/**
 * Pure-Kotlin receipt line parser and proportional tax/fee bill splitter.
 * All math is integer paise — shares always sum exactly to [ParsedReceipt.totalPaise].
 */
object ReceiptBillSplitter {

    private val TAX_KEYWORDS = setOf("gst", "cgst", "sgst", "tax", "service charge", "service tax", "tip", "delivery")
    private val TOTAL_KEYWORDS = setOf("total", "grand total", "net total", "amount due", "bill total", "subtotal", "sub total")
    private val LINE_AMOUNT_REGEX = Regex("""^(.*?)\s+(?:₹|rs\.?|inr)?\s*(\d+(?:[.,]\d{1,2})?)\s*$""", RegexOption.IGNORE_CASE)

    fun parseReceiptText(rawText: String): ParsedReceipt {
        val items = mutableListOf<ReceiptLineItem>()
        var taxTotal = 0L
        var nextId = 1

        rawText.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            val match = LINE_AMOUNT_REGEX.matchEntire(line) ?: return@forEach
            val rawName = match.groupValues[1].trim().trimEnd('-', ':')
            val amtToken = match.groupValues[2].replace(",", "")
            if (rawName.isBlank()) return@forEach
            val lower = rawName.lowercase()

            // Skip explicit summary/total lines so they aren't double-counted as items
            if (TOTAL_KEYWORDS.any { kw -> lower == kw || lower.startsWith("$kw ") || lower.startsWith("$kw:") }) {
                return@forEach
            }

            val paise = Money.parseOrNull(amtToken)?.paise ?: return@forEach
            if (paise <= 0L) return@forEach

            val isTax = TAX_KEYWORDS.any { kw -> kw in lower }
            if (isTax) {
                taxTotal += paise
            } else {
                items.add(ReceiptLineItem(id = nextId++, name = rawName, amountPaise = paise, isTaxOrFee = false))
            }
        }

        val subtotal = items.sumOf { it.amountPaise }
        return ParsedReceipt(
            items = items,
            taxPaise = taxTotal,
            subtotalPaise = subtotal,
            totalPaise = subtotal + taxTotal,
        )
    }

    /**
     * Splits item amounts among assigned participants and distributes [taxPaise]
     * proportionally using largest-remainder integer paise so the final sum is exact.
     */
    fun computeShares(
        items: List<ReceiptLineItem>,
        assignments: Map<Int, Set<String>>,
        taxPaise: Long = 0L,
    ): Map<String, Long> {
        val baseShares = mutableMapOf<String, Long>()
        for (item in items) {
            val participants = assignments[item.id]?.filter { it.isNotBlank() }?.sorted()
            if (participants.isNullOrEmpty()) continue
            val count = participants.size
            val perPerson = item.amountPaise / count
            var rem = item.amountPaise % count
            for (person in participants) {
                val extra = if (rem > 0L) {
                    rem--
                    1L
                } else {
                    0L
                }
                baseShares[person] = (baseShares[person] ?: 0L) + perPerson + extra
            }
        }

        if (taxPaise <= 0L || baseShares.isEmpty()) return baseShares

        val baseSum = baseShares.values.sum()
        if (baseSum <= 0L) return baseShares

        // Largest-remainder proportional distribution of taxPaise
        val people = baseShares.keys.sorted()
        val allocated = mutableMapOf<String, Long>()
        val remainders = mutableListOf<Pair<String, Long>>()
        var distributed = 0L

        for (person in people) {
            val numerator = baseShares.getValue(person) * taxPaise
            val share = numerator / baseSum
            val rem = numerator % baseSum
            allocated[person] = baseShares.getValue(person) + share
            remainders.add(person to rem)
            distributed += share
        }

        var leftover = taxPaise - distributed
        remainders.sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
            .forEach { (person, _) ->
                if (leftover > 0L) {
                    allocated[person] = (allocated[person] ?: 0L) + 1L
                    leftover--
                }
            }

        return allocated
    }
}
