package com.aether.ledger.core.money

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

/**
 * Minor-unit integer money value object (Martin Fowler PoEAA Money pattern).
 * For INR, 100 minor units = ₹1.00 (100 paise). Never uses Float or Double.
 */
@JvmInline
value class Money(val minorUnits: Long) : Comparable<Money> {

    operator fun plus(other: Money): Money = Money(Math.addExact(minorUnits, other.minorUnits))

    operator fun minus(other: Money): Money = Money(Math.subtractExact(minorUnits, other.minorUnits))

    operator fun unaryMinus(): Money = Money(Math.negateExact(minorUnits))

    operator fun times(factor: Long): Money = Money(Math.multiplyExact(minorUnits, factor))

    override fun compareTo(other: Money): Int = minorUnits.compareTo(other.minorUnits)

    val isZero: Boolean get() = minorUnits == 0L
    val isPositive: Boolean get() = minorUnits > 0L
    val isNegative: Boolean get() = minorUnits < 0L
    val absValue: Money get() = Money(abs(minorUnits))

    /**
     * Split equally across [parts] without losing a single paisa/cent.
     * Sum of returned parts always equals [minorUnits].
     */
    fun allocate(parts: Int): List<Money> {
        require(parts > 0) { "parts must be positive" }
        val base = minorUnits / parts
        val remainder = minorUnits % parts
        val step = if (remainder >= 0L) 1L else -1L
        val absRem = abs(remainder)
        return List(parts) { index ->
            Money(base + if (index < absRem) step else 0L)
        }
    }

    /**
     * Format using Indian digit grouping (₹1,23,456.78) for INR, otherwise standard locale format.
     */
    fun format(currencyCode: String = DEFAULT_CURRENCY, showPlus: Boolean = false): String {
        val sign = when {
            minorUnits < 0L -> "−"
            showPlus && minorUnits > 0L -> "+"
            else -> ""
        }
        val absMinor = abs(minorUnits)
        val whole = absMinor / 100L
        val fraction = absMinor % 100L
        val formattedWhole = if (currencyCode == "INR") {
            formatIndianGrouping(whole)
        } else {
            NumberFormat.getIntegerInstance(Locale.US).format(whole)
        }
        val symbol = symbolFor(currencyCode)
        val fractionPart = if (fraction == 0L) "" else ".${fraction.toString().padStart(2, '0')}"
        return "$sign$symbol$formattedWhole$fractionPart"
    }

    fun formatExact(currencyCode: String = DEFAULT_CURRENCY, showPlus: Boolean = false): String {
        val sign = when {
            minorUnits < 0L -> "−"
            showPlus && minorUnits > 0L -> "+"
            else -> ""
        }
        val absMinor = abs(minorUnits)
        val whole = absMinor / 100L
        val fraction = (absMinor % 100L).toString().padStart(2, '0')
        val formattedWhole = if (currencyCode == "INR") {
            formatIndianGrouping(whole)
        } else {
            NumberFormat.getIntegerInstance(Locale.US).format(whole)
        }
        return "$sign${symbolFor(currencyCode)}$formattedWhole.$fraction"
    }

    companion object {
        const val DEFAULT_CURRENCY = "INR"
        val ZERO = Money(0L)

        fun fromMajorUnits(major: Long, minor: Long = 0L): Money {
            require(minor in 0L..99L) { "minor must be in 0..99" }
            val total = Math.addExact(Math.multiplyExact(abs(major), 100L), minor)
            return Money(if (major < 0L) -total else total)
        }

        /**
         * Parse a simple decimal string (e.g. "125", "125.5", "125.50") into integer minor units
         * using pure string/integer arithmetic — zero Double parsing.
         */
        fun parseToMinorUnits(raw: String): Money? {
            val cleaned = raw.trim().replace(",", "")
            if (cleaned.isEmpty()) return null
            val negative = cleaned.startsWith("-") || cleaned.startsWith("−")
            val hasExplicitSign = negative || cleaned.startsWith("+")
            val unsigned = if (hasExplicitSign) cleaned.substring(1) else cleaned
            if (!Regex("^\\d+(\\.\\d{0,2})?$").matches(unsigned)) return null
            val parts = unsigned.split(".")
            val whole = parts[0].toLongOrNull() ?: return null
            val fracStr = parts.getOrNull(1).orEmpty().padEnd(2, '0')
            val frac = if (fracStr.isEmpty()) 0L else fracStr.toLongOrNull() ?: return null
            return runCatching {
                val total = Math.addExact(Math.multiplyExact(whole, 100L), frac)
                Money(if (negative) Math.negateExact(total) else total)
            }.getOrNull()
        }

        fun symbolFor(currencyCode: String): String = when (currencyCode.uppercase(Locale.ROOT)) {
            "INR" -> "₹"
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            "JPY" -> "¥"
            else -> runCatching { Currency.getInstance(currencyCode).symbol }.getOrDefault("$currencyCode ")
        }

        private fun formatIndianGrouping(value: Long): String {
            val s = value.toString()
            if (s.length <= 3) return s
            val lastThree = s.takeLast(3)
            val rest = s.dropLast(3)
            val groupedRest = rest.reversed().chunked(2).joinToString(",").reversed()
            return "$groupedRest,$lastThree"
        }
    }
}
