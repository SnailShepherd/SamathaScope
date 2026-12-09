# SamathaScope

SamathaScope is an Android neurofeedback app for the NeuroSky MindWave Mobile 2 headset. It reads the raw single-channel frontal EEG over Bluetooth, builds a personal baseline, and classifies each second of signal with a frontal-state model that rewards relaxed alertness (settled, awake attention) and treats sinking separately. Feedback is calm background noise whose volume follows the metric you choose, an eyes-closed generative soundscape, or a visual practice scene.

Current version: `0.91` (`versionCode 14`)

## Dashboard

The screen you practise from: one large action first, the instrumentation one tap away.

- **Practice card:** whether you're ready to practise and, if not, the next step with its button (**Grant permissions**, **Bluetooth settings** or **Connect**); **Eyes** — Auto, Open or Closed (Auto: open while the app is on screen, closed when it isn't; a change during a sit lasts for that sit; the row dims and holds still while calibrating and while a stop can be undone); the **Artefact capture** switch (42 s), which is remembered; and one large **Start** button, which is ready once a live stream is confirmed. While calibrating: **Calibrating · 56 s**, its bar and what to do now, with **Skip calibration**. While the artefact capture runs: **Artefact capture** over its own countdown, the time left in all seven tasks. While practising: **Practising** over the clock, which starts at 0:00 with the first scored window, so it agrees with the closing card; under it one reading, **Now · Settled** (the calculated state, left blank while it is uncertain), with a hint line when the signal is disturbed, then **Pause** and **Stop**. Paused reads **Paused** (or **Headset lost**), large, over the dimmed clock, with the reason under it when the pause wasn't by hand. Nothing above Pause and Stop changes size during a sit, so they never move under your finger; notes about the baseline sit below them. Stop pauses at once and gives five seconds to undo, with **Undo** where Stop was; meanwhile **Sit ending** is the card's one message, over the dimmed clock (or the dimmed calibration countdown) with no pause word, reading or instruction. After a sit with 30 s or more of practice, a short closing card: how long you practised, to the nearest minute, how long you were settled, to the nearest 10 seconds (shown from 10 seconds), and how often you came back: once, about twice, about three times, then about the number. Its headline fits one line on a phone at normal text size.
- **Headset:** folds to one line, **Headset connected**, once the signal flows, and stays folded when the Bluetooth stream flickers; the line itself names any trouble, the connection error first. **Manage** opens the paired devices, the link and stream state (On, Waiting, Confirming, Stalled), and explanations of connection problems. While the debug loop plays, the card folds to **Debug loop**, and opened it shows only the loop's switch and **Playing · 60 s loop**: nothing about Bluetooth until the switch is off.
- **Metric explorer:** six names, the ones a sitter reads: Meditation Proxy, Settledness, Alertness, Mind wandering, Sinking and Face tension. With developer options on, Control, Drift, Artefact score and the headset's own eSense Meditation and Attention wait under them behind an **Other measures** fold, folded at each start as in Learn; while they are folded away, or developer options are off, their lines leave the plot but stay chosen, and come back with them. New installs show Meditation Proxy, Settledness and Alertness. Overlay any number of traces (tap a name to toggle, hold to read what it means: what moves it and its formula, tagged **Feedback source** or **Plot only**); the names carry no numbers, so nothing beside the plot changes during a sit. The names follow one order everywhere, Learn included. The gesture hint appears once there are lines to drag. The plot is scaled 0–100 and its time axis is labelled (−5:00 … now), with the newest point at the right edge; five window buttons in one row under it pick 1 to 10 minutes or the whole sit; drag sideways to look back, also during a sit.
- **Signal details** (folded by default): the live raw signal, then the signal on the same scale as the dot (**Signal good · 82%**, fair, poor or contaminated, with a short line under all but good), the state, the average Meditation Proxy (for the running sit, then for the last one while its closing card is up), the drift terms, the artefacts (Poor contact, Mains hum, Face tension, Blinks and transients, Clipping, Packet stalls and the Artefact score), your blink and face tension references, **Headset contact (0 is best)**, **Samples a second**, **Stream stall** and battery. The scores themselves are on the chips, so they aren't repeated here. Before a sit is scored it shows only the live signal, the headset's own numbers and battery, with one line saying readings appear once a sit is scored.

