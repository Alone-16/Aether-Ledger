package com.aether.ledger.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.aether.ledger.data.local.entity.AccountEntity
import com.aether.ledger.data.local.entity.CounterpartyEntity
import com.aether.ledger.data.local.entity.GoalAllocationEntity
import com.aether.ledger.data.local.entity.GoalEntity
import com.aether.ledger.data.local.entity.JournalEntryEntity
import com.aether.ledger.data.local.entity.PostingEntity
import com.aether.ledger.data.local.entity.SyncOutboxEntity
import kotlinx.coroutines.flow.Flow

data class AccountWithBalance(
    val id: String,
    val name: String,
    val type: String,
    val subtype: String,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "icon_key") val iconKey: String,
    @ColumnInfo(name = "is_archived") val isArchived: Int,
    @ColumnInfo(name = "balance_minor") val balanceMinor: Long,
)

data class CounterpartySummaryRow(
    val id: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    val note: String?,
    @ColumnInfo(name = "receivable_account_id") val receivableAccountId: String,
    @ColumnInfo(name = "payable_account_id") val payableAccountId: String,
    @ColumnInfo(name = "receivable_minor") val receivableMinor: Long,
    @ColumnInfo(name = "payable_minor") val payableMinor: Long,
)

data class GoalWithSavedRow(
    val id: String,
    val title: String,
    @ColumnInfo(name = "target_minor") val targetMinor: Long,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "target_date_epoch_day") val targetDateEpochDay: Long?,
    @ColumnInfo(name = "icon_key") val iconKey: String,
    val status: String,
    @ColumnInfo(name = "purchased_entry_id") val purchasedEntryId: String?,
    @ColumnInfo(name = "saved_minor") val savedMinor: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

data class JournalEntryRow(
    val id: String,
    @ColumnInfo(name = "entry_type") val entryType: String,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    val note: String,
    @ColumnInfo(name = "counterparty_id") val counterpartyId: String?,
    @ColumnInfo(name = "counterparty_name") val counterpartyName: String?,
    @ColumnInfo(name = "reverses_entry_id") val reversesEntryId: String?,
    @ColumnInfo(name = "is_reversed") val isReversed: Int,
    @ColumnInfo(name = "headline_minor") val headlineMinor: Long,
)

@Dao
interface LedgerDao {

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun accountCount(): Int

    @Query("SELECT * FROM accounts ORDER BY type, sort_order, name")
    suspend fun getAllAccounts(): List<AccountEntity>

    @Query(
        """
        SELECT a.id, a.name, a.type, a.subtype, a.currency_code, a.icon_key, a.is_archived,
               COALESCE((
                   SELECT SUM(p.amount_minor)
                   FROM postings p
                   INNER JOIN journal_entries j ON j.id = p.entry_id
                   WHERE p.account_id = a.id AND j.deleted_at IS NULL
               ), 0) AS balance_minor
        FROM accounts a
        WHERE a.is_archived = 0 AND a.deleted_at IS NULL
        ORDER BY a.sort_order, a.name
        """
    )
    fun observeAccountsWithBalances(): Flow<List<AccountWithBalance>>

    @Query(
        """
        SELECT COALESCE(SUM(p.amount_minor), 0)
        FROM postings p
        INNER JOIN accounts a ON a.id = p.account_id
        INNER JOIN journal_entries j ON j.id = p.entry_id
        WHERE a.type = 'ASSET' AND j.deleted_at IS NULL
        """
    )
    fun observeTotalAssetBalanceMinor(): Flow<Long>

    @Query("UPDATE accounts SET is_archived = 1, updated_at = :updatedAt WHERE id = :accountId")
    suspend fun archiveAccount(accountId: String, updatedAt: Long)

    @Query(
        """
        SELECT c.id, c.display_name, c.note, c.receivable_account_id, c.payable_account_id,
               COALESCE((SELECT SUM(p.amount_minor) FROM postings p INNER JOIN journal_entries j ON j.id = p.entry_id WHERE p.account_id = c.receivable_account_id AND j.deleted_at IS NULL), 0) AS receivable_minor,
               COALESCE((SELECT SUM(p.amount_minor) FROM postings p INNER JOIN journal_entries j ON j.id = p.entry_id WHERE p.account_id = c.payable_account_id AND j.deleted_at IS NULL), 0) AS payable_minor
        FROM counterparties c
        WHERE c.is_archived = 0 AND c.deleted_at IS NULL
        ORDER BY c.display_name
        """
    )
    fun observeCounterpartySummaries(): Flow<List<CounterpartySummaryRow>>

