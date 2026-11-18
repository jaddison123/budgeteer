package com.jude.budgeteer.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.jude.budgeteer.data.local.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.YearMonth
import java.time.format.DateTimeParseException

data class Settings(
    val monthlyBudgetMinor: Long? = null,
    val categoryLimits: Map<Category, Long> = emptyMap(),
    val budgetAlertsEnabled: Boolean = false,
)

private val MONTHLY_BUDGET = longPreferencesKey("monthly_budget_minor")
private val BUDGET_ALERTS = booleanPreferencesKey("budget_alerts_enabled")
private val LAST_ALERT_MONTH = stringPreferencesKey("last_budget_alert_month")

private fun limitKey(category: Category) = longPreferencesKey("limit_minor_${category.name}")

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    // Bad stored values are ignored, so a corrupted file can't show nonsense.
    val settings: Flow<Settings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            val limits = mutableMapOf<Category, Long>()
            for (category in Category.entries) {
                val limit = prefs[limitKey(category)]
                if (limit != null && limit > 0) limits[category] = limit
            }
            Settings(
                monthlyBudgetMinor = prefs[MONTHLY_BUDGET]?.takeIf { it > 0 },
                categoryLimits = limits,
                budgetAlertsEnabled = prefs[BUDGET_ALERTS] ?: false,
            )
        }
        .distinctUntilChanged()

    suspend fun setMonthlyBudget(minor: Long?): Result<Unit> = save { prefs ->
        if (minor == null) prefs.remove(MONTHLY_BUDGET) else prefs[MONTHLY_BUDGET] = minor
    }

    suspend fun setCategoryLimit(category: Category, minor: Long?): Result<Unit> = save { prefs ->
        if (minor == null) prefs.remove(limitKey(category)) else prefs[limitKey(category)] = minor
    }

    suspend fun setBudgetAlertsEnabled(enabled: Boolean): Result<Unit> = save { it[BUDGET_ALERTS] = enabled }

    // An unreadable value counts as "never", so at worst one extra alert is sent.
    suspend fun lastBudgetAlertMonth(): YearMonth? {
        return try {
            dataStore.data.first()[LAST_ALERT_MONTH]?.let { YearMonth.parse(it) }
        } catch (e: IOException) {
            null
        } catch (e: DateTimeParseException) {
            null
        }
    }

    suspend fun setLastBudgetAlertMonth(month: YearMonth): Result<Unit> =
        save { it[LAST_ALERT_MONTH] = month.toString() }

    private suspend fun save(change: (MutablePreferences) -> Unit): Result<Unit> {
        return try {
            dataStore.edit(change)
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }
}
