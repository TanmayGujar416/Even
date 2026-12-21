package com.even.tracker.domain

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Integer-paise monetary wrapper to prevent floating-point drift across balances and splits.
 * Example: ₹5,432.50 is stored strictly as 543_250L paise.
 */
@JvmInline
value class Money(val paise: Long) : Comparable<Money> {

    operator fun plus(other: Money): Money = Money(Math.addExact(paise, other.paise))

    operator fun minus(other: Money): Money = Money(Math.subtractExact(paise, other.paise))

    operator fun unaryMinus(): Money = Money(Math.negateExact(paise))

    operator fun times(factor: Long): Money = Money(Math.multiplyExact(paise, factor))

    override fun compareTo(other: Money): Int = paise.compareTo(other.paise)

    val isZero: Boolean get() = paise == 0L
    val isPositive: Boolean get() = paise > 0L
    val isNegative: Boolean get() = paise < 0L

    /**
     * Formats using Indian digit grouping (e.g. ₹40, ₹5,432.50, ₹12,34,567).
     * Per DESIGN.md, decimal ".00" is omitted when paise is zero.
     */
    fun formatInr(showPlusSign: Boolean = false, forceDecimals: Boolean = false): String {
        val sign = when {
            paise < 0L -> "-"
            showPlusSign && paise > 0L -> "+"
            else -> ""
        }
        val absPaise = abs(paise)
        val rupees = absPaise / 100L
        val remPaise = absPaise % 100L

        val groupedRupees = formatIndianGrouping(rupees)
        return if (remPaise == 0L && !forceDecimals) {
            "${sign}₹$groupedRupees"
        } else {
            val decimals = remPaise.toString().padStart(2, '0')
            "${sign}₹$groupedRupees.$decimals"
        }
    }

    override fun toString(): String = formatInr()

    companion object {
        val ZERO = Money(0L)

        fun fromRupees(rupees: Long): Money = Money(Math.multiplyExact(rupees, 100L))

        /**
         * Safely parses strings like "5,432.50", "₹40", "1299.5", or "1,00,000.00"
         * using BigDecimal with HALF_UP rounding to exact integer paise.
         */
        fun parseOrNull(raw: String): Money? {
            val cleaned = raw
                .trim()
                .replace("₹", "")
                .replace("Rs.", "", ignoreCase = true)
                .replace("Rs", "", ignoreCase = true)
                .replace("INR", "", ignoreCase = true)
                .replace(",", "")
                .replace(" ", "")
            if (cleaned.isEmpty()) return null
            return try {
                val decimal = BigDecimal(cleaned)
                val scaled = decimal.movePointRight(2).setScale(0, RoundingMode.HALF_UP)
                Money(scaled.longValueExact())
            } catch (_: RuntimeException) {
                null
            }
        }

        internal fun formatIndianGrouping(value: Long): String {
            val s = value.toString()
            if (s.length <= 3) return s
            val lastThree = s.takeLast(3)
            val rest = s.dropLast(3)
            val groupedRest = rest
                .reversed()
                .chunked(2)
                .joinToString(",")
                .reversed()
            return "$groupedRest,$lastThree"
        }
    }
}
