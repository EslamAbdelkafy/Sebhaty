package com.tasbeeh.app.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Offline sunset calculator based on the NOAA Solar Calculation equations.
 */
object SunsetCalculator {

    private const val ZENITH_OFFICIAL = 90.833

    fun calculateSunset(
        latitude: Double,
        longitude: Double,
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
        offsetMinutes: Int = 0
    ): LocalTime {
        val dayOfYear = date.dayOfYear.toDouble()
        val gamma = (2.0 * Math.PI / 365.0) * (dayOfYear - 1.0 + (18.0 - 12.0) / 24.0)

        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) -
                0.040849 * sin(2.0 * gamma)
            )

        val decl = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

        val latRad = Math.toRadians(latitude.coerceIn(-66.0, 66.0))
        val zenithRad = Math.toRadians(ZENITH_OFFICIAL)

        val cosHourAngle = (cos(zenithRad) / (cos(latRad) * cos(decl))) - (tan(latRad) * tan(decl))
        val clampedCos = cosHourAngle.coerceIn(-1.0, 1.0)
        // Sunset uses the negative hour angle -> positive offset after solar noon
        val hourAngleDeg = Math.toDegrees(acos(clampedCos))

        val sunsetUtcMinutes = 720.0 - 4.0 * (longitude - hourAngleDeg) - eqTime
        val tzOffsetSeconds = zoneId.rules.getOffset(date.atTime(12, 0)).totalSeconds
        val tzOffsetMinutes = tzOffsetSeconds / 60.0

        var localMinutes = sunsetUtcMinutes + tzOffsetMinutes + offsetMinutes
        localMinutes = ((localMinutes % 1440.0) + 1440.0) % 1440.0

        val hour = floor(localMinutes / 60.0).toInt().coerceIn(0, 23)
        val minute = floor(localMinutes % 60.0).toInt().coerceIn(0, 59)
        return LocalTime.of(hour, minute)
    }
}
