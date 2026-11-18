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

private const val CHANNEL_ID = "budget_alerts"
private const val BUDGET_ALERT_ID = 1

fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
}

// Also false if the user turned notifications off in system settings.
fun notificationsAllowed(context: Context): Boolean =
    hasNotificationPermission(context) && NotificationManagerCompat.from(context).areNotificationsEnabled()

fun createNotificationChannel(context: Context) {
    val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
        .setName(context.getString(R.string.channel_budget_alerts))
        .setDescription(context.getString(R.string.channel_budget_alerts_description))
        .build()
    NotificationManagerCompat.from(context).createNotificationChannel(channel)
}

// Returns false if it couldn't be shown, so it isn't recorded as sent.
fun showBudgetAlert(context: Context, spentMinor: Long, budgetMinor: Long, month: YearMonth): Boolean {
    if (!notificationsAllowed(context)) return false

    val title = context.getString(
        R.string.notif_budget_title,
        percentOf(spentMinor, budgetMinor),
        month.format(DateTimeFormatter.ofPattern("MMMM")),
    )
    val text = context.getString(
        R.string.notif_spent_of,
        formatAmount(spentMinor, HOME_CURRENCY),
        formatAmount(budgetMinor, HOME_CURRENCY),
    )
    val intent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    val pendingIntent = PendingIntent.getActivity(
        context,
        0,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)
        .build()

    // The permission could be revoked between the check above and here.
    return try {
        NotificationManagerCompat.from(context).notify(BUDGET_ALERT_ID, notification)
        true
    } catch (e: SecurityException) {
        false
    }
}
