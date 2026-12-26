package ing.paperclip.mobile.core.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ing.paperclip.mobile.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.paperclipPrefs by preferencesDataStore(name = "paperclip_prefs")

class AppPreferences(private val context: Context) {
    private object Keys {
        val ACTIVE_COMPANY_ID = stringPreferencesKey("active_company_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }

    val activeCompanyId: Flow<String?> = context.paperclipPrefs.data.map { it[Keys.ACTIVE_COMPANY_ID] }

    val themeMode: Flow<ThemeMode> = context.paperclipPrefs.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE]
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.DARK
    }

    val onboardingDone: Flow<Boolean> = context.paperclipPrefs.data.map { it[Keys.ONBOARDING_DONE] ?: false }

    suspend fun setActiveCompanyId(id: String) {
        context.paperclipPrefs.edit { it[Keys.ACTIVE_COMPANY_ID] = id }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.paperclipPrefs.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.paperclipPrefs.edit { it[Keys.ONBOARDING_DONE] = done }
    }
}
