package com.aether.ledger.domain

import com.aether.ledger.core.money.Money
import java.time.LocalDate

/**
 * Pure domain calculations for Safe-to-Spend, goal savings pace, and debt netting.
 * Zero Float/Double in monetary outputs.
 */
object LedgerMath {

    /**
     * Safe-to-Spend = Real Cash Held − Earmarked in Active Goals − What You Currently Owe Others.
     */
    fun safeToSpend(
        totalAssets: Money,
        reservedInGoals: Money,
        totalYouOwe: Money,
    ): Money = totalAssets - reservedInGoals - totalYouOwe

    /**
     * Returns required daily savings (rounded up to the nearest paisa so you never fall short)
     * to hit [target] starting from [saved] by [targetDate].
     */
    fun requiredPerDay(
        saved: Money,
        target: Money,
        today: LocalDate,
        targetDate: LocalDate,
    ): Money? {
        val remaining = target - saved
        if (!remaining.isPositive) return Money.ZERO
        val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, targetDate)
        if (daysLeft <= 0L) return remaining
        val ceilUnits = (remaining.minorUnits + daysLeft - 1L) / daysLeft
        return Money(ceilUnits)
    }

    /**
     * Integer percentage (0..100) for progress indicators without floating point drift.
     */
    fun progressPercent(saved: Money, target: Money): Int {
        if (target.minorUnits <= 0L || saved.minorUnits <= 0L) return 0
        if (saved.minorUnits >= target.minorUnits) return 100
        return ((saved.minorUnits * 100L) / target.minorUnits).toInt().coerceIn(0, 100)
    }

    /**
     * Evaluates safe integer arithmetic expressions for the Quick Entry numpad (e.g. "250+120-50").
     */
    fun evaluateNumpadExpression(expression: String): Money? {
        val normalized = expression.replace(" ", "").replace("−", "-")
        if (normalized.isEmpty()) return null
        val tokens = Regex("[+-]?[^+-]+").findAll(normalized).map { it.value }.toList()
        if (tokens.isEmpty()) return null
        var acc = 0L
        for (token in tokens) {
            val parsed = Money.parseToMinorUnits(token) ?: return null
            acc = runCatching { Math.addExact(acc, parsed.minorUnits) }.getOrNull() ?: return null
        }
        return Money(acc)
    }

    data class Settlement(
        val fromName: String,
        val toName: String,
        val amount: Money,
    )

    /**
     * Greedy min-cash-flow simplification: collapses net balances (>0 creditor, <0 debtor)
     * into minimal settlement transfers while leaving every person's net balance invariant.
     */
    fun simplifyDebts(netBalances: Map<String, Money>): List<Settlement> {
        val creditors = netBalances.filterValues { it.isPositive }
            .map { it.key to it.value.minorUnits }
            .toMutableList()
        val debtors = netBalances.filterValues { it.isNegative }
            .map { it.key to -it.value.minorUnits }
            .toMutableList()

        val result = mutableListOf<Settlement>()
        while (creditors.isNotEmpty() && debtors.isNotEmpty()) {
            creditors.sortByDescending { it.second }
            debtors.sortByDescending { it.second }
            val (cName, cAmt) = creditors.removeAt(0)
            val (dName, dAmt) = debtors.removeAt(0)
            val settled = minOf(cAmt, dAmt)
            result += Settlement(fromName = dName, toName = cName, amount = Money(settled))
            if (cAmt > settled) creditors += cName to (cAmt - settled)
            if (dAmt > settled) debtors += dName to (dAmt - settled)
        }
        return result
    }
}

enum class QuickFilterGroup(val label: String, val types: Set<EntryType>?) {
    ALL("All", null),
    SPEND("Spend", setOf(EntryType.EXPENSE, EntryType.GOAL_BUY)),
    INCOME("Income", setOf(EntryType.INCOME, EntryType.REFUND)),
    PEOPLE(
        "People",
        setOf(EntryType.LEND, EntryType.BORROW, EntryType.REPAY_IN, EntryType.REPAY_OUT, EntryType.FORGIVE),
    ),
}

enum class DateRangeFilter(val label: String) {
    ALL_TIME("All time"),
    TODAY("Today"),
    LAST_7_DAYS("Last 7 days"),
    THIS_MONTH("This month");

    fun startEpochMs(today: LocalDate = LocalDate.now(), zoneId: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long? =
        when (this) {
            ALL_TIME -> null
            TODAY -> today.atStartOfDay(zoneId).toInstant().toEpochMilli()
            LAST_7_DAYS -> today.minusDays(6).atStartOfDay(zoneId).toInstant().toEpochMilli()
            THIS_MONTH -> today.withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        }
}

data class LedgerFilterSpec(
    val query: String = "",
    val quickGroup: QuickFilterGroup = QuickFilterGroup.ALL,
    val selectedTypes: Set<EntryType> = emptySet(),
    val counterpartyId: String? = null,
    val dateRange: DateRangeFilter = DateRangeFilter.ALL_TIME,
) {
    val activeSheetFilterCount: Int
        get() = (if (selectedTypes.isNotEmpty()) 1 else 0) +
            (if (counterpartyId != null) 1 else 0) +
            (if (dateRange != DateRangeFilter.ALL_TIME) 1 else 0)

    fun matches(
        entryType: EntryType,
        note: String,
        counterpartyId: String?,
        counterpartyName: String?,
        occurredAtMs: Long,
        today: LocalDate = LocalDate.now(),
        zoneId: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    ): Boolean {
        val groupOk = if (selectedTypes.isNotEmpty()) {
            entryType in selectedTypes
        } else {
            quickGroup.types == null || entryType in quickGroup.types
        }
        if (!groupOk) return false

        if (this.counterpartyId != null && this.counterpartyId != counterpartyId) return false

        val minMs = dateRange.startEpochMs(today, zoneId)
        if (minMs != null && occurredAtMs < minMs) return false

        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        return note.lowercase().contains(q) ||
            counterpartyName?.lowercase()?.contains(q) == true ||
            entryType.label.lowercase().contains(q) ||
            entryType.dbValue.lowercase().contains(q)
    }
}
