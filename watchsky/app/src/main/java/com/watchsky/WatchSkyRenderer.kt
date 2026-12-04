package com.watchsky

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.LinearGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.view.SurfaceHolder
import androidx.core.graphics.PathParser
import androidx.wear.watchface.ComplicationSlotsManager
import androidx.wear.watchface.CanvasType
import androidx.wear.watchface.DrawMode
import androidx.wear.watchface.Renderer
import androidx.wear.watchface.WatchState
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.style.CurrentUserStyleRepository
import androidx.wear.watchface.style.UserStyle
import androidx.wear.watchface.style.UserStyleSetting
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Ids of the settings in the on-watch Customise menu. Must match [WatchSkyService]. */
object Ids {
    const val LATITUDE = "latitude"
    const val WEATHER = "weather"
    const val MOON = "moon"
    const val BAR = "middle_bar"
    const val LAYOUT = "bottom_layout"
    const val SHOW_DATE = "show_date"
    const val SHADOW = "border_shadow"
    const val DARK_GROUND = "dark_ground"
    const val CX_AOD = "complications_aod"
}

/** Complication slot ids: one long slot under the date, and a left/right pair for the curved layout. */
object Slots {
    const val LONG = 100
    const val LEFT = 101
    const val RIGHT = 102
}

// Gradient stops from the XML, as ARGB. Radial gradients evenly spaced, as the demo draws them.
private val SUN_GLOW = arrayOf(
    "#D9FFF3D6", "#BDFFEEC4", "#9EFFE4A8", "#80FFD98E", "#61F7C978",
    "#45ECB763", "#2BDFA452", "#14D09244", "#00C48238",
).map { Color.parseColor(it) }.toIntArray()

private val MOON_HALO = arrayOf(
    "#8CD2E0FF", "#75C6D8FF", "#60BACFFF", "#4CADC6FF", "#3A9FBDFF",
    "#2A91B4FF", "#1B83ABFF", "#0D74A1FF", "#006598FF",
).map { Color.parseColor(it) }.toIntArray()

private val GROUND_COLORS = arrayOf("#61000000", "#A6000000", "#D7000000", "#F5000000", "#FF000000")
    .map { Color.parseColor(it) }.toIntArray()

private val EDGE_COLORS = arrayOf("#00000000", "#00000000", "#66000000", "#FF000000")
    .map { Color.parseColor(it) }.toIntArray()
private val EDGE_POS = floatArrayOf(0f, 0.95f, 0.985f, 1f)

// Material icons, as the providers draw them (24-unit viewBox)
private const val ICON_BATTERY = "M9,2h6v2h2q0.42,0 0.71,0.29T18,5v16q0,0.42-0.29,0.71T17,22H7q-0.42,0-0.71-0.29T6,21V5q0-0.42 0.29-0.71T7,4h2V2Zm-1,4v14h8V6H8Zm1,5h6v8H9v-8Z"
private const val ICON_STEPS = "M5.9,8a2.6,4.2 0 1,0 5.2,0a2.6,4.2 0 1,0 -5.2,0ZM6.3,15.6a2.2,1.9 0 1,0 4.4,0a2.2,1.9 0 1,0 -4.4,0ZM12.9,11a2.6,4.2 0 1,0 5.2,0a2.6,4.2 0 1,0 -5.2,0ZM13.3,18.6a2.2,1.9 0 1,0 4.4,0a2.2,1.9 0 1,0 -4.4,0Z"

// Curved pair geometry (degrees clockwise from 12 o'clock, radii in 450-unit space)
private const val ARC_R = 165.0
private const val ARC_TEXT_R = 173.0          // ARC_R + 8: the baseline, so 22 px glyphs centre on the arc
private val ARC_RECT = RectF(60f, 60f, 390f, 390f)


/**
 * Draws the face. The canvas is the demo's 450×450 space, scaled to the screen.
 * Everything here follows watchsky.js; comments name the function they come from.
 */
