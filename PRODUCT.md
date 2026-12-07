# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Any meditator who owns a NeuroSky MindWave Mobile 2, from beginner to experienced, in any tradition.

- **The situation:** they sit with the headset on and the phone nearby. Their eyes are either:
  - open on a Practice scene, or
  - closed, with the sound only.
- **The screen:** they look at it to start, pause or stop, and otherwise leave it alone.
- **After a sit:** some read the closing card, the Dashboard or Learn to understand it.
- **The Theravada framing is background, never assumed knowledge.** It covers samatha, the hindrances and the early texts. Every Pali or technical term is explained where it appears.

## Product Purpose

SamathaScope gives live neurofeedback for calm, steady attention.

**How it works:**
1. It reads the raw frontal EEG.
2. It builds a personal baseline for each sit, one for eyes open and one for eyes closed.
3. It turns each second of clean signal into sound, and optionally a visual scene, that settle as the meditator settles.

**What success means:**
- The meditator practises with the feedback in the background.
- They notice wandering sooner and come back gently.
- They are never rewarded for growing drowsy.

## Positioning

- **Sinking isn't rewarded.** The model rewards relaxed alertness: settled and awake. It splits drift into mind wandering and sinking, so dullness and dozing never read as calm. A plain "calm score" would reward drowsiness; this one fades instead.
- **Honest about one electrode.** It is a training aid, not a medical device.
  - One dry electrode at Fp1 can't see the whole brain, and the app says so.
  - Nothing unmeasured is shown as a measurement: dashes until the first scored window.
- **Calm, never gamified.** There are no scores to chase, and no streaks, badges or targets.
  - The sound and scenes recede so the practice leads.
  - The end of a sit says how long you were settled and about how often you came back, and that each return is the practice.

## Operating Context

- **A sit runs in this order:**
  1. an optional artefact capture (42 s)
  2. a 60 s calibration: 30 s eyes open, then 30 s eyes closed, with chimes at the switch and at the end
  3. practice, with its clock counting from 0:00
  - Pause can be pressed at any time. Stop gives five seconds to Undo.
- **The screen may be off.** A running sit carries on, with a lock-screen notification carrying Pause or Resume, and Stop.
- **Eyes open:** the Practice tab's scenes, Flame, Fern and Tower. **Eyes closed:** the soundscape. Eyes Auto switches by whether the app is on screen.
- **The headset link can drop.** The sit pauses and waits a minute for it to come back, then carries on or ends.
- **The debug loop** stands in for the headset when testing. It plays 60 s of captured signal and sits behind Developer options.

## Capabilities and Constraints

- **Stays offline, always:** no account, no network, no analytics. Recordings stay on the phone; a sit leaves it only through the user's own Share.
- **Usable with eyes half-closed:**
  - Controls during a sit work by touch at arm's length.
  - They never move under the finger.
  - They fade from the scenes and come back on a touch.
- **Platform:** Android, minSdk 33, Kotlin and Jetpack Compose. Android is the only platform today; others are not ruled out.
- **Headset:** NeuroSky MindWave Mobile 2 over Bluetooth, one Fp1 electrode, 512 samples a second. It is the only supported device today; others are not ruled out.
- **Feedback source:**
  - Meditation Proxy by default, chosen in Settings. It drives the sound and the scenes.
  - The other metrics are plot only.
- **Dashboard lines:** six, the ones a sitter reads: Meditation Proxy, Settledness, Alertness, Mind wandering, Sinking, Face tension. Developer options add five, behind an "Other measures" fold under the six: Control, Drift, Artefact score, eSense Meditation, eSense Attention. Learn explains all of them, the six first, then "Other measures" behind a fold. The chips carry no numbers.
- **The scene artwork** of the Flame, Fern and Tower is fixed. Changes touch only the controls and text over it.
- **Terminology, one name per thing:**
  - **"Sit"** wherever a person reads; "session" only in exported files and data names.
  - **Fixed names:** "debug loop", "live signal", "feedback source". "Meditation Proxy" keeps its name.
  - **Metric names** are in sentence case, except Meditation Proxy and the eSense names.
  - **Signal quality:** good, fair, poor, contaminated. The percentage is called Quality confidence, and only on its own card in Learn.
  - **The muscle signal is "Face tension"; mains hum is "Mains hum".** Decided on 7 December 2026. Code and recordings keep `FRONTAL_TENSION` and `lineNoise`.

