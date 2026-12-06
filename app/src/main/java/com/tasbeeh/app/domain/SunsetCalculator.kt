package com.tasbeeh.app.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

data class PrayerTimes(
    val fajr: LocalTime,
    val sunrise: LocalTime,
    val dhuhr: LocalTime,
    val asr: LocalTime,
    val maghrib: LocalTime
)

/**
 * Offline solar & prayer-times calculator (NOAA Solar equations + Egyptian General Authority of Survey angles).
 */
object SunsetCalculator {

    private const val ZENITH_OFFICIAL = 90.833
    private const val ZENITH_FAJR_EGYPT = 109.5 // 90 + 19.5 degrees

    fun calculatePrayerTimes(
        latitude: Double,
        longitude: Double,
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
        maghribOffsetMinutes: Int = 0
    ): PrayerTimes {
        val dayOfYear = date.dayOfYear.toDouble()
        val daysInYear = date.lengthOfYear().toDouble()
        val gamma = (2.0 * Math.PI / daysInYear) * (dayOfYear - 1.0)

        val eqTime = equationOfTimeMinutes(gamma)
        val decl = solarDeclinationRad(gamma)
        val latRad = Math.toRadians(latitude.coerceIn(-66.0, 66.0))
        val tzOffsetMinutes = zoneId.rules.getOffset(date.atTime(12, 0)).totalSeconds / 60.0

        val dhuhrMinutes = 720.0 - 4.0 * longitude - eqTime + tzOffsetMinutes

        val fajrHaDeg = hourAngleDeg(latRad, decl, ZENITH_FAJR_EGYPT)
        val sunriseHaDeg = hourAngleDeg(latRad, decl, ZENITH_OFFICIAL)

        val asrAltRad = atan(1.0 / (1.0 + tan(abs(latRad - decl))))
        val asrZenithDeg = 90.0 - Math.toDegrees(asrAltRad)
        val asrHaDeg = hourAngleDeg(latRad, decl, asrZenithDeg)

        val fajr = minutesToLocalTime(dhuhrMinutes - 4.0 * fajrHaDeg)
        val sunrise = minutesToLocalTime(dhuhrMinutes - 4.0 * sunriseHaDeg)
        val dhuhr = minutesToLocalTime(dhuhrMinutes)
        val asr = minutesToLocalTime(dhuhrMinutes + 4.0 * asrHaDeg)
        val maghrib = calculateSunset(
            latitude = latitude,
            longitude = longitude,
            date = date,
            zoneId = zoneId,
            offsetMinutes = maghribOffsetMinutes
        )

        return PrayerTimes(
            fajr = fajr,
            sunrise = sunrise,
            dhuhr = dhuhr,
            asr = asr,
            maghrib = maghrib
        )
    }

    fun calculateSunset(
        latitude: Double,
        longitude: Double,
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
        offsetMinutes: Int = 0
    ): LocalTime {
        val dayOfYear = date.dayOfYear.toDouble()
        val daysInYear = date.lengthOfYear().toDouble()
        val gamma = (2.0 * Math.PI / daysInYear) * (dayOfYear - 1.0 + (18.0 - 12.0) / 24.0)

        val eqTime = equationOfTimeMinutes(gamma)
        val decl = solarDeclinationRad(gamma)
        val latRad = Math.toRadians(latitude.coerceIn(-66.0, 66.0))
        val hourAngleDeg = hourAngleDeg(latRad, decl, ZENITH_OFFICIAL)

        val sunsetUtcMinutes = 720.0 - 4.0 * (longitude - hourAngleDeg) - eqTime
        val tzOffsetSeconds = zoneId.rules.getOffset(date.atTime(12, 0)).totalSeconds
        val tzOffsetMinutes = tzOffsetSeconds / 60.0

        return minutesToLocalTime(sunsetUtcMinutes + tzOffsetMinutes + offsetMinutes)
    }

    private fun equationOfTimeMinutes(gamma: Double): Double =
        229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) -
                0.040849 * sin(2.0 * gamma)
            )

    private fun solarDeclinationRad(gamma: Double): Double =
        0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

    private fun hourAngleDeg(latRad: Double, declRad: Double, zenithDeg: Double): Double {
        val zenithRad = Math.toRadians(zenithDeg)
        val cosHourAngle = (cos(zenithRad) / (cos(latRad) * cos(declRad))) - (tan(latRad) * tan(declRad))
        return Math.toDegrees(acos(cosHourAngle.coerceIn(-1.0, 1.0)))
    }

    private fun minutesToLocalTime(rawMinutes: Double): LocalTime {
        val totalMinutes = ((rawMinutes.roundToInt() % 1440) + 1440) % 1440
        val hour = (totalMinutes / 60).coerceIn(0, 23)
        val minute = (totalMinutes % 60).coerceIn(0, 59)
        return LocalTime.of(hour, minute)
    }
}
