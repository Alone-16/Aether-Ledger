package com.aether.ledger.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aether.ledger.LedgerApp
import com.aether.ledger.data.auth.AuthStore
import com.aether.ledger.data.local.LedgerDatabase
import com.aether.ledger.data.local.entity.AccountEntity
import com.aether.ledger.data.local.entity.CounterpartyEntity
import com.aether.ledger.data.local.entity.GoalAllocationEntity
import com.aether.ledger.data.local.entity.GoalEntity
import com.aether.ledger.data.local.entity.JournalEntryEntity
import com.aether.ledger.data.local.entity.PostingEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class SyncStatus(
    val isOnline: Boolean = false,
    val isSyncing: Boolean = false,
    val lastError: String? = null,
)

/**
 * Online-first + offline diff sync engine:
 * - While online: pushes every new write immediately to Cloudflare D1 and pulls remote diffs.
 * - While offline: diffs stay queued in `sync_outbox` and flush automatically the instant network returns.
 */
class SyncEngine(
    private val context: Context,
    private val db: LedgerDatabase,
    private val authStore: AuthStore,
    private val scope: CoroutineScope,
    private val onPulledChanges: suspend () -> Unit,
) {
    private val dao = db.ledgerDao()
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _status = MutableStateFlow(SyncStatus(isOnline = checkConnected()))
    val status: StateFlow<SyncStatus> = _status

    fun startMonitoring() {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            connectivityManager.registerNetworkCallback(
                request,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        _status.value = _status.value.copy(isOnline = true, lastError = null)
                        scope.launch { syncNow() }
                    }

                    override fun onLost(network: Network) {
                        _status.value = _status.value.copy(isOnline = checkConnected())
                    }
                },
            )
        }
    }

    fun triggerSyncSoon() {
        if (checkConnected()) {
            scope.launch { syncNow() }
        } else {
            enqueueDeferredWork()
        }
    }

    private fun enqueueDeferredWork() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = OneTimeWorkRequestBuilder<LedgerSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "aether_ledger_sync",
            ExistingWorkPolicy.KEEP,
            req,
        )
    }

    suspend fun syncNow(): Boolean = mutex.withLock {
        val auth = authStore.current()
        if (!auth.isSignedIn || auth.apiBaseUrl.isBlank()) return false
        if (!checkConnected()) {
            _status.value = _status.value.copy(isOnline = false)
            enqueueDeferredWork()
            return false
        }

        _status.value = _status.value.copy(isOnline = true, isSyncing = true, lastError = null)
        return try {
            var token = auth.accessToken!!

            // 1. Push pending offline diffs
            val pending = dao.getPendingOutbox(limit = 200)
            if (pending.isNotEmpty()) {
                val arr = buildJsonArray {
                    pending.forEach { item ->
                        val payloadElement = runCatching { json.parseToJsonElement(item.payloadJson) }
                            .getOrElse { buildJsonObject {} }
                        add(
                            buildJsonObject {
                                put("seq", item.seq)
                                put("entity_type", item.entityType)
                                put("entity_id", item.entityId)
                                put("operation", item.operation)
                                put("payload", payloadElement)
                                put("idempotency_key", item.idempotencyKey)
                                put("created_at", item.createdAt)
                            }
                        )
                    }
                }
                val body = AetherApiClient.buildPushPayload(deviceId = android.os.Build.MODEL ?: "android", mutationsJsonArray = arr)
                var res = AetherApiClient.request(auth.apiBaseUrl, "/v1/ledger/sync/push", "POST", body, token)
                if (res.statusCode == 401) {
                    token = refreshAccessToken(auth.apiBaseUrl, auth.refreshToken!!) ?: return false
                    res = AetherApiClient.request(auth.apiBaseUrl, "/v1/ledger/sync/push", "POST", body, token)
                }
                if (!res.ok) {
                    _status.value = SyncStatus(isOnline = true, isSyncing = false, lastError = res.errorMessage)
                    enqueueDeferredWork()
                    return false
                }
                val acked = res.data?.get("acked_seqs")?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.longOrNull }
                    .orEmpty()
                if (acked.isNotEmpty()) {
                    dao.markOutboxSynced(acked, System.currentTimeMillis())
                }
            }

            // 2. Pull remote changes since cursor (Admin edits / restores / other devices)
            var pullRes = AetherApiClient.request(
                baseUrl = auth.apiBaseUrl,
                path = "/v1/ledger/sync/pull?cursor=${auth.lastSyncCursor}",
                method = "GET",
                bearerToken = token,
            )
            if (pullRes.statusCode == 401) {
                token = refreshAccessToken(auth.apiBaseUrl, auth.refreshToken!!) ?: return false
                pullRes = AetherApiClient.request(
                    baseUrl = auth.apiBaseUrl,
                    path = "/v1/ledger/sync/pull?cursor=${auth.lastSyncCursor}",
                    method = "GET",
                    bearerToken = token,
                )
            }
            if (pullRes.ok && pullRes.data != null) {
                applyRemotePull(pullRes.data)
                val nextCursor = pullRes.data["server_cursor"]?.jsonPrimitive?.content ?: auth.lastSyncCursor
                authStore.updateSyncCursor(nextCursor, System.currentTimeMillis())
                onPulledChanges()
            }

            _status.value = SyncStatus(isOnline = true, isSyncing = false, lastError = null)
            true
        } catch (e: Exception) {
            _status.value = SyncStatus(isOnline = checkConnected(), isSyncing = false, lastError = e.message)
            enqueueDeferredWork()
            false
        }
    }

    private suspend fun refreshAccessToken(baseUrl: String, refreshToken: String): String? {
        val body = """{"refresh_token":"$refreshToken"}"""
        val res = AetherApiClient.request(baseUrl, "/v1/auth/refresh", "POST", body)
        val newToken = res.data?.get("access_token")?.jsonPrimitive?.content
        if (res.ok && !newToken.isNullOrBlank()) {
            authStore.updateAccessToken(newToken)
            return newToken
        }
        return null
    }

    private suspend fun applyRemotePull(data: kotlinx.serialization.json.JsonObject) {
        data["accounts"]?.jsonArray?.forEach { el ->
            runCatching { dao.upsertAccount(json.decodeFromString<AccountEntity>(el.toString())) }
        }
        data["counterparties"]?.jsonArray?.forEach { el ->
            runCatching { dao.upsertCounterparty(json.decodeFromString<CounterpartyEntity>(el.toString())) }
        }
        data["journal_entries"]?.jsonArray?.forEach { el ->
            runCatching { dao.upsertJournalEntry(json.decodeFromString<JournalEntryEntity>(el.toString())) }
        }
        val postings = data["postings"]?.jsonArray?.mapNotNull { el ->
            runCatching { json.decodeFromString<PostingEntity>(el.toString()) }.getOrNull()
        }.orEmpty()
        if (postings.isNotEmpty()) dao.insertPostingsIgnore(postings)
        data["goals"]?.jsonArray?.forEach { el ->
            runCatching { dao.upsertGoal(json.decodeFromString<GoalEntity>(el.toString())) }
        }
        data["goal_allocations"]?.jsonArray?.forEach { el ->
            runCatching { dao.upsertGoalAllocation(json.decodeFromString<GoalAllocationEntity>(el.toString())) }
        }
        // Apply Admin-issued HARD_DELETE tombstones from the web dashboard (FK-safe order).
        data["hard_deletes"]?.jsonArray?.forEach { el ->
            runCatching {
                val obj = el as kotlinx.serialization.json.JsonObject
                val entityType = obj["entity_type"]?.jsonPrimitive?.content ?: return@runCatching
                val entityId = obj["entity_id"]?.jsonPrimitive?.content ?: return@runCatching
                when (entityType) {
                    "journal_entry" -> {
                        dao.unlinkReversalOf(entityId)
                        dao.unlinkRelatedOf(entityId)
                        dao.deletePostingsForEntry(entityId)
                        dao.deleteEntryById(entityId)
                    }
                    "goal_allocation" -> dao.deleteGoalAllocationById(entityId)
                    "goal" -> {
                        dao.deleteGoalAllocationsForGoal(entityId)
                        dao.deleteGoalById(entityId)
                    }
                    "counterparty" -> dao.deleteCounterpartyById(entityId)
                }
            }
        }
    }

    private fun checkConnected(): Boolean {
        val active = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

class LedgerSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as LedgerApp
        return if (app.syncEngine.syncNow()) Result.success() else Result.retry()
    }
}
