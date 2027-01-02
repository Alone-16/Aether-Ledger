package com.aether.ledger.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aether.ledger.core.money.Money
import com.aether.ledger.data.auth.AuthState
import com.aether.ledger.data.auth.AuthStore
import com.aether.ledger.data.backup.BackupManager
import com.aether.ledger.data.local.dao.AccountWithBalance
import com.aether.ledger.data.local.dao.CounterpartySummaryRow
import com.aether.ledger.data.local.dao.GoalWithSavedRow
import com.aether.ledger.data.local.dao.JournalEntryRow
import com.aether.ledger.data.prefs.LedgerSettings
import com.aether.ledger.data.prefs.SettingsStore
import com.aether.ledger.data.repository.LedgerRepository
import com.aether.ledger.data.sync.AetherApiClient
import com.aether.ledger.data.sync.SyncEngine
import com.aether.ledger.data.sync.SyncStatus
import com.aether.ledger.domain.AccountType
import com.aether.ledger.domain.LedgerMath
import com.aether.ledger.domain.PostingBuilder
import com.aether.ledger.ui.components.QuickEntryMode
import com.aether.ledger.ui.components.QuickEntrySubmission
import com.aether.ledger.ui.theme.LedgerThemeId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Immutable
data class LedgerUiState(
    val settings: LedgerSettings = LedgerSettings(),
    val auth: AuthState = AuthState(),
    val syncStatus: SyncStatus = SyncStatus(),
    val accounts: List<AccountWithBalance> = emptyList(),
    val counterparties: List<CounterpartySummaryRow> = emptyList(),
    val goals: List<GoalWithSavedRow> = emptyList(),
    val recentEntries: List<JournalEntryRow> = emptyList(),
    val totalAssets: Money = Money.ZERO,
    val totalOwedToYou: Money = Money.ZERO,
    val totalYouOwe: Money = Money.ZERO,
    val reservedInGoals: Money = Money.ZERO,
    val safeToSpend: Money = Money.ZERO,
    val pendingOutboxCount: Int = 0,
    val statusMessage: String? = null,
)

