package com.aether.ledger

import com.aether.ledger.core.money.Money
import com.aether.ledger.domain.DateRangeFilter
import com.aether.ledger.domain.EntryType
import com.aether.ledger.domain.LedgerFilterSpec
import com.aether.ledger.domain.LedgerMath
import com.aether.ledger.domain.PostingBuilder
import com.aether.ledger.domain.QuickFilterGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

class AccountingInvariantsTest {

    @Test
    fun `indian rupee formatting handles lakhs and crores without float`() {
        assertEquals("₹0", Money.ZERO.format("INR"))
        assertEquals("₹120", Money(12_000L).format("INR"))
        assertEquals("₹12,345.50", Money(1_234_550L).format("INR"))
        assertEquals("₹1,25,000", Money(12_500_000L).format("INR"))
        assertEquals("−₹500.25", Money(-50_025L).format("INR"))
        assertEquals("+₹500", Money(50_000L).format("INR", showPlus = true))
    }

    @Test
    fun `money allocate preserves every single paisa`() {
        val total = Money(10_000L) // ₹100.00
        val split = total.allocate(3)
        assertEquals(listOf(Money(3334L), Money(3333L), Money(3333L)), split)
        assertEquals(total.minorUnits, split.sumOf { it.minorUnits })
    }

    @Test
    fun `numpad expression evaluates chained additions and subtractions`() {
        assertEquals(Money(32_000L), LedgerMath.evaluateNumpadExpression("250+120-50"))
        assertEquals(Money(15_075L), LedgerMath.evaluateNumpadExpression("100.25+50.5"))
    }

    @Test
    fun `safe to spend subtracts goals and money owed`() {
        val safe = LedgerMath.safeToSpend(
            totalAssets = Money(1_650_000L), // ₹16,500
            reservedInGoals = Money(600_000L), // ₹6,000
            totalYouOwe = Money(200_000L), // ₹2,000
        )
        assertEquals(Money(850_000L), safe) // ₹8,500
    }

    @Test
    fun `goal pace rounds up per day and clamps percentage`() {
        val perDay = LedgerMath.requiredPerDay(
            saved = Money(600_000L),
            target = Money(2_500_000L),
            today = LocalDate.of(2027, 1, 1),
            targetDate = LocalDate.of(2027, 1, 11),
        )
        assertEquals(Money(190_000L), perDay)
        assertEquals(24, LedgerMath.progressPercent(Money(600_000L), Money(2_500_000L)))
        assertEquals(100, LedgerMath.progressPercent(Money(3_000_000L), Money(2_500_000L)))
    }

    @Test
    fun `thousand randomized double-entry operations preserve trial balance zero`() {
        val rng = Random(42)
        val accounts = mutableMapOf<String, Long>()
        val ts = 1_767_225_600_000L

        fun apply(postings: List<com.aether.ledger.domain.DraftPosting>) {
            assertEquals(0L, postings.sumOf { it.amount.minorUnits })
            for (p in postings) {
                accounts[p.accountId] = (accounts[p.accountId] ?: 0L) + p.amount.minorUnits
            }
        }

        repeat(1000) { i ->
            val amt = Money(rng.nextLong(1L, 500_000L))
            val entry = when (i % 7) {
                0 -> PostingBuilder.expense("bank", "food", amt, ts + i, "food")
                1 -> PostingBuilder.income("bank", "salary", amt, ts + i, "income")
                2 -> PostingBuilder.transfer("bank", "cash", amt, ts + i, "atm")
                3 -> PostingBuilder.lend("bank", "arjun", "arjun_rec", amt, ts + i, "lend", Money(rng.nextLong(0L, 50_000L)), "food")
                4 -> PostingBuilder.borrow("bank", "mom", "mom_pay", amt, ts + i, "borrow")
                5 -> PostingBuilder.repaymentReceived("cash", "arjun", "arjun_rec", amt, ts + i, "repay")
                else -> PostingBuilder.refund("bank", "food", amt, ts + i, "refund")
            }
            apply(entry.postings)
        }

        assertEquals(0L, accounts.values.sum())
    }