    @Query("SELECT * FROM counterparties ORDER BY display_name")
    suspend fun getAllCounterparties(): List<CounterpartyEntity>

    @Query(
        """
        SELECT g.id, g.title, g.target_minor, g.currency_code, g.target_date_epoch_day,
               g.icon_key, g.status, g.purchased_entry_id, g.created_at,
               COALESCE(SUM(CASE WHEN ga.deleted_at IS NULL THEN ga.amount_minor ELSE 0 END), 0) AS saved_minor
        FROM goals g
        LEFT JOIN goal_allocations ga ON ga.goal_id = g.id
        WHERE g.status != 'ARCHIVED' AND g.deleted_at IS NULL
        GROUP BY g.id
        ORDER BY CASE g.status WHEN 'ACTIVE' THEN 0 WHEN 'REACHED' THEN 1 ELSE 2 END, g.created_at DESC
        """
    )
    fun observeGoalsWithSaved(): Flow<List<GoalWithSavedRow>>

    @Query(
        """
        SELECT COALESCE(SUM(ga.amount_minor), 0)
        FROM goal_allocations ga
        INNER JOIN goals g ON g.id = ga.goal_id
        WHERE g.status IN ('ACTIVE','REACHED') AND g.deleted_at IS NULL AND ga.deleted_at IS NULL
        """
    )
    fun observeTotalReservedInActiveGoals(): Flow<Long>

    @Query("SELECT * FROM goals")
    suspend fun getAllGoals(): List<GoalEntity>

    @Query("SELECT * FROM goal_allocations ORDER BY created_at ASC")
    suspend fun getAllGoalAllocations(): List<GoalAllocationEntity>

    @Query(
        """
        SELECT j.id, j.entry_type, j.currency_code, j.occurred_at, j.note,
               j.counterparty_id,
               c.display_name AS counterparty_name,
               j.reverses_entry_id,
               CASE WHEN EXISTS (
                   SELECT 1 FROM journal_entries r WHERE r.reverses_entry_id = j.id AND r.deleted_at IS NULL
               ) THEN 1 ELSE 0 END AS is_reversed,
               COALESCE((SELECT MAX(ABS(p.amount_minor)) FROM postings p WHERE p.entry_id = j.id), 0) AS headline_minor
        FROM journal_entries j
        LEFT JOIN counterparties c ON c.id = j.counterparty_id
        WHERE j.deleted_at IS NULL
        ORDER BY j.occurred_at DESC, j.created_at DESC
        LIMIT :limit
        """
    )
    fun observeRecentEntries(limit: Int): Flow<List<JournalEntryRow>>

    @Query("SELECT * FROM journal_entries WHERE id = :id")
    suspend fun getEntryById(id: String): JournalEntryEntity?

    @Query("UPDATE journal_entries SET note = :note, updated_at = :updatedAt WHERE id = :entryId")
    suspend fun updateEntryNote(entryId: String, note: String, updatedAt: Long)

    @Query("SELECT * FROM postings WHERE entry_id = :entryId")
    suspend fun getPostingsForEntry(entryId: String): List<PostingEntity>

    @Query("SELECT * FROM journal_entries ORDER BY occurred_at ASC")
    suspend fun getAllEntries(): List<JournalEntryEntity>

    @Query("SELECT * FROM postings")
    suspend fun getAllPostings(): List<PostingEntity>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE synced_at IS NULL")
    fun observePendingOutboxCount(): Flow<Int>

    @Query("SELECT * FROM sync_outbox WHERE synced_at IS NULL ORDER BY seq ASC LIMIT :limit")
    suspend fun getPendingOutbox(limit: Int = 200): List<SyncOutboxEntity>

    @Query("UPDATE sync_outbox SET synced_at = :syncedAt WHERE seq IN (:seqs)")
    suspend fun markOutboxSynced(seqs: List<Long>, syncedAt: Long)

