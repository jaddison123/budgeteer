package com.jude.budgeteer.work

import android.content.Context
import android.database.SQLException
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.shouldSendBudgetAlert
import com.jude.budgeteer.data.repository.Settings
import com.jude.budgeteer.data.summarise
import com.jude.budgeteer.di.AppContainer
import kotlinx.coroutines.flow.first
import java.time.YearMonth

/**
 * Optionally refreshes exchange rates, then sends the monthly budget alert if it is due. Runs
 * daily (with the refresh) and once after each saved expense (without it). Workers reach the
 * repositories through the app container, so WorkManager's default factory is enough.
 */
class BudgetCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as BudgeteerApplication).container
        val settings = container.settingsRepository.settings.first()
        if (inputData.getBoolean(KEY_REFRESH_RATES, false)) {
            // A failed refresh is not retried here; the next daily run will try again, and
            // the budget check below doesn't depend on it.
            container.rateRepository.refreshIfStale()
        }
        if (!settings.budgetAlertsEnabled) return Result.success()
        return try {
            sendAlertIfDue(container, settings)
            Result.success()
        } catch (e: SQLException) {
            Result.retry()
        }
    }

    private suspend fun sendAlertIfDue(container: AppContainer, settings: Settings) {
        // If notifications are blocked, nothing is recorded, so the alert can still be sent
        // later this month once the user allows them.
        if (!notificationsAllowed(applicationContext)) return
        val budget = settings.monthlyBudgetMinor ?: return
        val month = YearMonth.now()
        val totals = container.transactionRepository.observeCategoryTotals(month).first()
        // Category limits only drive dashboard warnings, so they play no part here.
        val summary = summarise(totals, budget, limits = emptyMap())
        val lastAlerted = container.settingsRepository.lastBudgetAlertMonth()
        if (!shouldSendBudgetAlert(summary, month, lastAlerted)) return
        if (BudgetNotifier(applicationContext).showBudgetAlert(summary.spentMinor, budget, month)) {
            container.settingsRepository.setLastBudgetAlertMonth(month)
        }
    }

    companion object {
        /** Input flag: refresh exchange rates before checking budgets. */
        const val KEY_REFRESH_RATES = "refresh_rates"
    }
}
