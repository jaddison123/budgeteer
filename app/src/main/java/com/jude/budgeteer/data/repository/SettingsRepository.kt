package com.jude.budgeteer.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

private val MONTHLY_BUDGET = longPreferencesKey("monthly_budget_minor")

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    // A bad stored value counts as "not set", so a corrupted file can't show nonsense.
    val monthlyBudgetMinor: Flow<Long?> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs -> prefs[MONTHLY_BUDGET]?.takeIf { it > 0 } }
        .distinctUntilChanged()

    suspend fun setMonthlyBudget(minor: Long?): Result<Unit> {
        return try {
            dataStore.edit { prefs ->
                if (minor == null) prefs.remove(MONTHLY_BUDGET) else prefs[MONTHLY_BUDGET] = minor
            }
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }
}
