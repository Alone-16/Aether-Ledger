package com.aether.ledger.domain

import com.aether.ledger.core.money.Money

enum class AccountType(val dbValue: String) {
    ASSET("ASSET"),
    LIABILITY("LIABILITY"),
    INCOME("INCOME"),
    EXPENSE("EXPENSE"),
    EQUITY("EQUITY"),
    RECEIVABLE("RECEIVABLE"),
    PAYABLE("PAYABLE");

    companion object {
        fun fromDb(value: String): AccountType = entries.first { it.dbValue == value }
    }
}

enum class EntryType(val dbValue: String, val label: String, val glyph: String) {
    EXPENSE("EXPENSE", "Expense", "−"),
    INCOME("INCOME", "Income", "+"),
    TRANSFER("TRANSFER", "Transfer", "⇄"),
    LEND("LEND", "Lent", "↗"),
    BORROW("BORROW", "Borrowed", "↙"),
    REPAY_IN("REPAY_IN", "Repaid to you", "↙"),
    REPAY_OUT("REPAY_OUT", "You repaid", "↗"),
    REFUND("REFUND", "Refund", "+"),
    FORGIVE("FORGIVE", "Forgiven", "⊘"),
    OPENING("OPENING", "Opening", "≡"),
    ADJUSTMENT("ADJUSTMENT", "Adjustment", "±"),
    REVERSAL("REVERSAL", "Reversal", "↺"),
    GOAL_BUY("GOAL_BUY", "Goal purchase", "◎");

    companion object {
        fun fromDb(value: String): EntryType = entries.first { it.dbValue == value }
    }
}

data class DraftPosting(
    val accountId: String,
    val amount: Money,
    val memo: String? = null,
)

data class BuiltEntry(
    val entryType: EntryType,
    val currencyCode: String,
    val occurredAt: Long,
    val note: String,
    val counterpartyId: String? = null,
    val relatedEntryId: String? = null,
    val reversesEntryId: String? = null,
    val postings: List<DraftPosting>,
) {
    init {
        require(postings.size >= 2) { "Entry must contain at least 2 postings" }
        require(postings.all { !it.amount.isZero }) { "Posting amount cannot be zero" }
        val sum = postings.fold(0L) { acc, p -> Math.addExact(acc, p.amount.minorUnits) }
        require(sum == 0L) { "Double-entry invariant violated: sum(postings)=$sum != 0 for $entryType" }
    }
}

/**
 * Pure double-entry builders guaranteeing zero-sum postings across every transaction type.
 */
object PostingBuilder {

