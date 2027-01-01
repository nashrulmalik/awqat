<p align="center"><img src="play/graphics/icon-512.png" width="112" alt="Awqat icon"></p>

<h1 align="center">Awqat</h1>

<p align="center">
A prayer times app for Android 10 and later, in Material 3 Expressive style.<br>
No ads, accounts or servers.
</p>

<p align="center"><a href="README.ar.md">العربية</a> · <a href="README.id.md">Bahasa Indonesia</a> · <a href="https://nashrulmalik.github.io/awqat/privacy/">Privacy policy</a></p>

<p align="center">
<img src="play/graphics/screenshots/en-US/2-today.png" width="24%" alt="Today screen: prayer times and a countdown">
<img src="play/graphics/screenshots/en-US/1-year.png" width="24%" alt="Year screen: chart of how Dhuhr shifts, with one pinned time">
<img src="play/graphics/screenshots/en-US/4-qibla.png" width="24%" alt="Qibla screen: compass to the Kaaba">
<img src="play/graphics/screenshots/en-US/5-settings.png" width="24%" alt="Settings screen: notifications, auto silent, location and calculation method">
</p>

<p align="center"><img src="play/graphics/readme-widget-en.png" width="60%" alt="4×1 widget with the five prayer times and a countdown bar"></p>

> **Status:** in closed testing on Google Play. Check the times against your official timetable or local mosque.

## Features

- **Today**: the five prayer times, a countdown and the Hijri date. During Fajr it counts down to sunrise.
  In South-East Asia it adds imsak during Ramadan.
- **Year**: a chart of how prayer times shift through the year. Pin one clock time, such as Dhuhr at 12:00, and see
  whether it falls within the prayer's window every day.
  Where the clocks change, daylight saving time and standard time each get a pin of their own.
- **Notifications** when a prayer begins, for the prayers you choose. In English and Indonesian it greets you
  by name, with wording that changes.
- **Alarms** that follow a prayer, sunrise, Dhuha, imsak, the middle or the last third of the night, such as 30 minutes before
  Fajr, with chosen days and sound. Each can be skipped once before it rings.
- **Qibla**: a compass to the Kaaba from the chosen place, corrected to true north.
- **4×1 widget**: place, date, five prayer times and a countdown bar that shrinks until the next prayer. Sunrise and Dhuha can be added in the settings.
- **Countdown widget**: a capsule with only the next prayer, place and date, beside a ring that shrinks during the last hour.
- **Sun path widget** (4×3): the sun moves along a curve from Fajr to Isha, above the five prayer times.
- **Large countdown widget** (4×2): a large ring that shrinks during the last hour, beside a short list of the five times.
- **Prayer times card** (4×1): the five times, place, date and countdown in one box, with a ring for the minutes of the last hour. Readable on any wallpaper.
- **Edit each widget**: touch and hold it, then tap the pencil, to choose its background (or the app's own colours, which change with the prayer times), a light or dark theme, the outline, the extra times, and whether it shows the place and date and the countdown.
- **Tablets and foldables**: navigation at the side, and two panes when the window is wide enough.
- **Sky background**: a sky with a mosque that changes from dawn to night, with colours throughout the app to match. It can be turned off in the settings.
- **Auto silent** when a prayer starts, or at the pinned time, with the sound restored afterwards.
- **21 languages**, including right-to-left layouts.

## Build

You need JDK 21 and Android SDK 37.

```bash
./gradlew :app:assembleDebug
```

Tests, which also write screenshots to `app/build/screenshots`:

```bash
./gradlew :app:testDebugUnitTest
```

## Structure

| Folder | Contents |
|---|---|
| `core` | Time calculation, pin analysis and silence schedule (plain Kotlin) |
| `data` | Settings, city list and device location |
| `silence` | Auto silent |
| `alarm` | Alarms that follow prayer times |
| `notice` | Notification when a prayer begins |
| `widget` | 4×1 widget |
| `ui` | Compose screens |

## Auto silent and Android 17

Android 17 ignores `AudioManager.setRingerMode()` from the background without an error. Therefore:

- **Silent** uses the app's own Do Not Disturb rule (`AutomaticZenRule`). Alarms and media still sound.
- **Vibrate** changes the ringer mode through a short foreground service. This requires `targetSdk` to stay at 36.

## Languages

Texts are in `app/src/main/res/values-*`. To add a language, also add it to `res/xml/locales_config.xml` and to
`LANGUAGES` in `SettingsScreen.kt`. The translations have not been reviewed by native speakers.

## Third-party licences

Icons from [Material Symbols](https://github.com/google/material-design-icons) (Apache 2.0).
Text in [Google Sans](https://github.com/googlefonts/googlesans) (SIL Open Font License 1.1).

## Google Play

Files and steps for the closed test are in [play/PANDUAN.md](play/PANDUAN.md) (in Indonesian).

## Author

Designed and maintained by [Nashrul Malik](https://github.com/nashrulmalik).
