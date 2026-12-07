package com.sgsk.wealth.mobile.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sgsk.wealth.mobile.data.model.AppCurrency
import com.sgsk.wealth.mobile.data.model.AppLanguage
import com.sgsk.wealth.mobile.data.model.AppThemeMode
import com.sgsk.wealth.mobile.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "sgsk_user_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val CURRENCY = stringPreferencesKey("currency")
        val LANGUAGE = stringPreferencesKey("language")
        val PRIVACY = booleanPreferencesKey("privacy_mode")
        val GUEST_MODE = booleanPreferencesKey("guest_mode")
    }

    val preferencesFlow: Flow<UserPreferences> = context.settingsDataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.DARK,
            currency = prefs[Keys.CURRENCY]?.let { runCatching { AppCurrency.valueOf(it) }.getOrNull() }
                ?: AppCurrency.THB,
            language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.EN,
            privacyMode = prefs[Keys.PRIVACY] ?: false,
        )
    }

    val guestModeFlow: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.GUEST_MODE] ?: false
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME] = mode.name }
    }

    suspend fun setCurrency(currency: AppCurrency) {
        context.settingsDataStore.edit { it[Keys.CURRENCY] = currency.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setPrivacyMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PRIVACY] = enabled }
    }

    suspend fun setGuestMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.GUEST_MODE] = enabled }
    }
}
