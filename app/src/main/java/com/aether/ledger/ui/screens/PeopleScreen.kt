package com.aether.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.ledger.core.money.Money
import com.aether.ledger.data.local.dao.CounterpartySummaryRow
import com.aether.ledger.ui.LedgerUiState
import com.aether.ledger.ui.components.AddPersonSheet
import com.aether.ledger.ui.components.HairlineDivider
import com.aether.ledger.ui.components.InitPersonBalanceSheet
import com.aether.ledger.ui.components.MoneyText
import com.aether.ledger.ui.components.QuickEntryMode
import com.aether.ledger.ui.theme.LocalLedgerPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeopleScreen(
    state: LedgerUiState,
    onAddPerson: (String, String?) -> Unit,
    onQuickAction: (QuickEntryMode, String) -> Unit,
    onInitOpeningBalance: (CounterpartySummaryRow, Boolean, Money, String?) -> Unit,
    onForgive: (CounterpartySummaryRow, Money) -> Unit,
    contentPadding: PaddingValues,
) {
    val palette = LocalLedgerPalette.current
    val currency = state.settings.defaultCurrency
    var showAddDialog by remember { mutableStateOf(false) }
    var initTargetPerson by remember { mutableStateOf<CounterpartySummaryRow?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
        contentPadding = contentPadding,
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("People & IOUs", color = palette.text, style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "Add person", tint = palette.accent)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SummaryBox("Owed to you", state.totalOwedToYou, currency, palette.lent, Modifier.weight(1f))
                SummaryBox("You owe", state.totalYouOwe, currency, palette.borrowed, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            HairlineDivider()
        }

        if (state.counterparties.isEmpty()) {
            item(key = "empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 32.dp),
                ) {
                    Text("No people added yet.", color = palette.text, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Add a friend, family member, or roommate to track lending, borrowing, and partial repayments.",
                        color = palette.muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else {
            items(state.counterparties, key = { it.id }) { person ->
                val net = Money(Math.addExact(person.receivableMinor, person.payableMinor))
                val statusLabel = when {
                    net.isPositive -> "Owes you"
                    net.isNegative -> "You owe"
                    else -> "Settled"
                }
                val accent = when {
                    net.isPositive -> palette.lent
                    net.isNegative -> palette.borrowed
                    else -> palette.inflow
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(person.displayName, color = palette.text, style = MaterialTheme.typography.titleMedium)
                            Text(statusLabel, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                        }
                        MoneyText(
                            money = net.absValue,
                            currencyCode = currency,
                            color = accent,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        TextButton(onClick = { onQuickAction(QuickEntryMode.LEND, person.id) }) {
                            Text("↗ Lend", color = palette.lent)
                        }
                        TextButton(onClick = { onQuickAction(QuickEntryMode.BORROW, person.id) }) {
                            Text("↙ Borrow", color = palette.borrowed)
                        }
                        TextButton(onClick = { initTargetPerson = person }) {
                            Text("≡ Set opening", color = palette.accent)
                        }
                        if (net.isPositive) {
                            TextButton(onClick = { onQuickAction(QuickEntryMode.REPAY_IN, person.id) }) {
                                Text("Repaid", color = palette.inflow)
                            }
                            TextButton(onClick = { onForgive(person, net) }) {
                                Text("Forgive", color = palette.muted)
                            }
                        } else if (net.isNegative) {
                            TextButton(onClick = { onQuickAction(QuickEntryMode.REPAY_OUT, person.id) }) {
                                Text("Pay back", color = palette.outflow)
                            }
                        }
                    }
                }
                HairlineDivider()
            }
        }
        item(key = "spacer") { Spacer(Modifier.height(92.dp)) }
    }

    if (showAddDialog) {
        AddPersonSheet(
            onDismiss = { showAddDialog = false },
            onAdd = { name, note -> onAddPerson(name, note) },
        )
    }

    initTargetPerson?.let { person ->
        InitPersonBalanceSheet(
            personName = person.displayName,
            currencyCode = currency,
            onDismiss = { initTargetPerson = null },
            onConfirm = { theyOweMe, amount, note ->
                onInitOpeningBalance(person, theyOweMe, amount, note)
            },
        )
    }
}

@Composable
private fun SummaryBox(
    label: String,
    money: Money,
    currency: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLedgerPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        Text(label, color = palette.muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        MoneyText(
            money = money,
            currencyCode = currency,
            color = color,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
    }
}
