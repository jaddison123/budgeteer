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
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

/** Hour (local time) on Sunday when the weekly summary is due. */
private const val WEEKLY_SUMMARY_HOUR = 18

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

    /** Starts or stops the weekly summary, first due on the coming Sunday evening. */
    fun setWeeklySummary(enabled: Boolean) {
        if (!enabled) {
            workManager.cancelUniqueWork(WEEKLY_SUMMARY)
            return
        }
        val delay = delayUntilSundayEvening(ZonedDateTime.now())
        val request = PeriodicWorkRequestBuilder<WeeklySummaryWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(WEEKLY_SUMMARY, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private companion object {
        const val DAILY_SYNC = "daily-sync"
        const val BUDGET_CHECK = "budget-check"
        const val WEEKLY_SUMMARY = "weekly-summary"
    }
}

/**
 * Time from [now] until the next Sunday at 18:00 in [now]'s time zone; if it is Sunday
 * before 18:00, that is today. Uses zoned arithmetic so clock changes are handled.
 */
internal fun delayUntilSundayEvening(now: ZonedDateTime): Duration {
    val thisSunday = now.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        .with(LocalTime.of(WEEKLY_SUMMARY_HOUR, 0))
    val target = if (thisSunday.isAfter(now)) thisSunday else thisSunday.plusWeeks(1)
    return Duration.between(now, target)
}

/**
 * The Monday-to-Sunday week the summary describes. WorkManager may run the job late, even on
 * Monday, so this is always the latest week that ends on or before [today].
 */
internal fun summaryWeek(today: LocalDate): Pair<LocalDate, LocalDate> {
    val end = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    return end.minusDays(6) to end
}
