package com.fallen.platform.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.fallen.R
import com.fallen.app.MainActivity
import com.fallen.app.di.LearningGraph
import com.fallen.domain.model.GUEST_OWNER
import java.time.ZonedDateTime

internal class StudyReminders(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val alarm = context.getSystemService(AlarmManager::class.java)
    // The reminder this device is waiting for. It stays out of the learner's synced preferences.
    private val pending = context.getSharedPreferences("study_reminder_alarm", Context.MODE_PRIVATE)
    private val action = PendingIntent.getBroadcast(
        context, 0, Intent(context, StudyReminderReceiver::class.java).setAction(fire),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun allowed(): Boolean {
        val permission = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permission && manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Whether Android lets the app ring on the minute; otherwise it may hold a reminder back for up to an hour. */
    fun exact(): Boolean = Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()

    /**
     * Sets the next reminder. One that is already due but not shown yet is shown first, because moving
     * the alarm to tomorrow would drop it. [fired] means the alarm itself called.
     */
    fun update(owner: String?, fired: Boolean = false) {
        val prefs = LearningGraph.get(context).preferences.state.value
        if (owner == null || prefs.reminderOwner != owner || !allowed()) {
            alarm.cancel(action)
            manager.cancel(notificationId)
            pending.edit().clear().apply()
            return
        }
        val now = ZonedDateTime.now()
        val due = pending.getLong(DUE_AT, 0).takeIf { pending.getInt(DUE_MINUTES, -1) == prefs.reminderMinutes }
        if (reminderIsDue(due, now.toInstant().toEpochMilli(), fired)) show()
        val next = nextReminder(now, prefs.reminderMinutes).toInstant().toEpochMilli()
        pending.edit().putLong(DUE_AT, next).putInt(DUE_MINUTES, prefs.reminderMinutes).apply()
        if (exact()) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, action)
        } else {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, action)
        }
    }

    private fun show() {
        manager.createNotificationChannel(NotificationChannel(channel, "Nhắc học & ôn tập", NotificationManager.IMPORTANCE_DEFAULT))
        val target = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.REVIEW, true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(context, 8, target, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(notificationId, Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_study_reminder)
            .setContentTitle("Đến giờ ôn từ")
            .setContentText("Mở fallEN và ôn một chút hôm nay.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build())
    }

    companion object {
        const val channel = "study_reminders"
        const val fire = "com.fallen.action.STUDY_REMINDER"
        private const val notificationId = 91
        private const val DUE_AT = "due_at"
        private const val DUE_MINUTES = "due_minutes"
    }
}

/** A reminder found this long after its time, such as after the phone was off, waits for the next day. */
private const val LATEST_CATCH_UP_MILLIS = 2 * 60 * 60 * 1000L

internal fun reminderIsDue(due: Long?, now: Long, fired: Boolean): Boolean =
    due != null && due <= now && (fired || now - due <= LATEST_CATCH_UP_MILLIS)

internal fun nextReminder(now: ZonedDateTime, minutes: Int): ZonedDateTime {
    val today = now.withHour(minutes / 60).withMinute(minutes % 60).withSecond(0).withNano(0)
    return if (today.isAfter(now)) today else today.plusDays(1)
}

class StudyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = LearningGraph.get(context)
        val owner = runCatching { graph.auth().currentUser?.uid ?: GUEST_OWNER }.getOrNull()
        StudyReminders(context).update(owner, fired = intent.action == StudyReminders.fire)
    }
}
