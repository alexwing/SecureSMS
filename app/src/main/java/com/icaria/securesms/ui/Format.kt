package com.icaria.securesms.ui

import android.text.format.DateUtils
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

object Format {
    fun shortDate(millis: Long): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = millis }
        return when {
            DateUtils.isToday(millis) -> DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(millis))
            now.get(Calendar.YEAR) == then.get(Calendar.YEAR) ->
                DateUtils.formatDateTime(null, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR)
            else -> DateFormat.getDateInstance(DateFormat.SHORT).format(Date(millis))
        }
    }

    fun dateTime(millis: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
}
