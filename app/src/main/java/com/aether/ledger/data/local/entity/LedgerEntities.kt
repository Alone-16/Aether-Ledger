package com.aether.ledger.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String, // ASSET | LIABILITY | INCOME | EXPENSE | EQUITY | RECEIVABLE | PAYABLE
    val subtype: String = "GENERAL",
    @ColumnInfo(name = "currency_code") val currencyCode: String = "INR",
    @ColumnInfo(name = "icon_key") val iconKey: String = "wallet",
    @ColumnInfo(name = "color_token") val colorToken: String? = null,
    @ColumnInfo(name = "is_archived") val isArchived: Int = 0,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "counterparties",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["receivable_account_id"]),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["payable_account_id"]),
    ],
    indices = [
        Index(value = ["receivable_account_id"], unique = true),
        Index(value = ["payable_account_id"], unique = true),
    ],
)
data class CounterpartyEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    val note: String? = null,
    @ColumnInfo(name = "receivable_account_id") val receivableAccountId: String,
    @ColumnInfo(name = "payable_account_id") val payableAccountId: String,
    @ColumnInfo(name = "is_archived") val isArchived: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "journal_entries",
    foreignKeys = [
        ForeignKey(entity = CounterpartyEntity::class, parentColumns = ["id"], childColumns = ["counterparty_id"]),
    ],
    indices = [
        Index(value = ["occurred_at"]),
        Index(value = ["entry_type", "occurred_at"]),
        Index(value = ["counterparty_id", "occurred_at"]),
        Index(value = ["reverses_entry_id"], unique = true),
        Index(value = ["idempotency_key"], unique = true),
    ],
)
data class JournalEntryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "entry_type") val entryType: String,
    @ColumnInfo(name = "currency_code") val currencyCode: String = "INR",
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    val note: String = "",
    @ColumnInfo(name = "counterparty_id") val counterpartyId: String? = null,
    @ColumnInfo(name = "related_entry_id") val relatedEntryId: String? = null,
    @ColumnInfo(name = "reverses_entry_id") val reversesEntryId: String? = null,
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "postings",
    foreignKeys = [
        ForeignKey(
            entity = JournalEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entry_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["entry_id"]),
        Index(value = ["account_id"]),
    ],
)
data class PostingEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "entry_id") val entryId: String,
    @ColumnInfo(name = "account_id") val accountId: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    val memo: String? = null,
)

@Serializable
@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "target_minor") val targetMinor: Long,
    @ColumnInfo(name = "currency_code") val currencyCode: String = "INR",
    @ColumnInfo(name = "target_date_epoch_day") val targetDateEpochDay: Long? = null,
    @ColumnInfo(name = "icon_key") val iconKey: String = "target",
    @ColumnInfo(name = "color_token") val colorToken: String? = null,
    val status: String = "ACTIVE", // ACTIVE | REACHED | PURCHASED | ARCHIVED
    @ColumnInfo(name = "purchased_entry_id") val purchasedEntryId: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "goal_allocations",
    foreignKeys = [
        ForeignKey(entity = GoalEntity::class, parentColumns = ["id"], childColumns = ["goal_id"]),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["backing_account_id"]),
    ],
    indices = [
        Index(value = ["goal_id", "created_at"]),
        Index(value = ["backing_account_id"]),
    ],
)
data class GoalAllocationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "goal_id") val goalId: String,
    @ColumnInfo(name = "backing_account_id") val backingAccountId: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    val note: String? = null,
    @ColumnInfo(name = "entry_id") val entryId: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["idempotency_key"], unique = true),
        Index(value = ["synced_at", "seq"]),
    ],
)
data class SyncOutboxEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0L,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val operation: String,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "synced_at") val syncedAt: Long? = null,
)
