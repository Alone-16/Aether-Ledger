package com.aether.ledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.ledger.core.money.Money
import com.aether.ledger.ui.theme.LocalLedgerPalette
import java.time.LocalDate

@Composable
fun LedgerTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val palette = LocalLedgerPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 13.sp) },
        placeholder = placeholder?.let { p -> { Text(p, fontSize = 13.sp, color = palette.muted) } },
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.border,
            focusedContainerColor = palette.surfaceWell,
            unfocusedContainerColor = palette.surfaceWell,
            focusedLabelColor = palette.accent,
            unfocusedLabelColor = palette.muted,
            focusedTextColor = palette.text,
            unfocusedTextColor = palette.text,
            cursorColor = palette.accent,
        ),
    )
}

@Composable
fun LedgerSheetContainer(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val palette = LocalLedgerPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = palette.text, style = MaterialTheme.typography.headlineSmall)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            content()
        }
    }
}

@Composable
fun AddPersonSheet(
    onDismiss: () -> Unit,
    onAdd: (name: String, note: String?) -> Unit,
) {
    val palette = LocalLedgerPalette.current
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    LedgerSheetContainer(
        title = "Add person",
        subtitle = "Track money lent, borrowed, and partial repayments.",
        onDismiss = onDismiss,
    ) {
        LedgerTextField(
            value = name,
            onValueChange = { name = it },
            label = "Name",
            placeholder = "e.g. Arjun, Mom, Roommate",
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
        )
        LedgerTextField(
            value = note,
            onValueChange = { note = it },
            label = "Note (optional)",
            placeholder = "e.g. Hostel, College friend",
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        )
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                onAdd(name.trim(), note.trim().ifBlank { null })
                onDismiss()
            },
            enabled = name.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.surfaceElevated,
                disabledContentColor = palette.muted,
            ),
        ) {
            Text("Add person", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun NewGoalSheet(
    currencyCode: String,
    onDismiss: () -> Unit,
    onCreate: (title: String, target: Money, targetEpochDay: Long?) -> Unit,
) {
    val palette = LocalLedgerPalette.current
    var title by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }
    var daysText by remember { mutableStateOf("") }
    val parsedTarget = Money.parseToMinorUnits(targetText)

    LedgerSheetContainer(
        title = "New savings goal",
        subtitle = "Track progress toward something you want to buy.",
        onDismiss = onDismiss,
    ) {
        LedgerTextField(
            value = title,
            onValueChange = { title = it },
            label = "What do you want to buy?",
            placeholder = "e.g. Headphones, Monitor, Trip",
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
        )
        LedgerTextField(
            value = targetText,
            onValueChange = { targetText = it },
            label = "Target amount (${Money.symbolFor(currencyCode)} $currencyCode)",
            placeholder = "e.g. 5000",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        )
        LedgerTextField(
            value = daysText,
            onValueChange = { daysText = it },
            label = "Target in days (optional)",
            placeholder = "e.g. 60",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        )
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                val days = daysText.toLongOrNull()?.takeIf { it > 0L }
                val epochDay = days?.let { LocalDate.now().plusDays(it).toEpochDay() }
                onCreate(title.trim(), parsedTarget!!, epochDay)
                onDismiss()
            },
            enabled = title.isNotBlank() && parsedTarget != null && parsedTarget.isPositive,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.surfaceElevated,
                disabledContentColor = palette.muted,
            ),
        ) {
            Text("Create goal", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun GoalAllocateSheet(
    goalTitle: String,
    currencyCode: String,
    releaseMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (delta: Money, note: String?) -> Unit,
) {
    val palette = LocalLedgerPalette.current
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val parsed = Money.parseToMinorUnits(amountText)

    LedgerSheetContainer(
        title = if (releaseMode) "Release from $goalTitle" else "Reserve for $goalTitle",
        subtitle = if (releaseMode) "Move earmarked money back into Safe to Spend." else "Set aside part of your balance toward this goal.",
        onDismiss = onDismiss,
    ) {
        LedgerTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = "Amount (${Money.symbolFor(currencyCode)})",
            placeholder = "e.g. 500",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        )
        LedgerTextField(
            value = note,
            onValueChange = { note = it },
            label = "Note (optional)",
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        )
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                val delta = if (releaseMode) -parsed!! else parsed!!
                onConfirm(delta, note.trim().ifBlank { null })
                onDismiss()
            },
            enabled = parsed != null && parsed.isPositive,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.surfaceElevated,
                disabledContentColor = palette.muted,
            ),
        ) {
            Text(if (releaseMode) "Release money" else "Reserve money", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun ConfirmRestoreSheet(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val palette = LocalLedgerPalette.current
    LedgerSheetContainer(
        title = "Restore backup?",
        subtitle = "Emergency local recovery replaces current phone entries with the selected JSON backup. Routine deletions are restricted to Admin on the web dashboard.",
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.gold, contentColor = palette.onAccent),
            ) {
                Text("Choose JSON backup", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp)),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Cancel", color = palette.textSecondary)
            }
        }
    }
}

