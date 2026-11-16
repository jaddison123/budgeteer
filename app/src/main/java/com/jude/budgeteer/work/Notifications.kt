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
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.percentOf
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private const val CHANNEL_BUDGET_ALERTS = "budget_alerts"
private const val BUDGET_ALERT_ID = 1

private val monthNameFormatter = DateTimeFormatter.ofPattern("MMMM")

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

    /** Registers the budget alert channel, so users can control it in system settings. Safe to repeat. */
    fun createChannel() {
        NotificationManagerCompat.from(context).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_BUDGET_ALERTS, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.channel_budget_alerts))
                .setDescription(context.getString(R.string.channel_budget_alerts_description))
                .build(),
        )
    }

    /**
     * Posts the monthly budget alert; returns false if notifications aren't allowed, so the
     * caller doesn't record it as sent.
     */
    fun showBudgetAlert(spentMinor: Long, budgetMinor: Long, month: YearMonth): Boolean {
        val title = context.getString(
            R.string.notif_budget_title,
            percentOf(spentMinor, budgetMinor),
            month.format(monthNameFormatter),
        )
        val text = context.getString(
            R.string.notif_spent_of,
            formatAmount(spentMinor, HOME_CURRENCY),
            formatAmount(budgetMinor, HOME_CURRENCY),
        )
        return post(BUDGET_ALERT_ID, title, text)
    }

    private fun post(id: Int, title: String, text: String): Boolean {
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
        val notification = NotificationCompat.Builder(context, CHANNEL_BUDGET_ALERTS)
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
