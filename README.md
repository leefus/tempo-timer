# Tempo Timer

An interval workout timer for Android (Kotlin + Jetpack Compose).

| Editor | Work | Workouts | Logger | Light mode |
|---|---|---|---|---|
| ![](docs/screenshots/1_editor.png) | ![](docs/screenshots/8_exercise_work.png) | ![](docs/screenshots/24_workouts_home.png) | ![](docs/screenshots/23_logger.png) | ![](docs/screenshots/28_editor_light.png) |

## Features
- "Dojo" look: charcoal with a red accent, Barlow / Barlow Condensed type, big tabular numbers; Light and Follow-phone themes in Settings
- Prepare / Work / Rest / Cycles / Sets / Rest between sets / Cool down
- Tap **–/+** or hold to repeat (accelerates); tap a number to type it
- Colour-coded run screen: exercise name, huge countdown, "Up next" list, `Round 3 of 8 · Set 1 of 2` and time left
- Pause, skip forward/back, **lock** (disables buttons and back gesture)
- **■ Finish** ends the workout early (asks first; disabled while locked). The Finish screen shows
  how long you trained ("03:12 of 06:04") and where you stopped; ⏮ takes you back there if it
  was an accident. The back gesture still just leaves the workout.
- Countdown beeps (3-2-1) and spoken phase names (system text-to-speech)
- **Distinct work start / work end sounds**: a recorded "Go!" when Work begins (default; a sharp
  beep or a recorded "Hajime!" are the other options), trimmed so it lands right on the beat after
  the 3-2-1 ticks, and a falling two-note tone when Work ends. Choose and preview on the Sound screen.
- **Pause after work** (default 1 s, 0 = off): a silent breather after each Work interval, before
  the rest. Never before Work, so the 3-2-1 ticks lead straight into the start beep. The stop
  sound plays as soon as Work ends; the screen holds the upcoming interval during the pause.
- Keeps running with the screen off (foreground service + wake lock), with pause/skip in the notification
- **Exercise list**: name your Work intervals (Push-ups, Squats…); they rotate through the cycles,
  the voice announces them, and rests show/say "Next: …". Add, rename, reorder, delete.
- **Sound settings** (⚙): separate beep and voice volumes with live preview, on/off switches,
  "announce next exercise during rest"
- **Lowers your music** briefly during each cue (Android audio ducking), then restores it
- **Vibration** (on by default): long buzz = work start, two short = work end, tiny ticks = 3-2-1,
  three = finished. Works with beeps off for silent training
- **Reps + tempo** mode for strength training: set reps and a 4-part tempo in standard
  notation (lowering first: `down-pause-up-pause`, e.g. 3-1-1-0; `X` = explosive, timed as 1 s).
  Work lasts reps × tempo. During a set the screen shows *Rep 3/10 · ↓ DOWN* with the seconds
  left in that part; a high tone = lift, low tone = lower, soft click = hold (+ matching
  vibrations). Choose whether reps start lowering (squat, bench) or lifting (curl, pull-up).
  Common tempos built in (as examples, not prescriptions), plus your own saved tempos.
