# Tempo Timer

An interval workout timer for Android (Kotlin + Jetpack Compose).

| Editor | Prepare | Work | Rest between sets | Finish |
|---|---|---|---|---|
| ![](docs/screenshots/1_editor.png) | ![](docs/screenshots/2_prepare.png) | ![](docs/screenshots/3_work.png) | ![](docs/screenshots/4_rest_between_sets.png) | ![](docs/screenshots/5_finish.png) |

## Features
- Prepare / Work / Rest / Cycles / Sets / Rest between sets / Cool down
- Tap **–/+** or hold to repeat (accelerates); tap a number to type it
- Colour-coded run screen with upcoming-interval list and `set/sets•cycle/cycles` counter
- Pause, skip forward/back, **lock** (disables buttons and back gesture)
- Countdown beeps (3-2-1) and spoken phase names (system text-to-speech)
- Keeps running with the screen off (foreground service + wake lock), with pause/skip in the notification
- Settings are remembered between launches

## Install
Sideload `dist/TempoTimer-1.0.apk` (enable "Install unknown apps" for your browser/file manager).
It is signed with a development key; replace with your own keystore before publishing.

## How the sequence is built
Within a set, Work and Rest alternate but the set **ends on Work**. The trailing Rest is dropped
and replaced by *Rest between sets* (or nothing after the last set). Zero-length intervals are skipped.

    intervals = [prep>0] + sets·(cycles + (cycles−1)·[rest>0]) + (sets−1)·[between>0] + [cool>0]
    total     =  prep    + sets·(cycles·work + (cycles−1)·rest) + (sets−1)·between + cool

Example: 7 / 6 / 6, 15 cycles, 2 sets, 9 s between → **60 intervals, 06:04**.
See `SequenceBuilder` in `model/Workout.kt` and the brute-force check in `SequenceBuilderTest`.

## Project layout
```
model/Workout.kt        pure logic: settings, sequence builder, formatting (unit-tested)
engine/TimerEngine.kt   drift-free clock, pause/skip/lock, emits sound cues
engine/TimerService.kt  foreground service: wake lock, notification, beeps, text-to-speech
data/SettingsStore.kt   SharedPreferences persistence
ui/EditorScreen.kt      settings editor
ui/RunScreen.kt         workout screen
```

## Build
```
./gradlew test             # logic tests + renders screenshots to app/build/screenshots
./gradlew assembleRelease  # APK in app/build/outputs/apk/release
```