    @Test
    fun `reversal negates original entry completely`() {
        val original = PostingBuilder.lend("bank", "arjun", "arjun_rec", Money(50_000L), 1L, "Dinner")
        val reversal = PostingBuilder.reversalOf("orig-1", original.postings, 2L, "Undo", "arjun")
        val combined = (original.postings + reversal.postings)
            .groupBy { it.accountId }
            .mapValues { (_, list) -> list.sumOf { it.amount.minorUnits } }
        assertTrue(combined.values.all { it == 0L })
    }

    @Test
    fun `debt simplification collapses net positions minimally`() {
        val settlements = LedgerMath.simplifyDebts(
            mapOf(
                "Alice" to Money(-10_000L),
                "Bob" to Money(-5_000L),
                "Charlie" to Money(15_000L),
            )
        )
        assertEquals(2, settlements.size)
        assertEquals(Money(15_000L), Money(settlements.sumOf { it.amount.minorUnits }))
    }

    @Test
    fun `quick filter groups and date range filters match accurately`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val today = LocalDate.of(2027, 1, 10)
        val todayMs = today.atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000L
        val oldMs = today.minusDays(20).atStartOfDay(zone).toInstant().toEpochMilli()

        val spendFilter = LedgerFilterSpec(quickGroup = QuickFilterGroup.SPEND)
        assertTrue(spendFilter.matches(EntryType.EXPENSE, "Lunch", null, null, todayMs, today, zone))
        assertTrue(spendFilter.matches(EntryType.GOAL_BUY, "Mouse", null, null, todayMs, today, zone))
        assertFalse(spendFilter.matches(EntryType.LEND, "Arjun", "p1", "Arjun", todayMs, today, zone))

        val peopleFilter = LedgerFilterSpec(quickGroup = QuickFilterGroup.PEOPLE)
        assertTrue(peopleFilter.matches(EntryType.LEND, "Dinner", "p1", "Arjun", todayMs, today, zone))
        assertTrue(peopleFilter.matches(EntryType.REPAY_IN, "Repaid", "p1", "Arjun", todayMs, today, zone))
        assertFalse(peopleFilter.matches(EntryType.INCOME, "Allowance", null, null, todayMs, today, zone))

        val combined = LedgerFilterSpec(
            selectedTypes = setOf(EntryType.LEND, EntryType.BORROW),
            counterpartyId = "p1",
            dateRange = DateRangeFilter.LAST_7_DAYS,
        )
        assertEquals(3, combined.activeSheetFilterCount)
        assertTrue(combined.matches(EntryType.LEND, "Dinner", "p1", "Arjun", todayMs, today, zone))
        assertFalse(combined.matches(EntryType.LEND, "Old loan", "p1", "Arjun", oldMs, today, zone))
        assertFalse(combined.matches(EntryType.LEND, "Other person", "p2", "Mom", todayMs, today, zone))
    }

    @Test
    fun `opening lend and borrow balance without touching asset wallet`() {
        val lent = PostingBuilder.openingReceivable(
            counterpartyId = "p1",
            receivableAccountId = "p1_rec",
            openingEquityAccountId = "opening_eq",
            amount = Money(50_000L),
            occurredAt = 1L,
            note = "Past loan",
        )
        assertEquals(EntryType.OPENING, lent.entryType)
        assertEquals(0L, lent.postings.sumOf { it.amount.minorUnits })
        assertEquals(Money(50_000L), lent.postings.first { it.accountId == "p1_rec" }.amount)
        assertFalse(lent.postings.any { it.accountId == "my_money" })

        val borrowed = PostingBuilder.openingPayable(
            counterpartyId = "p2",
            payableAccountId = "p2_pay",
            openingEquityAccountId = "opening_eq",
            amount = Money(30_000L),
            occurredAt = 2L,
            note = "Past borrow",
        )
        assertEquals(EntryType.OPENING, borrowed.entryType)
        assertEquals(0L, borrowed.postings.sumOf { it.amount.minorUnits })
        assertEquals(Money(-30_000L), borrowed.postings.first { it.accountId == "p2_pay" }.amount)
        assertFalse(borrowed.postings.any { it.accountId == "my_money" })
    }
}
