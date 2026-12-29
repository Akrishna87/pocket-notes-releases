package app.pocketnotes.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.pocketnotes.data.suggestedReminders
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

/** Sets, changes or removes a reminder, and asks for permission to show it the first time. */
@Composable
fun ReminderPicker(remindAt: Long?, onSet: (Long?) -> Unit) {
    val context = LocalContext.current
    val notifications = remember { NotificationManagerCompat.from(context) }
    var allowed by remember { mutableStateOf(notifications.areNotificationsEnabled()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    var waiting by rememberSaveable { mutableStateOf<Long?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onSet(waiting) else refused = true
    }
    LifecycleResumeEffect(Unit) {
        allowed = notifications.areNotificationsEnabled()
        if (allowed) refused = false
        onPauseOrDispose {}
    }

    fun choose(at: Long) {
        val canAsk = Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        when {
            notifications.areNotificationsEnabled() -> onSet(at)
            canAsk -> {
                waiting = at
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> refused = true
        }
    }

    Column {
        ChipFlow {
            if (remindAt != null) {
                Chip(dayAndTime(context, remindAt), true, { picking = true })
                Chip("Remove", false, { onSet(null) })
            } else {
                suggestedReminders(ZonedDateTime.now()).forEach {
                    val at = it.toInstant().toEpochMilli()
                    Chip(dayAndTime(context, at), false, { choose(at) })
                }
                Chip("Pick a time", false, { picking = true })
            }
        }
        if (refused || (remindAt != null && !allowed)) {
            Text(
                "Notifications are off for Pocket Notes, so reminders can't show.",
                Modifier.padding(top = 12.dp, bottom = 8.dp), style = Type.meta, color = AppTheme.colors.sub,
            )
            Chip("Turn on notifications", false, {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            })
        }
    }
    if (picking) {
        DateAndTimeDialogs(remindAt, onDismiss = { picking = false }) {
            picking = false
            choose(it)
        }
    }
}

/** First the day, then the time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateAndTimeDialogs(current: Long?, onDismiss: () -> Unit, onPicked: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val start = current?.let { Instant.ofEpochMilli(it).atZone(zone) } ?: ZonedDateTime.now().plusDays(1).with(LocalTime.of(9, 0))
    var day by rememberSaveable { mutableStateOf<Long?>(null) } // In days since 1970.
    val dates = rememberDatePickerState(
        // The calendar works in UTC, whatever the time zone of the phone.
        initialSelectedDateMillis = start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcDay(utcTimeMillis) >= LocalDate.now()
            override fun isSelectableYear(year: Int) = year >= LocalDate.now().year
        },
    )
    val chosenDay = day
    if (chosenDay == null) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                DialogButton("Next", enabled = dates.selectedDateMillis != null) { day = dates.selectedDateMillis?.let { utcDay(it).toEpochDay() } }
            },
            dismissButton = { DialogButton("Cancel", onClick = onDismiss) },
        ) { DatePicker(dates) }
    } else {
        val time = rememberTimePickerState(start.hour, start.minute, DateFormat.is24HourFormat(LocalContext.current))
        val picked = LocalDate.ofEpochDay(chosenDay).atTime(time.hour, time.minute).atZone(zone).toInstant().toEpochMilli()
        TimePickerDialog(
            onDismissRequest = onDismiss,
            title = { Text("Time", Modifier.padding(bottom = 20.dp), style = Type.name, color = AppTheme.colors.ink) },
            confirmButton = { DialogButton("Set reminder", enabled = picked > System.currentTimeMillis()) { onPicked(picked) } },
            dismissButton = { DialogButton("Back") { day = null } },
        ) { TimePicker(time) }
    }
}

@Composable
private fun DialogButton(label: String, enabled: Boolean = true, onClick: () -> Unit) =
    TextButton(onClick, enabled = enabled) { Text(label, style = Type.section) }

private fun utcDay(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

/** Such as "Tomorrow, 9:00 AM", in the phone's own time format. */
fun dayAndTime(context: Context, at: Long): String {
    val day = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
    return "${dayName(day, LocalDate.now())}, ${DateFormat.getTimeFormat(context).format(Date(at))}"
}

fun dayName(day: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String = when (ChronoUnit.DAYS.between(today, day)) {
    -1L -> "Yesterday"
    0L -> "Today"
    1L -> "Tomorrow"
    in 2L..6L -> day.format(DateTimeFormatter.ofPattern("EEEE", locale))
    else -> day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (day.year == today.year) "EEEdMMM" else "dMMMyyyy"), locale))
}
