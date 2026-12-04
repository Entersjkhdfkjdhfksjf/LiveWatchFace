package com.watchsky

import android.graphics.Color
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Ported from watchsky.js: the solar model, the sky layers, the moon and the weather.

internal fun rad(d: Double) = d * PI / 180.0
internal fun deg(r: Double) = r * 180.0 / PI
internal fun sinD(d: Double) = sin(rad(d))
internal fun clamp(v: Double, lo: Double = 0.0, hi: Double = 1.0) = min(hi, max(lo, v))

/** What depends on the day: sin(declination) and cos(declination) terms, equation of time, DST, half-day. */
class SunDay(val a: Double, val b: Double, val eot: Double, val dst: Double, val h0: Double)

/** The sun at one moment: hour angle H (degrees, solar noon = 0), sin(altitude), and whether it is up. */
class SunNow(val h: Double, val sinAlt: Double, val up: Boolean)

/** Solar model for a latitude band. The face knows the band and the date, not a location: solar noon is 12:00 local. */
fun sunDay(zdt: ZonedDateTime, lat: Double): SunDay {
    val g = rad(360.0 * (zdt.dayOfYear - 81) / 365.0)   // 0 at the March equinox
    val sd = 0.3978 * sin(g)                             // sin(declination); 0.3978 = sin(23.44°)
    val cd = sqrt(1 - sd * sd)
    val a = sinD(lat) * sd
    val b = cos(rad(lat)) * cd
    val eot = 9.87 * sin(2 * g) - 7.53 * cos(g) - 1.5 * sin(g)   // minutes
    val dst = if (zdt.zone.rules.isDaylightSavings(zdt.toInstant())) 1.0 else 0.0
    // Horizon at -0.833° (refraction plus half the disc). The clamp gives polar day and polar night.
    val h0 = deg(acos(clamp((-0.0145 - a) / b, -1.0, 1.0)))
    return SunDay(a, b, eot, dst, h0)
}

/** The sun at clock hour t. */
fun sunAt(t: Double, day: SunDay): SunNow {
    val h = ((15 * (t - day.dst + day.eot / 60 - 12) + 540) % 360) - 180
    return SunNow(h, day.a + day.b * cos(rad(h)), day.h0 > abs(h))
}

/** Where the sun or moon sits on the dashed arc: -90° at sunrise, 0 at the top, +90° at sunset. */
fun orbitAngle(sun: SunNow, day: SunDay): Double {
    if (sun.up) return 90 * sun.h / day.h0
    val night = 360 - 2 * day.h0
    return if (night > 0) (((sun.h + 360 - day.h0) % 360) / night) * 180 - 90 else 90.0
}

/** Stars: all out once the sun is 18° down, gone by 6° down. */
fun starAlpha(sinAlt: Double): Double = clamp((sinD(-6.0) - sinAlt) / (sinD(-6.0) - sinD(-18.0)))

// ---------------------------------------------------------------------------
// Sky palettes (watchface.xml day_layers, opaque alpha dropped)
// ---------------------------------------------------------------------------

private class Pal(val top: String, val bot: String)
private class Layer(val lo: Double, val hi: Double, val fixed: Pal?, val byBucket: Map<String, Pal>?)

private val BASE = Pal("#01030C", "#0D0548")

private val LAYERS = listOf(
    Layer(-18.0, -12.0, Pal("#0D0548", "#202B7A"), null),          // nautical twilight
    Layer(-12.0, -6.0, Pal("#202B7A", "#063AB0"), null),           // blue hour
    Layer(-6.0, -1.0, null, mapOf(                                  // civil twilight
        "clear" to Pal("#4E518B", "#E5793F"), "partly" to Pal("#4A4078", "#FF6B3D"),
        "overcast" to Pal("#551F60", "#A05F38"), "stormy" to Pal("#2A2E3A", "#5A3038"))),
    Layer(-1.0, 8.0, null, mapOf(                                   // golden hour
        "clear" to Pal("#54AAD1", "#F2C460"), "partly" to Pal("#6FA8C8", "#FFB347"),
        "overcast" to Pal("#6A4670", "#B58A55"), "stormy" to Pal("#3A4250", "#6E5A50"))),
    Layer(8.0, 25.0, null, mapOf(                                   // day
        "clear" to Pal("#2B5C8F", "#54AAD1"), "partly" to Pal("#4D7AA8", "#8FB6D8"),
        "overcast" to Pal("#6A7480", "#9DA8B2"), "stormy" to Pal("#353C45", "#52595E"))),
)

