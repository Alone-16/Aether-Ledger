package com.aether.ledger.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.aether.ledger.LedgerApp
import com.aether.ledger.MainActivity
import com.aether.ledger.core.money.Money
import com.aether.ledger.domain.AccountType
import com.aether.ledger.domain.LedgerMath
import kotlinx.coroutines.flow.first

class LedgerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LedgerGlanceWidget()
}

object LedgerWidgetUpdater {
    suspend fun refreshAll(context: Context) {
        runCatching { LedgerGlanceWidget().updateAll(context) }
    }
}

/**
 * True-Black AMOLED home screen widget (event-driven refresh only — zero idle battery draw).
 */
class LedgerGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as LedgerApp
        val settings = app.settingsStore.settings.first()
        val totalAssetMinor = app.repository.totalAssetBalanceMinor.first()
        val people = app.repository.counterparties.first()
        val reserved = app.repository.totalReservedInGoals.first()

        val totalAssets = Money(totalAssetMinor)
        val owedToYou = Money(people.sumOf { (it.receivableMinor + it.payableMinor).coerceAtLeast(0L) })
        val youOwe = Money(people.sumOf { (-(it.receivableMinor + it.payableMinor)).coerceAtLeast(0L) })
        val safe = LedgerMath.safeToSpend(totalAssets, Money(reserved.coerceAtLeast(0L)), youOwe)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_quick_entry", true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        provideContent {
            WidgetContent(
                safeText = if (settings.privacyBlurEnabled) "₹••••" else safe.format(settings.defaultCurrency),
                owedText = if (settings.privacyBlurEnabled) "₹••••" else "+${owedToYou.format(settings.defaultCurrency)}",
                oweText = if (settings.privacyBlurEnabled) "₹••••" else "−${youOwe.format(settings.defaultCurrency)}",
                openIntent = openIntent,
            )
        }
    }

    @Composable
    private fun WidgetContent(
        safeText: String,
        owedText: String,
        oweText: String,
        openIntent: Intent,
    ) {
        val bg = ColorProvider(Color(0xFF000000))
        val text = ColorProvider(Color(0xFFEDF2F7))
        val muted = ColorProvider(Color(0xFF94A3B8))
        val accent = ColorProvider(Color(0xFF2DD4BF))
        val lent = ColorProvider(Color(0xFF38BDF8))
        val borrowed = ColorProvider(Color(0xFFFBBF24))

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(bg)
                .padding(14.dp)
                .clickable(actionStartActivity(openIntent)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Safe to spend", style = TextStyle(color = muted, fontSize = 12.sp))
                Spacer(GlanceModifier.defaultWeight())
                Text("+ Log", style = TextStyle(color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold))
            }
            Spacer(GlanceModifier.height(4.dp))
            Text(safeText, style = TextStyle(color = text, fontSize = 24.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.height(8.dp))
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                Text("Owed $owedText", style = TextStyle(color = lent, fontSize = 12.sp))
                Spacer(GlanceModifier.defaultWeight())
                Text("Owe $oweText", style = TextStyle(color = borrowed, fontSize = 12.sp))
            }
        }
    }
}
