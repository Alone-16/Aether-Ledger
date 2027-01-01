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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.ledger.core.money.Money
import com.aether.ledger.domain.LedgerMath
import com.aether.ledger.ui.LedgerUiState
import com.aether.ledger.ui.components.GoalSegmentedBar
import com.aether.ledger.ui.components.HairlineDivider
import com.aether.ledger.ui.components.MoneyText
import com.aether.ledger.ui.components.TransactionRow
import com.aether.ledger.ui.theme.LocalLedgerPalette

@Composable
fun HomeScreen(
    state: LedgerUiState,
    onTogglePrivacy: () -> Unit,
    onOpenLedger: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenPeople: () -> Unit,
    onEntryClick: (String) -> Unit,
    contentPadding: PaddingValues,
) {
    val palette = LocalLedgerPalette.current
    val currency = state.settings.defaultCurrency
    val activeGoals = state.goals.filter { it.status == "ACTIVE" || it.status == "REACHED" }
    val recent = state.recentEntries.take(8)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
        contentPadding = contentPadding,
    ) {
        // Compact top bar with Privacy Mask toggle
        item(key = "topbar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Aether Ledger",
                    color = palette.text,
                    style = MaterialTheme.typography.headlineSmall,
                )
                IconButton(onClick = onTogglePrivacy) {
                    Icon(
                        imageVector = if (state.settings.privacyBlurEnabled) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (state.settings.privacyBlurEnabled) "Show amounts" else "Hide amounts",
                        tint = if (state.settings.privacyBlurEnabled) palette.accent else palette.muted,
                    )
                }
            }
        }

        // Single visual centerpiece: Safe-to-Spend & Net Position
        item(key = "hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    text = "Safe to spend",
                    color = palette.muted,
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.height(4.dp))
                MoneyText(
                    money = state.safeToSpend,
                    currencyCode = currency,
                    exact = true,
                    color = if (state.safeToSpend.isNegative) palette.outflow else palette.text,
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 38.sp),
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PositionStat("You have", state.totalAssets, currency, palette.text, Modifier.weight(1f))
                    PositionStat("Goal reserve", -state.reservedInGoals, currency, palette.goal, Modifier.weight(1f), onOpenGoals)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PositionStat("Owed to you", state.totalOwedToYou, currency, palette.lent, Modifier.weight(1f), onOpenPeople)
                    PositionStat("You owe", -state.totalYouOwe, currency, palette.borrowed, Modifier.weight(1f), onOpenPeople)
                }
            }
            HairlineDivider()
        }

        // Active savings goals preview
        if (activeGoals.isNotEmpty()) {
            item(key = "goals_header") {
                SectionHeader("Savings goals", "See all", onOpenGoals)
            }
            items(activeGoals.take(2), key = { "goal_${it.id}" }) { goal ->
                val saved = Money(goal.savedMinor)
                val target = Money(goal.targetMinor)
                val pct = LedgerMath.progressPercent(saved, target)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenGoals)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(goal.title, color = palette.text, style = MaterialTheme.typography.titleMedium)
                        Text("$pct%", color = palette.goal, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(6.dp))
                    GoalSegmentedBar(percent = pct, accentColor = palette.goal)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MoneyText(saved, currencyCode = goal.currencyCode, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                        MoneyText(target, currencyCode = goal.currencyCode, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item(key = "goals_divider") { HairlineDivider() }
        }

        // Recent activity stream
        item(key = "recent_header") {
            SectionHeader("Recent activity", "Full history", onOpenLedger)
        }
        if (recent.isEmpty()) {
            item(key = "empty_recent") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text("Your ledger is empty.", color = palette.text, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tap + below to record your first spend, income, loan, or opening balance.",
                        color = palette.muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else {
            items(recent, key = { it.id }, contentType = { "tx" }) { row ->
                TransactionRow(row = row, onClick = { onEntryClick(row.id) })
                HairlineDivider(Modifier.padding(start = 68.dp))
            }
        }
        item(key = "bottom_spacer") { Spacer(Modifier.height(92.dp)) }
    }
}

@Composable
private fun PositionStat(
    label: String,
    money: Money,
    currencyCode: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalLedgerPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, color = palette.muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(2.dp))
        MoneyText(
            money = money,
            currencyCode = currencyCode,
            color = accent,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
private fun SectionHeader(title: String, actionLabel: String, onAction: () -> Unit) {
    val palette = LocalLedgerPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = palette.text, style = MaterialTheme.typography.titleMedium)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(actionLabel, color = palette.accent, style = MaterialTheme.typography.labelLarge)
        }
    }
}
