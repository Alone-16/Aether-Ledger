package com.aether.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import com.aether.ledger.data.local.dao.JournalEntryRow
import com.aether.ledger.domain.DateRangeFilter
import com.aether.ledger.domain.EntryType
import com.aether.ledger.domain.LedgerFilterSpec
import com.aether.ledger.domain.QuickFilterGroup
import com.aether.ledger.ui.LedgerUiState
import com.aether.ledger.ui.components.HairlineDivider
import com.aether.ledger.ui.components.LedgerSheetContainer
import com.aether.ledger.ui.components.MoneyText
import com.aether.ledger.ui.components.TransactionRow
import com.aether.ledger.ui.theme.LocalLedgerPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val detailDateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LedgerScreen(
    state: LedgerUiState,
    onUpdateNote: (String, String) -> Unit,
    onReverseEntry: (String) -> Unit,
    contentPadding: PaddingValues,
) {
    val palette = LocalLedgerPalette.current
    var filter by remember { mutableStateOf(LedgerFilterSpec()) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var inspectedEntry by remember { mutableStateOf<JournalEntryRow?>(null) }

    val filtered = remember(state.recentEntries, filter) {
        state.recentEntries.filter { row ->
            filter.matches(
                entryType = EntryType.fromDb(row.entryType),
                note = row.note,
                counterpartyId = row.counterpartyId,
                counterpartyName = row.counterpartyName,
                occurredAtMs = row.occurredAt,
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
        contentPadding = contentPadding,
    ) {
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Transaction history", color = palette.text, style = MaterialTheme.typography.headlineSmall)
                    val activeCount = filter.activeSheetFilterCount
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (activeCount > 0) palette.accent.copy(alpha = 0.16f) else palette.surface)
                            .border(1.dp, if (activeCount > 0) palette.accent else palette.border, RoundedCornerShape(10.dp))
                            .clickable { showFilterSheet = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Rounded.FilterList,
                            contentDescription = "Open filters",
                            tint = if (activeCount > 0) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (activeCount > 0) "Filter ($activeCount)" else "Filter",
                            color = if (activeCount > 0) palette.accent else palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { filter = filter.copy(query = it) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.muted) },
                    trailingIcon = {
                        if (filter.query.isNotEmpty()) {
                            IconButton(onClick = { filter = filter.copy(query = "") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = palette.muted)
                            }
                        }
                    },
                    placeholder = { Text("Search note, person, or type", color = palette.muted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedContainerColor = palette.surfaceWell,
                        unfocusedContainerColor = palette.surfaceWell,
                        focusedTextColor = palette.text,
                        unfocusedTextColor = palette.text,
                    ),
                )

                // Zero-scroll 4-way quick filter bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QuickFilterGroup.entries.forEach { group ->
                        val selected = filter.selectedTypes.isEmpty() && filter.quickGroup == group
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.accent else palette.surface)
                                .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(10.dp))
                                .clickable {
                                    filter = filter.copy(quickGroup = group, selectedTypes = emptySet())
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = group.label,
                                color = if (selected) palette.onAccent else palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
            HairlineDivider()
        }

        if (filtered.isEmpty()) {
            item(key = "empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "No transactions match this filter.",
                        color = palette.text,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (filter.activeSheetFilterCount > 0 || filter.quickGroup != QuickFilterGroup.ALL || filter.query.isNotBlank()) {
                        Text(
                            "Clear filters",
                            color = palette.accent,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clickable { filter = LedgerFilterSpec() },
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }, contentType = { "tx" }) { row ->
                TransactionRow(row = row, onClick = { inspectedEntry = row })
                HairlineDivider(Modifier.padding(start = 68.dp))
            }
        }
        item(key = "spacer") { Spacer(Modifier.height(92.dp)) }
    }

    // Accessible wrapping Filter Bottom Sheet (zero sideways scrolling)
    if (showFilterSheet) {
        var draftTypes by remember { mutableStateOf(filter.selectedTypes) }
        var draftPersonId by remember { mutableStateOf(filter.counterpartyId) }
        var draftDateRange by remember { mutableStateOf(filter.dateRange) }

        val visibleTypes = remember {
            EntryType.entries.filter { it != EntryType.TRANSFER }
        }

        LedgerSheetContainer(
            title = "Filter history",
            subtitle = "Combine transaction types, person, and date range.",
            onDismiss = { showFilterSheet = false },
        ) {
            Text("Transaction type", color = palette.muted, style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                visibleTypes.forEach { t ->
                    val selected = t in draftTypes
                    SheetFilterChip("${t.glyph} ${t.label}", selected) {
                        draftTypes = if (selected) draftTypes - t else draftTypes + t
                    }
                }
            }

            if (state.counterparties.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("Person", color = palette.muted, style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SheetFilterChip("Anyone", draftPersonId == null) { draftPersonId = null }
                    state.counterparties.forEach { cp ->
                        SheetFilterChip(cp.displayName, draftPersonId == cp.id) {
                            draftPersonId = if (draftPersonId == cp.id) null else cp.id
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text("Date range", color = palette.muted, style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DateRangeFilter.entries.forEach { range ->
                    SheetFilterChip(range.label, draftDateRange == range) { draftDateRange = range }
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        draftTypes = emptySet()
                        draftPersonId = null
                        draftDateRange = DateRangeFilter.ALL_TIME
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Clear", color = palette.textSecondary)
                }
                Button(
                    onClick = {
                        filter = filter.copy(
                            selectedTypes = draftTypes,
                            counterpartyId = draftPersonId,
                            dateRange = draftDateRange,
                            quickGroup = if (draftTypes.isNotEmpty()) QuickFilterGroup.ALL else filter.quickGroup,
                        )
                        showFilterSheet = false
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Text("Apply filters", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // Design-matched Entry Details Bottom Sheet (Reverse only — hard deletion restricted to Web Admin)
    inspectedEntry?.let { row ->
        val entryType = EntryType.fromDb(row.entryType)
        val canReverse = row.isReversed == 0 && row.reversesEntryId == null
        val timestamp = Instant.ofEpochMilli(row.occurredAt)
            .atZone(ZoneId.systemDefault())
            .format(detailDateFormatter)
        var editNote by remember(row.id) { mutableStateOf(row.note) }

        LedgerSheetContainer(
            title = "${entryType.glyph} ${entryType.label}",
            subtitle = timestamp,
            onDismiss = { inspectedEntry = null },
        ) {
            MoneyText(
                money = Money(row.headlineMinor),
                currencyCode = row.currencyCode,
                exact = true,
                color = palette.text,
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp),
                strikethrough = row.isReversed == 1,
            )
            if (!row.counterpartyName.isNullOrBlank()) {
                DetailLine("Person", row.counterpartyName)
            }
            OutlinedTextField(
                value = editNote,
                onValueChange = { editNote = it },
                label = { Text("Description / note", fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border,
                    focusedContainerColor = palette.surfaceWell,
                    unfocusedContainerColor = palette.surfaceWell,
                    focusedLabelColor = palette.accent,
                    unfocusedLabelColor = palette.muted,
                    focusedTextColor = palette.text,
                    unfocusedTextColor = palette.text,
                ),
            )
            Button(
                onClick = {
                    onUpdateNote(row.id, editNote)
                    inspectedEntry = null
                },
                enabled = editNote.trim() != row.note.trim(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                    disabledContainerColor = palette.surfaceElevated,
                    disabledContentColor = palette.muted,
                ),
            ) {
                Text("Save description", fontWeight = FontWeight.SemiBold)
            }

            if (row.isReversed == 1) {
                Text("This entry has already been reversed.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
            } else if (row.reversesEntryId != null) {
                Text("This is a compensating reversal entry.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surfaceWell)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(12.dp),
            ) {
                Text(
                    text = "Amounts are immutable and permanent deletion is Admin-only on the web dashboard. You can edit the description anytime or reverse the entry.",
                    color = palette.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (canReverse) {
                Button(
                    onClick = {
                        onReverseEntry(row.id)
                        inspectedEntry = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.outflow.copy(alpha = 0.16f),
                        contentColor = palette.outflow,
                    ),
                ) {
                    Text("Reverse entry", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SheetFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalLedgerPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) palette.accent else palette.surfaceWell)
            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            color = if (selected) palette.onAccent else palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val palette = LocalLedgerPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = palette.muted, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = palette.text, style = MaterialTheme.typography.bodyMedium)
    }
}
