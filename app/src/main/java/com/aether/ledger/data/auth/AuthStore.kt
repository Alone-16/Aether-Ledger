package com.aether.ledger.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.authDataStore by preferencesDataStore(name = "ledger_auth")

data class AuthState(
    val apiBaseUrl: String = DEFAULT_API_BASE_URL,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val userId: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val lastSyncCursor: String = "0",
    val lastSyncedAtMs: Long? = null,
) {
    val isSignedIn: Boolean get() = !accessToken.isNullOrBlank() && !refreshToken.isNullOrBlank() && !email.isNullOrBlank()

    companion object {
        const val DEFAULT_API_BASE_URL = "https://aether-ledger.nadeempubgmobile2-0.workers.dev"
    }
}

class AuthStore(private val context: Context) {
    private object Keys {
        val API_URL = stringPreferencesKey("api_base_url")
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val USER_ID = stringPreferencesKey("user_id")
        val EMAIL = stringPreferencesKey("email")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val SYNC_CURSOR = stringPreferencesKey("sync_cursor")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at")
    }

    val state: Flow<AuthState> = context.authDataStore.data.map { p ->
        AuthState(
            apiBaseUrl = p[Keys.API_URL].orEmpty().ifBlank { AuthState.DEFAULT_API_BASE_URL },
            accessToken = p[Keys.ACCESS_TOKEN],
            refreshToken = p[Keys.REFRESH_TOKEN],
            userId = p[Keys.USER_ID],
            email = p[Keys.EMAIL],
            displayName = p[Keys.DISPLAY_NAME],
            lastSyncCursor = p[Keys.SYNC_CURSOR] ?: "0",
            lastSyncedAtMs = p[Keys.LAST_SYNCED_AT],
        )
    }

    suspend fun current(): AuthState = state.first()

    suspend fun setApiBaseUrl(url: String) {
        val normalized = url.trim().trimEnd('/')
        context.authDataStore.edit { it[Keys.API_URL] = normalized }
    }

    suspend fun saveSession(
        apiBaseUrl: String,
        accessToken: String,
        refreshToken: String,
        userId: String,
        email: String,
        displayName: String?,
    ) {
        context.authDataStore.edit {
            it[Keys.API_URL] = apiBaseUrl.trim().trimEnd('/')
            it[Keys.ACCESS_TOKEN] = accessToken
            it[Keys.REFRESH_TOKEN] = refreshToken
            it[Keys.USER_ID] = userId
            it[Keys.EMAIL] = email
            if (displayName != null) it[Keys.DISPLAY_NAME] = displayName else it.remove(Keys.DISPLAY_NAME)
        }
    }

    suspend fun updateAccessToken(accessToken: String) {
        context.authDataStore.edit { it[Keys.ACCESS_TOKEN] = accessToken }
    }

    suspend fun updateSyncCursor(cursor: String, syncedAtMs: Long) {
        context.authDataStore.edit {
            it[Keys.SYNC_CURSOR] = cursor
            it[Keys.LAST_SYNCED_AT] = syncedAtMs
        }
    }

    suspend fun clearSession() {
        context.authDataStore.edit {
            it.remove(Keys.ACCESS_TOKEN)
            it.remove(Keys.REFRESH_TOKEN)
            it.remove(Keys.USER_ID)
            it.remove(Keys.EMAIL)
            it.remove(Keys.DISPLAY_NAME)
        }
    }
}
