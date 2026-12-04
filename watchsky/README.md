# WatchSky for Wear OS (WFF 5)

A native port of the WatchSky web demo: the sky, sun, moon, stars, weather, middle bar,
bottom complications, and the settings, all in the watch's own Customise menu.

## Build the APK

1. Install **Android Studio** (Ladybug or newer). It includes the SDK and JDK 17.
2. File → Open → select this `WatchSky-WearOS` folder. Let Gradle sync. Android Studio
   creates the Gradle wrapper on first sync.
3. Build → Build Bundle(s) / APK(s) → Build APK(s).
   The debug APK lands at `app/build/outputs/apk/debug/app-debug.apk`.

Or from a terminal, once the project is open once: `./gradlew assembleDebug`

## Install on the Galaxy Watch 7

1. On the watch: Settings → About watch → Software → tap **Software version** repeatedly
   until developer mode is on. Then Settings → Developer options → turn on **ADB debugging**
   and **Debug over Wi-Fi**. Note the watch's IP and port.
2. On the computer (same Wi-Fi): `adb connect <watch-ip>:<port>`
3. `adb install -r app-debug.apk`
4. On the watch: long-press the current face → **Customise** (or the edit button) → pick
   **WatchSky** from the faces list, or add it from the face picker. Its settings appear
   under Customise.

## Customise menu (all on the watch)

| Setting | Options |
|---|---|
| Latitude | 25 bands, 70° N to 50° S, with the demo's city labels. Default 40° N |
| Weather | Partly cloudy (default), Off, Clear, Cloudy, Fog, Rain, Thunderstorm, Snow |
| Moon phase | Live (default), or any of the eight fixed phases |
| Middle bar | Seconds (default), Minutes, Battery, Off |
| Bottom complication | Single line (default), Curved pair |
| Show date | On |
| Border shadow | Off |
| Dark ground | Off |
| Complications in always-on | On |

Taps on the time open alarms; taps on the date open the calendar.

## What is different from the web demo

- **Weather** follows the condition you pick, as the demo does. The temperatures (24, 21, 17…)
  are the demo's sample readings. To use real weather, replace `weatherOf()` in `Sky.kt` with
  a value from a weather complication.
- **Bottom complication** shows real data from the system's next-event provider (single line),
  the battery and step-count providers (curved pair). The demo used sample calendar events.
- **Curved pair** is drawn by the app, so it works on Wear OS 5 as well as 7. The demo labelled
  it Wear OS 7 only.
- **Fonts.** The demo's Inter Tight and Google Sans Flex aren't in the zip, so the face uses the
  system sans-serif (light for the time, thin in always-on). Drop the font files into `res/font`
  and point `Typeface.create` at them to match the demo exactly.
- **Web-only controls** are not on the watch: the time slider, play-a-day, moment buttons,
  the always-on preview toggle, pointer tilt, and the palette crossfade. On the watch, time is
  always the real time.

## Status: Watch Face Format 5

This folder is now a Watch Face Format bundle (`res/raw/watchface.xml`), which Wear OS requires for
installing watch faces since January 2026. The earlier Jetpack Kotlin version is kept in the
`watchsky-v1.4` release and git history.

Ported: the time, the date, the weather, moon-phase and middle-bar choices, and border shadow,
all in the Customise menu.

Not yet ported (the Jetpack version had them): the sky gradient, sun path, stars, latitude,
dark ground, the bottom complications, and the tap handlers. Those depend on the sun-position
and complication code, which needs WFF features that are not yet verified against the reference.

Verify before publishing: run the WFF and memory validator, and check that the face appears in the
watch face picker. The `[HOUR]`, `[MINUTE]` and image element attributes were written from the
WFF reference and need confirming with the validator.
