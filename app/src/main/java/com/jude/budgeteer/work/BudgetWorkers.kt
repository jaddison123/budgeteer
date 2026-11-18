package com.jude.budgeteer.work

import android.content.Context
import android.database.SQLException
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.data.shouldSendBudgetAlert
import com.jude.budgeteer.data.summarise
import kotlinx.coroutines.flow.first
import java.time.YearMonth
import java.util.concurrent.TimeUnit

private const val KEY_REFRESH_RATES = "refresh_rates"

// Daily: refreshes rates then checks the budget. After a save: only checks the budget.
class BudgetCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as BudgeteerApplication).container
        if (inputData.getBoolean(KEY_REFRESH_RATES, false)) {
            container.rateRepository.refreshIfStale()
        }

        val settings = container.settingsRepository.settings.first()
        val budget = settings.monthlyBudgetMinor
        if (!settings.budgetAlertsEnabled || budget == null) return Result.success()
        // Nothing gets recorded while notifications are blocked, so the alert can still go out later.
        if (!notificationsAllowed(applicationContext)) return Result.success()

        try {
            val month = YearMonth.now()
            val totals = container.transactionRepository.observeCategoryTotals(month).first()
            val summary = summarise(totals, budget, emptyMap())
            val lastAlerted = container.settingsRepository.lastBudgetAlertMonth()
            if (shouldSendBudgetAlert(summary, month, lastAlerted) &&
                showBudgetAlert(applicationContext, summary.spentMinor, budget, month)
            ) {
                container.settingsRepository.setLastBudgetAlertMonth(month)
            }
            return Result.success()
        } catch (e: SQLException) {
            return Result.retry()
        }
    }
}

class WorkScheduler(context: Context) {
    private val workManager = WorkManager.getInstance(context)

    // KEEP so calling this on every app start doesn't push the next run back.
    fun scheduleDailySync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<BudgetCheckWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints)
            .setInputData(workDataOf(KEY_REFRESH_RATES to true))
            .build()
        workManager.enqueueUniquePeriodicWork("daily-sync", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    // REPLACE so several quick saves only cause one check.
    fun checkBudgetsSoon() {
        workManager.enqueueUniqueWork(
            "budget-check",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<BudgetCheckWorker>().build(),
        )
    }
}
