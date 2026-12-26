package io.github.mimimimineko.luma.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/** 通信がなくても出せるように、日の出と日の入りは端末の中で計算する。白夜や極夜では null。 */
data class SunTimes(val rise: ZonedDateTime?, val set: ZonedDateTime?) {
    companion object {
        private const val J2000 = 2451545.0
        private const val UNIX_EPOCH_JULIAN = 2440587.5

        fun of(date: LocalDate, latitude: Double, longitude: Double, zone: ZoneId): SunTimes {
            val noon = date.atTime(12, 0).atZone(zone).withZoneSameInstant(ZoneOffset.UTC)
            val day = Math.round(noon.toInstant().toEpochMilli() / 86_400_000.0 + UNIX_EPOCH_JULIAN - J2000 + longitude / 360)
            val transitMean = day - longitude / 360
            val anomaly = rad((357.5291 + 0.98560028 * transitMean) % 360)
            val center = 1.9148 * sin(anomaly) + 0.02 * sin(2 * anomaly) + 0.0003 * sin(3 * anomaly)
            val ecliptic = rad((Math.toDegrees(anomaly) + center + 180 + 102.9372) % 360)
            val transit = J2000 + transitMean + 0.0053 * sin(anomaly) - 0.0069 * sin(2 * ecliptic)
            val declination = asin(sin(ecliptic) * sin(rad(23.4397)))
            val lat = rad(latitude)
            val cosHour = (sin(rad(-0.833)) - sin(lat) * sin(declination)) / (cos(lat) * cos(declination))
            if (cosHour !in -1.0..1.0) return SunTimes(null, null)
            val half = acos(cosHour) / (2 * PI)
            return SunTimes(instant(transit - half).atZone(zone), instant(transit + half).atZone(zone))
        }

        private fun rad(degrees: Double) = degrees * PI / 180
        private fun instant(julian: Double) = Instant.ofEpochMilli(((julian - UNIX_EPOCH_JULIAN) * 86_400_000).toLong())
    }
}

enum class TimeOfDay { MORNING, DAY, EVENING, NIGHT }

fun SunTimes.timeOfDay(now: ZonedDateTime): TimeOfDay {
    if (rise == null || set == null) return if (now.hour in 6..17) TimeOfDay.DAY else TimeOfDay.NIGHT
    fun minutesAfter(t: ZonedDateTime) = Duration.between(t, now).toMinutes()
    return when {
        minutesAfter(rise) < -30 || minutesAfter(set) >= 30 -> TimeOfDay.NIGHT
        minutesAfter(rise) < 90 -> TimeOfDay.MORNING
        minutesAfter(set) >= -60 -> TimeOfDay.EVENING
        else -> TimeOfDay.DAY
    }
}