A running sit keeps going with the screen off. Its notification counts down the calibration and the artefact capture, then shows the practice clock from 0:00 (**Paused · 1:59** while paused), with **Pause**/**Resume** and **Stop** (with the same five seconds to undo), readable on the lock screen. If the headset link drops mid-sit, the sit pauses and waits a minute while the app reconnects, with a chime when the link drops and again when it returns: it carries on by itself, or ends if the headset doesn't come back in time. Sinking is the mind sinking toward dullness or sleep, as opposed to restless mind wandering.

## Calibration

- **Clean baseline:** 60 seconds — 30 with eyes open, then 30 with eyes closed; a chime marks the switch and the end. Each half gives its own baseline from robust statistics, and the sit is scored against the half matching its eyes setting. During the sit the baseline adapts slowly, blended with a rolling 30-minute window of clean signal, so slow drift is followed without erasing a sustained good state.
- **Drowsy baseline note:** if the eyes-open baseline measures slow, drowsy alpha, the Dashboard says so after calibration and offers a fresh one — scores against such a baseline understate sinking.
- **Skipping:** at any time. With enough windows in the matching half the baseline builds from them; otherwise scores stay neutral, and a baseline builds automatically once about 20 seconds of clean signal arrive.
- **Optional artefact capture:** with **Artefact capture** ticked before the sit, a 42-second guided capture (eye movements, blinks, eye squeeze, jaw clench, frown) runs straight after the baseline. It sets how large your blinks and how much muscle noise count as contamination for you; **Cancel** stops it and applies nothing. It doesn't touch the clean baseline.
- Blinks are cut out of every window before its spectrum is computed, so ordinary blinking doesn't spoil the signal.

## Practice tab

Visual scenes for eyes-open practice, scored against the eyes-open baseline; the screen stays on while a sit runs. Each scene is driven by your feedback metric rescaled to your own recent range, so "typical for you today" sits in the middle. The scene fills the whole screen; Pause, Stop and the calibration controls sit in a translucent band across its bottom edge. Once practice begins, the top row shows the practice clock and **Reset scene** (for five seconds afterwards it reads **Undo**); before that it shows nothing, unless the sit is paused or the headset is lost, and while a stop can be undone it shows nothing, leaving **Sit ending** and **Undo** in the band. Over the pale Tower and Fern in the light theme, the pills take the band's paper with a hairline edge; the Flame keeps dark ones. The calibration prompt (and the artefact capture's task) is said once, large, in that band, which keeps one height through every prompt, so Pause and Stop never move. During a running sit the band and the top row fade five seconds after the last touch or change of scene, so they are always there when you arrive; a tap brings them back (that tap only shows them, so it can't press anything). The first time they fade, **Tap to show the controls** says so, once. With no live signal, the top pill **Connect the headset ›** opens the Dashboard. A sit stopped here ends with the same closing lines, in that band, once the scene has settled. While the signal is contaminated the scene holds its last clean value under a veil of mist — nothing is punished for a blink. The **Guide** page says what each cue means; **Learn** has the details.

- **Flame (kasina):** a single candle flame at a fixed point, the classic visual object of samatha. Calm burns still and bright; restlessness flickers it; sinking greys it; a contaminated signal makes it gutter and smoke, and a lost signal leaves a small, cool-tinted flame. Each return swells its light, and sustained calm gathers a still halo around it. The flame never moves from its point, so the eyes can rest.
- **Fern:** a fern crozier painted in teal watercolour, unfurling endlessly from a still centre. Restlessness is wind: the outer turns sway and every leaflet trembles, while calm leaves a faint breathing. Each branch is born with its character — broad and deep-toned leaflets when calm, narrow and pale ones when restless — and keeps it, so the frond remembers the sit. Blossom builds while you stay above your typical level, its flowers opening in the small ring where the spiral starts; each return is greeted by a soft golden light at the centre and a golden flower appearing with it. Sinking greys the frond and closes a soft rounded halo of mist in from the screen's edges.
- **Tower:** a stone tower built among misty ink-wash hills, one swinging stone released every 10 seconds on a rope. Calm hooks each stone with a gentler swing and chooses flatter stones; restlessness rocks them, and an off-centre stone falls. Once a newer stone has landed on it, a stone is frozen for good and grows moss and vines — a collapse can only take the top stone. **Reset scene** starts it afresh without stopping the sit.

## Signal dot

A dot at the left of the tab row shows the signal quality from every tab, by its fill as well as its colour: a full green dot is good, an amber ring half filled is fair, a red ring a quarter filled is poor or contaminated (its label says which), and an empty grey ring is no live signal. Tapping it opens the Dashboard. Tapping the tab already shown takes it back to its top. The feedback source (the metric that drives the sound and the scenes) is chosen in Settings → General → Feedback.

## Audio feedback

One fully synthesised, never-repeating soundscape, for eyes open or closed. Any part can be switched off:

- **Sea and wind:** a noise bed (brown, pink or white) as slow *Waves*, drifting *Wind* or *Still*, matched to the same perceived loudness. It fades as you settle, by an amount and at a point you choose.
- **Drops:** many and clearer when restless, a few soft ones when settled — bamboo knocks, tent ticks or soft tuned notes.
- **Drone:** a low chord that beats when restless and resolves to a pure fifth as you settle; its key is selectable.

Settings → Sound has one panel per part, each with one ⓘ: **Sound**, **Sea and wind**, **Drops** and **Drone**. **Preview** plays it outside a sit with a Restless/Settled slider. If another app takes the audio the sit pauses; stopping a sit fades the sound out instead of cutting it.

## Settings

All settings are saved and restored on the next launch. On a phone they come in two views, switched at the top; a tablet shows both side by side.

- **General:** **Feedback source** (which drives the sound and the scenes) with a **Threshold** slider (0–80%, how quietly the sound and scenes answer small changes), **Appearance** (theme), **Data and filters** (**Record each sit on this phone**, **Share last sit**, and the **Mains hum filter** — 50 or 60 Hz is detected from the signal), and **Developer** (off by default: the **debug loop** captures 60 seconds of raw EEG once and loops it as the signal source, to test the whole app without wearing the headset; a sample loop ships with the app, and the choice to use it is remembered across restarts; developer options also add five lines to the metric explorer).
- **Sound:** **Sound** (Sound during sits, Overall volume, Calibration chime level and **Preview**), **Sea and wind** (level, movement, noise colour, how far it quiets as you settle and **When it fades**, from Early to Late), **Drops** (level and kind), **Drone** (level and key), and **Reset all sound settings**, which includes Overall volume and has an Undo.

## Learn

Four pages, read in order, each a single column of short cards. The page you left is still there when you come back to the tab (Settings keeps its view the same way).

- **Foundations:** reward the return, don't punish the wandering; key terms.
- **Signal:** the brain rhythms; how alpha flips with the eyes; the calibration; the artefact capture; what the readings assume; what it can't tell you.
- **Metrics:** how the feedback is scored; why settled is not sinking; then choose a metric, the Dashboard's six first, with the seven **Other measures** behind a Show fold, and read what it means, what it rises with, its formula and its limits; last, how the scenes respond.
- **Texts:** the early texts (MN 20, MN 19, MN 118), the wandering cycle, and sources, each with a line on what it is.

Lists are real lists, announced as such by TalkBack. Links carry a small mark: they open in the browser.

## Quick start

1. Pair the MindWave Mobile 2 in Android's Bluetooth settings.
2. Open SamathaScope. On the first launch, tap **Grant permissions** (Bluetooth).
3. On the **Dashboard**, the practice card names the next step and carries its button: pick the headset, tap **Connect**, and wait for **Ready to practise**. Choose **Eyes** (Auto, Open or Closed), optionally tick **Artefact capture**, then tap **Start** (Android 13+ asks to show notifications; the sit starts either way).
4. Follow the calibration prompts; a chime marks the half-way switch, so you can skip a half you won't need. With the artefact switch on, its capture follows straight after.
5. In **Settings → General → Feedback source**, choose the metric — then meditate and let the audio guide you. Pause or stop to review the plots; turn on recording to keep the data.

## How it works

Raw 16-bit samples arrive at 512 Hz; each 5-second window is scored every second against your calibrated baseline: a Welch spectrum, robust z-scores, then a two-step drift model — a `Drift` term split by the alpha centroid into **Mind wandering** (faster-than-baseline alpha) and **Sinking** (slower), with off-object windows of unclear direction shown as **Drifting**. Labels change only after a run of consistent windows, so the feedback doesn't flicker. Contaminated windows are labelled as such and the reward fades; scenes hold their last clean value. The full methodology — every formula, constant and source file — is in [docs/samatha_score_methodology.md](docs/samatha_score_methodology.md).

## Recording

With recording on (Settings → General → Data and filters), each sit is written to `Android/data/com.mordin.samathascope/files/sessions/<timestamp>/`: the raw samples (`raw.raw16le`), one row per analysis window (`features.csv`), what the practice scene did (`practice_events.csv`), and `meta.txt`. **Share last sit** zips the most recent one. Recordings stay in the app's own storage; nothing leaves the phone unless you share it.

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

The last command runs the instrumented tests on a connected device, including a full sit on the bundled debug loop (no headset needed). Gradle installs over the existing app and **uninstalls it when it finishes**, which deletes its recordings and settings.

## Permissions

| Permission | Why |
|---|---|
| `BLUETOOTH_CONNECT` | Connect to the paired headset. No scanning: only already-paired devices are used. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` | Keep a running sit alive with the screen off. |
| `POST_NOTIFICATIONS` | Show the sit's notification (its countdown or clock, Pause and Stop); asked for the first time a sit starts. |

## Project layout

- `app/src/main/java/com/mordin/samathascope/` — the EEG pipeline (`EegProcessor`, `ScoreModel`, `CalibrationManager`, `WindowScore`, `OutputSmoothing`), the Bluetooth link and packet parsing (`BluetoothMindWaveClient`, `ThinkGearParser`), audio feedback (`FeedbackAudio`, `SoundscapeEngine`), recording and sharing (`SessionRecorder`, `SessionExport`), the Compose UI (`DashboardTab`, `SettingsTab`, `LearnTab`, `Plots`), and the practice scenes under `practice/` (`kasina/`, `fern/`, `tower/`).
- `docs/` — the methodology in full and the Theravada context.
- `gradle/libs.versions.toml` — dependency and plugin versions.

## License

MIT. See [LICENSE](LICENSE).
