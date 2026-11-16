package com.jude.budgeteer.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/** The one place that knows the app's background jobs and how they are scheduled. */
class WorkScheduler(context: Context) {
    private val workManager = WorkManager.getInstance(context)

    /**
     * Daily rate refresh and budget check. KEEP leaves an existing schedule alone, so calling
     * this on every app start doesn't push the next run back.
     */
    fun scheduleDailySync() {
        val request = PeriodicWorkRequestBuilder<BudgetCheckWorker>(1, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .setInputData(workDataOf(BudgetCheckWorker.KEY_REFRESH_RATES to true))
            .build()
        workManager.enqueueUniquePeriodicWork(DAILY_SYNC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /**
     * Checks budgets straight after an expense is saved, so crossing a limit is noticed
     * within seconds rather than at the next daily run. No network is needed. REPLACE means
     * several quick saves lead to a single check.
     */
    fun checkBudgetsSoon() {
        workManager.enqueueUniqueWork(
            BUDGET_CHECK,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<BudgetCheckWorker>().build(),
        )
    }

    private companion object {
        const val DAILY_SYNC = "daily-sync"
        const val BUDGET_CHECK = "budget-check"
    }
}