    @Query("SELECT COALESCE(SUM(amount_minor), 0) FROM postings")
    suspend fun trialBalance(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccounts(accounts: List<AccountEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCounterparty(counterparty: CounterpartyEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJournalEntry(entry: JournalEntryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPostings(postings: List<PostingEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGoal(goal: GoalEntity)

    @Update
    suspend fun updateGoal(goal: GoalEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGoalAllocation(allocation: GoalAllocationEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOutbox(item: SyncOutboxEntity)

    @Upsert
    suspend fun upsertAccount(account: AccountEntity)

    @Upsert
    suspend fun upsertCounterparty(counterparty: CounterpartyEntity)

    @Upsert
    suspend fun upsertJournalEntry(entry: JournalEntryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPostingsIgnore(postings: List<PostingEntity>)

    @Upsert
    suspend fun upsertGoal(goal: GoalEntity)

    @Upsert
    suspend fun upsertGoalAllocation(allocation: GoalAllocationEntity)

    @Query("UPDATE journal_entries SET deleted_at = :deletedAt, updated_at = :deletedAt WHERE deleted_at IS NULL")
    suspend fun softDeleteAllEntries(deletedAt: Long)

    @Query("UPDATE counterparties SET deleted_at = :deletedAt, updated_at = :deletedAt WHERE deleted_at IS NULL")
    suspend fun softDeleteAllCounterparties(deletedAt: Long)

    @Query("UPDATE goals SET deleted_at = :deletedAt, updated_at = :deletedAt WHERE deleted_at IS NULL")
    suspend fun softDeleteAllGoals(deletedAt: Long)

    @Query("UPDATE goal_allocations SET deleted_at = :deletedAt WHERE deleted_at IS NULL")
    suspend fun softDeleteAllGoalAllocations(deletedAt: Long)

    @Query("DELETE FROM goal_allocations")
    suspend fun clearGoalAllocations()

    // Admin-initiated HARD_DELETE propagation (called strictly from SyncEngine pull)
    @Query("UPDATE journal_entries SET reverses_entry_id = NULL WHERE reverses_entry_id = :entryId")
    suspend fun unlinkReversalOf(entryId: String)

    @Query("UPDATE journal_entries SET related_entry_id = NULL WHERE related_entry_id = :entryId")
    suspend fun unlinkRelatedOf(entryId: String)

    @Query("DELETE FROM postings WHERE entry_id = :entryId")
    suspend fun deletePostingsForEntry(entryId: String)

    @Query("DELETE FROM journal_entries WHERE id = :entryId")
    suspend fun deleteEntryById(entryId: String)

    @Query("DELETE FROM goal_allocations WHERE id = :allocId")
    suspend fun deleteGoalAllocationById(allocId: String)

    @Query("DELETE FROM goal_allocations WHERE goal_id = :goalId")
    suspend fun deleteGoalAllocationsForGoal(goalId: String)

    @Query("DELETE FROM goals WHERE id = :goalId")
    suspend fun deleteGoalById(goalId: String)

    @Query("DELETE FROM counterparties WHERE id = :counterpartyId")
    suspend fun deleteCounterpartyById(counterpartyId: String)

    @Query("DELETE FROM goals")
    suspend fun clearGoals()

    @Query("DELETE FROM postings")
    suspend fun clearPostings()

    @Query("DELETE FROM journal_entries")
    suspend fun clearJournalEntries()

    @Query("DELETE FROM counterparties")
    suspend fun clearCounterparties()

    @Query("DELETE FROM accounts")
    suspend fun clearAccounts()

    @Query("DELETE FROM sync_outbox")
    suspend fun clearOutbox()

    @Transaction
    suspend fun insertEntryWithPostingsAndOutbox(
        entry: JournalEntryEntity,
        postings: List<PostingEntity>,
        outbox: SyncOutboxEntity,
    ) {
        val sum = postings.fold(0L) { acc, p -> Math.addExact(acc, p.amountMinor) }
        require(sum == 0L) { "Zero-sum double-entry violation: $sum" }
        insertJournalEntry(entry)
        insertPostings(postings)
        insertOutbox(outbox)
    }

    @Transaction
    suspend fun replaceAllData(
        accounts: List<AccountEntity>,
        counterparties: List<CounterpartyEntity>,
        entries: List<JournalEntryEntity>,
        postings: List<PostingEntity>,
        goals: List<GoalEntity>,
        allocations: List<GoalAllocationEntity>,
    ) {
        clearGoalAllocations()
        clearGoals()
        clearPostings()
        clearJournalEntries()
        clearCounterparties()
        clearAccounts()
        clearOutbox()
        accounts.forEach { insertAccount(it) }
        counterparties.forEach { insertCounterparty(it) }
        entries.forEach { insertJournalEntry(it) }
        insertPostings(postings)
        goals.forEach { insertGoal(it) }
        allocations.forEach { insertGoalAllocation(it) }
    }
}
