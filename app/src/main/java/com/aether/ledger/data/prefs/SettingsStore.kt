package com.aether.ledger.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aether.ledger.core.money.Money
import com.aether.ledger.ui.theme.LedgerThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "ledger_settings")

data class LedgerSettings(
    val themeId: LedgerThemeId = LedgerThemeId.TRUE_BLACK,
    val defaultCurrency: String = Money.DEFAULT_CURRENCY,
    val privacyBlurEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val CURRENCY = stringPreferencesKey("default_currency")
        val PRIVACY_BLUR = booleanPreferencesKey("privacy_blur")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
    }

    val settings: Flow<LedgerSettings> = context.settingsDataStore.data.map { prefs ->
        LedgerSettings(
            themeId = LedgerThemeId.fromKey(prefs[Keys.THEME_ID]),
            defaultCurrency = prefs[Keys.CURRENCY] ?: Money.DEFAULT_CURRENCY,
            privacyBlurEnabled = prefs[Keys.PRIVACY_BLUR] ?: false,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
        )
    }

    suspend fun setTheme(themeId: LedgerThemeId) {
        context.settingsDataStore.edit { it[Keys.THEME_ID] = themeId.storageKey }
    }

    suspend fun setCurrency(code: String) {
        context.settingsDataStore.edit { it[Keys.CURRENCY] = code.uppercase() }
    }

    suspend fun setPrivacyBlur(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PRIVACY_BLUR] = enabled }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }
}
