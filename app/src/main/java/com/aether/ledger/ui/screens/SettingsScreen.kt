package com.aether.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.ledger.core.money.Money
import com.aether.ledger.ui.LedgerUiState
import com.aether.ledger.ui.components.AetherLoginSheet
import com.aether.ledger.ui.components.ConfirmClearAllSheet
import com.aether.ledger.ui.components.ConfirmRestoreSheet
import com.aether.ledger.ui.components.HairlineDivider
import com.aether.ledger.ui.theme.GeneratedTokens
import com.aether.ledger.ui.theme.LedgerThemeId
import com.aether.ledger.ui.theme.LocalLedgerPalette

@Composable
fun SettingsScreen(
    state: LedgerUiState,
    onSelectTheme: (LedgerThemeId) -> Unit,
    onSelectCurrency: (String) -> Unit,
    onTogglePrivacy: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSignIn: (String, String, String, (Result<Unit>) -> Unit) -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onClearAllSoftDelete: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onImportJson: () -> Unit,
    contentPadding: PaddingValues,
) {
    val palette = LocalLedgerPalette.current
    var themeMenuExpanded by remember { mutableStateOf(false) }
    var showRestoreConfirm by remember { mutableStateOf(false) }
    var showLoginSheet by remember { mutableStateOf(false) }
    var showClearAllSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
        contentPadding = contentPadding,
    ) {
        item(key = "header") {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Settings & backup", color = palette.text, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(2.dp))
                Text("Unified single-wallet vault", color = palette.muted, style = MaterialTheme.typography.bodySmall)
            }
            HairlineDivider()
        }

        // Theme dropdown selector
        item(key = "theme") {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Theme", color = palette.text, style = MaterialTheme.typography.titleMedium)
                Box(modifier = Modifier.fillMaxWidth()) {
                    val activePalette = GeneratedTokens.paletteFor(state.settings.themeId)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .clickable { themeMenuExpanded = true }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(activePalette.bg)
                                    .border(2.dp, activePalette.accent, CircleShape),
                            )
                            Text(
                                text = state.settings.themeId.label,
                                color = palette.text,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Choose theme",
                            tint = palette.muted,
                        )
                    }

                    DropdownMenu(
                        expanded = themeMenuExpanded,
                        onDismissRequest = { themeMenuExpanded = false },
                        containerColor = palette.surfaceElevated,
                    ) {
                        LedgerThemeId.entries.forEach { tid ->
                            val itemPalette = GeneratedTokens.paletteFor(tid)
                            val selected = tid == state.settings.themeId
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = tid.label,
                                        color = if (selected) palette.accent else palette.text,
                                        fontSize = 14.sp,
                                    )
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(itemPalette.bg)
                                            .border(2.dp, itemPalette.accent, CircleShape),
                                    )
                                },
                                trailingIcon = {
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                },
                                onClick = {
                                    onSelectTheme(tid)
                                    themeMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
            HairlineDivider()
        }

        // Currency
        item(key = "currency") {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Default currency", color = palette.text, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("INR", "USD", "EUR", "GBP").forEach { code ->
                        val selected = state.settings.defaultCurrency == code
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) palette.accent else palette.surface)
                                .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(8.dp))
                                .clickable { onSelectCurrency(code) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "${Money.symbolFor(code)} $code",
                                color = if (selected) palette.onAccent else palette.textSecondary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
            HairlineDivider()
        }

        // Security & Privacy
        item(key = "security") {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Privacy & lock", color = palette.text, style = MaterialTheme.typography.titleMedium)
                ToggleRow("Privacy mask", "Hide amounts on screen in public", state.settings.privacyBlurEnabled) { onTogglePrivacy() }
                ToggleRow("Biometric app lock", "Require fingerprint or face on launch", state.settings.biometricLockEnabled, onToggleBiometric)
            }
            HairlineDivider()
        }

        // Aether Account & Live Cloud Sync
        item(key = "cloud_sync") {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Aether Account & sync", color = palette.text, style = MaterialTheme.typography.titleMedium)
                if (state.auth.isSignedIn) {
                    Text(
                        text = "${state.auth.email}  ·  " + when {
                            state.syncStatus.isSyncing -> "Syncing…"
                            !state.syncStatus.isOnline -> "Offline (${state.pendingOutboxCount} queued)"
                            state.pendingOutboxCount > 0 -> "${state.pendingOutboxCount} pending upload"
                            else -> "All synced"
                        },
                        color = if (state.syncStatus.isOnline) palette.inflow else palette.borrowed,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!state.syncStatus.lastError.isNullOrBlank()) {
                        Text(state.syncStatus.lastError, color = palette.outflow, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onSyncNow) { Text("Sync now", color = palette.accent) }
                        TextButton(onClick = onSignOut) { Text("Sign out", color = palette.muted) }
                    }
                } else {
                    Text(
                        text = "Sign in with your existing Aether Codex account to sync live when online and queue diffs when offline.",
                        color = palette.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = { showLoginSheet = true }) {
                        Text("Sign in to Aether", color = palette.accent)
                    }
                }
            }
            HairlineDivider()
        }

        // Admin & Deletion Policy
        item(key = "policy") {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Admin & deletion control", color = palette.text, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Permanent deletion is Admin-only on the web dashboard. Clearing app data below hides records on this phone while keeping them in the cloud marked as deleted.",
                    color = palette.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { showClearAllSheet = true }) {
                    Text("Clear all app data (soft delete)", color = palette.outflow)
                }
            }
            HairlineDivider()
        }

        // Backup & Future Sync
        item(key = "backup") {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Backup & future web sync", color = palette.text, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Pending outbox mutations ready for future Cloudflare D1 sync: ${state.pendingOutboxCount}",
                    color = palette.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onExportJson) { Text("Export JSON", color = palette.accent) }
                    TextButton(onClick = onExportCsv) { Text("Export CSV", color = palette.accent) }
                    TextButton(onClick = { showRestoreConfirm = true }) { Text("Restore JSON", color = palette.gold) }
                }
            }
            HairlineDivider()
        }

        // Realme UI note
        item(key = "realme") {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Realme UI background note", color = palette.text, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Aether Ledger runs offline with zero background polling to preserve your 7000 mAh battery. When cloud sync or reminders are added later, disable App Quick Freeze for Ledger under Battery settings.",
                    color = palette.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        item(key = "spacer") { Spacer(Modifier.height(92.dp)) }
    }

    if (showRestoreConfirm) {
        ConfirmRestoreSheet(
            onDismiss = { showRestoreConfirm = false },
            onConfirm = onImportJson,
        )
    }

    if (showLoginSheet) {
        AetherLoginSheet(
            initialBaseUrl = state.auth.apiBaseUrl,
            onDismiss = { showLoginSheet = false },
            onSubmit = onSignIn,
        )
    }

    if (showClearAllSheet) {
        ConfirmClearAllSheet(
            onDismiss = { showClearAllSheet = false },
            onConfirm = onClearAllSoftDelete,
        )
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalLedgerPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = palette.text, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, color = palette.muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
            ),
        )
    }
}
