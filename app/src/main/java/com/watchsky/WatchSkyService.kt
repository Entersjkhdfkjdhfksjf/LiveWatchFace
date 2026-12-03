package com.watchsky

import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.view.SurfaceHolder
import androidx.wear.watchface.CanvasComplicationFactory
import androidx.wear.watchface.ComplicationSlot
import androidx.wear.watchface.complications.ComplicationSlotBounds
import androidx.wear.watchface.ComplicationSlotsManager
import androidx.wear.watchface.TapEvent
import androidx.wear.watchface.WatchFace
import androidx.wear.watchface.WatchFaceService
import androidx.wear.watchface.WatchFaceType
import androidx.wear.watchface.WatchState
import androidx.wear.watchface.complications.DefaultComplicationDataSourcePolicy
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.datasource.SystemDataSources
import androidx.wear.watchface.complications.rendering.CanvasComplicationDrawable
import androidx.wear.watchface.complications.rendering.ComplicationDrawable
import androidx.wear.watchface.style.CurrentUserStyleRepository
import androidx.wear.watchface.style.UserStyleSchema
import androidx.wear.watchface.style.UserStyleSetting
import androidx.wear.watchface.style.WatchFaceLayer

/** WatchFace.TapListener tap type for a completed tap (the documented value, 1). */
private const val TAP_TYPE_TAP = 1

/** One choice in a Customise list: its id, its name, and an optional preview icon. */
internal class Opt(val id: String, val name: Int, val icon: Int? = null)

/**
 * WatchSky for Wear OS. The Customise menu on the watch is built from [createUserStyleSchema]:
 * latitude, weather, moon, middle bar, bottom layout, and the four switches.
 */
class WatchSkyService : WatchFaceService() {

    private val weatherOptions = listOf(
        Opt("partly", R.string.opt_weather_partly, R.drawable.weather_cloudy),
        Opt("off", R.string.opt_weather_off, R.drawable.weather_setting),
        Opt("clear", R.string.opt_weather_clear),
        Opt("cloudy", R.string.opt_weather_cloudy, R.drawable.weather_cloudy),
        Opt("fog", R.string.opt_weather_fog, R.drawable.weather_fog),
        Opt("rain", R.string.opt_weather_rain, R.drawable.weather_rain),
        Opt("storm", R.string.opt_weather_storm, R.drawable.weather_storm),
        Opt("snow", R.string.opt_weather_snow, R.drawable.weather_snow),
    )

    private val moonOptions = listOf(
        Opt("live", R.string.opt_moon_live, R.drawable.moon_live),
        Opt("new", R.string.opt_moon_new, R.drawable.moon_new),
        Opt("waxing_crescent", R.string.opt_moon_waxing_crescent, R.drawable.moon_waxing_crescent),
        Opt("first_quarter", R.string.opt_moon_first_quarter, R.drawable.moon_first_quarter),
        Opt("waxing_gibbous", R.string.opt_moon_waxing_gibbous, R.drawable.moon_waxing_gibbous),
        Opt("full", R.string.opt_moon_full, R.drawable.moon_full),
        Opt("waning_gibbous", R.string.opt_moon_waning_gibbous, R.drawable.moon_waning_gibbous),
        Opt("last_quarter", R.string.opt_moon_last_quarter, R.drawable.moon_last_quarter),
        Opt("waning_crescent", R.string.opt_moon_waning_crescent, R.drawable.moon_waning_crescent),
    )

    private val barOptions = listOf(
        Opt("seconds", R.string.opt_bar_seconds, R.drawable.middle_bar_seconds),
        Opt("minutes", R.string.opt_bar_minutes, R.drawable.middle_bar_minutes),
        Opt("battery", R.string.opt_bar_battery, R.drawable.middle_bar_battery),
        Opt("off", R.string.opt_bar_off, R.drawable.middle_bar_disabled),
    )

    private val layoutOptions = listOf(
        Opt("long", R.string.opt_layout_long, R.drawable.layout_long),
        Opt("curved", R.string.opt_layout_curved, R.drawable.layout_curved),
    )

    // The settings, kept so the renderer can read the user's choices by id
    private var settings: List<UserStyleSetting> = emptyList()

    override fun createUserStyleSchema(): UserStyleSchema {
        val layers = listOf(WatchFaceLayer.BASE, WatchFaceLayer.COMPLICATIONS)
        val all = listOf(
                listSetting(Ids.LATITUDE, R.string.setting_latitude, R.string.setting_latitude_desc, null,
                    LAT_OPTIONS, layers),
                listSetting(Ids.WEATHER, R.string.setting_weather, R.string.setting_weather_desc, R.drawable.weather_cloudy,
                    weatherOptions, layers),
                listSetting(Ids.MOON, R.string.setting_moon, R.string.setting_moon_desc, R.drawable.moon_live,
                    moonOptions, layers),
                listSetting(Ids.BAR, R.string.setting_bar, R.string.setting_bar_desc, R.drawable.middle_bar_seconds,
                    barOptions, layers),
                listSetting(Ids.LAYOUT, R.string.setting_layout, R.string.setting_layout_desc, R.drawable.layout_long,
                    layoutOptions, layers),
                boolSetting(Ids.SHOW_DATE, R.string.setting_show_date, R.string.setting_show_date_desc,
                    R.drawable.date_setting, true, layers),
                boolSetting(Ids.SHADOW, R.string.setting_shadow, R.string.setting_shadow_desc,
                    R.drawable.border_shadow_setting, false, layers),
                boolSetting(Ids.DARK_GROUND, R.string.setting_dark_ground, R.string.setting_dark_ground_desc,
                    R.drawable.dark_ground_setting, false, layers),
                boolSetting(Ids.CX_AOD, R.string.setting_cx_aod, R.string.setting_cx_aod_desc,
                    R.drawable.aod_setting, true, layers),
        )
        settings = all
        return UserStyleSchema(all)
    }

