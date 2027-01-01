package com.aether.ledger.data.repository

import androidx.room.withTransaction
import com.aether.ledger.core.id.UuidV7
import com.aether.ledger.core.money.Money
import com.aether.ledger.data.local.LedgerDatabase
import com.aether.ledger.data.local.dao.AccountWithBalance
import com.aether.ledger.data.local.dao.CounterpartySummaryRow
import com.aether.ledger.data.local.dao.GoalWithSavedRow
import com.aether.ledger.data.local.dao.JournalEntryRow
import com.aether.ledger.data.local.entity.AccountEntity
import com.aether.ledger.data.local.entity.CounterpartyEntity
import com.aether.ledger.data.local.entity.GoalAllocationEntity
import com.aether.ledger.data.local.entity.GoalEntity
import com.aether.ledger.data.local.entity.JournalEntryEntity
import com.aether.ledger.data.local.entity.PostingEntity
import com.aether.ledger.data.local.entity.SyncOutboxEntity
import com.aether.ledger.domain.AccountType
import com.aether.ledger.domain.BuiltEntry
import com.aether.ledger.domain.DraftPosting
import com.aether.ledger.domain.PostingBuilder
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put

class LedgerRepository(
    private val db: LedgerDatabase,
    private val onDataChanged: suspend () -> Unit = {},
) {
    private val dao = db.ledgerDao()
    private val json = Json { encodeDefaults = true }

    val accountsWithBalances: Flow<List<AccountWithBalance>> = dao.observeAccountsWithBalances()
    val totalAssetBalanceMinor: Flow<Long> = dao.observeTotalAssetBalanceMinor()
    val counterparties: Flow<List<CounterpartySummaryRow>> = dao.observeCounterpartySummaries()
    val goals: Flow<List<GoalWithSavedRow>> = dao.observeGoalsWithSaved()
    val totalReservedInGoals: Flow<Long> = dao.observeTotalReservedInActiveGoals()
    val recentEntries: Flow<List<JournalEntryRow>> = dao.observeRecentEntries(limit = 500)
    val pendingOutboxCount: Flow<Int> = dao.observePendingOutboxCount()

    suspend fun seedDefaultsIfEmpty(defaultCurrency: String = Money.DEFAULT_CURRENCY) {
        val now = System.currentTimeMillis()
        if (dao.accountCount() == 0) {
            val defaults = listOf(
                AccountEntity(UuidV7.generate(now), "My Money", AccountType.ASSET.dbValue, "UNIFIED", defaultCurrency, "wallet", null, 0, 1, now, now),
                AccountEntity(UuidV7.generate(now + 1), "Opening Equity", AccountType.EQUITY.dbValue, "OPENING", defaultCurrency, "tune", null, 0, 10, now, now),
                AccountEntity(UuidV7.generate(now + 2), "Income", AccountType.INCOME.dbValue, "CATEGORY", defaultCurrency, "south_west", null, 0, 20, now, now),
                AccountEntity(UuidV7.generate(now + 3), "Food & Dining", AccountType.EXPENSE.dbValue, "CATEGORY", defaultCurrency, "restaurant", null, 0, 30, now, now),
                AccountEntity(UuidV7.generate(now + 4), "Transport", AccountType.EXPENSE.dbValue, "CATEGORY", defaultCurrency, "directions_bus", null, 0, 31, now, now),
                AccountEntity(UuidV7.generate(now + 5), "Shopping", AccountType.EXPENSE.dbValue, "CATEGORY", defaultCurrency, "shopping_bag", null, 0, 32, now, now),
                AccountEntity(UuidV7.generate(now + 6), "Games", AccountType.EXPENSE.dbValue, "CATEGORY", defaultCurrency, "sports_esports", null, 0, 33, now, now),
                AccountEntity(UuidV7.generate(now + 7), "Bills & Recharge", AccountType.EXPENSE.dbValue, "CATEGORY", defaultCurrency, "receipt_long", null, 0, 34, now, now),
                AccountEntity(UuidV7.generate(now + 8), "Tech & Gear", AccountType.EXPENSE.dbValue, "CATEGORY", defaultCurrency, "devices", null, 0, 35, now, now),
                AccountEntity(UuidV7.generate(now + 9), "Forgiven / Write-off", AccountType.EXPENSE.dbValue, "WRITEOFF", defaultCurrency, "heart_broken", null, 0, 99, now, now),
            )
            db.withTransaction {
                dao.insertAccounts(defaults)
                defaults.forEach { acc ->
                    dao.insertOutbox(
                        SyncOutboxEntity(
                            entityType = "account",
                            entityId = acc.id,
                            operation = "UPSERT",
                            payloadJson = json.encodeToString(acc),
                            idempotencyKey = "seed:account:${acc.id}",
                            createdAt = now,
                        )
                    )
                }
            }
            onDataChanged()
            return
        }
        ensureUnifiedPrimaryWallet(defaultCurrency)
    }

    private suspend fun ensureUnifiedPrimaryWallet(defaultCurrency: String) {
        val allAccounts = dao.getAllAccounts()
        val hasUnified = allAccounts.any {
            it.type == AccountType.ASSET.dbValue && it.subtype == "UNIFIED" && it.isArchived == 0 && it.deletedAt == null
        }
        val legacyAssets = allAccounts.filter {
            it.type == AccountType.ASSET.dbValue && it.subtype != "UNIFIED" && it.isArchived == 0
        }
        if (hasUnified && legacyAssets.isEmpty()) return

        val now = System.currentTimeMillis()
        var changed = false
        db.withTransaction {
            if (!hasUnified) {
                val unified = AccountEntity(
                    id = UuidV7.generate(now),
                    name = "My Money",
                    type = AccountType.ASSET.dbValue,
                    subtype = "UNIFIED",
                    currencyCode = defaultCurrency,
                    iconKey = "wallet",
                    sortOrder = 1,
                    createdAt = now,
                    updatedAt = now,
                )
                dao.insertAccount(unified)
                dao.insertOutbox(
                    SyncOutboxEntity(
                        entityType = "account",
                        entityId = unified.id,
                        operation = "UPSERT",
                        payloadJson = json.encodeToString(unified),
                        idempotencyKey = "migrate:unified:${unified.id}",
                        createdAt = now,
                    )
                )
                changed = true
            }
            legacyAssets.forEach { old ->
                dao.archiveAccount(old.id, now)
                changed = true
            }
        }
        if (changed) onDataChanged()
    }

    suspend fun createTag(name: String, currencyCode: String = Money.DEFAULT_CURRENCY): AccountEntity {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Tag name cannot be empty" }
        val existing = dao.getAllAccounts().firstOrNull {
            it.type == AccountType.EXPENSE.dbValue && it.deletedAt == null && it.name.equals(clean, ignoreCase = true)
        }
        if (existing != null) return existing
        val now = System.currentTimeMillis()
        val tag = AccountEntity(
            id = UuidV7.generate(now),
            name = clean,
            type = AccountType.EXPENSE.dbValue,
            subtype = "CATEGORY",
            currencyCode = currencyCode,
            iconKey = "label",
            sortOrder = 50,
            createdAt = now,
            updatedAt = now,
        )
        db.withTransaction {
            dao.insertAccount(tag)
            dao.insertOutbox(
                SyncOutboxEntity(
                    entityType = "account",
                    entityId = tag.id,
                    operation = "UPSERT",
                    payloadJson = json.encodeToString(tag),
                    idempotencyKey = "outbox:tag:${tag.id}",
                    createdAt = now,
                )
            )
        }
        onDataChanged()
        return tag
    }

    suspend fun updateEntryNote(entryId: String, newNote: String) {
        val clean = newNote.trim().take(240)
        val now = System.currentTimeMillis()
        val existing = requireNotNull(dao.getEntryById(entryId)) { "Entry not found" }
        val updated = existing.copy(note = clean, updatedAt = now)
        val postings = dao.getPostingsForEntry(entryId)
        db.withTransaction {
            dao.updateEntryNote(entryId, clean, now)
            dao.insertOutbox(
                SyncOutboxEntity(
                    entityType = "journal_entry",
                    entityId = entryId,
                    operation = "UPSERT",
                    payloadJson = encodeEntryWithPostings(updated, postings),
                    idempotencyKey = "outbox:note:$entryId:$now",
                    createdAt = now,
                )
            )
        }
        onDataChanged()
    }

    /**
     * Soft-deletes all current user data from the app immediately, while queuing a `soft_delete_all`
     * TOMBSTONE so Cloudflare D1 preserves every record marked with `deleted_at = <timestamp>`
     * for Admin inspection/restore/purge on the website.
     */
    suspend fun softDeleteAllData() {
        val now = System.currentTimeMillis()
        db.withTransaction {
            dao.softDeleteAllEntries(now)
            dao.softDeleteAllCounterparties(now)
            dao.softDeleteAllGoals(now)
            dao.softDeleteAllGoalAllocations(now)
            val payload = buildJsonObject {
                put("deleted_at", now)
                put("reason", "Cleared from Android app (preserved in D1 as deleted)")
            }
            dao.insertOutbox(
                SyncOutboxEntity(
                    entityType = "soft_delete_all",
                    entityId = "all",
                    operation = "TOMBSTONE",
                    payloadJson = payload.toString(),
                    idempotencyKey = "outbox:soft_delete_all:$now",
                    createdAt = now,
                )
            )
        }
        onDataChanged()
    }

    suspend fun recordEntry(built: BuiltEntry): String {
        val now = System.currentTimeMillis()
        val entryId = UuidV7.generate(now)
        val entry = JournalEntryEntity(
            id = entryId,
            entryType = built.entryType.dbValue,
            currencyCode = built.currencyCode,
            occurredAt = built.occurredAt,
            note = built.note.trim(),
            counterpartyId = built.counterpartyId,
            relatedEntryId = built.relatedEntryId,
            reversesEntryId = built.reversesEntryId,
            idempotencyKey = "entry:$entryId",
            createdAt = now,
            updatedAt = now,
        )
        val postings = built.postings.mapIndexed { idx, p ->
            PostingEntity(
                id = UuidV7.generate(now + idx),
                entryId = entryId,
                accountId = p.accountId,
                amountMinor = p.amount.minorUnits,
                memo = p.memo,
            )
        }
        val outbox = SyncOutboxEntity(
            entityType = "journal_entry",
            entityId = entryId,
            operation = "UPSERT",
            payloadJson = encodeEntryWithPostings(entry, postings),
            idempotencyKey = "outbox:entry:$entryId",
            createdAt = now,
        )
        dao.insertEntryWithPostingsAndOutbox(entry, postings, outbox)
        onDataChanged()
        return entryId
    }

    suspend fun reverseEntry(originalEntryId: String, reason: String): Result<String> = runCatching {
        val original = requireNotNull(dao.getEntryById(originalEntryId)) { "Entry not found" }
        require(original.reversesEntryId == null) { "Cannot reverse a reversal entry" }
        val originalPostings = dao.getPostingsForEntry(originalEntryId)
            .map { DraftPosting(it.accountId, Money(it.amountMinor), it.memo) }
        val built = PostingBuilder.reversalOf(
            originalEntryId = original.id,
            originalPostings = originalPostings,
            occurredAt = System.currentTimeMillis(),
            note = reason.ifBlank { "Reversed: ${original.note.ifBlank { original.entryType }}" },
            counterpartyId = original.counterpartyId,
            currencyCode = original.currencyCode,
        )
        recordEntry(built)
    }

    suspend fun createCounterparty(
        displayName: String,
        note: String? = null,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): CounterpartyEntity {
        val cleanName = displayName.trim()
        require(cleanName.isNotEmpty()) { "Person name cannot be empty" }
        val now = System.currentTimeMillis()
        val recAcc = AccountEntity(
            id = UuidV7.generate(now),
            name = "$cleanName (Receivable)",
            type = AccountType.RECEIVABLE.dbValue,
            subtype = "FRIEND",
            currencyCode = currencyCode,
            iconKey = "person",
            createdAt = now,
            updatedAt = now,
        )
        val payAcc = AccountEntity(
            id = UuidV7.generate(now + 1),
            name = "$cleanName (Payable)",
            type = AccountType.PAYABLE.dbValue,
            subtype = "FRIEND",
            currencyCode = currencyCode,
            iconKey = "person",
            createdAt = now,
            updatedAt = now,
        )
        val cp = CounterpartyEntity(
            id = UuidV7.generate(now + 2),
            displayName = cleanName,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            receivableAccountId = recAcc.id,
            payableAccountId = payAcc.id,
            createdAt = now,
            updatedAt = now,
        )
        db.withTransaction {
            dao.insertAccounts(listOf(recAcc, payAcc))
            dao.insertCounterparty(cp)
            dao.insertOutbox(
                SyncOutboxEntity(entityType = "account", entityId = recAcc.id, operation = "UPSERT", payloadJson = json.encodeToString(recAcc), idempotencyKey = "outbox:acc:${recAcc.id}", createdAt = now)
            )
            dao.insertOutbox(
                SyncOutboxEntity(entityType = "account", entityId = payAcc.id, operation = "UPSERT", payloadJson = json.encodeToString(payAcc), idempotencyKey = "outbox:acc:${payAcc.id}", createdAt = now)
            )
            dao.insertOutbox(
                SyncOutboxEntity(entityType = "counterparty", entityId = cp.id, operation = "UPSERT", payloadJson = json.encodeToString(cp), idempotencyKey = "outbox:cp:${cp.id}", createdAt = now)
            )
        }
        onDataChanged()
        return cp
    }

    suspend fun createGoal(
        title: String,
        target: Money,
        targetDateEpochDay: Long? = null,
        currencyCode: String = Money.DEFAULT_CURRENCY,
    ): GoalEntity {
        require(title.isNotBlank()) { "Goal title cannot be empty" }
        require(target.isPositive) { "Target must be greater than zero" }
        val now = System.currentTimeMillis()
        val goal = GoalEntity(
            id = UuidV7.generate(now),
            title = title.trim(),
            targetMinor = target.minorUnits,
            currencyCode = currencyCode,
            targetDateEpochDay = targetDateEpochDay,
            createdAt = now,
            updatedAt = now,
        )
        db.withTransaction {
            dao.insertGoal(goal)
            dao.insertOutbox(
                SyncOutboxEntity(entityType = "goal", entityId = goal.id, operation = "UPSERT", payloadJson = json.encodeToString(goal), idempotencyKey = "outbox:goal:${goal.id}", createdAt = now)
            )
        }
        onDataChanged()
        return goal
    }

    suspend fun allocateToGoal(
        goalId: String,
        backingAccountId: String,
        delta: Money,
        note: String? = null,
    ) {
        require(!delta.isZero) { "Allocation amount cannot be zero" }
        val now = System.currentTimeMillis()
        val alloc = GoalAllocationEntity(
            id = UuidV7.generate(now),
            goalId = goalId,
            backingAccountId = backingAccountId,
            amountMinor = delta.minorUnits,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = now,
        )
        db.withTransaction {
            dao.insertGoalAllocation(alloc)
            val goal = dao.getAllGoals().firstOrNull { it.id == goalId }
            if (goal != null && goal.status == "ACTIVE") {
                val saved = dao.getAllGoalAllocations().filter { it.goalId == goalId && it.deletedAt == null }.sumOf { it.amountMinor }
                if (saved >= goal.targetMinor) {
                    val updatedGoal = goal.copy(status = "REACHED", updatedAt = now)
                    dao.updateGoal(updatedGoal)
                    dao.insertOutbox(
                        SyncOutboxEntity(entityType = "goal", entityId = updatedGoal.id, operation = "UPSERT", payloadJson = json.encodeToString(updatedGoal), idempotencyKey = "outbox:goal_reached:${updatedGoal.id}:$now", createdAt = now)
                    )
                }
            }
            dao.insertOutbox(
                SyncOutboxEntity(entityType = "goal_allocation", entityId = alloc.id, operation = "UPSERT", payloadJson = json.encodeToString(alloc), idempotencyKey = "outbox:goal_alloc:${alloc.id}", createdAt = now)
            )
        }
        onDataChanged()
    }

    suspend fun markGoalPurchased(
        goalId: String,
        fromAssetAccountId: String,
        expenseCategoryAccountId: String,
        purchaseAmount: Money,
    ) {
        val now = System.currentTimeMillis()
        val goal = requireNotNull(dao.getAllGoals().firstOrNull { it.id == goalId }) { "Goal not found" }
        val built = PostingBuilder.goalPurchase(
            fromAssetAccountId = fromAssetAccountId,
            expenseCategoryAccountId = expenseCategoryAccountId,
            amount = purchaseAmount,
            occurredAt = now,
            note = "Purchased: ${goal.title}",
            currencyCode = goal.currencyCode,
        )
        val entryId = UuidV7.generate(now)
        db.withTransaction {
            val entry = JournalEntryEntity(
                id = entryId,
                entryType = built.entryType.dbValue,
                currencyCode = built.currencyCode,
                occurredAt = built.occurredAt,
                note = built.note,
                idempotencyKey = "entry:$entryId",
                createdAt = now,
                updatedAt = now,
            )
            val postings = built.postings.mapIndexed { idx, p ->
                PostingEntity(UuidV7.generate(now + idx), entryId, p.accountId, p.amount.minorUnits, p.memo)
            }
            dao.insertEntryWithPostingsAndOutbox(
                entry = entry,
                postings = postings,
                outbox = SyncOutboxEntity(
                    entityType = "journal_entry",
                    entityId = entryId,
                    operation = "UPSERT",
                    payloadJson = encodeEntryWithPostings(entry, postings),
                    idempotencyKey = "outbox:entry:$entryId",
                    createdAt = now,
                ),
            )
            val currentlyReserved = dao.getAllGoalAllocations().filter { it.goalId == goalId && it.deletedAt == null }.sumOf { it.amountMinor }
            if (currentlyReserved > 0L) {
                val release = GoalAllocationEntity(
                    id = UuidV7.generate(now + 10),
                    goalId = goalId,
                    backingAccountId = fromAssetAccountId,
                    amountMinor = -currentlyReserved,
                    note = "Released on purchase",
                    entryId = entryId,
                    createdAt = now,
                )
                dao.insertGoalAllocation(release)
                dao.insertOutbox(
                    SyncOutboxEntity(entityType = "goal_allocation", entityId = release.id, operation = "UPSERT", payloadJson = json.encodeToString(release), idempotencyKey = "outbox:goal_rel:${release.id}", createdAt = now)
                )
            }
            val updatedGoal = goal.copy(status = "PURCHASED", purchasedEntryId = entryId, updatedAt = now)
            dao.updateGoal(updatedGoal)
            dao.insertOutbox(
                SyncOutboxEntity(entityType = "goal", entityId = updatedGoal.id, operation = "UPSERT", payloadJson = json.encodeToString(updatedGoal), idempotencyKey = "outbox:goal_buy:${updatedGoal.id}:$now", createdAt = now)
            )
        }
        onDataChanged()
    }

    suspend fun trialBalance(): Long = dao.trialBalance()

    /**
     * Re-enqueues a fresh snake_case snapshot of all local rows + postings so D1 matches the phone 100%.
     */
    suspend fun enqueueFullSnapshotForSync() {
        val now = System.currentTimeMillis()
        val accounts = dao.getAllAccounts()
        val counterparties = dao.getAllCounterparties()
        val entries = dao.getAllEntries()
        val postingsByEntry = dao.getAllPostings().groupBy { it.entryId }
        val goals = dao.getAllGoals()
        val allocations = dao.getAllGoalAllocations()
        db.withTransaction {
            accounts.forEach { acc ->
                dao.insertOutbox(
                    SyncOutboxEntity(entityType = "account", entityId = acc.id, operation = "UPSERT", payloadJson = json.encodeToString(acc), idempotencyKey = "snap:acc:${acc.id}:$now", createdAt = now)
                )
            }
            counterparties.forEach { cp ->
                dao.insertOutbox(
                    SyncOutboxEntity(entityType = "counterparty", entityId = cp.id, operation = "UPSERT", payloadJson = json.encodeToString(cp), idempotencyKey = "snap:cp:${cp.id}:$now", createdAt = now)
                )
            }
            entries.forEach { e ->
                val postings = postingsByEntry[e.id].orEmpty()
                dao.insertOutbox(
                    SyncOutboxEntity(entityType = "journal_entry", entityId = e.id, operation = "UPSERT", payloadJson = encodeEntryWithPostings(e, postings), idempotencyKey = "snap:entry:${e.id}:$now", createdAt = now)
                )
            }
            goals.forEach { g ->
                dao.insertOutbox(
                    SyncOutboxEntity(entityType = "goal", entityId = g.id, operation = "UPSERT", payloadJson = json.encodeToString(g), idempotencyKey = "snap:goal:${g.id}:$now", createdAt = now)
                )
            }
            allocations.forEach { ga ->
                dao.insertOutbox(
                    SyncOutboxEntity(entityType = "goal_allocation", entityId = ga.id, operation = "UPSERT", payloadJson = json.encodeToString(ga), idempotencyKey = "snap:ga:${ga.id}:$now", createdAt = now)
                )
            }
        }
        onDataChanged()
    }

    private fun encodeEntryWithPostings(entry: JournalEntryEntity, postings: List<PostingEntity>): String {
        val obj = json.encodeToJsonElement(entry) as JsonObject
        val postingsEl = json.encodeToJsonElement(postings)
        return JsonObject(obj + ("postings" to postingsEl)).toString()
    }
}