    fun expense(
        fromAssetAccountId: String,
        expenseCategoryAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(amount.isPositive) { "Expense amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.EXPENSE,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            postings = listOf(
                DraftPosting(expenseCategoryAccountId, amount),
                DraftPosting(fromAssetAccountId, -amount),
            ),
        )
    }

    fun income(
        toAssetAccountId: String,
        incomeAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(amount.isPositive) { "Income amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.INCOME,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            postings = listOf(
                DraftPosting(toAssetAccountId, amount),
                DraftPosting(incomeAccountId, -amount),
            ),
        )
    }

    fun transfer(
        fromAssetAccountId: String,
        toAssetAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(fromAssetAccountId != toAssetAccountId) { "Transfer accounts must differ" }
        require(amount.isPositive) { "Transfer amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.TRANSFER,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            postings = listOf(
                DraftPosting(toAssetAccountId, amount),
                DraftPosting(fromAssetAccountId, -amount),
            ),
        )
    }

    /** Lend money to a friend (optionally splitting a bill where [myShare] goes to an expense account). */
    fun lend(
        fromAssetAccountId: String,
        counterpartyId: String,
        receivableAccountId: String,
        lentAmount: Money,
        occurredAt: Long,
        note: String,
        myShare: Money = Money.ZERO,
        expenseCategoryAccountId: String? = null,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(lentAmount.isPositive) { "Lent amount must be positive" }
        require(!myShare.isNegative) { "Personal share cannot be negative" }
        val postings = mutableListOf(
            DraftPosting(receivableAccountId, lentAmount),
        )
        if (myShare.isPositive) {
            requireNotNull(expenseCategoryAccountId) { "Expense category required for split bill" }
            postings += DraftPosting(expenseCategoryAccountId, myShare)
        }
        val totalPaid = lentAmount + myShare
        postings += DraftPosting(fromAssetAccountId, -totalPaid)
        return BuiltEntry(
            entryType = EntryType.LEND,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            counterpartyId = counterpartyId,
            postings = postings,
        )
    }

    fun borrow(
        toAssetAccountId: String,
        counterpartyId: String,
        payableAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(amount.isPositive) { "Borrowed amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.BORROW,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            counterpartyId = counterpartyId,
            postings = listOf(
                DraftPosting(toAssetAccountId, amount),
                DraftPosting(payableAccountId, -amount),
            ),
        )
    }

    fun repaymentReceived(
        toAssetAccountId: String,
        counterpartyId: String,
        receivableAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        relatedEntryId: String? = null,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(amount.isPositive) { "Repayment amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.REPAY_IN,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            counterpartyId = counterpartyId,
            relatedEntryId = relatedEntryId,
            postings = listOf(
                DraftPosting(toAssetAccountId, amount),
                DraftPosting(receivableAccountId, -amount),
            ),
        )
    }

    fun repaymentPaid(
        fromAssetAccountId: String,
        counterpartyId: String,
        payableAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        relatedEntryId: String? = null,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(amount.isPositive) { "Repayment amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.REPAY_OUT,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            counterpartyId = counterpartyId,
            relatedEntryId = relatedEntryId,
            postings = listOf(
                DraftPosting(payableAccountId, amount),
                DraftPosting(fromAssetAccountId, -amount),
            ),
        )
    }

    fun refund(
        toAssetAccountId: String,
        expenseCategoryAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        relatedEntryId: String? = null,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(amount.isPositive) { "Refund amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.REFUND,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            relatedEntryId = relatedEntryId,
            postings = listOf(
                DraftPosting(toAssetAccountId, amount),
                DraftPosting(expenseCategoryAccountId, -amount),
            ),
        )
    }

    fun forgiveReceivable(
        writeOffExpenseAccountId: String,
        counterpartyId: String,
        receivableAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(amount.isPositive) { "Forgive amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.FORGIVE,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            counterpartyId = counterpartyId,
            postings = listOf(
                DraftPosting(writeOffExpenseAccountId, amount),
                DraftPosting(receivableAccountId, -amount),
            ),
        )
    }

    fun openingBalance(
        assetAccountId: String,
        openingEquityAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String = "Opening balance",
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(!amount.isZero) { "Opening balance cannot be zero" }
        return BuiltEntry(
            entryType = EntryType.OPENING,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            postings = listOf(
                DraftPosting(assetAccountId, amount),
                DraftPosting(openingEquityAccountId, -amount),
            ),
        )
    }

    /**
     * Initialises a pre-existing amount someone owes you WITHOUT touching your current cash balance.
     * Postings: RECEIVABLE +amount, EQUITY:Opening Equity -amount (sum = 0).
     */
    fun openingReceivable(
        counterpartyId: String,
        receivableAccountId: String,
        openingEquityAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(amount.isPositive) { "Opening amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.OPENING,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            counterpartyId = counterpartyId,
            postings = listOf(
                DraftPosting(receivableAccountId, amount),
                DraftPosting(openingEquityAccountId, -amount),
            ),
        )
    }

    /**
     * Initialises a pre-existing amount you owe someone WITHOUT touching your current cash balance.
     * Postings: EQUITY:Opening Equity +amount, PAYABLE -amount (sum = 0).
     */
    fun openingPayable(
        counterpartyId: String,
        payableAccountId: String,
        openingEquityAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(amount.isPositive) { "Opening amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.OPENING,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            counterpartyId = counterpartyId,
            postings = listOf(
                DraftPosting(openingEquityAccountId, amount),
                DraftPosting(payableAccountId, -amount),
            ),
        )
    }

    fun goalPurchase(
        fromAssetAccountId: String,
        expenseCategoryAccountId: String,
        amount: Money,
        occurredAt: Long,
        note: String,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(amount.isPositive) { "Purchase amount must be positive" }
        return BuiltEntry(
            entryType = EntryType.GOAL_BUY,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            postings = listOf(
                DraftPosting(expenseCategoryAccountId, amount),
                DraftPosting(fromAssetAccountId, -amount),
            ),
        )
    }

    /** Creates an exact compensating reversal entry so original history stays immutable. */
    fun reversalOf(
        originalEntryId: String,
        originalPostings: List<DraftPosting>,
        occurredAt: Long,
        note: String,
        counterpartyId: String? = null,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): BuiltEntry {
        require(originalPostings.size >= 2) { "Original entry must have >= 2 postings" }
        return BuiltEntry(
            entryType = EntryType.REVERSAL,
            currencyCode = currencyCode,
            occurredAt = occurredAt,
            note = note,
            counterpartyId = counterpartyId,
            reversesEntryId = originalEntryId,
            postings = originalPostings.map { DraftPosting(it.accountId, -it.amount, memo = "Reversal") },
        )
    }
}
