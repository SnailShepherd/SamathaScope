# SamathaScope

SamathaScope is an Android neurofeedback app for the NeuroSky MindWave Mobile 2 headset. It reads the raw single-channel frontal EEG over Bluetooth, builds a personal baseline, and classifies each second of signal with a frontal-state model that rewards relaxed alertness (settled, awake attention) and treats sinking separately. Feedback is delivered as calm background noise whose volume follows the metric you choose, as an eyes-closed generative soundscape, or as a visual practice scene.

Current version: `0.90` (`versionCode 13`)

## Features

### Dashboard
The Dashboard is the screen you practise from: one large action first, the instrumentation one tap away.

- **Practice card** (top, in the Practice tower's ink-wash teal)
  - Says whether you're ready to practise, and if not, why (connect the headset, waiting for the signal, and so on).
  - Eyes closed or open for the session (the ⓘ explains how calibration and switching work), and **Switch automatically**.
  - One large **Start session** button. It unlocks once a live stream has been confirmed: about 2 s of samples measured at 512 per second (±10%).
  - While calibrating: the countdown, the instruction and **Skip calibration**. While practising: the elapsed time as a clock, the calculated state and the average Meditation Proxy (dashes until the first scored window), with **Pause** and **Stop**.
  - **After a session** of 30 seconds or more, a short closing card: how long you practised, how long you were settled, and about how many times you came back (a settled window after mind wandering or sinking). Lines with nothing to say are left out, and there is no score. **Done** closes it.
  - A running session keeps going with the screen off; an ongoing notification shows while it runs.
- **Headset**
  - Folds to one line ("Headset connected, live stream") once the signal flows; **Manage** opens it. It stays folded when the stream flickers (Bluetooth delivery is bursty when audio is shared) and the one line itself names the trouble, so the Dashboard doesn't jump.
  - Open, it lists your paired devices, remembers the last one across restarts, shows the link and stream state (waiting, confirming, live, stalled, or an unexpected sample rate) and explains connection problems: Bluetooth off, connection failed, or connection lost.
- **Metric explorer**
  - Overlays any number of metric traces, each with a stable colour. Tap a name to show or hide its line; hold a name to read what it means just below the names; the window buttons under the plot pick 60, 180, 300 or 600 seconds, or the whole session.
  - Drag the plot sideways to look back, also during a session.
- **Signal details** (folded by default)
  - The live raw signal (draggable while paused or stopped) and the diagnostics: signal reliability, Settledness, Control, Alertness, Sinking and Quality confidence, the sinking evidence terms, the artefact breakdown, the personal blink and muscle references, battery, poor signal, samples per second and stall time, and the headset's own eSense values.
  - Values show as dashes and the reliability badge says "Waiting for the session" until a running session has scored its first window, so nothing unmeasured reads as a measurement.
  - Sinking (formerly "Drowsiness") is the mind sinking toward dullness or sleep, as opposed to restless mind wandering.

Resetting all sound settings, or resetting a Practice scene, can be undone from the snackbar for a few seconds.

### Calibration
- **Clean baseline:** 60 seconds, 30 with eyes open, then 30 with eyes closed. The calibration chime (one soft tone, used for every step of both calibrations) marks the switch and the end.
  - Each half gives its own baseline, from robust statistics (median and MAD) of the windows that lie fully inside it. The session is scored against the half matching its eyes setting.
  - **Eyes open or closed can change during a session:** by hand on the Dashboard, or automatically (Settings → Session): eyes open while the app is on screen, eyes closed when the screen is off or another app is in front, once the change has lasted 5 seconds. Each state keeps its own baseline and adaptive window.
  - The timer stops while the session is paused.
  - During the session the baseline adapts slowly: the calibration baseline is blended with a rolling 30-minute window of clean signal, whose weight grows to 50% after 10 minutes and at most 75%. Slow drift is followed without erasing a sustained good state.
- **Drowsy baseline note:** if the calibration's eyes-open baseline measures slow, drowsy alpha (centroid below 9.5 Hz), the Dashboard says so once calibration ends: scores against such a baseline will understate sinking, so the note offers a fresh calibration (or to keep it). The note is dismissed with the button and never comes back mid-session.
- **Skipping:** you can skip calibration at any time.
  - If the half matching the session already has at least 20 analysis windows, the baseline is built from them.
  - Otherwise scores stay neutral and the dashboard says so. A baseline builds automatically once about 20 seconds of clean signal arrive.
  - The same applies if the timer runs out with too little data in that half (for example after a stream stall): calibration still ends on time.
- **Optional artefact calibration:** a short guided capture (eye movements, blinks, eye squeeze, jaw clench, frown). A chime announces each task; within it, soft lower ticks mark each look or blink, and a held tone shows how long to hold each squeeze, clench or frown. The blink task measures how large your blinks are, which helps catch blinks in very blinky stretches; the squeeze, jaw and frown tasks set how much muscle noise counts as contamination for you. It doesn't touch the clean baseline.
- **Blinks are cut out** of every window before its spectrum is computed, so ordinary blinking doesn't spoil the signal; only a window that is mostly blinks is set aside.

### Practice tab
Visual scenes for eyes-open practice. Sessions started here use the eyes-open baseline, and the screen stays on while one runs. Each scene receives your feedback metric rescaled to your own recent range, so "typical for you today" sits in the middle. While the signal is contaminated the scene keeps the last clean value and a veil of mist drifts over it; nothing is punished for a blink.

Scenes stay still until a session starts (the candle is unlit). The first page, **Guide**, says in a line what each visual cue means; **Learn** has the details. The scene fills the whole screen height; the session bar and the baseline controls (skip, and the artefact calibration offer) float over it in a translucent card at the bottom, so they never take space from the scene. The buttons are only the ones that work now: **Start session** (and **Reset** on a scene) before a session; **Pause**, **Stop** and **Reset** during one.

Flame and Fern sit on a teal background: deep in the dark theme, muted in the light theme. In the dark theme the flame's light and the fern's ink are softened, so the contrast doesn't tire the eyes on long sits.

- **Flame (kasina):** a single candle flame at a fixed point, the classic visual object of samatha. Calm makes it burn still and bright, restlessness makes it flicker, clear sinking (above 55%) greys it, a contaminated signal makes it gutter and smoke, and a lost signal leaves a small, cool-tinted flame - so "no signal" reads as its own state, unlike both the held flame and the grey of sinking. Seen up close, it has a faint blue base and casts a warm light on the wall behind. While the baseline is calibrated the wick glows as an ember and catches into flame as calibration completes; each return swells its light for a few seconds; sustained calm gathers a perfectly still halo of light around it; and when the session ends the flame is snuffed, a thin curl of smoke rising from the wick. The flame itself never moves from its point, so the eyes can rest.
- **Fern:** a fern crozier painted in teal watercolour. The main stem rises from the bottom edge in a calm S across the lower left and winds into a spiral whose centre stays perfectly still, a little above the middle of the screen. New growth keeps unfurling at that centre and flows slowly outward along the spiral, growing as it goes, like an endless zoom, while the stem and its root never move; once the zoom has eased in the flow itself settles to half its pace, so the frond lingers and its small movements can be seen against it. Every node carries two pinnae, a long one on the outside of the curve and a short one inside, never mirrored, each carrying rounded leaflets painted as one translucent wash, deeper at the base and paler and greener towards the tips, each pinna's colour drifting between blue-teal, teal and sage. Young pinnae near the centre end in tight curls that loosen as they drift out, and branches only grow as they flow outward, never shrinking or crossing one another. **Restlessness is wind:** the frond is a set of damped springs, so in a restless state the outer turns sway around the still centre and every pinna trembles on its own, while calm leaves only a faint breathing. Each branch is born with a character from the state when it first comes into its own: broad, rounder, deeper-toned leaflets when calm, narrow, paler ones when restless, and it keeps them, so the new growth shows the present and the grown frond remembers the session. Right at the centre is the muted zone: within a small circle of the still point every detail of the frond is muted to the stem\'s colour and nothing is decided. A pinna takes its flower (or none) and its character just outside it, where the spiral starts, and colour is a function of place — blending from the stem\'s ink to each detail\'s own over the first short stretch of growth — so no leaf is ever seen changing colour, and nothing appears or becomes fixed at the point the gaze rests on. **Blossom builds** while you stay above your typical level and fades half as fast while you drift, so every return adds to it. Held well above typical, bare to full blossom takes about a minute and a half. Flowers are drops of deep blue and violet ink overlapping into a denser, brighter heart; they open only in the small ring right after the muted zone, where the spiral starts, and stay as the frond grows outward. **Each return is greeted:** when attention comes back (a settled moment after mind wandering or sinking, counted as on the closing card), a soft light rises at the centre, the inner turns nod, and the innermost pinna past the muted zone flowers in bright gold in the same frame — the light and its flower appear together, one golden flower per return, so the frond carries a trail of your returns. The light is also the light of settle itself: it holds at full while settle is sustained, rides out brief flickers, and fades a few seconds after settle really breaks. **Sinking** greys the colours and brings a soft rounded halo of mist closing in from the screen's edges, which clears as attention comes back. **Each session starts with a tight fiddlehead** sitting on the bottom edge, every pinna folded against the stem; it unrolls while the baseline is calibrated (over a few seconds without one), its coil rising until its centre lands on the still point, and only then does the unfurling begin, easing in. A small mark at the still point, lit by the background's glow, appears once the calibration is done, so the gaze can rest there. Only the part of the frond on screen is computed, so the cost stays the same however long the session runs.
- **Tower:** a stone tower among misty ink-wash teal hills, built one swinging stone at a time. Restlessness rolls mist in over the hills and the tower; calm lifts it. Frozen stones gather moss in their seams and vines that climb from the platform. The tower stands on a low slab with river pebbles heaped against it, moss between them and a few small ferns; a V of distant birds drifts across the sky, and each session begins in a mist that lifts as the baseline is calibrated. A rope comes down from above the top edge of the screen; each stone hangs in a two-legged sling, so it swings without turning over. The engine simulates rope and stone together as a real pendulum while rope is paid out, and the stone is released every 10 seconds. Stones are all about half a metre wide (within about 18 %) and differ in height and shape, so each one has room to land on the last. Calm hooks each stone with a gentler swing and chooses flatter stones; after that the signal never touches it. Once a newer stone has landed on it, a stone is frozen into the tower for good and grows moss and vines, so a collapse can only take the top stone. The platform is 0.6 m wide, just wider than a stone, so an off-centre stone falls off instead of landing beside the tower. The view shows 3.6 m of height with the tower's top about half way up. Stones that fall off are counted, and **Reset** starts the scene afresh without stopping the session (Undo brings the old tower back).

### Signal dot
A coloured dot at the left of the tab row shows the signal from every tab: green good, amber fair, red poor, grey no live signal. During a scored session it follows the reliability shown on the Dashboard; before that, the headset's own signal value. Tapping it opens the Dashboard. The feedback source (the metric that drives the sound and the scenes) is chosen in Settings → Session.

### Metric explorer
Tap a name to show or hide its line; hold a name to read what it means, right below the names. The buttons under the plot pick its window: 60, 180, 300 or 600 seconds, or **Whole** (the session so far). Drag the plot sideways to look back, also during a session: the view then stays on that stretch until you tap **Back to live**.

### Audio feedback
The feedback is one fully synthesised, never-repeating soundscape for eyes open or closed. Any part can be switched off, so plain noise is the sea/wind bed alone:

- **Sea and wind:** a noise bed (brown, pink or white, highs cut above 2.4 kHz) that moves as *Waves* (slow swells whose filter opens at each crest), *Wind* (resonances drifting at random, with gusts) or *Steady*. Every colour and movement is matched to the same perceived loudness, so switching needs no volume change; the movement is in the colour of the sound. It fades as you settle, by an amount and at a point you choose; Steady also turns from an open, airy hush to a warm, dark one.
- **Drops:** many and clearer when restless, a few soft ones when settled, in three sounds: *Bamboo* (hollow wooden knocks, like a struck bamboo tube), *Tent* (dry ticks, like light rain on a tent) or *Tuned* (soft notes tuned to the drone's chord, like wind chimes).
- **Drone:** a low chord that beats when restless and resolves to a pure fifth; as you settle its upper harmonics (twelfth, double octave and the fifth above) slowly open. Its key is selectable.

Settings keep three kinds apart, after the **Audio** switch and **Preview**: **Sound levels** (overall volume and each part, plus the calibration chime, in dB with off at the far left), **Sound character** (movement, colour, drop sound, drone key) and **How the sound follows you** (how far and when the sea fades, how quickly it all follows). **Preview** plays it outside a session, with a Restless/Settled slider. Each box's explanation sits behind the ⓘ at the right of its heading. **Reset all sound settings**, under the last sound box, puts all of them back (with Undo).

- If another app takes the audio (a call, a video), the session pauses; tap Resume when ready. Notification sounds only duck it briefly.
- Stopping a session fades the sound out instead of cutting it.

### Settings

All settings are saved and restored on the next launch.

In this order, from what the feedback follows to the developer tools:

- **Session:** the feedback source (the metric that drives the sound and the scenes).
- **Audio** and the three sound boxes: the feedback options above.
- **Data and filters**
  - Local session recording, starting with the next session, when the last one was made, and **Share last session**, which zips the most recent recording and opens Android's share sheet.
  - Optional mains notch filter; 50 or 60 Hz is detected from the signal.
- **Appearance:** System, Light or Dark theme.
- **Developer:** off by default. Turning it on shows debug raw replay in the same box:
  - Capture 60 seconds of live raw EEG once.
  - Loop it as the signal source to test the whole app without wearing the headset.
  - A sample loop ships with the app, so replay works on a fresh install.

### Learn
Two buttons at the top switch between the views; each is a single column of cards.

- **How metrics work:** choose a metric by its full name in one card; the next card explains it (formula and interpretation), and a last one gives the assumptions behind single-channel frontal EEG.
- **Foundations** opens with *reward the return, don't punish the wandering*, then the brain rhythms (delta to gamma, and the Fourier transform that measures them) and the key terms (samatha as relaxed alertness, mind wandering, sinking, artefacts, neurofeedback), each with one-tap Wikipedia links, the early texts (MN 20, MN 19, MN 118) and research on the mind-wandering cycle (with links), the frontal-state feedback proxy, why "settled" is not "sinking", how calibration works, and interpretation limits.

## Quick start

1. Pair the MindWave Mobile 2 in Android's Bluetooth settings.
2. Open SamathaScope. On the first launch, tap **Grant permissions** (Bluetooth).
3. On the **Dashboard**, pick the headset (it stays selected next time) and tap **Connect**.
4. Wait for the stream state to show **Live raw EEG**, choose **Eyes closed** or **Eyes open**, then tap **Start session**. On Android 13+ the first start asks to show notifications, for the "Session running" notification; the session starts either way.
5. Follow the calibration prompts. Calibration starts with the session's eyes state (eyes open when it switches automatically); a chime marks the switch to the other half, so you can skip that half if you won't need it.
6. Optionally run the artefact calibration when it's offered.
7. In **Settings**, choose the feedback metric. Then meditate and let the audio guide you.
8. Pause or stop to review the plots. Turn on recording in **Settings** to keep the data.

## EEG pipeline

- **Raw input:** 512 Hz, signed 16-bit samples, parsed from the ThinkGear packet protocol.
- **Analysis window:** the last 5 s, updated every 1 s.
- **Mains:** 50 vs 60 Hz is detected from the raw spectrum (with hysteresis).
- **Optional mains notch:** a streaming IIR notch (Q = 10) at the detected frequency, applied to the samples before blink detection and both spectral branches. Line-noise and clipping checks always use the unfiltered signal.
- **Main branch:** detrend, then analysis over 1–35 Hz.
- **High-frequency branch:** detrend, for 20–40 Hz EMG diagnostics. Line noise is measured on the unfiltered spectrum.
- **Power spectrum:** Welch method with 2 s segments and 50% overlap (4 segments per window, 0.5 Hz resolution).
- **Signal gaps:** samples the packet parser reports lost (corrupt or dropped bytes) are replaced by a held value, so the window keeps real time, and counted as missing signal. A window whose arrival times span more than 300 ms beyond what its samples explain also counts the excess as a gap. Bursty but complete Bluetooth delivery is not a gap.

Features computed for each window:

| Feature | Definition |
|---|---|
| `P_theta` | power 4–8 Hz |
| `P_alpha` | power 8–13 Hz |
| `P_beta` | power 13–30 Hz |
| `P_beta_low` | power 13–20 Hz (the beta input to the scores) |
| alpha centroid | power-weighted mean frequency over 7–14 Hz |
| `TBR` | theta / beta (recorded diagnostic) |
| `TAR` | theta / alpha (recorded diagnostic) |
| `ABR` | alpha / beta (recorded diagnostic) |
| entropy | spectral entropy over 4–30 Hz (recorded diagnostic) |
| quality | blink/transient rate, clipping, signal gaps, line noise, poor-signal value |

Bands are half-open (each includes its lower edge, not its upper one), so they are contiguous: theta + alpha + beta = 4–30 Hz.

## Feedback model

1. **Quality gate:**
   - Inputs: poor contact, blinks and transients, EMG-like high-frequency power, clipping, and signal gaps.
   - Contaminated windows are labelled `SIGNAL_CONTAMINATED`, and reward is faded down.
2. **Drift first:** from log band powers, `Drift` estimates whether attention has left the object, towards thought or towards sleep, before any meditation-style reward is given.
3. **Direction, tentatively:** within drift, the alpha centroid splits `Mind Wandering` (faster-than-baseline alpha) from `Sinking` (slower); `W + Sinking = Drift`. An off-the-object window whose direction is unclear is labelled `OFF_OBJECT`.
4. **State classification:** clean windows are labelled `MIND_WANDERING`, `SINKING`, `OFF_OBJECT`, `SETTLED` or `UNCERTAIN`. In the app's HUD the `OFF_OBJECT` label is shown as **Drifting** — attention off the object, direction unclear — so it reads as the family it belongs to.

Scores, each `z(...)` a robust z-score against the baseline for the session's eyes state (`s` is the eyes-state sign, −1 closed, +1 open):

- `Dr = sigmoid(zT + s*zA - 0.5*zBl)` (theta up, alpha the drifting way, low beta down)
- `W = Dr * sigmoid(zFa)`, `Sinking = Dr * sigmoid(-zFa)` (`zFa`: alpha centroid, 7–14 Hz)
- `Settledness = sigmoid(-s*zA - 0.5*zT)`

Continuous dimensions:

- `Alertness = 1 - Sinking` (about 75% at your baseline)
- `Control = sigmoid(-(zT - zBl))` (display only)
- `FrontalTension = z(EMG)`, shown as `(z + 4) / 8` (display only)
- `QualityConfidence = 1 - ArtefactScore`
- `MeditationProxy = sqrt(Settledness * Alertness) * QualityConfidence` (about 61% × quality at your baseline)

The methodology in full is in [docs/samatha_score_methodology.md](docs/samatha_score_methodology.md).

## Recording

When recording is on, each session is written to:

`Android/data/com.mordin.samathascope/files/sessions/<timestamp>/`

- `raw.raw16le`: raw samples as signed int16, little-endian; samples lost in transmission are written as the last value, so the file keeps real time
- `features.csv`: one row per analysis window, with:
  - wall-clock timestamps
  - signal gap (ms) and detected mains frequency
  - band powers, the alpha centroid, and their z-scores
  - artefact terms and drift model terms
  - classifier probabilities and state
  - the selected feedback source and its value
- `practice_events.csv`: what a Practice scene did (`timestamp_ms,scene,event,value`), e.g. `stone_dropped`, `stone_lost`, `height`, `fern_cycle`; only written when a scene ran
- `meta.txt`: `key=value` lines: sample rate and format, app version, start time, window length, eyes mode, notch, feedback source, then the baseline (median and MAD per feature, or `none_provisional`) when calibration ends, and the end time and duration when the session stops

## Building

| Component | Version |
|---|---|
| Android Gradle Plugin | 9.5.1, with built-in Kotlin |
| Gradle | 9.9.1 (wrapper included) |
| Kotlin | 2.4.21 |
| Compose BOM | 2026.09.00 |
| compileSdk / targetSdk / minSdk | 37 / 36 / 33 (Android 13, for AGSL shaders) |
| dyn4j | 6.0.0 (2D physics for the stone tower) |
| Java target | 17 |

Versions are kept in [`gradle/libs.versions.toml`](gradle/libs.versions.toml). You need JDK 17 or newer; Android Studio's bundled JBR works.

Open the project in Android Studio, or build from the command line:

```bash
./gradlew :app:assembleDebug
```

```bash
./gradlew :app:testDebugUnitTest
```

```bash
./gradlew :app:connectedDebugAndroidTest
```

The last command runs the instrumented tests on a connected device, including a full session on the bundled debug loop (no headset needed). Gradle installs over the existing app and **uninstalls it when it finishes**, which deletes its recordings and settings.

## Permissions

| Permission | Why |
|---|---|
| `BLUETOOTH_CONNECT` | Connect to the paired headset. No scanning: only already-paired devices are used. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` | Keep a running session alive with the screen off. |
| `POST_NOTIFICATIONS` | Show the "Session running" notification; asked for at the first session start. |

Recordings stay in the app's own storage; nothing leaves the phone unless you use **Share last session**.

## Project layout

- `app/src/main/java/com/mordin/samathascope/`
  - `BluetoothMindWaveClient.kt`, `ThinkGearParser.kt`: RFCOMM link and packet parsing
  - `EegProcessor.kt`: filtering, Welch PSD and feature extraction
  - `CalibrationManager.kt`, `ScoreModel.kt`: baseline and frontal-state classifier
  - `EegStream.kt`: stream health (stalls, sample-rate check)
  - `MainViewModel.kt`: session lifecycle, signal routing and state
  - `OutputSmoothing.kt`: smoothing and the displayed state label
  - `WindowScore.kt`: per-window session stats, plot history, feedback value and recorded row
  - `FeedbackAudio.kt`, `FeedbackAudioFocus.kt`, `FeedbackSynth.kt`, `SoundscapeEngine.kt`, `BellSoundPlayer.kt`: audio feedback
  - `SessionRecorder.kt`, `SessionExport.kt`: recording, metadata and sharing
  - `DebugRawLoopStore.kt`, `DebugRawLoopCapture.kt`: debug replay
  - `SessionKeepAliveService.kt`: keeps a session running with the screen off
  - `SettingsStores.kt`: saved settings
  - `MetricGlossary.kt`: metric explanations (text in `res/values/strings.xml`)
  - `practice/`: the Practice tab
    - `NeuroSignal.kt`: rescaling, holding and interpolating the signal for scenes
    - `PracticeScene.kt`, `PracticeScenes.kt`, `PracticeTab.kt`: scene host, frame loop and tab
    - `kasina/`: AGSL candle flame (`CandleState.kt`: lighting with calibration, the swell of returns, the halo, snuffing)
    - `fern/`: a watercolour fern crozier that unrolls during calibration, then keeps unfurling from its still centre (`CrozierFern.kt` is the pure model, `FernSprings.kt` its spring physics, `FernInk.kt` paints it into batches, `FlowerMemory.kt` keeps each branch's flower)
    - `tower/`: stone tower (`StackPhysics.kt` interface and stone generator, `Dyn4jStackPhysics.kt`, `TowerGame.kt`, `TowerScene.kt`)
  - `App.kt`, `DashboardTab.kt`, `SettingsTab.kt`, `LearnTab.kt`, `Plots.kt`, `UiComponents.kt`: Compose UI
- `gradle/libs.versions.toml`: dependency and plugin versions
- `docs/`: methodology, Theravada context, and design notes

## License

MIT. See [LICENSE](LICENSE).
