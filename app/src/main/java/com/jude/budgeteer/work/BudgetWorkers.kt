package com.jude.budgeteer.work

import android.content.Context
import android.database.SQLException
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.data.alertsDue
import com.jude.budgeteer.data.repository.Settings
import com.jude.budgeteer.data.summarise
import com.jude.budgeteer.di.AppContainer
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.YearMonth

/**
 * Optionally refreshes exchange rates, then sends any budget alerts that are due. Runs daily
 * (with the refresh) and once after each saved expense (without it). Workers reach the
 * repositories through the app container, so WorkManager's default factory is enough.
 */
class BudgetCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as BudgeteerApplication).container
        val settings = container.settingsRepository.settings.first()
        if (inputData.getBoolean(KEY_REFRESH_RATES, false)) {
            // A failed refresh is not retried here; the next daily run will try again, and
            // the budget check below doesn't depend on it.
            container.rateRepository.refresh(settings.homeCurrency)
        }
        if (!settings.budgetAlertsEnabled) return Result.success()
        return try {
            sendDueAlerts(container, settings)
            Result.success()
        } catch (e: SQLException) {
            Result.retry()
        }
    }

    private suspend fun sendDueAlerts(container: AppContainer, settings: Settings) {
        val notifier = BudgetNotifier(applicationContext)
        // If notifications are blocked, nothing is recorded, so the alert can still be sent
        // later this month once the user allows them.
        if (!notificationsAllowed(applicationContext)) return
        val month = YearMonth.now()
        val totals = container.transactionRepository.observeCategoryTotals(month).first()
        val summary = summarise(totals, settings.monthlyBudgetMinor, settings.categoryLimits)
        val due = alertsDue(summary, container.settingsRepository.sentAlerts(), month)
        val sent = due.filter { notifier.showBudgetAlert(it, settings.homeCurrency, month) }
        if (sent.isNotEmpty()) {
            container.settingsRepository.recordSentAlerts(sent.flatMap { it.sentKeys(month) }.toSet(), month)
        }
    }

    companion object {
        /** Input flag: refresh exchange rates before checking budgets. */
        const val KEY_REFRESH_RATES = "refresh_rates"
    }
}

/** Sends the Sunday-evening summary of the week's spending, if the user turned it on. */
class WeeklySummaryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as BudgeteerApplication).container
        val settings = container.settingsRepository.settings.first()
        if (!settings.weeklySummaryEnabled) return Result.success()
        return try {
            val (start, end) = summaryWeek(LocalDate.now())
            val weekTotal = container.transactionRepository.totalBetween(start, end)
            val month = YearMonth.from(end)
            val monthTotals = container.transactionRepository.observeCategoryTotals(month).first()
            val monthSummary = summarise(monthTotals, settings.monthlyBudgetMinor, settings.categoryLimits)
            BudgetNotifier(applicationContext)
                .showWeeklySummary(weekTotal, start, end, monthSummary, settings.homeCurrency)
            Result.success()
        } catch (e: SQLException) {
            Result.retry()
        }
    }
}
