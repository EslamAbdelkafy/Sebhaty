package com.tasbeeh.app.domain

import com.tasbeeh.app.data.local.DailyStatEntity
import java.time.DayOfWeek
import java.time.LocalDate

data class BadgeItem(
    val id: String,
    val title: String,
    val description: String,
    val iconEmoji: String,
    val unlocked: Boolean
)

data class StreakSummary(
    val currentStreak: Int,
    val longestStreak: Int,
    val todayTotal: Int,
    val allTimeTotal: Long
)

object StreakAndBadges {

    fun arabicDayName(dayOfWeekValue: Int): String = when (dayOfWeekValue) {
        0 -> "بدون إجازة"
        DayOfWeek.MONDAY.value -> "الإثنين"
        DayOfWeek.TUESDAY.value -> "الثلاثاء"
        DayOfWeek.WEDNESDAY.value -> "الأربعاء"
        DayOfWeek.THURSDAY.value -> "الخميس"
        DayOfWeek.FRIDAY.value -> "الجمعة"
        DayOfWeek.SATURDAY.value -> "السبت"
        DayOfWeek.SUNDAY.value -> "الأحد"
        else -> "الجمعة"
    }

    fun calculateStreak(
        stats: List<DailyStatEntity>,
        minDaily: Int,
        restDayOfWeek: Int,
        today: LocalDate = LocalDate.now()
    ): StreakSummary {
        val threshold = minDaily.coerceAtLeast(1)
        val map = stats.associate { it.dateStr to it.totalCount }
        val todayTotal = map[today.toString()] ?: 0
        val allTimeTotal = stats.sumOf { it.totalCount.toLong() }

        var currentStreak = 0
        var cursor = today

        // If today hasn't reached the goal yet, don't break yesterday's active streak
        val todayQualified = todayTotal >= threshold
        if (!todayQualified) {
            cursor = today.minusDays(1)
        }

        var safety = 0
        while (safety < 3650) {
            safety++
            val count = map[cursor.toString()] ?: 0
            val isRestDay = restDayOfWeek in 1..7 && cursor.dayOfWeek.value == restDayOfWeek
            if (count >= threshold) {
                currentStreak++
                cursor = cursor.minusDays(1)
            } else if (isRestDay) {
                cursor = cursor.minusDays(1)
            } else {
                break
            }
        }

        // Longest streak across all recorded dates
        var longest = currentStreak
        if (stats.isNotEmpty()) {
            val minDate = stats.minOfOrNull { runCatching { LocalDate.parse(it.dateStr) }.getOrNull() ?: today } ?: today
            var scan = minDate
            var running = 0
            while (!scan.isAfter(today)) {
                val count = map[scan.toString()] ?: 0
                val isRestDay = restDayOfWeek in 1..7 && scan.dayOfWeek.value == restDayOfWeek
                if (count >= threshold) {
                    running++
                    if (running > longest) longest = running
                } else if (!isRestDay) {
                    running = 0
                }
                scan = scan.plusDays(1)
            }
        }

        return StreakSummary(
            currentStreak = currentStreak,
            longestStreak = longest,
            todayTotal = todayTotal,
            allTimeTotal = allTimeTotal
        )
    }

    fun evaluateBadges(summary: StreakSummary, totalSessions: Int): List<BadgeItem> {
        val total = summary.allTimeTotal
        val streak = maxOf(summary.currentStreak, summary.longestStreak)
        return listOf(
            BadgeItem(
                id = "first_100",
                title = "البداية المباركة",
                description = "إتمام 100 تسبيحة",
                iconEmoji = "🌱",
                unlocked = total >= 100
            ),
            BadgeItem(
                id = "first_1000",
                title = "الذاكر المداوم",
                description = "إتمام 1,000 تسبيحة",
                iconEmoji = "🌿",
                unlocked = total >= 1_000
            ),
            BadgeItem(
                id = "ten_thousand",
                title = "قلب مطمئن",
                description = "إتمام 10,000 تسبيحة",
                iconEmoji = "✨",
                unlocked = total >= 10_000
            ),
            BadgeItem(
                id = "hundred_thousand",
                title = "من الذاكرين كثيرًا",
                description = "إتمام 100,000 تسبيحة",
                iconEmoji = "👑",
                unlocked = total >= 100_000
            ),
            BadgeItem(
                id = "streak_7",
                title = "أسبوع من الذكر",
                description = "سلسلة مواظبة 7 أيام",
                iconEmoji = "🔥",
                unlocked = streak >= 7
            ),
            BadgeItem(
                id = "streak_30",
                title = "شهر ثابت",
                description = "سلسلة مواظبة 30 يومًا",
                iconEmoji = "🏅",
                unlocked = streak >= 30
            ),
            BadgeItem(
                id = "sessions_25",
                title = "مجالس الذكر",
                description = "إتمام 25 جلسة تسبيح",
                iconEmoji = "📿",
                unlocked = totalSessions >= 25
            )
        )
    }
}
