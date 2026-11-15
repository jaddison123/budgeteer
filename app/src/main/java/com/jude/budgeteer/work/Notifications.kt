package com.jude.budgeteer.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.jude.budgeteer.MainActivity
import com.jude.budgeteer.R
import com.jude.budgeteer.data.AlertLevel
import com.jude.budgeteer.data.BudgetAlert
import com.jude.budgeteer.data.BudgetSummary
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.ui.transactions.labelRes
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private const val CHANNEL_BUDGET_ALERTS = "budget_alerts"
private const val CHANNEL_WEEKLY_SUMMARY = "weekly_summary"
private const val WEEKLY_SUMMARY_ID = 1
private const val BUDGET_ALERT_ID_BASE = 1000

private val monthNameFormatter = DateTimeFormatter.ofPattern("MMMM")
private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM")

/**
 * True if the app may post notifications right now: the runtime permission (Android 13+)
 * is granted and the user hasn't switched notifications off for the app in system settings.
 */
fun notificationsAllowed(context: Context): Boolean = hasNotificationPermission(context) &&
    NotificationManagerCompat.from(context).areNotificationsEnabled()

/** True if POST_NOTIFICATIONS is granted, or not needed (before Android 13). */
fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

/** Builds and posts the app's notifications. Every post checks permission first. */
class BudgetNotifier(private val context: Context) {

    /** Registers the two channels so users can control each one separately. Safe to repeat. */
    fun createChannels() {
        NotificationManagerCompat.from(context).createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(CHANNEL_BUDGET_ALERTS, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName(context.getString(R.string.channel_budget_alerts))
                    .setDescription(context.getString(R.string.channel_budget_alerts_description))
                    .build(),
                NotificationChannelCompat.Builder(CHANNEL_WEEKLY_SUMMARY, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName(context.getString(R.string.channel_weekly_summary))
                    .setDescription(context.getString(R.string.channel_weekly_summary_description))
                    .build(),
            ),
        )
    }

    /** Posts [alert]; returns false if notifications aren't allowed, so it isn't marked as sent. */
    fun showBudgetAlert(alert: BudgetAlert, currency: String, month: YearMonth): Boolean {
        val monthName = month.format(monthNameFormatter)
        val over = alert.spentMinor > alert.limitMinor
        val category = alert.category?.let { context.getString(it.labelRes) }
        val title = when {
            category == null && alert.level == AlertLevel.NEAR ->
                context.getString(R.string.notif_budget_near_title, alert.percent, monthName)
            category == null && over -> context.getString(R.string.notif_budget_over_title, monthName)
            category == null -> context.getString(R.string.notif_budget_reached_title, monthName)
            alert.level == AlertLevel.NEAR -> context.getString(R.string.notif_category_near_title, category, alert.percent)
            over -> context.getString(R.string.notif_category_over_title, category)
            else -> context.getString(R.string.notif_category_reached_title, category)
        }
        val text = context.getString(
            R.string.notif_spent_of,
            formatAmount(alert.spentMinor, currency),
            formatAmount(alert.limitMinor, currency),
        )
        // One id per budget or category, so the 100% alert replaces that target's 80% alert.
        val id = BUDGET_ALERT_ID_BASE + (alert.category?.ordinal ?: -1)
        return post(id, CHANNEL_BUDGET_ALERTS, title, text)
    }

    /** Posts the weekly summary for the week [start] to [end]. */
    fun showWeeklySummary(
        weekTotalMinor: Long,
        start: LocalDate,
        end: LocalDate,
        monthSummary: BudgetSummary,
        currency: String,
    ): Boolean {
        val title = context.getString(R.string.notif_weekly_title, formatAmount(weekTotalMinor, currency))
        val range = context.getString(R.string.notif_weekly_range, start.format(shortDateFormatter), end.format(shortDateFormatter))
        val monthName = end.format(monthNameFormatter)
        val remaining = monthSummary.remainingMinor
        val text = when {
            remaining == null -> range
            remaining >= 0 -> context.getString(
                R.string.notif_weekly_left,
                range,
                formatAmount(remaining, currency),
                monthName,
            )
            else -> context.getString(R.string.notif_weekly_over, range, formatAmount(-remaining, currency), monthName)
        }
        return post(WEEKLY_SUMMARY_ID, CHANNEL_WEEKLY_SUMMARY, title, text)
    }

    private fun post(id: Int, channel: String, title: String, text: String): Boolean {
        if (!notificationsAllowed(context)) return false
        // Opens the app fresh on the Dashboard, where budget progress is shown.
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        // The permission can be revoked between the check above and this call.
        return try {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
