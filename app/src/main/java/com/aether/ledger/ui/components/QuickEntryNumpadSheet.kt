package com.aether.ledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.ledger.core.money.Money
import com.aether.ledger.data.local.dao.AccountWithBalance
import com.aether.ledger.data.local.dao.CounterpartySummaryRow
import com.aether.ledger.domain.AccountType
import com.aether.ledger.domain.EntryType
import com.aether.ledger.domain.LedgerMath
import com.aether.ledger.ui.theme.LedgerFontFamilies
import com.aether.ledger.ui.theme.LocalLedgerPalette

enum class QuickEntryMode(val label: String, val entryType: EntryType) {
    EXPENSE("Spend", EntryType.EXPENSE),
    INCOME("Add", EntryType.INCOME),
    LEND("Lent", EntryType.LEND),
    BORROW("Borrowed", EntryType.BORROW),
    REPAY_IN("Repaid me", EntryType.REPAY_IN),
    REPAY_OUT("I repaid", EntryType.REPAY_OUT),
    REFUND("Refund", EntryType.REFUND),
}

data class QuickEntrySubmission(
    val mode: QuickEntryMode,
    val amount: Money,
    val targetAccountId: String?,
    val counterpartyId: String?,
    val myShare: Money = Money.ZERO,
    val note: String,
)

