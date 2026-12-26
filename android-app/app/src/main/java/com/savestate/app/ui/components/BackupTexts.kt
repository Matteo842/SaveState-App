package com.savestate.app.ui.components

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.savestate.app.data.model.GameProfile
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

/** From here on an age says less than the date. */
private const val OLDEST_AGE_DAYS = 30

/**
 * How old a backup is, with the words of the desktop: "just now", "5 minutes ago", "yesterday",
 * "3 days ago", then the date. A time in the future (the clock was changed) is a date too.
 */
fun ageText(date: Date, now: Long): String {
    val passed = now - date.time
    val days = calendarDays(date, Date(now))
    return when {
        // The clock on the screen can be a little late
        passed < -2 * MINUTE || days > OLDEST_AGE_DAYS -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(date)
        passed < MINUTE -> "just now"
        passed < HOUR -> ago(passed / MINUTE, "minute")
        passed < 24 * HOUR -> ago(passed / HOUR, "hour")
        days <= 1 -> "yesterday"
        else -> ago(days.toLong(), "day")
    }
}

private fun ago(count: Long, unit: String) = if (count == 1L) "1 $unit ago" else "$count ${unit}s ago"

/** The days between two dates of the calendar, whatever the hour is. */
private fun calendarDays(from: Date, to: Date): Int {
    fun day(date: Date): Long {
        val local = Calendar.getInstance().apply { time = date }
        // In UTC every day has 24 hours
        return Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).run {
            clear()
            set(local[Calendar.YEAR], local[Calendar.MONTH], local[Calendar.DAY_OF_MONTH])
            timeInMillis / (24 * HOUR)
        }
    }
    return (day(to) - day(from)).toInt()
}

/** Date and time of a backup, in the format of the phone. */
fun dateTimeText(date: Date): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(date)

/** "5 backups", "1 backup", "No backups". */
fun countText(backups: Int): String = when (backups) {
    0 -> "No backups"
    1 -> "1 backup"
    else -> "$backups backups"
}

/** How old the last backup is, null when there is none. */
fun GameProfile.lastBackupAge(now: Long): String? {
    val written = lastBackup?.takeIf { backupCount > 0 } ?: return null
    val date = runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).parse(written) }.getOrNull()
    // A date of another format is shown as it is
    return if (date == null) written else ageText(date, now)
}

/** The time, for the texts with an age: it changes once a minute while the screen is open. */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MINUTE / 4)
            val next = System.currentTimeMillis()
            // The same minute again draws nothing
            if (next / MINUTE != now / MINUTE) now = next
        }
    }
    return now
}

/** The folder of the saves as the user knows it: a picked folder is kept as an address. */
fun readablePath(savePath: String): String {
    if (!savePath.startsWith("content://")) return savePath
    val document = Uri.decode(savePath.substringAfter("/document/", savePath.substringAfter("/tree/")))
    val volume = document.substringBefore(':', "")
    val folder = document.substringAfter(':')
    return when {
        !savePath.startsWith("content://com.android.externalstorage.documents/") -> document
        volume == "primary" -> "/storage/emulated/0/$folder"
        volume.isNotEmpty() -> "/storage/$volume/$folder"
        else -> document
    }
}
