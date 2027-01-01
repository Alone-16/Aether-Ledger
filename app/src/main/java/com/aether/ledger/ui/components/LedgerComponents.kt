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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.ledger.core.money.Money
import com.aether.ledger.data.local.dao.JournalEntryRow
import com.aether.ledger.domain.EntryType
import com.aether.ledger.ui.theme.LedgerFontFamilies
import com.aether.ledger.ui.theme.LedgerPalette
import com.aether.ledger.ui.theme.LocalLedgerPalette
import com.aether.ledger.ui.theme.LocalPrivacyMask
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val entryDateFormatter = DateTimeFormatter.ofPattern("dd MMM")

/**
 * Tabular monetary readout that respects Privacy Mask without expensive blur layers
 * on scrolling 120Hz lists.
 */
@Composable
fun MoneyText(
    money: Money,
    modifier: Modifier = Modifier,
    currencyCode: String = Money.DEFAULT_CURRENCY,
    showPlus: Boolean = false,
    exact: Boolean = false,
    color: Color = LocalLedgerPalette.current.text,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    strikethrough: Boolean = false,
) {
    val masked = LocalPrivacyMask.current
    val text = if (masked) {
        "${Money.symbolFor(currencyCode)}••••"
    } else if (exact) {
        money.formatExact(currencyCode, showPlus)
    } else {
        money.format(currencyCode, showPlus)
    }
    Text(
        text = text,
        color = color,
        style = style.copy(
            fontFamily = if (style.fontSize >= 28.sp) LedgerFontFamilies.Display else LedgerFontFamilies.Mono,
            fontFeatureSettings = "tnum",
            textDecoration = if (strikethrough) TextDecoration.LineThrough else null,
        ),
        maxLines = 1,
        modifier = modifier.semantics {
            contentDescription = if (masked) "Amount hidden" else text
        },
    )
}

fun entryVisuals(entryType: EntryType, palette: LedgerPalette): Pair<ImageVector, Color> = when (entryType) {
    EntryType.EXPENSE -> Icons.Rounded.ArrowUpward to palette.outflow
    EntryType.INCOME -> Icons.Rounded.ArrowDownward to palette.inflow
    EntryType.TRANSFER -> Icons.Rounded.SwapHoriz to palette.transfer
    EntryType.LEND -> Icons.AutoMirrored.Rounded.CallMade to palette.lent
    EntryType.BORROW -> Icons.AutoMirrored.Rounded.CallReceived to palette.borrowed
    EntryType.REPAY_IN -> Icons.AutoMirrored.Rounded.CallReceived to palette.inflow
    EntryType.REPAY_OUT -> Icons.AutoMirrored.Rounded.CallMade to palette.outflow
    EntryType.REFUND -> Icons.Rounded.ArrowDownward to palette.inflow
    EntryType.FORGIVE -> Icons.Rounded.Block to palette.muted
    EntryType.OPENING -> Icons.Rounded.Tune to palette.muted
    EntryType.ADJUSTMENT -> Icons.Rounded.Tune to palette.transfer
    EntryType.REVERSAL -> Icons.Rounded.Replay to palette.muted
    EntryType.GOAL_BUY -> Icons.Rounded.TrackChanges to palette.goal
}

@Composable
fun TransactionRow(
    row: JournalEntryRow,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLedgerPalette.current
    val entryType = EntryType.fromDb(row.entryType)
    val (icon, tint) = entryVisuals(entryType, palette)
    val dateText = Instant.ofEpochMilli(row.occurredAt)
        .atZone(ZoneId.systemDefault())
        .format(entryDateFormatter)

    val signedAmount = when (entryType) {
        EntryType.EXPENSE, EntryType.REPAY_OUT, EntryType.GOAL_BUY -> Money(-row.headlineMinor)
        EntryType.INCOME, EntryType.REPAY_IN, EntryType.REFUND, EntryType.BORROW -> Money(row.headlineMinor)
        else -> Money(row.headlineMinor)
    }
    val showPlus = entryType in setOf(EntryType.INCOME, EntryType.REPAY_IN, EntryType.REFUND, EntryType.BORROW)
    val isReversed = row.isReversed == 1

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = entryType.label,
                tint = if (isReversed) palette.muted else tint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            val title = row.note.ifBlank {
                if (row.counterpartyName != null) "${entryType.label} (${row.counterpartyName})" else entryType.label
            }
            Text(
                text = title,
                color = if (isReversed) palette.muted else palette.text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    textDecoration = if (isReversed) TextDecoration.LineThrough else null,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val subtitle = buildString {
                append(entryType.glyph)
                append(" ")
                append(entryType.label)
                if (!row.counterpartyName.isNullOrBlank()) {
                    append("  ")
                    append(row.counterpartyName)
                }
                append("  ")
                append(dateText)
                if (isReversed) append("  Reversed")
            }
            Text(
                text = subtitle,
                color = palette.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        MoneyText(
            money = signedAmount,
            currencyCode = row.currencyCode,
            showPlus = showPlus,
            color = when {
                isReversed -> palette.muted
                entryType == EntryType.TRANSFER || entryType == EntryType.REVERSAL -> palette.textSecondary
                else -> tint
            },
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            strikethrough = isReversed,
        )
    }
}

/**
 * Accessible segmented waffle progress bar (10 cells) matching ui-ux-pro-max chart guidelines.
 */
@Composable
fun GoalSegmentedBar(
    percent: Int,
    accentColor: Color,
    modifier: Modifier = Modifier,
    segments: Int = 10,
) {
    val palette = LocalLedgerPalette.current
    val filledCount = ((percent.coerceIn(0, 100) * segments) + 50) / 100
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Goal progress $percent percent" },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(segments) { idx ->
            val filled = idx < filledCount
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (filled) accentColor else palette.surfaceElevated)
                    .border(
                        width = if (filled) 0.dp else 1.dp,
                        color = if (filled) Color.Transparent else palette.border,
                        shape = RoundedCornerShape(3.dp),
                    ),
            )
        }
    }
}

@Composable
fun HairlineDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(LocalLedgerPalette.current.border),
    )
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color),
    )
}