/**
 * Simplified, zero-scroll Quick Entry sheet tailored for one-handed use on Realme GT 7T.
 * All money routes automatically to the single unified "My Money" balance (no From/To pickers).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickEntryNumpadSheet(
    accounts: List<AccountWithBalance>,
    counterparties: List<CounterpartySummaryRow>,
    currencyCode: String,
    initialMode: QuickEntryMode = QuickEntryMode.EXPENSE,
    initialCounterpartyId: String? = null,
    onCreateTag: (String, (String) -> Unit) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
    onSubmit: (QuickEntrySubmission) -> Unit,
) {
    val palette = LocalLedgerPalette.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val expenseAccounts = remember(accounts) {
        accounts.filter { it.type == AccountType.EXPENSE.dbValue && it.subtype != "WRITEOFF" }
    }

    var mode by remember { mutableStateOf(initialMode) }
    var expr by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf(expenseAccounts.firstOrNull()?.id) }
    var selectedCounterpartyId by remember { mutableStateOf(initialCounterpartyId ?: counterparties.firstOrNull()?.id) }
    var showSplitShare by remember { mutableStateOf(false) }
    var showCreateTag by remember { mutableStateOf(false) }
    var myShareText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val evaluated = remember(expr) { LedgerMath.evaluateNumpadExpression(expr) }
    val needsCounterparty = mode in setOf(
        QuickEntryMode.LEND,
        QuickEntryMode.BORROW,
        QuickEntryMode.REPAY_IN,
        QuickEntryMode.REPAY_OUT,
    )
    val needsCategory = mode in setOf(QuickEntryMode.EXPENSE, QuickEntryMode.REFUND) ||
        (mode == QuickEntryMode.LEND && showSplitShare)

    val primaryModes = listOf(QuickEntryMode.EXPENSE, QuickEntryMode.INCOME, QuickEntryMode.LEND, QuickEntryMode.BORROW)
    val secondaryModes = listOf(QuickEntryMode.REPAY_IN, QuickEntryMode.REPAY_OUT, QuickEntryMode.REFUND)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        contentColor = palette.text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Row 1: Primary modes — all visible, zero horizontal scroll
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                primaryModes.forEach { m ->
                    ModePill(
                        label = "${m.entryType.glyph} ${m.label}",
                        selected = mode == m,
                        compact = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            mode = m
                            errorMsg = null
                        },
                    )
                }
            }

            // Row 2: Secondary modes — all visible, zero horizontal scroll
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                secondaryModes.forEach { m ->
                    ModePill(
                        label = m.label,
                        selected = mode == m,
                        compact = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            mode = m
                            errorMsg = null
                        },
                    )
                }
            }

            // Live expression + evaluated total readout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surfaceWell)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (expr.isEmpty()) "0" else if (expr.length > 18) "…${expr.takeLast(18)}" else expr,
                    color = palette.text,
                    fontFamily = LedgerFontFamilies.Mono,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.weight(1f),
                )
                if (expr.contains("+") || expr.contains("-")) {
                    Text(
                        text = evaluated?.let { "= ${it.format(currencyCode)}" } ?: "",
                        color = palette.accent,
                        fontFamily = LedgerFontFamilies.Mono,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    Text(
                        text = Money.symbolFor(currencyCode),
                        color = palette.muted,
                        fontFamily = LedgerFontFamilies.Mono,
                        fontSize = 18.sp,
                    )
                }
            }

            // Person selector (only for lending / borrowing / repayments)
            if (needsCounterparty) {
                if (counterparties.isEmpty()) {
                    Text(
                        text = "Add a person in the People tab first to log lending or borrowing.",
                        color = palette.borrowed,
                        fontSize = 13.sp,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        counterparties.forEach { cp ->
                            SelectorChip(
                                label = cp.displayName,
                                selected = cp.id == selectedCounterpartyId,
                                onClick = { selectedCounterpartyId = cp.id },
                            )
                        }
                        if (mode == QuickEntryMode.LEND) {
                            SelectorChip(
                                label = if (showSplitShare) "− Hide split" else "+ Split my share",
                                selected = showSplitShare,
                                onClick = {
                                    showSplitShare = !showSplitShare
                                    if (!showSplitShare) myShareText = ""
                                },
                            )
                        }
                    }
                }
            }

            // Compact wrapping Category pills (zero horizontal scroll)
            if (needsCategory) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    expenseAccounts.forEach { cat ->
                        SelectorChip(
                            label = cat.name,
                            selected = cat.id == selectedCategoryId,
                            onClick = { selectedCategoryId = cat.id },
                        )
                    }
                    SelectorChip(
                        label = "+ Tag",
                        selected = false,
                        onClick = { showCreateTag = true },
                    )
                }
            }

            // Optional note (+ optional split share field only when toggled on)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("Note (optional)", fontSize = 13.sp, color = palette.muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedContainerColor = palette.surfaceWell,
                        unfocusedContainerColor = palette.surfaceWell,
                        focusedTextColor = palette.text,
                        unfocusedTextColor = palette.text,
                    ),
                )
                if (mode == QuickEntryMode.LEND && showSplitShare) {
                    OutlinedTextField(
                        value = myShareText,
                        onValueChange = { myShareText = it },
                        placeholder = { Text("My share", fontSize = 13.sp, color = palette.muted) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.55f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border,
                            focusedContainerColor = palette.surfaceWell,
                            unfocusedContainerColor = palette.surfaceWell,
                            focusedTextColor = palette.text,
                            unfocusedTextColor = palette.text,
                        ),
                    )
                }
            }

            if (errorMsg != null) {
                Text(text = errorMsg!!, color = palette.outflow, fontSize = 12.sp)
            }

            // Bottom-zone 4x4 tactile calculator numpad
            val keys = listOf(
                listOf("7", "8", "9", "+"),
                listOf("4", "5", "6", "-"),
                listOf("1", "2", "3", "⌫"),
                listOf(".", "0", "00", "CLR"),
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                keys.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        row.forEach { key ->
                            val isOp = key in setOf("+", "-", "⌫", "CLR")
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isOp) palette.surfaceElevated else palette.surfaceWell)
                                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        errorMsg = null
                                        expr = when (key) {
                                            "⌫" -> expr.dropLast(1)
                                            "CLR" -> ""
                                            else -> if (expr.length < 24) expr + key else expr
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = key,
                                    color = if (isOp) palette.accent else palette.text,
                                    fontFamily = LedgerFontFamilies.Mono,
                                    fontSize = if (key == "CLR") 12.sp else 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            Button(
                onClick = {
                    val amount = evaluated
                    when {
                        amount == null || !amount.isPositive -> errorMsg = "Enter a valid amount greater than zero."
                        needsCounterparty && selectedCounterpartyId == null -> errorMsg = "Add or pick a person first."
                        else -> {
                            val myShare = if (mode == QuickEntryMode.LEND && showSplitShare && myShareText.isNotBlank()) {
                                Money.parseToMinorUnits(myShareText) ?: Money.ZERO
                            } else Money.ZERO
                            val targetId = when (mode) {
                                QuickEntryMode.EXPENSE, QuickEntryMode.REFUND -> selectedCategoryId
                                QuickEntryMode.LEND -> if (myShare.isPositive) selectedCategoryId else null
                                else -> null
                            }
                            onSubmit(
                                QuickEntrySubmission(
                                    mode = mode,
                                    amount = amount,
                                    targetAccountId = targetId,
                                    counterpartyId = if (needsCounterparty) selectedCounterpartyId else null,
                                    myShare = myShare,
                                    note = note,
                                )
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ),
            ) {
                val verb = when (mode) {
                    QuickEntryMode.INCOME -> "Add"
                    else -> "Save"
                }
                Text(
                    text = evaluated?.takeIf { it.isPositive }?.let { "$verb ${it.format(currencyCode)}" } ?: "$verb entry",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    if (showCreateTag) {
        CreateTagSheet(
            onDismiss = { showCreateTag = false },
            onCreate = { name ->
                onCreateTag(name) { newTagId ->
                    selectedCategoryId = newTagId
                }
            },
        )
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLedgerPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.accent else palette.surfaceElevated)
            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = if (compact) 7.dp else 9.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) palette.onAccent else palette.textSecondary,
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun SelectorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalLedgerPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.16f) else palette.surfaceWell)
            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            color = if (selected) palette.accent else palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
