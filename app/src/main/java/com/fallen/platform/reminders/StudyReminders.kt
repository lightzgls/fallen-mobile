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

    fun update(owner: String?) {
        val prefs = LearningGraph.get(context).preferences.state.value
        if (owner == null || prefs.reminderOwner != owner || !allowed()) {
            alarm.cancel(action)
            manager.cancel(notificationId)
            return
        }
        val now = ZonedDateTime.now()
        var next = now.withHour(prefs.reminderMinutes / 60).withMinute(prefs.reminderMinutes % 60)
            .withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), action)
    }

    fun deliver(owner: String?) {
        val prefs = LearningGraph.get(context).preferences.state.value
        if (owner == null || prefs.reminderOwner != owner || !allowed()) return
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
    }
}

class StudyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = LearningGraph.get(context)
        val owner = runCatching { graph.auth().currentUser?.uid ?: GUEST_OWNER }.getOrNull()
        val reminders = StudyReminders(context)
        if (intent.action == StudyReminders.fire) reminders.deliver(owner)
        reminders.update(owner)
    }
}
