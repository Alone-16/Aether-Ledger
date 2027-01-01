package com.aether.ledger.data.backup

import com.aether.ledger.data.local.dao.LedgerDao
import com.aether.ledger.data.local.entity.AccountEntity
import com.aether.ledger.data.local.entity.CounterpartyEntity
import com.aether.ledger.data.local.entity.GoalAllocationEntity
import com.aether.ledger.data.local.entity.GoalEntity
import com.aether.ledger.data.local.entity.JournalEntryEntity
import com.aether.ledger.data.local.entity.PostingEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

@Serializable
data class LedgerBackupEnvelope(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long,
    val sha256Checksum: String,
    val payload: LedgerBackupPayload,
)

@Serializable
data class LedgerBackupPayload(
    val accounts: List<AccountEntity>,
    val counterparties: List<CounterpartyEntity>,
    val journalEntries: List<JournalEntryEntity>,
    val postings: List<PostingEntity>,
    val goals: List<GoalEntity>,
    val goalAllocations: List<GoalAllocationEntity>,
)

class BackupManager(private val dao: LedgerDao) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportJson(): String {
        val payload = LedgerBackupPayload(
            accounts = dao.getAllAccounts(),
            counterparties = dao.getAllCounterparties(),
            journalEntries = dao.getAllEntries(),
            postings = dao.getAllPostings(),
            goals = dao.getAllGoals(),
            goalAllocations = dao.getAllGoalAllocations(),
        )
        val rawPayload = json.encodeToString(payload)
        val envelope = LedgerBackupEnvelope(
            schemaVersion = 1,
            exportedAtMs = System.currentTimeMillis(),
            sha256Checksum = sha256(rawPayload),
            payload = payload,
        )
        return json.encodeToString(envelope)
    }

    suspend fun importJson(rawJson: String): Result<Int> = runCatching {
        val envelope = json.decodeFromString<LedgerBackupEnvelope>(rawJson)
        val rawPayload = json.encodeToString(envelope.payload)
        require(sha256(rawPayload) == envelope.sha256Checksum) {
            "Backup checksum mismatch — file may be corrupted or modified."
        }
        val trial = envelope.payload.postings.fold(0L) { acc, p -> Math.addExact(acc, p.amountMinor) }
        require(trial == 0L) { "Backup postings do not balance to zero (sum=$trial)." }
        dao.replaceAllData(
            accounts = envelope.payload.accounts,
            counterparties = envelope.payload.counterparties,
            entries = envelope.payload.journalEntries,
            postings = envelope.payload.postings,
            goals = envelope.payload.goals,
            allocations = envelope.payload.goalAllocations,
        )
        envelope.payload.journalEntries.size
    }

    suspend fun exportCsv(): String {
        val entries = dao.getAllEntries()
        val accountsById = dao.getAllAccounts().associateBy { it.id }
        val counterpartiesById = dao.getAllCounterparties().associateBy { it.id }
        val postingsByEntry = dao.getAllPostings().groupBy { it.entryId }
        val sb = StringBuilder()
        sb.appendLine("entry_id,occurred_at_epoch_ms,type,currency,counterparty,note,postings")
        for (e in entries) {
            val cp = e.counterpartyId?.let { counterpartiesById[it]?.displayName }.orEmpty()
            val postingSummary = postingsByEntry[e.id].orEmpty().joinToString(" | ") { p ->
                "${accountsById[p.accountId]?.name ?: p.accountId}:${p.amountMinor}"
            }
            sb.appendLine(
                listOf(e.id, e.occurredAt.toString(), e.entryType, e.currencyCode, cp, e.note, postingSummary)
                    .joinToString(",") { cell -> "\"${cell.replace("\"", "\"\"")}\"" }
            )
        }
        return sb.toString()
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
