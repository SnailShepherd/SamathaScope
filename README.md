# SamathaScope

SamathaScope is an Android neurofeedback app for the NeuroSky MindWave Mobile 2 headset. It reads the raw single-channel frontal EEG over Bluetooth, builds a personal baseline, and classifies each second of signal with a frontal-state model that rewards relaxed alertness (settled, awake attention) and treats sinking separately. Feedback is calm background noise whose volume follows the metric you choose, an eyes-closed generative soundscape, or a visual practice scene.

Current version: `0.90` (`versionCode 13`)

## Dashboard

The screen you practise from: one large action first, the instrumentation one tap away.

- **Practice card:** whether you're ready to practise and, if not, the next step with its button (**Grant permissions**, **Bluetooth settings** or **Connect**); **Eyes** — Auto, Open or Closed (Auto: open while the app is on screen, closed when it isn't; a change during a sit lasts for that sit); the **Artefact capture after the baseline** switch, which is remembered; and one large **Start session** button, which unlocks once a live stream is confirmed. While calibrating: the countdown, its bar and what to do now, with **Skip calibration**. While practising: the clock and under it one reading, **Now · Settled** (the calculated state), with a hint line when the signal is disturbed, then **Pause** and **Stop**. Paused reads **Paused** (or **Headset lost**), large, over the dimmed clock, with the reason under it when the pause wasn't by hand. Nothing above Pause and Stop changes size during a sit, so they never move under your finger; notes about the baseline sit below them. Stop pauses at once and gives five seconds to undo, with **Undo** where Stop was. After a sit with 30 s or more of practice (the baseline and the artefact capture don't count), a short closing card: how long you practised, to the nearest minute, how long you were settled, and about how many times you came back.
- **Headset:** folds to one line once the signal flows, and stays folded when the Bluetooth stream flickers; the line itself names any trouble. **Manage** opens the paired devices, the link and stream state, and explanations of connection problems.
- **Metric explorer:** overlay any number of metric traces (tap a name to toggle, hold to read what it means); each shown name carries its latest value. The plot is scaled 0–100 and its time axis is labelled (−5:00 … now), with the newest point at the right edge; window buttons under it pick 1 to 10 minutes or the whole session; drag sideways to look back, also during a session.
- **Signal details** (folded by default): the live raw signal and the diagnostics — reliability, the state, the average Meditation Proxy (for the running sit, then for the last one while its closing card is up), Settledness, Control, Alertness, Sinking, quality, the artefact breakdown, your personal blink and muscle references, battery and the headset's eSense values. Nothing unmeasured reads as a measurement: everything shows dashes until the first scored window.

A running session keeps going with the screen off. Its notification shows the sit's clock with **Pause**/**Resume** and **Stop** (with the same five seconds to undo), readable on the lock screen. If the headset link drops mid-sit, the sit pauses and waits a minute while the app reconnects, with a chime when the link drops and again when it returns: it carries on by itself, or ends if the headset doesn't come back in time. Sinking is the mind sinking toward dullness or sleep, as opposed to restless mind wandering.

## Calibration

- **Clean baseline:** 60 seconds — 30 with eyes open, then 30 with eyes closed; a chime marks the switch and the end. Each half gives its own baseline from robust statistics, and the session is scored against the half matching its eyes setting. During the session the baseline adapts slowly, blended with a rolling 30-minute window of clean signal, so slow drift is followed without erasing a sustained good state.
- **Drowsy baseline note:** if the eyes-open baseline measures slow, drowsy alpha, the Dashboard says so after calibration and offers a fresh one — scores against such a baseline understate sinking.
- **Skipping:** at any time. With enough windows in the matching half the baseline builds from them; otherwise scores stay neutral, and a baseline builds automatically once about 20 seconds of clean signal arrive.
- **Optional artefact capture:** with **Artefact capture after the baseline** ticked before the sit, a 42-second guided capture (eye movements, blinks, eye squeeze, jaw clench, frown) runs straight after the baseline. It sets how large your blinks and how much muscle noise count as contamination for you; **Cancel** stops it and applies nothing. It doesn't touch the clean baseline.
- Blinks are cut out of every window before its spectrum is computed, so ordinary blinking doesn't spoil the signal.