private fun rgbOf(hex: String): DoubleArray {
    val c = Color.parseColor(hex)
    return doubleArrayOf(Color.red(c).toDouble(), Color.green(c).toDouble(), Color.blue(c).toDouble())
}

private fun mix(a: DoubleArray, b: DoubleArray, t: Double) = DoubleArray(3) { a[it] + (b[it] - a[it]) * t }

private fun ramp(sinAlt: Double, lo: Double, hi: Double) = clamp((sinAlt - sinD(lo)) / (sinD(hi) - sinD(lo)))

class SkyColors(val top: Int, val bottom: Int)

/** The sky at this altitude: the base, then each layer composited over it at its ramp. */
fun skyColors(sinAlt: Double, bucket: String): SkyColors {
    var top = rgbOf(BASE.top)
    var bot = rgbOf(BASE.bot)
    for (l in LAYERS) {
        val a = ramp(sinAlt, l.lo, l.hi)
        if (a <= 0.0) continue
        val p = l.fixed ?: l.byBucket!![bucket] ?: l.byBucket!!.getValue("clear")
        top = mix(top, rgbOf(p.top), a)
        bot = mix(bot, rgbOf(p.bot), a)
    }
    return SkyColors(toColor(top), toColor(bot))
}

private fun toColor(c: DoubleArray) = Color.rgb(c[0].roundToInt(), c[1].roundToInt(), c[2].roundToInt())

// ---------------------------------------------------------------------------
// Weather. The demo's WEATHER table: which sky bucket, which glyph, and its alpha.
// Temperatures are the demo's sample readings; wire a real weather source here.
// ---------------------------------------------------------------------------

class Weather(val bucket: String?, val icon: Int?, val alpha: Int, val temp: Int)

fun weatherOf(id: String): Weather = when (id) {
    "off" -> Weather(null, null, 0, 0)
    "clear" -> Weather("clear", null, 0, 24)
    "partly" -> Weather("partly", R.drawable.weather_cloudy, 220, 21)
    "cloudy" -> Weather("overcast", R.drawable.weather_cloudy, 220, 17)
    "fog" -> Weather("overcast", R.drawable.weather_fog, 215, 11)
    "rain" -> Weather("stormy", R.drawable.weather_rain, 235, 14)
    "storm" -> Weather("stormy", R.drawable.weather_storm, 245, 19)
    "snow" -> Weather("overcast", R.drawable.weather_snow, 235, -2)
    else -> Weather(null, null, 0, 0)
}

// ---------------------------------------------------------------------------
// Moon
// ---------------------------------------------------------------------------

private val MOON_REF = ZonedDateTime.of(2000, 1, 6, 18, 14, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

/** Moon age as a fraction of the synodic month: 0 new, 0.5 full. */
fun moonPhase(epochMillis: Long): Double {
    val days = (epochMillis - MOON_REF) / 864e5
    val p = (days / 29.530588853) % 1.0
    return if (p < 0) p + 1 else p
}

/** The fixed moon options, as fractions of the month. */
val MOON_FRACTIONS = mapOf(
    "new" to 0.0, "waxing_crescent" to 0.125, "first_quarter" to 0.25, "waxing_gibbous" to 0.375,
    "full" to 0.5, "waning_gibbous" to 0.625, "last_quarter" to 0.75, "waning_crescent" to 0.875,
)