@Composable
fun CreateTagSheet(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    val palette = LocalLedgerPalette.current
    var tagName by remember { mutableStateOf("") }
    LedgerSheetContainer(
        title = "Create tag",
        subtitle = "Group spending under custom tags like Games, Chai, or Gym.",
        onDismiss = onDismiss,
    ) {
        LedgerTextField(
            value = tagName,
            onValueChange = { tagName = it },
            label = "Tag name",
            placeholder = "e.g. Games, Subscriptions, Hostel",
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
            ),
        )
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                onCreate(tagName.trim())
                onDismiss()
            },
            enabled = tagName.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.surfaceElevated,
                disabledContentColor = palette.muted,
            ),
        ) {
            Text("Add tag", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun AetherLoginSheet(
    initialBaseUrl: String,
    onDismiss: () -> Unit,
    onSubmit: (baseUrl: String, email: String, password: String, onDone: (Result<Unit>) -> Unit) -> Unit,
) {
    val palette = LocalLedgerPalette.current
    val resolvedUrl = initialBaseUrl.ifBlank { com.aether.ledger.data.auth.AuthState.DEFAULT_API_BASE_URL }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LedgerSheetContainer(
        title = "Sign in to Aether",
        subtitle = "Uses your existing Aether Codex account for live sync & offline diff upload.",
        onDismiss = onDismiss,
    ) {
        LedgerTextField(
            value = email,
            onValueChange = { email = it },
            label = "Email",
            placeholder = "you@example.com",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password", fontSize = 13.sp) },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            shape = RoundedCornerShape(14.dp),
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
                cursorColor = palette.accent,
            ),
        )
        if (errorMsg != null) {
            Text(errorMsg!!, color = palette.outflow, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                busy = true
                errorMsg = null
                onSubmit(resolvedUrl, email.trim(), password) { res ->
                    busy = false
                    res.onSuccess { onDismiss() }
                        .onFailure { errorMsg = it.message ?: "Sign in failed" }
                }
            },
            enabled = !busy && email.contains("@") && password.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.surfaceElevated,
                disabledContentColor = palette.muted,
            ),
        ) {
            Text(if (busy) "Signing in…" else "Sign in & sync", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun ConfirmClearAllSheet(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val palette = LocalLedgerPalette.current
    LedgerSheetContainer(
        title = "Clear all app data?",
        subtitle = "Everything disappears from this phone right away, while every record is kept safely in your cloud database marked as deleted for Admin review or recovery.",
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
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
                Text("Clear app data (keep in cloud)", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp)),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Cancel", color = palette.textSecondary)
            }
        }
    }
}

@Composable
fun InitPersonBalanceSheet(
    personName: String,
    currencyCode: String,
    onDismiss: () -> Unit,
    onConfirm: (theyOweMe: Boolean, amount: Money, note: String?) -> Unit,
) {
    val palette = LocalLedgerPalette.current
    var theyOweMe by remember { mutableStateOf(true) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val parsed = Money.parseToMinorUnits(amountText)

    LedgerSheetContainer(
        title = "Opening balance · $personName",
        subtitle = "Initialises a past Lend or Borrow without changing your current My Money balance.",
        onDismiss = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(true to "↗ They owe me", false to "↙ I owe them").forEach { (isLent, label) ->
                val selected = theyOweMe == isLent
                val tint = if (isLent) palette.lent else palette.borrowed
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) tint.copy(alpha = 0.16f) else palette.surfaceWell)
                        .border(1.dp, if (selected) tint else palette.border, RoundedCornerShape(12.dp))
                        .clickable { theyOweMe = isLent }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) tint else palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
        LedgerTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = "Amount (${Money.symbolFor(currencyCode)})",
            placeholder = "e.g. 500",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        )
        LedgerTextField(
            value = note,
            onValueChange = { note = it },
            label = "Note (optional)",
            placeholder = if (theyOweMe) "e.g. Past dinner split" else "e.g. Borrowed earlier",
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        )
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                onConfirm(theyOweMe, parsed!!, note.trim().ifBlank { null })
                onDismiss()
            },
            enabled = parsed != null && parsed.isPositive,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.surfaceElevated,
                disabledContentColor = palette.muted,
            ),
        ) {
            val cta = parsed?.takeIf { it.isPositive }?.let {
                if (theyOweMe) "Set ${it.format(currencyCode)} owed to you"
                else "Set ${it.format(currencyCode)} you owe"
            } ?: "Save opening balance"
            Text(cta, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