## Practice tab

Visual scenes for eyes-open practice, scored against the eyes-open baseline; the screen stays on while a session runs. Each scene is driven by your feedback metric rescaled to your own recent range, so "typical for you today" sits in the middle. The scene fills the whole screen; the session bar and calibration controls sit in a translucent band across its bottom edge, and **Reset** in its top corner (for five seconds afterwards it reads **Undo**). The calibration prompt (and the artefact capture's task) is said once, large, in that band. During a running sit the band and the top row fade five seconds after the last touch; a tap brings them back (that tap only shows them, so it can't press anything). With no live signal, the top pill **Connect the headset ›** opens the Dashboard. A sit stopped here ends with the same closing lines, in that band, once the scene has settled. While the signal is contaminated the scene holds its last clean value under a veil of mist — nothing is punished for a blink. The **Guide** page says what each cue means; **Learn** has the details.

- **Flame (kasina):** a single candle flame at a fixed point, the classic visual object of samatha. Calm burns still and bright; restlessness flickers it; sinking greys it; a contaminated signal makes it gutter and smoke, and a lost signal leaves a small, cool-tinted flame. Each return swells its light, and sustained calm gathers a perfectly still halo around it. The flame never moves from its point, so the eyes can rest.
- **Fern:** a fern crozier painted in teal watercolour, unfurling endlessly from a still centre. Restlessness is wind: the outer turns sway and every pinna trembles, while calm leaves a faint breathing. Each branch is born with its character — broad and deep-toned leaflets when calm, narrow and pale ones when restless — and keeps it, so the frond remembers the session. Blossom builds while you stay above your typical level, its flowers opening in the small ring where the spiral starts; each return is greeted by a soft golden light at the centre and a golden flower appearing with it. Sinking greys the frond and closes a soft rounded halo of mist in from the screen's edges.
- **Tower:** a stone tower built among misty ink-wash hills, one swinging stone released every 10 seconds on a rope. Calm hooks each stone with a gentler swing and chooses flatter stones; restlessness rocks them, and an off-centre stone falls. Once a newer stone has landed on it, a stone is frozen for good and grows moss and vines — a collapse can only take the top stone. **Reset** starts the scene afresh without stopping the session.

## Signal dot

A dot at the left of the tab row shows the signal quality from every tab, by its fill as well as its colour: a full green dot is good, an amber ring half filled is fair, a red ring a quarter filled is poor, and an empty grey ring is no live signal. Tapping it opens the Dashboard. The feedback source (the metric that drives the sound and the scenes) is chosen in Settings → General → Session.

## Audio feedback

One fully synthesised, never-repeating soundscape, for eyes open or closed. Any part can be switched off:

- **Sea and wind:** a noise bed (brown, pink or white) as slow *Waves*, drifting *Wind* or *Steady*, matched to the same perceived loudness. It fades as you settle, by an amount and at a point you choose.
- **Drops:** many and clearer when restless, a few soft ones when settled — bamboo knocks, tent ticks or soft tuned notes.
- **Drone:** a low chord that beats when restless and resolves to a pure fifth as you settle; its key is selectable.

Settings → Sound keeps three kinds apart — **Sound levels**, **Sound character** and **How the sound follows you** — each explained behind its ⓘ. **Preview** plays it outside a session with a Restless/Settled slider. If another app takes the audio the session pauses; stopping a session fades the sound out instead of cutting it.

## Settings

All settings are saved and restored on the next launch. On a phone they come in two views, switched at the top; a tablet shows both side by side.

- **General:** **Session** (the feedback source), **Appearance** (theme), **Data and filters** (local recording, share last session, optional mains notch — 50 or 60 Hz is detected from the signal), and **Developer** (off by default: capture 60 seconds of raw EEG once and loop it as the signal source to test the whole app without wearing the headset; a sample loop ships with the app, and the choice to use it is remembered across restarts).
- **Sound:** **Audio** (on or off, and **Preview**), **Sound levels**, **Sound character**, **How the sound follows you**, and **Reset all sound settings**, with an Undo.

