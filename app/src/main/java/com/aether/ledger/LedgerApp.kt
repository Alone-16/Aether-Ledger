package com.aether.ledger

import android.app.Application
import com.aether.ledger.data.auth.AuthStore
import com.aether.ledger.data.backup.BackupManager
import com.aether.ledger.data.local.LedgerDatabase
import com.aether.ledger.data.prefs.SettingsStore
import com.aether.ledger.data.repository.LedgerRepository
import com.aether.ledger.data.sync.SyncEngine
import com.aether.ledger.widget.LedgerWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LedgerApp : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var database: LedgerDatabase
        private set
    lateinit var repository: LedgerRepository
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var authStore: AuthStore
        private set
    lateinit var syncEngine: SyncEngine
        private set
    lateinit var backupManager: BackupManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = LedgerDatabase.create(this)
        settingsStore = SettingsStore(this)
        authStore = AuthStore(this)
        repository = LedgerRepository(
            db = database,
            onDataChanged = {
                LedgerWidgetUpdater.refreshAll(this@LedgerApp)
                syncEngine.triggerSyncSoon()
            },
        )
        syncEngine = SyncEngine(
            context = this,
            db = database,
            authStore = authStore,
            scope = applicationScope,
            onPulledChanges = { LedgerWidgetUpdater.refreshAll(this@LedgerApp) },
        )
        backupManager = BackupManager(database.ledgerDao())

        syncEngine.startMonitoring()
        applicationScope.launch(Dispatchers.IO) {
            repository.seedDefaultsIfEmpty()
            syncEngine.syncNow()
        }
    }
}