- **Saved workouts**: [≡] opens the library (▶ start, ⋮ edit / rename / duplicate / move / delete
  with undo); [+] saves changes or saves as new. A workout stores its structure (times, sets,
  exercises, reps + tempo); sound, voice and vibration settings stay app-wide. Starters include
  Tabata, a VO2 max 4×4 and Zone 2 (from Peter Attia's *Outlive*), EMOM, kumite rounds, and
  5×5 / 4×10 / 10×10 strength schemes seen in Buff Dudes programs. Each card's note says what
  comes from the source and which values (e.g. rest times) are placeholders.
- Settings are remembered between launches

| Workouts | Editor with a workout open |
|---|---|
| ![](docs/screenshots/14_workouts.png) | ![](docs/screenshots/15_editor_unsaved.png) |

| Reps mode | Tempo | During a rep |
|---|---|---|
| ![](docs/screenshots/11_editor_reps.png) | ![](docs/screenshots/12_tempo.png) | ![](docs/screenshots/13_run_rep.png) |

| Sound | Exercises | Exercise (work) | Rest with "Next" |
|---|---|---|---|
| ![](docs/screenshots/6_settings.png) | ![](docs/screenshots/7_exercises.png) | ![](docs/screenshots/8_exercise_work.png) | ![](docs/screenshots/9_exercise_rest.png) |

## Multi-segment timer
Under **More blocks** in the editor, add blocks that play after the main settings and before Cool down,
each with its own name, work, rest, cycles, sets and a rest before it, e.g. 10:00 Prepare (warm-up) →
8 × 0:20 / 0:10 → rest 2:00 → "Kumite rounds" 5 × 3:00 / 1:00 → 5:00 Cool down. The run screen shows
"Block 2/3: Kumite rounds" and the counter follows the current block. Reps + tempo applies to the main block only.

| Blocks | Running block 2 |
|---|---|
| ![](docs/screenshots/19_editor_blocks_list.png) | ![](docs/screenshots/18_run_block.png) |

## Workout logger and programs
- **Run on timer:** starting a program day or your session asks *Log it* / *Run on timer*; the logger's ▶ opens it any time. The big timer walks the workout set by set (supersets alternate round by round): exercise name, `Set 2 of 4 · 135 lb × 10`, count-up with tempo cues (or a countdown for timed sets), a big **Done**, then rest with −15/+15/Skip/Edit set and *Next* / *Up next*. Each set is ticked in the log; the current step is simply the first unticked set, so you can switch between the log and the timer freely.

| Set | Rest |
|---|---|
| ![](docs/screenshots/30_guided_set.png) | ![](docs/screenshots/31_guided_rest.png) |

- **Timers inside each exercise card** (one runs at a time; starting one stops the rest timer):
  - Timed sets (plank, holds, warm-up): ▶ gives a 3-2-1 get-ready, counts down in the card, then ticks the set (which starts rest). Exercises linked to a saved multi-block timer still open the full run screen.
  - Rep sets: the ⏱ button counts up; with a program tempo (e.g. `3010`) it cues each rep part (up / down / hold) and shows `Rep 2 of 10`, with the stop tone after the planned reps.
- Default start sound is now a distinct A6 beep (Go and Hajime recordings remain in Settings).

![](docs/screenshots/29_logger_set_timer.png)

Design: [docs/design/workout-logger.md](docs/design/workout-logger.md). Bottom tabs: **Timer | Workouts |
Exercises | History**.
- **Exercise library:** 887 exercises (search, muscle/equipment filters, instructions, "logged as" type you
  can correct, custom exercises). The timer's exercise list can also pick names from it.
- **Logger:** sets with a Previous column (tap to copy), weight/reps, warm-up / drop / failure / AMRAP sets,
  supersets and circuits, notes, replace/move/remove, a rest timer with the timer's sounds, and a
  minimised bar while you use the rest of the app. Finishing drops unticked sets.
- **Programs:** weeks and days with progress, Resume the next day, a day opens pre-filled from the plan.
  Create one by pasting text (`Bench Press: 3 x 8-10 @ 135 lb tempo 3010 rest 90s`, groups, rounds, weeks),
  or import a `.json` program file; both show a review screen with library matches before saving.
- **My session:** "Start my session" lays out a new workout as warm-up → your exercises → finisher
  (default Warm-up 10 min and Max Trainer 35 min; edit under the button, 0 min leaves one out). The finisher
  stays last as you add exercises. Timed sets have a ▶ button that runs the real timer (screen-off safe,
  same sounds); when it ends, the time actually done (Prepare excluded) is written into the set and ticked.
  A timed exercise's ⋮ menu can link a saved timer, e.g. a Max Trainer mix of steady and interval blocks.
- **History** with workout details, and **backup export/import** (History → ⋮; import merges, never deletes).

| Logger | Workouts | Program | Import review |
|---|---|---|---|
| ![](docs/screenshots/23_logger.png) | ![](docs/screenshots/24_workouts_home.png) | ![](docs/screenshots/25_program_detail.png) | ![](docs/screenshots/26_review.png) |

Next: progress charts and suggested weight/rep increases.

Exercise data: [free-exercise-db](https://github.com/yuhonas/free-exercise-db), public domain (Unlicense).
Its images are not included (their copyright status is unclear).

## Install
Sideload `dist/TempoTimer-1.20.apk` (enable "Install unknown apps" for your browser/file manager).
Every release is signed with the same Tempo Timer key, so new versions install over old ones and keep your settings.

## How the sequence is built
Within a set, Work and Rest alternate but the set **ends on Work**. The trailing Rest is dropped
and replaced by *Rest between sets* (or nothing after the last set). Zero-length intervals are skipped.

    intervals = [prep>0] + sets·(cycles + (cycles−1)·[rest>0]) + (sets−1)·[between>0] + [cool>0]
    total     =  prep    + sets·(cycles·work + (cycles−1)·rest) + (sets−1)·between + cool
                 + (sets·(cycles−1)·[rest>0] + (sets−1)·[between>0] + [cool>0])·pause

(One pause after each Work that's followed by a rest, rest-between-sets or cool-down.)

Example: 7 / 6 / 6, 15 cycles, 2 sets, 9 s between → **60 intervals, 06:04** (06:33 with a 1 s pause after work).
See `SequenceBuilder` in `model/Workout.kt` and the brute-force check in `SequenceBuilderTest`.

## Custom voice start sounds
The "Go" and "Hajime" options on the Sound screen play `res/raw/work_start_go.wav` and
`res/raw/work_start_voice.wav`. To replace one, record something short (play it back to check
it isn't silent), then:

    tools/install_start_sound.sh go.mp3 app/src/main/res/raw work_start_go
    tools/install_start_sound.sh hajime.mp3                      # -> work_start_voice

The script measures the recording's background noise and trims just above it, so the word starts
at the very beginning of the clip even in a noisy room; it also normalises and rejects silent clips.
    ./gradlew assembleRelease

`tools/make_tones.py` regenerates the default start/stop tones.

## Project layout
```
model/Workout.kt        pure logic: settings, sequence builder, formatting (unit-tested)
engine/TimerEngine.kt   drift-free clock, pause/skip/lock, emits sound cues
engine/TimerService.kt  foreground service: wake lock, notification, plays cues
engine/SoundPlayer.kt   beeps, start/stop clips (SoundPool), text-to-speech, music ducking
engine/Haptics.kt       vibration patterns
model/CuePlan.kt        pure rules: which sound/speech/vibration for each moment (unit-tested)
model/Tempo.kt          tempo notation, presets, RepClock (rep + part from elapsed time)
ui/TempoScreen.kt       tempo picker
ui/SettingsScreen.kt    sound settings
ui/ExercisesScreen.kt   exercise list editor
data/SettingsStore.kt   SharedPreferences persistence
data/WorkoutStore.kt    workout library (JSON), starters seeded once
model/SavedWorkout.kt   workout structure, list operations, starter workouts
ui/WorkoutsScreen.kt    library screen
ui/EditorScreen.kt      settings editor
ui/RunScreen.kt         workout screen
```

## Build
```
./gradlew test             # logic tests + renders screenshots to app/build/screenshots
./gradlew assembleRelease  # APK in app/build/outputs/apk/release (needs the signing key, below)
tools/verify_signature.sh app/build/outputs/apk/release/app-release.apk
```

## Signing
Release APKs must be signed with the **Tempo Timer release key** (`tempo-timer-release.jks`, alias
`tempo-timer`), which is kept **outside this repo** by the owner together with its password.
Android only installs an update over an existing app if both were signed with the same key, so
never sign a release with any other key.

- Point the build at it with `keystore.properties` (copy `keystore.properties.example`; git-ignored)
  or the env vars `TEMPO_KEYSTORE` / `TEMPO_KEYSTORE_PASSWORD`. Without it, `assembleRelease` stops.
- Certificate SHA-256 (public, safe to share):
  `5A:C8:B0:D9:10:71:CB:85:40:3B:B4:91:BC:C3:42:FA:C9:5B:69:C0:CF:F1:81:4D:51:A0:73:31:3B:92:29:04`
- `tools/verify_signature.sh` checks an APK against that fingerprint. Run it before sharing an APK.

## Credits
- Fonts: [Barlow](https://github.com/jpt/barlow) by Jeremy Tribby, SIL Open Font License 1.1 (`docs/licenses/Barlow-OFL.txt`).
- Exercise data: free-exercise-db (public domain).
