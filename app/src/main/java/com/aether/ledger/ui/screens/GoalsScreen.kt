package com.aether.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.ledger.core.money.Money
import com.aether.ledger.data.local.dao.GoalWithSavedRow
import com.aether.ledger.domain.AccountType
import com.aether.ledger.domain.LedgerMath
import com.aether.ledger.ui.LedgerUiState
import com.aether.ledger.ui.components.GoalAllocateSheet
import com.aether.ledger.ui.components.GoalSegmentedBar
import com.aether.ledger.ui.components.HairlineDivider
import com.aether.ledger.ui.components.MoneyText
import com.aether.ledger.ui.components.NewGoalSheet
import com.aether.ledger.ui.theme.LocalLedgerPalette
import java.time.LocalDate

@Composable
fun GoalsScreen(
    state: LedgerUiState,
    onAddGoal: (String, Money, Long?) -> Unit,
    onAllocate: (String, String, Money, String?) -> Unit,
    onMarkPurchased: (String, String, String, Money) -> Unit,
    contentPadding: PaddingValues,
) {
    val palette = LocalLedgerPalette.current
    val assetAccounts = state.accounts.filter { it.type == AccountType.ASSET.dbValue }
    val expenseAccounts = state.accounts.filter { it.type == AccountType.EXPENSE.dbValue && it.subtype != "WRITEOFF" }
    var showCreate by remember { mutableStateOf(false) }
    var allocateGoal by remember { mutableStateOf<GoalWithSavedRow?>(null) }
    var allocateNegative by remember { mutableStateOf(false) }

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
                Text("Savings goals", color = palette.text, style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = { showCreate = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add goal", tint = palette.accent)
                }
            }
            Text(
                text = "Goals earmark cash virtually so your bank balance stays exact and Safe to Spend reflects what is truly free.",
                color = palette.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            HairlineDivider()
        }

        if (state.goals.isEmpty()) {
            item(key = "empty") {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 32.dp)) {
                    Text("No goals yet.", color = palette.text, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text("Add something you want to buy and track your progress toward it.", color = palette.muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            items(state.goals, key = { it.id }) { goal ->
                val saved = Money(goal.savedMinor)
                val target = Money(goal.targetMinor)
                val remaining = (target - saved).let { if (it.isPositive) it else Money.ZERO }
                val pct = LedgerMath.progressPercent(saved, target)
                val isPurchased = goal.status == "PURCHASED"
                val dailyPace = goal.targetDateEpochDay?.let {
                    LedgerMath.requiredPerDay(saved, target, LocalDate.now(), LocalDate.ofEpochDay(it))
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
                            Text(goal.title, color = palette.text, style = MaterialTheme.typography.titleMedium)
                            val subtitle = when (goal.status) {
                                "PURCHASED" -> "Purchased"
                                "REACHED" -> "Target reached"
                                else -> "Remaining ${remaining.format(goal.currencyCode)}" +
                                    (dailyPace?.let { "  (${it.format(goal.currencyCode)}/day)" } ?: "")
                            }
                            Text(subtitle, color = if (goal.status == "REACHED") palette.inflow else palette.muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            text = if (isPurchased) "Done" else "$pct%",
                            color = if (isPurchased) palette.inflow else palette.goal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    GoalSegmentedBar(
                        percent = if (isPurchased) 100 else pct,
                        accentColor = if (isPurchased) palette.inflow else palette.goal,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MoneyText(saved, currencyCode = goal.currencyCode, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                        MoneyText(target, currencyCode = goal.currencyCode, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    if (!isPurchased) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                allocateNegative = false
                                allocateGoal = goal
                            }) { Text("+ Reserve", color = palette.accent) }
                            if (saved.isPositive) {
                                TextButton(onClick = {
                                    allocateNegative = true
                                    allocateGoal = goal
                                }) { Text("Release", color = palette.muted) }
                            }
                            val defaultAsset = assetAccounts.firstOrNull()
                            val defaultExpense = expenseAccounts.firstOrNull()
                            if (defaultAsset != null && defaultExpense != null) {
                                TextButton(onClick = {
                                    onMarkPurchased(goal.id, defaultAsset.id, defaultExpense.id, target)
                                }) { Text("Mark bought", color = palette.gold) }
                            }
                        }
                    }
                }
                HairlineDivider()
            }
        }
        item(key = "spacer") { Spacer(Modifier.height(92.dp)) }
    }

    if (showCreate) {
        NewGoalSheet(
            currencyCode = state.settings.defaultCurrency,
            onDismiss = { showCreate = false },
            onCreate = onAddGoal,
        )
    }

    allocateGoal?.let { goal ->
        val defaultAsset = assetAccounts.firstOrNull()
        GoalAllocateSheet(
            goalTitle = goal.title,
            currencyCode = goal.currencyCode,
            releaseMode = allocateNegative,
            onDismiss = { allocateGoal = null },
            onConfirm = { delta, note ->
                if (defaultAsset != null) {
                    onAllocate(goal.id, defaultAsset.id, delta, note)
                }
            },
        )
    }
}
