package com.aether.ledger

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.aether.ledger.ui.LedgerViewModel
import com.aether.ledger.ui.components.QuickEntryMode
import com.aether.ledger.ui.components.QuickEntryNumpadSheet
import com.aether.ledger.ui.screens.GoalsScreen
import com.aether.ledger.ui.screens.HomeScreen
import com.aether.ledger.ui.screens.LedgerScreen
import com.aether.ledger.ui.screens.PeopleScreen
import com.aether.ledger.ui.screens.SettingsScreen
import com.aether.ledger.ui.theme.AetherLedgerTheme
import com.aether.ledger.ui.theme.LocalLedgerPalette
import kotlinx.coroutines.launch

enum class LedgerTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    LEDGER("Ledger", Icons.AutoMirrored.Rounded.ReceiptLong),
    PEOPLE("People", Icons.Rounded.Group),
    GOALS("Goals", Icons.Rounded.TrackChanges),
    SETTINGS("More", Icons.Rounded.Settings),
}

class MainActivity : FragmentActivity() {

    private val viewModel: LedgerViewModel by viewModels {
        val app = application as LedgerApp
        LedgerViewModel.Factory(app.repository, app.settingsStore, app.authStore, app.syncEngine, app.backupManager)
    }

    private var unlocked by mutableStateOf(false)
    private var openQuickEntryFromWidget by mutableStateOf(false)

    private val exportJsonLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val payload = viewModel.exportJsonBackup()
            contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        }
    }

    private val exportCsvLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val payload = viewModel.exportCsvBackup()
            contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        }
    }

    private val importJsonLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        if (text != null) viewModel.importJsonBackup(text)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        openQuickEntryFromWidget = intent?.getBooleanExtra("open_quick_entry", false) == true

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            AetherLedgerTheme(
                themeId = state.settings.themeId,
                privacyMaskEnabled = state.settings.privacyBlurEnabled,
            ) {
                val requiresLock = state.settings.biometricLockEnabled && !unlocked
                LaunchedEffect(requiresLock) {
                    if (requiresLock) promptBiometric()
                }
                if (requiresLock) {
                    LockScreen(onUnlock = ::promptBiometric)
                } else {
                    LedgerShell(
                        state = state,
                        initialQuickEntry = openQuickEntryFromWidget,
                        onQuickEntryConsumed = { openQuickEntryFromWidget = false },
                        viewModel = viewModel,
                        onExportJson = { exportJsonLauncher.launch("aether-ledger-backup.json") },
                        onExportCsv = { exportCsvLauncher.launch("aether-ledger-export.csv") },
                        onImportJson = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("open_quick_entry", false)) {
            openQuickEntryFromWidget = true
        }
    }

    override fun onResume() {
        super.onResume()
        (application as LedgerApp).syncEngine.triggerSyncSoon()
    }

    private fun promptBiometric() {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            unlocked = true
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    unlocked = true
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Aether Ledger")
                .setSubtitle("Verify to view your balances and history")
                .setAllowedAuthenticators(authenticators)
                .build()
        )
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    val palette = LocalLedgerPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent)
            Text("Aether Ledger is locked", color = palette.text)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onUnlock,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
            ) {
                Text("Unlock")
            }
        }
    }
}

@Composable
private fun LedgerShell(
    state: com.aether.ledger.ui.LedgerUiState,
    initialQuickEntry: Boolean,
    onQuickEntryConsumed: () -> Unit,
    viewModel: LedgerViewModel,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onImportJson: () -> Unit,
) {
    val palette = LocalLedgerPalette.current
    var currentTab by remember { mutableStateOf(LedgerTab.HOME) }
    var showQuickEntry by remember { mutableStateOf(false) }
    var quickMode by remember { mutableStateOf(QuickEntryMode.EXPENSE) }
    var quickPersonId by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(initialQuickEntry) {
        if (initialQuickEntry) {
            quickMode = QuickEntryMode.EXPENSE
            quickPersonId = null
            showQuickEntry = true
            onQuickEntryConsumed()
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatus()
    }

    Scaffold(
        containerColor = palette.bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (currentTab != LedgerTab.SETTINGS) {
                FloatingActionButton(
                    onClick = {
                        quickMode = QuickEntryMode.EXPENSE
                        quickPersonId = null
                        showQuickEntry = true
                    },
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Log transaction")
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = palette.surface, contentColor = palette.text) {
                LedgerTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = palette.onAccent,
                            selectedTextColor = palette.accent,
                            indicatorColor = palette.accent,
                            unselectedIconColor = palette.muted,
                            unselectedTextColor = palette.muted,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        when (currentTab) {
            LedgerTab.HOME -> HomeScreen(
                state = state,
                onTogglePrivacy = viewModel::togglePrivacyBlur,
                onOpenLedger = { currentTab = LedgerTab.LEDGER },
                onOpenGoals = { currentTab = LedgerTab.GOALS },
                onOpenPeople = { currentTab = LedgerTab.PEOPLE },
                onEntryClick = { currentTab = LedgerTab.LEDGER },
                contentPadding = innerPadding,
            )
            LedgerTab.LEDGER -> LedgerScreen(
                state = state,
                onUpdateNote = viewModel::updateEntryNote,
                onReverseEntry = viewModel::reverseEntry,
                contentPadding = innerPadding,
            )
            LedgerTab.PEOPLE -> PeopleScreen(
                state = state,
                onAddPerson = viewModel::addPerson,
                onQuickAction = { mode, personId ->
                    quickMode = mode
                    quickPersonId = personId
                    showQuickEntry = true
                },
                onInitOpeningBalance = viewModel::initPersonBalance,
                onForgive = viewModel::forgiveBalance,
                contentPadding = innerPadding,
            )
            LedgerTab.GOALS -> GoalsScreen(
                state = state,
                onAddGoal = viewModel::addGoal,
                onAllocate = viewModel::allocateToGoal,
                onMarkPurchased = viewModel::markGoalPurchased,
                contentPadding = innerPadding,
            )
            LedgerTab.SETTINGS -> SettingsScreen(
                state = state,
                onSelectTheme = viewModel::setTheme,
                onSelectCurrency = viewModel::setCurrency,
                onTogglePrivacy = viewModel::togglePrivacyBlur,
                onToggleBiometric = viewModel::setBiometricLock,
                onSignIn = viewModel::signInWithAether,
                onSignOut = viewModel::signOut,
                onSyncNow = viewModel::syncNow,
                onClearAllSoftDelete = viewModel::softDeleteAllData,
                onExportJson = onExportJson,
                onExportCsv = onExportCsv,
                onImportJson = onImportJson,
                contentPadding = innerPadding,
            )
        }
    }

    if (showQuickEntry) {
        QuickEntryNumpadSheet(
            accounts = state.accounts,
            counterparties = state.counterparties,
            currencyCode = state.settings.defaultCurrency,
            initialMode = quickMode,
            initialCounterpartyId = quickPersonId,
            onCreateTag = viewModel::createTag,
            onDismiss = { showQuickEntry = false },
            onSubmit = { submission ->
                viewModel.submitQuickEntry(submission)
                showQuickEntry = false
            },
        )
    }
}
