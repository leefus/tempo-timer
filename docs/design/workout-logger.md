# Tempo Timer: Workout Logger Design (draft for review)

Status: **plan only, no code yet.** Please review the *Decisions needed* section at the end.

## 1. Goal

Add a strength-training logger to Tempo Timer: build programs, follow them day by day, log every
set, see history and charts, and get **suggestions for next week's reps or weight**. It's modelled on
the *workflow* in the reference screenshots (a commercial fitness app), reusing Tempo Timer's
timing, sounds, vibration and music ducking.

### Non-goals (version 1)
- Community/social features, accounts, cloud sync.
- Any of the reference app's **content**: its name/branding, illustrations, exercise photos, or its
  paid programs and their text. We copy *features and flow*, not content. (You can still type a
  program you own into the app for personal use.)
- Medical or coaching claims. Suggestions are rules of thumb you can override.

## 2. What the reference app does → what we build

| Screenshot | Reference feature | Tempo Timer version |
|---|---|---|
| 1 | Home: Active / Plans / Custom tabs, program card with "22/24 days", **Resume** | **Workouts** tab: Active program card + progress bar + Resume; My programs; Single workouts |
| 2 | Program details: weeks, days, goal, level, description, weekly schedule | Program details (your own text), schedule as day labels |
| 3–4 | Progress map: weeks, day nodes with ✓, tap a day → its name | Week list with day "chips" (✓ done, ● next, ○ later); tap → day preview. A simple list, not an illustrated map |
| 5 | Day preview: "4 × Single Arm Snatch · Dumbbell", **Start Workout** | Same: sets × exercise · equipment, Start |
| 6–9 | Live log: elapsed clock, rest timer, **Finish**; totals Volume/Reps/Sets; workout note; per-exercise cards with **Set / Previous / lbs / Reps / ✓**; per-side; failure sets (F); timed sets ▶ 00:20; Add Exercise; Cancel | Same structure (details in §5) |
| 10 | Exercise ⋮: Add note, Add set, Auto rest timer, Weight unit, Replace | Same, plus Remove exercise and Reorder |
| 11 | Replace Exercise: alternatives | Alternatives = same primary muscle + similar movement, your recent ones first |
| — (your request) | Suggested increase vs last week | §8 Progression suggestions |

## 2b. Requirements from real-world programs

Checked against the owner's own long-term training plans (private; not reproduced here). A real
program needs these things the first draft didn't have:

