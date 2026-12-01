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
- **Distinct work start / work end sounds**: a recorded "Hajime!" when Work begins, a falling
  two-note tone when it ends. Preview both on the Sound screen.
- **Pause between intervals** (default 1 s, 0 = off): a silent gap between every two intervals.
  The screen holds the upcoming interval during it; the stop sound plays as soon as Work ends.
- Keeps running with the screen off (foreground service + wake lock), with pause/skip in the notification
- **Exercise list**: name your Work intervals (Push-ups, Squats…); they rotate through the cycles,
  the voice announces them, and rests show/say "Next: …". Add, rename, reorder, delete.
- **Sound settings** (⚙): separate beep and voice volumes with live preview, on/off switches,
  "announce next exercise during rest"
- Settings are remembered between launches

| Sound | Exercises | Exercise (work) | Rest with "Next" |
|---|---|---|---|
| ![](docs/screenshots/6_settings.png) | ![](docs/screenshots/7_exercises.png) | ![](docs/screenshots/8_exercise_work.png) | ![](docs/screenshots/9_exercise_rest.png) |

## Install
Sideload `dist/TempoTimer-1.4.apk` (enable "Install unknown apps" for your browser/file manager).
It is signed with a development key; replace with your own keystore before publishing.

## How the sequence is built
Within a set, Work and Rest alternate but the set **ends on Work**. The trailing Rest is dropped
and replaced by *Rest between sets* (or nothing after the last set). Zero-length intervals are skipped.

    intervals = [prep>0] + sets·(cycles + (cycles−1)·[rest>0]) + (sets−1)·[between>0] + [cool>0]
    total     =  prep    + sets·(cycles·work + (cycles−1)·rest) + (sets−1)·between + cool
                 + (intervals − 1)·pause

Example: 7 / 6 / 6, 15 cycles, 2 sets, 9 s between → **60 intervals, 06:04** (07:03 with a 1 s pause).
See `SequenceBuilder` in `model/Workout.kt` and the brute-force check in `SequenceBuilderTest`.

## Custom start sound
Record yourself saying "Hajime!" (or anything short) (play it back to check it isn't silent), then:

    tools/install_start_sound.sh hajime.mp3     # trims silence, normalises, rejects silent clips
    ./gradlew assembleRelease

`tools/make_tones.py` regenerates the default start/stop tones.

## Project layout
```
model/Workout.kt        pure logic: settings, sequence builder, formatting (unit-tested)
engine/TimerEngine.kt   drift-free clock, pause/skip/lock, emits sound cues
engine/TimerService.kt  foreground service: wake lock, notification, plays cues
engine/SoundPlayer.kt   beeps, start/stop clips (SoundPool), text-to-speech
model/CuePlan.kt        pure rules: which sound/speech for each phase change (unit-tested)
ui/SettingsScreen.kt    sound settings
ui/ExercisesScreen.kt   exercise list editor
data/SettingsStore.kt   SharedPreferences persistence
ui/EditorScreen.kt      settings editor
ui/RunScreen.kt         workout screen
```

## Build
```
./gradlew test             # logic tests + renders screenshots to app/build/screenshots
./gradlew assembleRelease  # APK in app/build/outputs/apk/release
```