## Brand Commitments

- **Name:** SamathaScope. The app icon is being reworked; no new icon is decided.
- **Voice:** plain, quiet and specific. British spelling: practise as the verb, colour, artefact.
- **Look:** nearly square corners, not pills or bubbles — panels 6 dp with a hairline border, buttons and chips 8 dp rectangles (decided 7 December 2026, replacing the rounded Material defaults). The typeface is Atkinson Hyperlegible by default, with a System choice in Settings. The tab bar draws no indicator line under the selected tab; the selected label is semibold and primary-coloured instead. Sub-navigation (scene, settings-view and Learn page pickers) sits above the scroll, always visible. Every panel and card heading is one size (titleLarge); choice buttons are one height (40 dp) in every row; inside Settings a group heading is semibold full-strength while a setting's own name is medium and muted (decided 8 December 2026).
- **Copy house style:**
  - **Short lines:** status lines, helper lines, pills, Headset-card lines and errors are one-line fragments.
    - 45 characters or fewer.
    - Two facts joined by " · ".
    - No closing full stop. Errors follow this since 7 December 2026; whole sentences of advice keep their full stop.
  - **Full sentences:** Learn and the ⓘ dialogs.
  - **Never:**
    - filler
    - intros that restate a title
    - em dashes in visible text
    - hedges on exact numbers
  - The reader's words come before the model's.
  - **Each fact is said once,** where it is first needed.
  - **Tests guard the copy:** `HelpTextTest`, `ShortLinesTest` and `MetricGlossaryTest`. A new short line joins `ShortLinesTest`'s list.

## Evidence on Hand

- **`docs/samatha_score_methodology.md`:** the pipeline, named file by file.
- **`docs/samatha_theravada_context.md`:** the framing and its sources.
- **`docs/screenshots/`:** the Dashboard and the three scenes.
- **`design/critique-2026-12-05/`, `-06/` and `-07/`:** UX critiques with phone screenshots.
- **A sample debug loop** ships with debug builds.
- **Absent, so never claimed:** no user numbers, testimonials, studies or validation data. The metrics are training proxies, not validated measures. Never claim clinical or research validation.

## Product Principles

1. **Never reward sinking.** Calm means settled and awake.
2. **Say only what the signal supports.** Limits are stated, nothing unmeasured reads as a measurement, and nothing is medical.
3. **The practice leads; the app recedes.** Nothing to chase, controls that hold still and fade, and an ending that is quiet.
4. **Reward the return.** Wandering is met gently; the feedback never punishes a blink or a wandering mind.
5. **Plain words for anyone.** No assumed tradition or jargon; one name per thing, said once.

## Accessibility & Inclusion

- **Readable for everyone, including readers with dyslexia:** the app runs in Atkinson Hyperlegible by default (SIL OFL), designed by the Braille Institute for low-vision readers, with line heights at least 1.5× the font size and a little letter spacing on small text. Settings offers a System choice (the platform's Roboto) with the same relaxed line heights. Formulas and numeric readouts use the family's Mono cut. Decided on 7 December 2026, replacing a decorative serif that was hard to read.
- **Usable with eyes half-closed:**
  - touch targets of at least 48 dp
  - controls that hold still during a sit
  - state never carried by colour alone: the signal dot fills as well as colours
- **TalkBack:**
  - Lists are real lists.
  - Every panel, card and dialog title is a heading; the calibration prompt is a live region.
  - The faded scene controls stay up under TalkBack's recommended timeout.
- **Contrast:** text pairs hold 4.5:1 and control borders and the signal dot 3:1 in both themes, measured from the declared tokens by ContrastTest (decided 8 December 2026). The Start button is solid primary for this reason.
- **Reduced motion:** when the system's remove-animations is on, the practice scenes hold still (state changes redraw instantly) and scrolls jump instead of animating. Decided 8 December 2026.
- **Copy:** no hype or gamified wording ("unlocks" and friends); SlopTest guards every string against a banned lexicon and exclamation marks. Decided 8 December 2026.
- **Large text:** supported. The sit card's layout test runs at two text sizes, and new layouts are checked at font scale 2.0.
