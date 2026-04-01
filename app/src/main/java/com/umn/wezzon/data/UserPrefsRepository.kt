package com.umn.wezzon.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class UserPrefs(
    val isLoggedIn: Boolean = false,
    val displayName: String = Defaults.displayName,
    val email: String = Defaults.email,
    val balanceCents: Int = Defaults.balanceCents,
    val avatarResName: String = Defaults.avatarResName
) {
    object Defaults {
        const val displayName = "Farhad Soleimani"
        const val email = "solei035@umn.edu"
        const val balanceCents = 10000 // $100.00
        const val avatarResName = "user1" // drawable name (user1.jpg)
    }
}

private val Context.userPrefsDataStore by preferencesDataStore(name = "user_prefs")

class UserPrefsRepository(
    private val context: Context
) {
    private object Keys {
        val IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val EMAIL = stringPreferencesKey("email")
        val BALANCE_CENTS = intPreferencesKey("balance_cents")
        val AVATAR_RES_NAME = stringPreferencesKey("avatar_res_name")
    }

    val userPrefs: Flow<UserPrefs> = context.userPrefsDataStore.data.map { prefs ->
        UserPrefs(
            isLoggedIn = prefs[Keys.IS_LOGGED_IN] ?: false,
            displayName = prefs[Keys.DISPLAY_NAME] ?: UserPrefs.Defaults.displayName,
            email = prefs[Keys.EMAIL] ?: UserPrefs.Defaults.email,
            balanceCents = prefs[Keys.BALANCE_CENTS] ?: UserPrefs.Defaults.balanceCents,
            avatarResName = prefs[Keys.AVATAR_RES_NAME] ?: UserPrefs.Defaults.avatarResName
        )
    }

    /**
     * Accepts ANY username/password for now (no auth).
     * Just flips the "logged in" bit and ensures profile defaults exist.
     */
    suspend fun login(anyUsername: String, anyPassword: String) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.IS_LOGGED_IN] = true

            // Ensure profile fields exist (so later you can change them without UI edits)
            if (!prefs.contains(Keys.DISPLAY_NAME)) prefs[Keys.DISPLAY_NAME] = UserPrefs.Defaults.displayName
            if (!prefs.contains(Keys.EMAIL)) prefs[Keys.EMAIL] = UserPrefs.Defaults.email
            if (!prefs.contains(Keys.BALANCE_CENTS)) prefs[Keys.BALANCE_CENTS] = UserPrefs.Defaults.balanceCents
            if (!prefs.contains(Keys.AVATAR_RES_NAME)) prefs[Keys.AVATAR_RES_NAME] = UserPrefs.Defaults.avatarResName
        }
    }

    suspend fun logout() {
        context.userPrefsDataStore.edit { it.clear() }
    }
}