class LedgerViewModel(
    private val repository: LedgerRepository,
    private val settingsStore: SettingsStore,
    private val authStore: AuthStore,
    private val syncEngine: SyncEngine,
    private val backupManager: BackupManager,
) : ViewModel() {

    private val statusMessage = MutableStateFlow<String?>(null)

    private val cloudSlice = combine(authStore.state, syncEngine.status) { auth, sync ->
        auth to sync
    }

    private val coreSlice = combine(
        settingsStore.settings,
        repository.accountsWithBalances,
        repository.totalAssetBalanceMinor,
        repository.counterparties,
        repository.goals,
    ) { settings, accounts, totalAssetMinor, people, goals ->
        BaseSlice(settings, accounts, totalAssetMinor, people, goals)
    }

    private val feedSlice = combine(
        repository.totalReservedInGoals,
        repository.recentEntries,
        repository.pendingOutboxCount,
        statusMessage,
    ) { reserved, entries, outbox, msg ->
        FeedSlice(reserved, entries, outbox, msg)
    }

    val uiState: StateFlow<LedgerUiState> = combine(coreSlice, feedSlice, cloudSlice) { base, feed, cloud ->
        val owedToYou = base.people.fold(0L) { acc, p ->
            val net = Math.addExact(p.receivableMinor, p.payableMinor)
            if (net > 0L) Math.addExact(acc, net) else acc
        }
        val youOwe = base.people.fold(0L) { acc, p ->
            val net = Math.addExact(p.receivableMinor, p.payableMinor)
            if (net < 0L) Math.addExact(acc, -net) else acc
        }
        val totalAssets = Money(base.totalAssetMinor)
        val totalYouOwe = Money(youOwe)
        val reservedMoney = Money(feed.reserved.coerceAtLeast(0L))
        LedgerUiState(
            settings = base.settings,
            auth = cloud.first,
            syncStatus = cloud.second,
            accounts = base.accounts,
            counterparties = base.people,
            goals = base.goals,
            recentEntries = feed.entries,
            totalAssets = totalAssets,
            totalOwedToYou = Money(owedToYou),
            totalYouOwe = totalYouOwe,
            reservedInGoals = reservedMoney,
            safeToSpend = LedgerMath.safeToSpend(totalAssets, reservedMoney, totalYouOwe),
            pendingOutboxCount = feed.outbox,
            statusMessage = feed.status,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerUiState())

    private data class BaseSlice(
        val settings: LedgerSettings,
        val accounts: List<AccountWithBalance>,
        val totalAssetMinor: Long,
        val people: List<CounterpartySummaryRow>,
        val goals: List<GoalWithSavedRow>,
    )

    private data class FeedSlice(
        val reserved: Long,
        val entries: List<JournalEntryRow>,
        val outbox: Int,
        val status: String?,
    )

    private fun resolvePrimaryAssetId(accounts: List<AccountWithBalance>): String =
        accounts.firstOrNull { it.type == AccountType.ASSET.dbValue && it.subtype == "UNIFIED" }?.id
            ?: accounts.first { it.type == AccountType.ASSET.dbValue }.id

    fun clearStatus() {
        statusMessage.value = null
    }

    fun submitQuickEntry(sub: QuickEntrySubmission) {
        viewModelScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                val accounts = uiState.value.accounts
                val primaryAssetId = resolvePrimaryAssetId(accounts)
                val currency = uiState.value.settings.defaultCurrency
                val cp = sub.counterpartyId?.let { id -> uiState.value.counterparties.firstOrNull { it.id == id } }
                val defaultIncomeId = accounts.firstOrNull { it.type == AccountType.INCOME.dbValue }?.id
                val defaultExpenseId = accounts.firstOrNull { it.type == AccountType.EXPENSE.dbValue && it.subtype != "WRITEOFF" }?.id

                val built = when (sub.mode) {
                    QuickEntryMode.EXPENSE -> PostingBuilder.expense(
                        fromAssetAccountId = primaryAssetId,
                        expenseCategoryAccountId = requireNotNull(sub.targetAccountId ?: defaultExpenseId),
                        amount = sub.amount,
                        occurredAt = now,
                        note = sub.note,
                        currencyCode = currency,
                    )
                    QuickEntryMode.INCOME -> PostingBuilder.income(
                        toAssetAccountId = primaryAssetId,
                        incomeAccountId = requireNotNull(defaultIncomeId),
                        amount = sub.amount,
                        occurredAt = now,
                        note = sub.note.ifBlank { "Added money" },
                        currencyCode = currency,
                    )
                    QuickEntryMode.LEND -> PostingBuilder.lend(
                        fromAssetAccountId = primaryAssetId,
                        counterpartyId = requireNotNull(cp).id,
                        receivableAccountId = cp.receivableAccountId,
                        lentAmount = sub.amount,
                        occurredAt = now,
                        note = sub.note.ifBlank { "Lent to ${cp.displayName}" },
                        myShare = sub.myShare,
                        expenseCategoryAccountId = sub.targetAccountId ?: defaultExpenseId,
                        currencyCode = currency,
                    )
                    QuickEntryMode.BORROW -> PostingBuilder.borrow(
                        toAssetAccountId = primaryAssetId,
                        counterpartyId = requireNotNull(cp).id,
                        payableAccountId = cp.payableAccountId,
                        amount = sub.amount,
                        occurredAt = now,
                        note = sub.note.ifBlank { "Borrowed from ${cp.displayName}" },
                        currencyCode = currency,
                    )
                    QuickEntryMode.REPAY_IN -> PostingBuilder.repaymentReceived(
                        toAssetAccountId = primaryAssetId,
                        counterpartyId = requireNotNull(cp).id,
                        receivableAccountId = cp.receivableAccountId,
                        amount = sub.amount,
                        occurredAt = now,
                        note = sub.note.ifBlank { "${cp.displayName} repaid" },
                        currencyCode = currency,
                    )
                    QuickEntryMode.REPAY_OUT -> PostingBuilder.repaymentPaid(
                        fromAssetAccountId = primaryAssetId,
                        counterpartyId = requireNotNull(cp).id,
                        payableAccountId = cp.payableAccountId,
                        amount = sub.amount,
                        occurredAt = now,
                        note = sub.note.ifBlank { "Repaid ${cp.displayName}" },
                        currencyCode = currency,
                    )
                    QuickEntryMode.REFUND -> PostingBuilder.refund(
                        toAssetAccountId = primaryAssetId,
                        expenseCategoryAccountId = requireNotNull(sub.targetAccountId ?: defaultExpenseId),
                        amount = sub.amount,
                        occurredAt = now,
                        note = sub.note.ifBlank { "Refund" },
                        currencyCode = currency,
                    )
                }
                repository.recordEntry(built)
            }.onSuccess {
                statusMessage.value = "Saved"
            }.onFailure { err ->
                statusMessage.value = err.message ?: "Failed to save entry"
            }
        }
    }

    fun updateEntryNote(entryId: String, newNote: String) {
        viewModelScope.launch {
            runCatching { repository.updateEntryNote(entryId, newNote) }
                .onSuccess { statusMessage.value = "Description updated" }
                .onFailure { statusMessage.value = it.message ?: "Could not update description" }
        }
    }

    fun createTag(name: String, onCreated: (String) -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repository.createTag(name, uiState.value.settings.defaultCurrency) }
                .onSuccess { tag ->
                    statusMessage.value = "Added tag ${tag.name}"
                    onCreated(tag.id)
                }
                .onFailure { statusMessage.value = it.message ?: "Could not create tag" }
        }
    }

    fun reverseEntry(entryId: String) {
        viewModelScope.launch {
            repository.reverseEntry(entryId, "Manual reversal")
                .onSuccess { statusMessage.value = "Entry reversed (original preserved)" }
                .onFailure { statusMessage.value = it.message ?: "Cannot reverse entry" }
        }
    }

    fun softDeleteAllData() {
        viewModelScope.launch {
            runCatching { repository.softDeleteAllData() }
                .onSuccess {
                    statusMessage.value = "Cleared from app (saved in cloud as deleted)"
                }
                .onFailure { statusMessage.value = it.message ?: "Could not clear data" }
        }
    }

    fun addPerson(name: String, note: String?) {
        viewModelScope.launch {
            runCatching { repository.createCounterparty(name, note, uiState.value.settings.defaultCurrency) }
                .onSuccess { statusMessage.value = "Added ${it.displayName}" }
                .onFailure { statusMessage.value = it.message ?: "Could not add person" }
        }
    }

    fun forgiveBalance(cp: CounterpartySummaryRow, amount: Money) {
        viewModelScope.launch {
            runCatching {
                val writeOff = uiState.value.accounts.first { it.subtype == "WRITEOFF" }
                repository.recordEntry(
                    PostingBuilder.forgiveReceivable(
                        writeOffExpenseAccountId = writeOff.id,
                        counterpartyId = cp.id,
                        receivableAccountId = cp.receivableAccountId,
                        amount = amount,
                        occurredAt = System.currentTimeMillis(),
                        note = "Forgiven balance for ${cp.displayName}",
                        currencyCode = uiState.value.settings.defaultCurrency,
                    )
                )
            }.onSuccess {
                statusMessage.value = "Balance forgiven"
            }.onFailure {
                statusMessage.value = it.message ?: "Could not forgive balance"
            }
        }
    }

    /**
     * Records a pre-existing Lend/Borrow against Opening Equity so My Money stays unchanged.
     */
    fun initPersonBalance(cp: CounterpartySummaryRow, theyOweMe: Boolean, amount: Money, note: String?) {
        viewModelScope.launch {
            runCatching {
                val openingEquity = uiState.value.accounts.first { it.type == AccountType.EQUITY.dbValue }
                val currency = uiState.value.settings.defaultCurrency
                val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
                val built = if (theyOweMe) {
                    PostingBuilder.openingReceivable(
                        counterpartyId = cp.id,
                        receivableAccountId = cp.receivableAccountId,
                        openingEquityAccountId = openingEquity.id,
                        amount = amount,
                        occurredAt = System.currentTimeMillis(),
                        note = cleanNote ?: "Opening balance: ${cp.displayName} owes you",
                        currencyCode = currency,
                    )
                } else {
                    PostingBuilder.openingPayable(
                        counterpartyId = cp.id,
                        payableAccountId = cp.payableAccountId,
                        openingEquityAccountId = openingEquity.id,
                        amount = amount,
                        occurredAt = System.currentTimeMillis(),
                        note = cleanNote ?: "Opening balance: You owe ${cp.displayName}",
                        currencyCode = currency,
                    )
                }
                repository.recordEntry(built)
            }.onSuccess {
                statusMessage.value = if (theyOweMe) {
                    "Opening lent balance saved (My Money unchanged)"
                } else {
                    "Opening borrowed balance saved (My Money unchanged)"
                }
            }.onFailure {
                statusMessage.value = it.message ?: "Could not save opening balance"
            }
        }
    }

    fun addGoal(title: String, target: Money, targetEpochDay: Long?) {
        viewModelScope.launch {
            runCatching { repository.createGoal(title, target, targetEpochDay, uiState.value.settings.defaultCurrency) }
                .onSuccess { statusMessage.value = "Goal created" }
                .onFailure { statusMessage.value = it.message ?: "Could not create goal" }
        }
    }

    fun allocateToGoal(goalId: String, backingAccountId: String, delta: Money, note: String?) {
        viewModelScope.launch {
            runCatching { repository.allocateToGoal(goalId, backingAccountId, delta, note) }
                .onSuccess { statusMessage.value = if (delta.isPositive) "Added to goal" else "Released back to cash" }
                .onFailure { statusMessage.value = it.message ?: "Allocation failed" }
        }
    }

    fun markGoalPurchased(goalId: String, fromAssetId: String, expenseCategoryId: String, price: Money) {
        viewModelScope.launch {
            runCatching { repository.markGoalPurchased(goalId, fromAssetId, expenseCategoryId, price) }
                .onSuccess { statusMessage.value = "Goal marked purchased" }
                .onFailure { statusMessage.value = it.message ?: "Purchase failed" }
        }
    }

    fun signInWithAether(
        apiBaseUrl: String,
        email: String,
        password: String,
        onResult: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            val payload = """{"email":${kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.serializer(), email.trim())},"password":${kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.serializer(), password)},"device_name":"Realme GT 7T (Aether Ledger)"}"""
            val res = AetherApiClient.request(apiBaseUrl, "/v1/auth/login", "POST", payload)
            val data = res.data
            if (res.ok && data != null) {
                val access = data["access_token"]?.jsonPrimitive?.content
                val refresh = data["refresh_token"]?.jsonPrimitive?.content
                val userObj = data["user"]?.jsonObject
                val userId = userObj?.get("id")?.jsonPrimitive?.content
                val userEmail = userObj?.get("email")?.jsonPrimitive?.content
                val userName = userObj?.get("name")?.jsonPrimitive?.content
                if (access != null && refresh != null && userId != null && userEmail != null) {
                    authStore.saveSession(apiBaseUrl, access, refresh, userId, userEmail, userName)
                    statusMessage.value = "Signed in as $userEmail"
                    syncEngine.syncNow()
                    onResult(Result.success(Unit))
                } else {
                    onResult(Result.failure(IllegalStateException("Malformed login response")))
                }
            } else {
                onResult(Result.failure(IllegalStateException(res.errorMessage ?: "Sign in failed")))
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            val auth = authStore.current()
            if (!auth.refreshToken.isNullOrBlank() && auth.apiBaseUrl.isNotBlank()) {
                AetherApiClient.request(
                    auth.apiBaseUrl,
                    "/v1/auth/logout",
                    "POST",
                    """{"refresh_token":"${auth.refreshToken}"}""",
                )
            }
            authStore.clearSession()
            statusMessage.value = "Signed out"
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            val ok = syncEngine.syncNow()
            statusMessage.value = if (ok) "Synced with cloud" else "Offline — diffs queued"
        }
    }

    fun setTheme(themeId: LedgerThemeId) {
        viewModelScope.launch { settingsStore.setTheme(themeId) }
    }

    fun setCurrency(code: String) {
        viewModelScope.launch { settingsStore.setCurrency(code) }
    }

    fun togglePrivacyBlur() {
        viewModelScope.launch { settingsStore.setPrivacyBlur(!uiState.value.settings.privacyBlurEnabled) }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setBiometricLock(enabled) }
    }

    suspend fun exportJsonBackup(): String = backupManager.exportJson()

    suspend fun exportCsvBackup(): String = backupManager.exportCsv()

    fun importJsonBackup(raw: String) {
        viewModelScope.launch {
            backupManager.importJson(raw)
                .onSuccess { count -> statusMessage.value = "Restored $count entries" }
                .onFailure { err -> statusMessage.value = err.message ?: "Restore failed" }
        }
    }

    class Factory(
        private val repository: LedgerRepository,
        private val settingsStore: SettingsStore,
        private val authStore: AuthStore,
        private val syncEngine: SyncEngine,
        private val backupManager: BackupManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LedgerViewModel(repository, settingsStore, authStore, syncEngine, backupManager) as T
    }
}
