package com.blushstudio.draw.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.blushstudio.draw.MainActivity
import com.blushstudio.draw.R
import java.time.LocalDateTime
import java.time.ZoneId

/** An opt-in nudge around 7 pm, only on days she has not drawn yet. */
object Reminder {
    private const val CHANNEL = "daily_doodle"

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, 7, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        var at = LocalDateTime.now().withHour(19).withMinute(0).withSecond(0).withNano(0)
        if (at.isBefore(LocalDateTime.now())) at = at.plusDays(1)
        am.setInexactRepeating(AlarmManager.RTC, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), AlarmManager.INTERVAL_DAY, pending(context))
    }

    fun cancel(context: Context) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(context))
    }

    fun show(context: Context, title: String, text: String) {
        if (!canNotify(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Daily doodle", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 8, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_heart)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(7, n)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = AppPrefs(context)
        if (!prefs.reminderOn || Streak(context).drewToday()) return
        com.blushstudio.draw.ui.I18n.lang = prefs.lang
        val prompt = Prompts.forDay(Streak.today())
        Reminder.show(context, com.blushstudio.draw.ui.I18n.t("Today's doodle is waiting"), com.blushstudio.draw.ui.I18n.f("%s? Just a few minutes is enough.", com.blushstudio.draw.ui.I18n.t(prompt)))
    }
}

/** Alarms are forgotten when the phone restarts, so they are set again here. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED && AppPrefs(context).reminderOn) Reminder.schedule(context)
    }
}