| Real programs use | Design change |
|---|---|
| Warm-up sets with set weights (e.g. "15 lb × 10, 25 lb × 8") | **Planned sets**, each warm-up or working, with weight × reps |
| Tempo written as 4 digits, e.g. **"3010"** | Accept "3010" and "3-0-1-0" (Tempo Timer's parser needs the same fix) |
| **RPE** targets and an RPE adjustment rule | RPE target per exercise/week, RPE logged per set, RPE-based suggestion mode (§8) |
| **Set weights per week** (weights rising week by week) | Planned weight can vary by week |
| **Deload weeks** (fewer sets, reduced weight) | Week type *Deload*, with a **per-program** reduction %, because programs use different amounts |
| **Alternating weeks** (e.g. a different session on odd vs even weeks) | Week templates (A, B, …) assigned to weeks, plus per-week overrides |
| **Non-lifting days**: martial-arts class, Zone 2 cardio with a heart-rate target | Day types: Strength, Cardio (duration + HR target), Activity, **Tempo Timer workout** (links a saved timer workout) |
| **Equipment ceiling** (e.g. max dumbbell weight) → progress via tempo, bands, sets | Max weight per equipment; when reached, suggest reps, tempo or sets instead of weight |
| **Bands**, **carries** (distance), "each side/arm" | Band note on a set; distance measure; per-side |
| Day **sections** (Warm-up, Main lifts, Accessories, Core…) | Section label on each planned exercise |

**More patterns, from a published bodybuilding-style program** (structure only, no content reproduced):

| Pattern | Design change |
|---|---|
| **Circuits**: pairs, triples, "giant sets", done back-to-back with rest only after the round, × N rounds | Exercise **groups** (superset/circuit) with rounds and rest-after-group; the logger steps through the group each round |
| **Pyramid reps** per set (e.g. 20, 15, 12, 10, 5, 8, 16) | Per-set rep targets (PlannedSet already allows it) |
| **Drop sets**, double and triple | Drop sets chained under their parent set |
| **AMRAP** sets | Set type with no rep target |
| Week variants that change only **rest** ("same as week 1, rest 50 s") | Week overrides for rest; **density** (less rest at the same work) as a suggestion option |
| **Two sessions per day** (morning cardio + later lifting) | A day can hold multiple sessions |
| Shared **warm-up** and **ab** routines referenced by many days | Reusable **blocks** that days include by reference |
| **Cardio after lifting** with an HR range | Cardio block inside a strength session |
| **Multi-segment intervals** (e.g. 15 s on / 45 s off × 10, then 10 s / 50 s × 10, warm-up and cool-down) | Needs a **multi-segment Tempo Timer** mode; separate follow-up project |
| Qualitative loads ("moderate") | Planned weight optional; intensity note |

**Import instead of typing** (Decision D7): structured program documents can be converted once
into an import file for the app's Import. Such files are personal and are never committed to this repo.

## 3. Navigation

Bottom bar on the main screen: **Timer | Workouts | Exercises | History**.
- **Timer**: today's Tempo Timer, unchanged.
- **Workouts**: active program, programs, single workouts, start an empty workout.
- **Exercises**: library search/filter, exercise detail (instructions, your records, chart).
- **History**: calendar/list of finished workouts; tap for the full log.

A workout in progress shows as a **mini bar** above the bottom bar ("Upper Body · 12:31 · Rest 0:45")
so you can browse the library mid-workout and jump back (like the ⌄ collapse in screenshot 6).

## 4. Exercise library

**Data source:** [free-exercise-db](https://github.com/yuhonas/free-exercise-db), checked 2026-12-16:
- **887 exercises**, about 1 MB JSON: name, category, equipment, level, force, mechanic, primary/secondary
  muscles, step-by-step instructions.
- **The data (JSON) is public domain (Unlicense).** Bundled in the app.
- **The photos are NOT confirmed public domain.** The project's README says: *"Do not assume they are
  public domain; review copyright ownership before using them."* So **no photos are bundled or committed.**
  See Decision D1 for options.
- Gaps: some exercises from your program aren't there (e.g. *Pendlay Row*). **Custom exercises** fill
  any gap and can be edited the same way.

**Measured as** (not in the dataset; inferred, editable per exercise):
| Type | Columns | Inferred when |
|---|---|---|
| Weight × reps | lbs, Reps | default for barbell/dumbbell/cable/machine/kettlebell |
| Weight × reps per side | lbs/side, Reps/side | name contains "One-Arm", "Single", "Alternating", "Unilateral" |
| Bodyweight reps (+ optional added weight) | +lbs, Reps | equipment "body only" |
| Time | Time ▶ | category cardio/stretching, or "Plank", "Hold", "Hang" |
| Distance/time | mi, Time | category cardio (optional) |

**Alternatives** (for Replace): same primary muscle, same force (push/pull), compound vs isolation
match; your previously used exercises first. You can pin favourite alternatives.

## 5. Workout logger (screenshots 6–10)

**Header:** ⌄ minimise · rest-timer button · elapsed clock (pause) · **Finish** (confirm; same pattern as
the timer's Finish). Totals strip: **Volume · Reps · Sets** (completed sets only).

**Exercise card:** name, ⋮ menu, optional note, then a set table:

| Set | Previous | lbs | Reps | ✓ |
|---|---|---|---|---|
| 1 | 17.5 lb × 8 | [ ] | [8] | ☐ |

- **Previous** = the same set number of this exercise in your most recent finished workout. Tap to copy.
- Inputs **pre-fill** from the program (reps target) and from the suggestion (weight), but are only
  counted once you tick ✓.
- **Set types:** normal, warm-up (W, excluded from volume), failure (F), drop set (D). Tap the set number to change.
- **Timed sets:** ▶ starts Tempo Timer's engine for that duration (same "Go" / stop sound / vibration),
  then the ✓ ticks itself.
- **Tempo** (optional per exercise): reuse the Reps + tempo cues for a set.
- **Rest timer:** after a ✓, auto-starts if enabled for that exercise (⋮ → Auto rest timer: off / 60 / 90 /
  120 / 180 s / custom). Uses the existing foreground service, so it works with the screen off; the
  countdown and "Go" mean "next set".
- ⋮ menu: Add note, Add set, Remove set (swipe), Auto rest timer, Weight unit (lb/kg), Replace, Remove, Reorder.
- **Add Exercise** (library picker), **Cancel Workout** (confirm; discards).
- Crash/kill safety: the in-progress workout is saved to the database after every change, so
  closing the app or a phone restart loses nothing; reopening offers **Resume**.

**Volume rule** (stated in the app): weight × reps for completed non-warm-up sets; per-side exercises
count **both sides** (lbs/side × reps/side × 2); bodyweight counts added weight only.

## 6. Programs & progress map (screenshots 1–5)

- A **program** = name, description, goal, level, number of weeks, and **weeks → days → exercises**
  (target sets × reps or time, optional tempo, rest).
- **Repeat week:** define one week and repeat it N times (most programs), then edit individual weeks
  where they differ (e.g. weeks 4–6 heavier). Copy-week and copy-day helpers.
- **Progress map:** weeks listed with day chips; done = ✓, next = highlighted; tap a day for its
  preview, **Start**. You can do days out of order or redo a day.
- **Resume** opens the next undone day. Progress bar = done days / total days.
- Single (custom) workouts: same day editor, outside a program.
- Starter programs: only generic, clearly-labelled templates (e.g. "Full-body 3×/week, 3×8-12") built
  from the public data. Nothing taken from commercial programs.

## 7. History & charts

- **History:** list by date (calendar later): name, duration, volume, sets; tap for the full log,
  **Repeat this workout**, edit or delete (with undo).
- **Per-exercise charts** (Exercise detail): best set weight, **estimated 1-rep max**, session volume,
  over 1 / 3 / 12 months / all. e1RM uses the **Epley** formula `weight × (1 + reps/30)` from sets of
  ≤ 12 reps (it's unreliable above that); labelled "estimate".
- **Records:** heaviest weight, best e1RM, most reps at a weight, highest session volume. A small 🏆
  in the log when you beat one.

## 8. Progression suggestions (your request)

Shown as a hint in the lbs/Reps boxes and as a line under the exercise, e.g.
**"Last week: 30 lb × 8, 8, 8, 8 → try 30 lb × 9 (or 35 lb × 8)"**. Never applied silently.

**Rule: "double progression"** (a widely used method), per exercise, with a target rep range
(from the program, default 8–12):
1. **All working sets reached the top of the range** at the same weight → suggest **more weight**
   (default +5 lb upper body / +10 lb lower body, or about +2.5–5%, rounded to your plate step), reps back to
   the bottom of the range.
2. **Some sets short of the top** → keep the weight, **+1 rep** on the sets that fell short.
3. **Failed the bottom of the range twice in a row** → suggest repeating, or a small **−5 to 10%** weight.
4. **Timed / bodyweight** → +1 rep or +5 s per set.
5. **Week-over-week volume** shown as "+6% vs last week"; a gentle note above **+20%** in one week.

**Other modes and limits** (from your programs, §2b):
- **RPE mode:** if your logged RPE is **2+ points below** the target → +5 lb next time; **2+ above** →
  −5 lb (a common autoregulation rule; the step is a setting).
- **Program-prescribed weights win:** if the program says 40 lb this week, the suggestion only comments
  ("last week 35 × 10, 10, 10, so 40 looks right" or "consider staying at 35").
- **Deload weeks:** never suggest increases; show the deload target instead.
- **Equipment ceiling:** at your max dumbbell weight, suggest +reps, slower tempo (e.g. 3010 → 5010) or
  +1 set instead of more weight.

Sources and honesty: progressive overload is a core principle in the ACSM position stand
*Progression Models in Resistance Training for Healthy Adults* (Med Sci Sports Exerc 2009;41(3):687-708,
[PubMed](https://pubmed.ncbi.nlm.nih.gov/19204579/)). It is commonly summarised as "increase load about
2–10% when you can do 1–2 reps over the target on consecutive sessions", **but I could not read the
original text from this environment, so that wording is unverified** (Decision D5). The +20% volume
note is a cautious heuristic, not a research threshold. All numbers are settings you can change.

## 9. Data model (Room / SQLite on the phone)

```
Exercise(id, name, source[DATASET|CUSTOM], category, equipment, primaryMuscles, secondaryMuscles,
         force, mechanic, level, instructions, measure[WEIGHT_REPS|PER_SIDE|BODYWEIGHT|TIME|DISTANCE],
         defaultRestSec, weightUnit, photoUri?, archived)
Program(id, name, description, goal, level, weeks, deloadPercent, createdAt, activeSince?)
ProgramWeek(programId, week, template[A|B|…], type[NORMAL|DELOAD], phaseLabel?, rpeTarget?)
ProgramDay(id, programId, template, dayIndex, name, scheduleLabel?,
           kind[STRENGTH|CARDIO|ACTIVITY|TIMER], durationMin?, hrMin?, hrMax?, timerWorkoutId?)
PlannedExercise(id, dayId, exerciseId, position, section?, tempo?, restSec?, rpeTarget?, perSide, note?)
PlannedSet(id, plannedExerciseId, index, type[WARMUP|WORKING], weight?, repMin?, repMax?,
           timeSec?, distance?, weekFrom?, weekTo?, band?)   // per-week weights via week ranges
Workout(id, name, programDayId?, week?, startedAt, endedAt?, status[IN_PROGRESS|FINISHED|CANCELLED], note)
WorkoutExercise(id, workoutId, exerciseId, position, note, restSec?, unit)
SetEntry(id, workoutExerciseId, index, type[NORMAL|WARMUP|FAILURE|DROP], weight?, reps?, timeSec?,
         distance?, rpe?, band?, completed, completedAt?)
EquipmentLimit(equipment, maxWeight, step)   // e.g. dumbbell, 50 lb, 2.5 lb
```
- **"Previous"** = latest FINISHED workout's SetEntry for the same exercise and set index (indexed query).
- Weights stored in **kg internally** (exact), shown in your unit; rounding only for display.
- **Schema migrations** are tested (Room migration tests) so updates never wipe history.
- **Backup:** Export/Import everything as a JSON file (share sheet). Uninstalling an Android app deletes
  its data, so this is the safety net until/unless we add cloud sync.

## 10. Build phases (an APK after each)

| Phase | Delivers | Key tests |
|---|---|---|
| 0. Foundation | Bottom bar, Room DB, dataset import, measure-type inference, export/import | DB + migration tests, import counts, inference table |
| 1. Logger + History | Empty/quick workout, library picker, set table, Previous, totals, rest timer, notes, replace, finish/cancel, crash-safe resume; History list/detail | Logger state machine, Previous lookup, volume rules, process-death resume |
| 2. Programs | Program/week/day editor, repeat & copy weeks, progress map, Resume, start from a day | Progress/Resume logic, day → workout creation |
| 3. Charts + suggestions | Per-exercise charts, records, double-progression suggestions, weekly volume delta | Suggestion rule table (every case in §8), e1RM, records |
| 4. Polish | Timed sets via the timer engine, tempo per exercise, kg/lb, plate-step settings, custom photos | End-to-end engine tests (as for the timer) |

Rough size: comparable to everything built so far, multiplied by about 3. Phase 0–1 is the biggest single step.

## 11. Risks & how we handle them

| Risk | Mitigation |
|---|---|
| Losing workout history (uninstall, bad update) | Tested DB migrations; JSON export/import; backups reminder |
| Rest timer stops with screen off | Reuse the existing foreground service + wake lock |
| Exercise photo copyright | Don't bundle dataset photos; your own photos only (D1) |
| Database library build setup (Room needs a code generator, KSP) | Verify it downloads/builds here in Phase 0 before anything else; fallback: plain SQLite |
| Wrong suggestions feel bossy | Only hints, explain the reason, one tap to dismiss, all rules adjustable |
| Scope creep | Phases ship independently; anything new goes after Phase 4 |
| App size | Dataset about 1 MB; no bundled images. Expect about 3 MB APK |

## 12. Decisions needed

- **D1 Exercise photos.** (a) none + your own photos (recommended), (b) let the app download dataset
  photos onto your phone for personal use only (still unclear copyright; never bundled), or (c) simple
  muscle-group icons I draw.
- **D2 Units:** **Decided:** lb, plate step 2.5 lb (suggested weights round to 2.5 lb).
- **D3 Program shape:** **Decided:** no special deload handling; deload weeks are just lighter planned weeks. Was:  updated after checking real programs: week templates (A/B…) assigned to weeks,
  deload weeks, per-week weights, and day types (strength / cardio / activity / timer). OK?
- **D4 Set types:** supersets/circuits, drop sets and AMRAP in v1? Circuit-style programs can't be followed
  without groups, so I now lean towards **yes** (it adds about 20% to Phase 1).
- **D9 Multi-segment timer:** **Decided:** yes, before charts. Was:  add a Tempo Timer mode for interval sessions with several segments
  (warm-up, block A, block B, cool-down)? Separate from the logger; could come before or after it.
- **D5 Suggestions:** **Decided:** shown only in the logger as a one-tap hint; never changes numbers by itself. Was:  OK with double progression as default and the numbers in §8? Should I try to get
  the ACSM text verified first? That needs the network allow-list widened, or you paste the passage.
- **D6 Phase order:** start with Phase 0–1 (log a workout), or Programs first?
- **D7 Import your programs:** convert your own program documents into a personal import file during
  Phase 2? (Which documents: discussed in chat, not recorded here.)
- **D8 Default suggestion mode:** **Decided:** both (RPE when logged, double progression otherwise). Was:  double progression, RPE-based, or both
  (RPE when you log it, double progression otherwise)?