## Learn

Two views, each a single column of cards: **How metrics work** (choose a metric by its full name and read its formula and interpretation) and **Foundations**, in three groups: **Practice** (reward the return, don't punish the wandering; key terms; why "settled" is not "sinking"; how the scenes respond), **Brain and signal** (the brain rhythms, the score, the calibration, the artefact capture, interpretation limits) and **Texts and sources** (the early texts — MN 20, MN 19, MN 118 — the research, and sources). Links carry a small mark: they open in the browser.

## Quick start

1. Pair the MindWave Mobile 2 in Android's Bluetooth settings.
2. Open SamathaScope. On the first launch, tap **Grant permissions** (Bluetooth).
3. On the **Dashboard**, the practice card names the next step and carries its button: pick the headset, tap **Connect**, and wait for **Ready to practise**. Choose **Eyes** (Auto, Open or Closed), optionally tick **Artefact capture after the baseline**, then tap **Start session** (Android 13+ asks to show notifications; the session starts either way).
4. Follow the calibration prompts; a chime marks the half-way switch, so you can skip a half you won't need. With the artefact switch on, its capture follows straight after.
5. In **Settings → General**, choose the feedback metric — then meditate and let the audio guide you. Pause or stop to review the plots; turn on recording to keep the data.

## How it works

Raw 16-bit samples arrive at 512 Hz; each 5-second window is scored every second against your calibrated baseline: a Welch spectrum, robust z-scores, then a two-step drift model — a `Drift` term split by the alpha centroid into **Mind Wandering** (faster-than-baseline alpha) and **Sinking** (slower), with off-object windows of unclear direction shown as **Drifting**. Labels change only after a run of consistent windows, so the feedback doesn't flicker. Contaminated windows are labelled as such and the reward fades; scenes hold their last clean value. The full methodology — every formula, constant and source file — is in [docs/samatha_score_methodology.md](docs/samatha_score_methodology.md).

## Recording

With recording on (Settings → General → Data and filters), each session is written to `Android/data/com.mordin.samathascope/files/sessions/<timestamp>/`: the raw samples (`raw.raw16le`), one row per analysis window (`features.csv`), what the practice scene did (`practice_events.csv`), and `meta.txt`. **Share last session** zips the most recent one. Recordings stay in the app's own storage; nothing leaves the phone unless you share it.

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

Versions live in [`gradle/libs.versions.toml`](gradle/libs.versions.toml). You need JDK 17 or newer; Android Studio's bundled JBR works. Open the project in Android Studio, or:

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

The last command runs the instrumented tests on a connected device, including a full session on the bundled debug loop (no headset needed). Gradle installs over the existing app and **uninstalls it when it finishes**, which deletes its recordings and settings.

## Permissions

| Permission | Why |
|---|---|
| `BLUETOOTH_CONNECT` | Connect to the paired headset. No scanning: only already-paired devices are used. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` | Keep a running session alive with the screen off. |
| `POST_NOTIFICATIONS` | Show the session's notification (its clock, Pause and Stop); asked for at the first session start. |

## Project layout

- `app/src/main/java/com/mordin/samathascope/` — the EEG pipeline (`EegProcessor`, `ScoreModel`, `CalibrationManager`, `WindowScore`, `OutputSmoothing`), the Bluetooth link and packet parsing (`BluetoothMindWaveClient`, `ThinkGearParser`), audio feedback (`FeedbackAudio`, `SoundscapeEngine`), recording and sharing (`SessionRecorder`, `SessionExport`), the Compose UI (`DashboardTab`, `SettingsTab`, `LearnTab`, `Plots`), and the practice scenes under `practice/` (`kasina/`, `fern/`, `tower/`).
- `docs/` — the methodology in full, Theravada context, and screenshots.
- `gradle/libs.versions.toml` — dependency and plugin versions.

## License

MIT. See [LICENSE](LICENSE).