    private fun icon(res: Int?): Icon? = res?.let { Icon.createWithResource(this, it) }

    private fun listSetting(
        id: String, name: Int, desc: Int, iconRes: Int?, options: List<Opt>,
        layers: Collection<WatchFaceLayer>,
    ) = UserStyleSetting.ListUserStyleSetting(
        UserStyleSetting.Id(id), resources, name, desc, icon(iconRes),
        options.map {
            UserStyleSetting.ListUserStyleSetting.ListOption(
                UserStyleSetting.Option.Id(it.id), resources, it.name, icon(it.icon),
            )
        },
        layers,
    )

    private fun boolSetting(
        id: String, name: Int, desc: Int, iconRes: Int, default: Boolean,
        layers: Collection<WatchFaceLayer>,
    ) = UserStyleSetting.BooleanUserStyleSetting(
        UserStyleSetting.Id(id), resources, name, desc, icon(iconRes), layers, default,
    )

    // -----------------------------------------------------------------------
    // Complications. Slots are declared with their providers; the renderer reads their data.
    // The face draws its own text, so each slot's built-in drawing is made transparent.
    // -----------------------------------------------------------------------

    private fun hiddenDrawable(): ComplicationDrawable = ComplicationDrawable(this).apply {
        val none = Color.TRANSPARENT
        activeStyle.backgroundColor = none
        activeStyle.borderColor = none
        activeStyle.textColor = none
        activeStyle.titleColor = none
        activeStyle.iconColor = none
        ambientStyle.backgroundColor = none
        ambientStyle.borderColor = none
        ambientStyle.textColor = none
        ambientStyle.titleColor = none
        ambientStyle.iconColor = none
    }

    private val hiddenFactory = CanvasComplicationFactory { watchState, listener ->
        CanvasComplicationDrawable(hiddenDrawable(), watchState, listener)
    }

    override fun createComplicationSlotsManager(
        currentUserStyleRepository: CurrentUserStyleRepository,
    ): ComplicationSlotsManager {
        val long = ComplicationSlot.createRoundRectComplicationSlotBuilder(
            Slots.LONG, hiddenFactory,
            listOf(ComplicationType.LONG_TEXT, ComplicationType.SHORT_TEXT),
            DefaultComplicationDataSourcePolicy(SystemDataSources.DATA_SOURCE_NEXT_EVENT, ComplicationType.LONG_TEXT),
            ComplicationSlotBounds(RectF(0.2f, 0.72f, 0.8f, 0.88f)),
        ).build()

        val left = ComplicationSlot.createRoundRectComplicationSlotBuilder(
            Slots.LEFT, hiddenFactory,
            listOf(ComplicationType.SHORT_TEXT),
            DefaultComplicationDataSourcePolicy(SystemDataSources.DATA_SOURCE_STEP_COUNT, ComplicationType.SHORT_TEXT),
            ComplicationSlotBounds(RectF(0.1f, 0.6f, 0.46f, 0.95f)),
        ).build()

        val right = ComplicationSlot.createRoundRectComplicationSlotBuilder(
            Slots.RIGHT, hiddenFactory,
            listOf(ComplicationType.RANGED_VALUE),
            DefaultComplicationDataSourcePolicy(SystemDataSources.DATA_SOURCE_WATCH_BATTERY, ComplicationType.RANGED_VALUE),
            ComplicationSlotBounds(RectF(0.54f, 0.6f, 0.9f, 0.95f)),
        ).build()

        return ComplicationSlotsManager(listOf(long, left, right), currentUserStyleRepository)
    }

    // -----------------------------------------------------------------------
    // The face
    // -----------------------------------------------------------------------

    override suspend fun createWatchFace(
        surfaceHolder: SurfaceHolder,
        watchState: WatchState,
        complicationSlotsManager: ComplicationSlotsManager,
        currentUserStyleRepository: CurrentUserStyleRepository,
    ): WatchFace {
        val renderer = WatchSkyRenderer(
            this, surfaceHolder, currentUserStyleRepository, watchState, complicationSlotsManager, settings,
        )
        return WatchFace(WatchFaceType.DIGITAL, renderer).setTapListener(object : WatchFace.TapListener {
            override fun onTapEvent(tapType: Int, tapEvent: TapEvent, complicationSlot: ComplicationSlot?) {
                // Taps on a complication are handled by the complication; the rest is the time or the date
                if (tapType == TAP_TYPE_TAP && complicationSlot == null) {
                    renderer.onTap(tapEvent.xPos, tapEvent.yPos)
                }
            }
        })
    }
}
