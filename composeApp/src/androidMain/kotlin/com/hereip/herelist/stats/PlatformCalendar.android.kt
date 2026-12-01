package com.hereip.herelist.stats

import java.util.Calendar

private fun calendarForEpoch(epochMs: Long): Calendar {
    return Calendar.getInstance().apply {
        timeInMillis = epochMs
    }
}

private fun Calendar.toDayKey(): Long {
    val year = get(Calendar.YEAR).toLong()
    val month = (get(Calendar.MONTH) + 1).toLong()
    val day = get(Calendar.DAY_OF_MONTH).toLong()
    return year * 10_000L + month * 100L + day
}

private fun Calendar.shortRuWeekday(): String = when (get(Calendar.DAY_OF_WEEK)) {
    Calendar.MONDAY -> "Пн"
    Calendar.TUESDAY -> "Вт"
    Calendar.WEDNESDAY -> "Ср"
    Calendar.THURSDAY -> "Чт"
    Calendar.FRIDAY -> "Пт"
    Calendar.SATURDAY -> "Сб"
    Calendar.SUNDAY -> "Вс"
    else -> "—"
}

actual fun resolveLocalDayKey(epochMs: Long): Long = calendarForEpoch(epochMs).toDayKey()

actual fun buildRecentWeekDaySlots(nowMs: Long): List<DaySlot> {
    val cal = calendarForEpoch(nowMs).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -6)
    }
    return List(7) {
        val slot = DaySlot(
            dayKey = cal.toDayKey(),
            shortLabel = cal.shortRuWeekday(),
            startOfDayMs = cal.timeInMillis
        )
        cal.add(Calendar.DAY_OF_YEAR, 1)
        slot
    }
}
