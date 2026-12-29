package app.pocketnotes.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import app.pocketnotes.MainActivity
import app.pocketnotes.PocketNotesApp
import app.pocketnotes.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/**
 * Only the next reminder has an alarm. When it goes off, everything that is due is shown and the one after it
 * gets the alarm. So a change to any link needs one thing: [arm] with the earliest time in the database.
 */
class Reminders(private val context: Context, private val dao: LinkDao) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** Runs for as long as the app does. A time that has passed goes off at once. */
    suspend fun keepArmed() = dao.nextReminder().collect(::arm)

    suspend fun showDue(now: Long = System.currentTimeMillis()) {
        dao.takeDueReminders(now).forEach(::show)
        arm(dao.nextReminder().first())
    }

    private fun arm(at: Long?) {
        val alarm = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        when {
            at == null -> alarms.cancel(alarm)
            Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms() -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm) // Can be some minutes late.
        }
    }

    private fun show(link: SavedLink) {
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java).putExtra(MainActivity.LINK_ID, link.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val id = link.id.toInt()
        // Without permission to show notifications, Android ignores this.
        notifications.notify(
            id,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(link.kind.reminderTitle)
                .setContentText(link.title)
                .setStyle(NotificationCompat.BigTextStyle().bigText(link.title))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build(),
        )
    }

    private companion object {
        const val CHANNEL = "reminders"
    }
}

private val LinkKind.reminderTitle get() = when (this) {
    LinkKind.ARTICLE -> "Reminder to read"
    LinkKind.PODCAST -> "Reminder to listen"
    LinkKind.RECIPE -> "Reminder to cook"
    LinkKind.VIDEO -> "Reminder to watch"
    LinkKind.IMAGE, LinkKind.OTHER -> "Reminder"
}

/** Also runs after a restart or an update, because a restart clears alarms. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as PocketNotesApp
        val pending = goAsync()
        app.scope.launch {
            try {
                app.reminders.showDue()
            } finally {
                pending.finish()
            }
        }
    }
}

/** The times offered with one tap: this evening, tomorrow morning and Saturday, as long as they still differ. */
fun suggestedReminders(now: ZonedDateTime): List<ZonedDateTime> {
    fun ZonedDateTime.at(hour: Int) = with(LocalTime.of(hour, 0))
    return listOfNotNull(
        now.at(20).takeIf { now.hour < 19 },
        now.plusDays(1).at(9),
        now.with(TemporalAdjusters.next(DayOfWeek.SATURDAY)).at(10).takeIf { now.dayOfWeek < DayOfWeek.FRIDAY },
    )
}