class WatchSkyRenderer(
    private val context: Context,
    surfaceHolder: SurfaceHolder,
    private val styleRepository: CurrentUserStyleRepository,
    watchState: WatchState,
    private val complications: ComplicationSlotsManager,
    private val settings: List<UserStyleSetting>,
) : Renderer.CanvasRenderer2<WatchSkyRenderer.SharedAssets>(
    surfaceHolder,
    styleRepository,
    watchState,
    CanvasType.HARDWARE,
    1000L,
    false,
) {

    class SharedAssets : Renderer.SharedAssets {
        override fun onDestroy() {}
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val body: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val clockLight: Typeface = Typeface.create(body, 300, false)
    private val clockThin: Typeface = Typeface.create(body, 100, false)
    private val fahrenheit = Locale.getDefault().country in setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW")
    private val drawables = HashMap<Int, Drawable>()
    private val settingsById by lazy { settings.associateBy { idText(it.id.value) } }

    /** Ids come back as strings or byte arrays depending on the type. */
private fun idText(v: Any): String = if (v is ByteArray) String(v) else v.toString()

    /** The current choice for a setting, by its id. Booleans come back as "true" or "false". */
    private fun UserStyle.choice(settingId: String): String? {
        val setting = settingsById[settingId] ?: return null
        val option = this[setting] ?: return null
        (option as? UserStyleSetting.BooleanUserStyleSetting.BooleanOption)?.let { return if (it.value) "true" else "false" }
        return idText(option.id.value)
    }
    private val batteryIcon: Path by lazy { PathParser.createPathFromPathData(ICON_BATTERY) }
    private val stepsIcon: Path by lazy { PathParser.createPathFromPathData(ICON_STEPS) }

    // Where the last frame landed on screen, for turning taps back into the 450-unit space
    private var scale = 1f
    private var offX = 0f
    private var offY = 0f

    override suspend fun createSharedAssets(): SharedAssets = SharedAssets()

    override fun render(canvas: Canvas, bounds: Rect, zonedDateTime: ZonedDateTime, sharedAssets: SharedAssets) {
        val ambient = renderParameters.drawMode == DrawMode.AMBIENT
        val style = styleRepository.userStyle.value

        val lat = style.choice(Ids.LATITUDE)?.removePrefix("lat_")?.toDoubleOrNull() ?: 40.0
        val weather = style.choice(Ids.WEATHER) ?: "partly"
        val wx = weatherOf(weather)
        val moonId = style.choice(Ids.MOON) ?: "live"
        val bar = style.choice(Ids.BAR) ?: "seconds"
        val curved = style.choice(Ids.LAYOUT) == "curved"
        val showDate = style.choice(Ids.SHOW_DATE) != "false"
        val shadow = style.choice(Ids.SHADOW) == "true"
        val darkGround = style.choice(Ids.DARK_GROUND) == "true"
        val cxAod = style.choice(Ids.CX_AOD) != "false"

        val now = zonedDateTime
        val ms = now.toInstant().toEpochMilli()
        val instant = now.toInstant()
        val t = now.hour + now.minute / 60.0 + now.second / 3600.0
        val day = sunDay(now, lat)
        val sun = sunAt(t, day)

        scale = bounds.width() / 450f
        offX = bounds.left.toFloat()
        offY = bounds.top.toFloat()

        canvas.drawColor(Color.BLACK)
        canvas.save()
        canvas.translate(offX, offY)
        canvas.scale(scale, scale)

        if (!ambient) {
            drawDay(canvas, now, ms, t, lat, day, sun, wx, moonId, showDate, darkGround)
        }
        drawBar(canvas, bar, now, ambient)
        if (!ambient || cxAod) {
            if (curved) drawCurved(canvas, instant) else drawLongComplication(canvas, instant)
        }
        drawClock(canvas, now, ambient)
        if (shadow) {
            paint.shader = RadialGradient(225f, 225f, 225f, EDGE_COLORS, EDGE_POS, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, 450f, 450f, paint)
            paint.shader = null
        }

        canvas.restore()
    }

    override fun renderHighlightLayer(canvas: Canvas, bounds: Rect, zonedDateTime: ZonedDateTime, sharedAssets: SharedAssets) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
    }

    // -----------------------------------------------------------------------
    // The day: sky, dark ground, horizon, arc, stars, sun or moon, weather, date
    // -----------------------------------------------------------------------

    private fun drawDay(
        c: Canvas, now: ZonedDateTime, ms: Long, t: Double, lat: Double, day: SunDay, sun: SunNow,
        wx: Weather, moonId: String, showDate: Boolean, darkGround: Boolean,
    ) {
        // The sky. Dark ground squeezes it into the top 315 px, so it ends at the horizon.
        val colors = skyColors(sun.sinAlt, wx.bucket ?: "clear")
        c.save()
        if (darkGround) c.scale(1f, 0.7f)
        paint.shader = LinearGradient(0f, 0f, 0f, 450f, colors.top, colors.bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 450f, 450f, paint)
        paint.shader = null
        c.restore()

        if (darkGround) {
            paint.shader = LinearGradient(0f, 270f, 0f, 315f, GROUND_COLORS, null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 270f, 450f, 320f, paint)
            paint.shader = null
        }

        // Horizon line, and the dashed arc the sun and moon ride
        paint.color = Color.argb(31, 255, 255, 255)
        c.drawRect(0f, 270f, 450f, 271f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.argb(38, 255, 255, 255)
        paint.pathEffect = DashPathEffect(floatArrayOf(2f, 4f), 0f)
        c.drawArc(ARC_RECT, 180f, 180f, false, paint)
        paint.pathEffect = null
        paint.style = Paint.Style.FILL

        drawStars(c, t, lat, starAlpha(sun.sinAlt))

        // Sun or moon on the arc
        c.save()
        c.rotate(orbitAngle(sun, day).toFloat(), 225f, 225f)
        if (sun.up) {
            drawSun(c, sun.sinAlt)
        } else {
            val phase = if (moonId == "live") moonPhase(ms) else (MOON_FRACTIONS[moonId] ?: 0.0)
            drawMoon(c, phase, moonId == "new")
        }
        c.restore()

        // Weather glyph and temperature
        if (wx.bucket != null) {
            wx.icon?.let { id ->
                val d = drawable(id)
                d.setBounds(170, 20, 266, 116)
                d.alpha = wx.alpha
                d.draw(c)
                d.alpha = 255
            }
            val temp = if (fahrenheit) "${(wx.temp * 1.8 + 32).roundToInt()}°F" else "${wx.temp}°C"
            text(c, temp, 225f, 138f, 28f, 0.9f)
        }

        if (showDate) {
            val wd = now.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH))
            val mo = now.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH))
            text(c, "$wd · $mo ${now.dayOfMonth}", 225f, 305f, 28f, 0.85f)
        }
    }

    /** Sun, glow and cream, with the glow growing as the sun climbs (drawSun in the demo's sun block). */
    private fun drawSun(c: Canvas, sinAlt: Double) {
        val k = 0.5 + 0.5 * clamp(sinAlt / sinD(25.0))
        val r = (40 * k).toFloat()
        paint.shader = RadialGradient(225f, 60f, r, SUN_GLOW, null, Shader.TileMode.CLAMP)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)       // blendMode PLUS
        c.drawCircle(225f, 60f, r, paint)
        paint.shader = null
        paint.xfermode = null

        paint.color = Color.parseColor("#E8A54A")
        c.drawCircle(225f, 60f, 15f, paint)
        paint.color = Color.parseColor("#FFF5D8")
        paint.alpha = (255 * clamp(sinAlt)).roundToInt()               // ochre on the horizon, whiter higher up
        c.drawCircle(225f, 60f, 15f, paint)
        paint.alpha = 255
    }

    /** The moon and its halo, drawn as the demo's drawMoon does. */
    private fun drawMoon(c: Canvas, p: Double, isNew: Boolean) {
        val cosP = cos(2 * Math.PI * p)

        paint.shader = RadialGradient(225f, 60f, 40f, MOON_HALO, null, Shader.TileMode.CLAMP)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)    // blendMode SCREEN
        paint.alpha = (255 * (1 - cosP) / 2).roundToInt()
        c.drawCircle(225f, 60f, 40f, paint)
        paint.shader = null
        paint.xfermode = null
        paint.alpha = 255

        c.save()
        c.clipPath(Path().apply { addCircle(225f, 60f, 15f, Path.Direction.CW) })
        if (isNew) {
            paint.color = Color.parseColor("#121C2F")                 // flat disc, a shade lighter than the shadow
            c.drawCircle(225f, 60f, 15f, paint)
        } else {
            paint.color = Color.parseColor("#030B1C")                 // the shadow side
            c.drawCircle(225f, 60f, 15f, paint)
            // Waxing lights the right half, waning the left
            paint.color = Color.parseColor("#E8EEF9")
            c.drawRect(if (p < 0.5) 225f else 210f, 45f, (if (p < 0.5) 240f else 225f), 75f, paint)
            // The terminator: crescent eats in, gibbous fills out
            paint.color = if (cosP > 0) Color.parseColor("#030B1C") else Color.parseColor("#E8EEF9")
            c.drawOval(RectF(225f - 15f * abs(cosP).toFloat(), 45f, 225f + 15f * abs(cosP).toFloat(), 75f), paint)
        }
        c.restore()
    }

    /** Stars wheel 15° an hour about the pole, which sits |latitude| below the horizon (drawStars). */
    private fun drawStars(c: Canvas, t: Double, lat: Double, alpha: Double) {
        if (alpha <= 0.0) return
        c.save()
        c.clipRect(0f, 0f, 450f, 270f)
        c.rotate(((15 * t) % 360).toFloat(), 225f, (270 + 2.5 * abs(lat)).toFloat())
        var i = 0
        while (i < STAR_DATA.size) {
            val x = STAR_DATA[i]
            val y = STAR_DATA[i + 1]
            val s = STAR_DATA[i + 2]
            paint.color = Color.rgb(0xE8, 0xEE, 0xF9)
            paint.alpha = (255 * alpha * (if (s > 2) 0.784 else 0.6)).roundToInt()
            c.drawCircle(x - 220 + s / 2f, y + s / 2f, s / 2f, paint)
            i += 3
        }
        paint.alpha = 255
        c.restore()
    }

    // -----------------------------------------------------------------------
    // The middle bar: seconds, minutes or battery. Seconds hide in always-on.
    // -----------------------------------------------------------------------

    private fun drawBar(c: Canvas, bar: String, now: ZonedDateTime, ambient: Boolean) {
        val sec = bar == "seconds"
        if (bar == "off" || (sec && ambient)) return
        val f = when {
            sec -> now.second / 60.0
            bar == "minutes" -> (now.minute + now.second / 60.0) / 60.0
            bar == "battery" -> batteryPercent() / 100.0
            else -> 0.0
        }
        paint.color = Color.argb(153, 255, 255, 255)
        c.drawRect(0f, 270f, (450 * f).toFloat(), 272f, paint)
    }

    // -----------------------------------------------------------------------
    // Complications
    // -----------------------------------------------------------------------

    /** Single line: the next event's time under the date, then its title (drawn from the slot data). */
    private fun drawLongComplication(c: Canvas, ms: java.time.Instant) {
        when (val d = complicationData(Slots.LONG)) {
            is LongTextComplicationData -> {
                d.title?.getTextAt(context.resources, ms)?.let { text(c, it.toString(), 225f, 339f, 28f, 0.85f) }
                text(c, d.text.getTextAt(context.resources, ms).toString(), 225f, 370f, 26f, 0.85f)
            }
            is ShortTextComplicationData -> text(c, d.text.getTextAt(context.resources, ms).toString(), 225f, 370f, 26f, 0.85f)
            else -> Unit
        }
    }

    /** The curved pair (drawCurved in the demo): battery on the right, steps on the left, both on the sun's arc. */
    private fun drawCurved(c: Canvas, ms: java.time.Instant) {
        // Right: battery as a ranged value. Track, fill, icon, then the figure.
        val batt = (complicationData(Slots.RIGHT) as? RangedValueComplicationData)
            ?.let { r -> ((r.value - r.min) / (r.max - r.min) * 100).roundToInt().coerceIn(0, 100) }
            ?: batteryPercent()
        val pct = "$batt%"
        val span = clamp(46 - pct.length * 4.5, 0.0, 46.0)
        val from = 112 + span
        arcStroke(c, from, 112.0, 4f, 0.2f)
        val f = batt / 100.0
        arcStroke(c, from, from - f * span + if (f > 0) 0.0 else 0.01, 5f, 1f)

        val iconDeg = deg(26.0 / ARC_R)
        val batteryPath = arcPath(ARC_TEXT_R, 171.0, 100.0)
        setText(22f, Paint.Align.LEFT, body)
        c.drawTextOnPath("\u00A0$pct", batteryPath, (rad(iconDeg) * ARC_TEXT_R).toFloat(), 0f, textPaint)
        placeIcon(c, batteryIcon, 171 - iconDeg / 2)

        // Left: steps, short text with an icon, centred between two bars
        val steps = (complicationData(Slots.LEFT) as? ShortTextComplicationData)
            ?.text?.getTextAt(context.resources, ms)?.toString() ?: return
        val gap = clamp(21.5 - (steps.length + 2.5) * 2.25, 0.0, 21.5)
        arcStroke(c, 189.0, 189.0 + gap, 5f, 1f)
        arcStroke(c, 248.0 - gap, 248.0, 5f, 1f)

        val label = "$steps\u00A0"
        setText(22f, Paint.Align.LEFT, body)
        val tw = textPaint.measureText(label)
        val arcLen = rad(83.0) * ARC_TEXT_R            // from 260° round to 177°
        val start = (arcLen / 2 - tw / 2 - 13).toFloat()  // the text is centred, nudged 13 px as the demo does
        c.drawTextOnPath(label, arcPath(ARC_TEXT_R, 260.0, 177.0), start, 0f, textPaint)
        val iconPos = start + tw + 13                   // the icon sits just past the text, nearest 6 o'clock
        placeIcon(c, stepsIcon, 260 - deg(iconPos / ARC_R))
    }

    private fun complicationData(slot: Int): ComplicationData? =
        complications.complicationSlots[slot]?.complicationData?.value

    // -----------------------------------------------------------------------
    // The clock. Thin in always-on, with a soft shadow when interactive.
    // -----------------------------------------------------------------------

    private fun drawClock(c: Canvas, now: ZonedDateTime, ambient: Boolean) {
        val is24 = DateFormat.is24HourFormat(context)
        val hh = if (is24) now.hour else (now.hour % 12).let { if (it == 0) 12 else it }
        textPaint.typeface = if (ambient) clockThin else clockLight
        textPaint.textSize = 97f
        textPaint.textAlign = Paint.Align.CENTER
        if (!ambient) textPaint.setShadowLayer(12f, 0f, 2f, Color.argb(102, 0, 0, 0))
        c.drawText("%02d:%02d".format(hh, now.minute), 225f, 260f, textPaint)
        textPaint.clearShadowLayer()
        textPaint.alpha = 255
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private fun setText(size: Float, align: Paint.Align, tf: Typeface) {
        textPaint.textSize = size
        textPaint.textAlign = align
        textPaint.typeface = tf
        textPaint.alpha = 255
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, alpha: Float) {
        setText(size, Paint.Align.CENTER, body)
        textPaint.alpha = (255 * alpha).roundToInt()
        c.drawText(s, x, y, textPaint)
        textPaint.alpha = 255
    }

    /** An arc from clock angle a1 to a2 (clockwise from 12), on the sun's circle. */
    private fun arcStroke(c: Canvas, a1: Double, a2: Double, width: Float, alpha: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Color.WHITE
        paint.alpha = (255 * alpha).roundToInt()
        c.drawArc(ARC_RECT, (a1 - 90).toFloat(), (a2 - a1).toFloat(), false, paint)
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT
        paint.alpha = 255
    }

    /** A path along an arc, running from a1 to a2. Direction matters: text follows it. */
    private fun arcPath(r: Double, a1: Double, a2: Double): Path {
        val p = Path()
        p.addArc(RectF((225 - r).toFloat(), (225 - r).toFloat(), (225 + r).toFloat(), (225 + r).toFloat()),
            (a1 - 90).toFloat(), (a2 - a1).toFloat())
        return p
    }

    /** An icon on the arc, its top towards the centre (upright at 6 o'clock). */
    private fun placeIcon(c: Canvas, icon: Path, a: Double) {
        val x = 225 + ARC_R * sin(rad(a))
        val y = 225 - ARC_R * cos(rad(a))
        c.save()
        c.translate(x.toFloat(), y.toFloat())
        c.rotate((a - 180).toFloat())
        c.translate(-13f, -13f)
        c.scale(1.0833f, 1.0833f)
        paint.color = Color.WHITE
        c.drawPath(icon, paint)
        c.restore()
    }

    private fun drawable(id: Int): Drawable = drawables.getOrPut(id) { context.getDrawable(id)!! }

    private fun batteryPercent(): Int {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 0
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return if (level < 0 || scale <= 0) 0 else level * 100 / scale
    }

    /** Taps: the time opens alarms, the date opens the calendar. Complications handle their own taps. */
    fun onTap(xPx: Int, yPx: Int) {
        val x = (xPx - offX) / scale
        val y = (yPx - offY) / scale
        when {
            x in 100f..350f && y in 180f..275f -> launch(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            x in 120f..330f && y in 280f..320f -> launch(
                Intent(Intent.ACTION_VIEW).setData(
                    CalendarContract.CONTENT_URI.buildUpon()
                        .appendPath("time")
                        .appendPath(System.currentTimeMillis().toString())
                        .build()
                )
            )
        }
    }

    private fun launch(i: Intent) {
        try {
            context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            // No clock or calendar app installed; nothing to open
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        drawables.clear()
    }
}

