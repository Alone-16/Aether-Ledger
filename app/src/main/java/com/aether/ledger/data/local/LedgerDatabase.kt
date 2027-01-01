package com.aether.ledger.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.aether.ledger.data.local.dao.LedgerDao
import com.aether.ledger.data.local.entity.AccountEntity
import com.aether.ledger.data.local.entity.CounterpartyEntity
import com.aether.ledger.data.local.entity.GoalAllocationEntity
import com.aether.ledger.data.local.entity.GoalEntity
import com.aether.ledger.data.local.entity.JournalEntryEntity
import com.aether.ledger.data.local.entity.PostingEntity
import com.aether.ledger.data.local.entity.SyncOutboxEntity

@Database(
    entities = [
        AccountEntity::class,
        CounterpartyEntity::class,
        JournalEntryEntity::class,
        PostingEntity::class,
        GoalEntity::class,
        GoalAllocationEntity::class,
        SyncOutboxEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        const val DB_NAME = "aether_ledger.db"

        /**
         * Adds soft-delete (`deleted_at`) columns non-destructively so existing Realme GT 7T data survives.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN deleted_at INTEGER")
                db.execSQL("ALTER TABLE counterparties ADD COLUMN deleted_at INTEGER")
                db.execSQL("ALTER TABLE journal_entries ADD COLUMN deleted_at INTEGER")
                db.execSQL("ALTER TABLE goals ADD COLUMN deleted_at INTEGER")
                db.execSQL("ALTER TABLE goal_allocations ADD COLUMN deleted_at INTEGER")
            }
        }

        fun create(context: Context): LedgerDatabase =
            Room.databaseBuilder(context.applicationContext, LedgerDatabase::class.java, DB_NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
