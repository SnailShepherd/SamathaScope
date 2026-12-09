# Frontal-State Feedback Methodology

This document describes the EEG analysis and feedback pipeline in SamathaScope `v0.91`. Every number here matches the code; the source file for each part is named so it can be checked.

## System intent

The app does not try to infer whole-brain meditation depth from one dry frontal electrode. It is a personalised frontal-state classifier for live feedback on the NeuroSky MindWave Mobile 2.

Design goals:

- reward relaxed alertness rather than mere quietness
- separate sinking from settled practice
- suppress reward when the signal is contaminated or incomplete
- keep formulas transparent and deterministic

## Abbreviations

- `Dr`: Drift, how far attention has left the object, whatever the cause
- `W`: Mind wandering, the part of drift with faster-than-baseline alpha
- `Sk`: Sinking, the part of drift with slower-than-baseline alpha
- `S`: Settledness, awake and resting on the object
- `MP`: Meditation Proxy
- `QC`: Quality confidence
- `zT`, `zA`, `zBl`, `zFa`: robust z-scores of log theta power, log alpha power, log low-beta power and alpha centroid
- `s`: eyes-state sign, `-1` eyes closed, `+1` eyes open
- `TBR`, `TAR`, `ABR`: theta/beta, theta/alpha and alpha/beta log ratios (recorded diagnostics)
- `EMG`: high-frequency muscle contamination proxy
- `HF`: high-frequency band used for artefact diagnostics (`20-40 Hz`)

The app shows `FrontalTension` and the `emg` artefact component as Face tension, and `lineNoise` as Mains hum. Code, settings and recordings keep the names used here.

## App workflow

- `Dashboard`: headset connection, sit control (eyes mode, the artefact-capture switch, pause and stop), raw EEG, metric explorer, diagnostics. The sit card counts down the calibration (`Calibrating · 56 s`) and the artefact capture (all seven tasks' remaining time, `ArtefactCalibrationUiState.totalRemainingSec`), then shows `Practising` over the practice clock, which starts at `0:00` with the first scored window (see the closing card below). In the sit card every line above Pause and Stop sits in a slot as tall as the tallest line it may hold (`ReservedSlot` in `UiComponents.kt`), so a state change, a pause or a note never moves the buttons; the baseline notes sit below them. While a stop can be undone (`UiState.stopUndoUntilMs`), "Sit ending" by Undo is the card's one message: the line over the clock and the reading slot are empty and the clock is dimmed, or during calibration the countdown is dimmed and the instruction slot empty. The plot-window buttons sit in one row from `360 dp` (`ChoiceRow` lays out a single row as a plain `Row`, so Material's `58 dp` button minimum can't force a wrap). Determinate bars draw no end dot (`PlainProgressBar`). The Eyes row is dimmed (`DIMMED_ALPHA`, `0.55`, the same as the dimmed clock) and takes no taps while calibrating and while a stop can be undone; `MainViewModel.setEyesChoice` refuses then too. The reading slot stays blank for `UNCERTAIN`. With the debug loop playing, the Headset card shows only the loop's switch, and folds to "Debug loop".
- The metric explorer shows six chips (`MetricGlossary.coreMetrics()`): MP, Settledness, Alertness, Mind wandering, Sinking and Face tension. With developer options on, an `Other measures` fold under them holds Control, Drift, Artefact score, eSense Meditation and eSense Attention (`dashboardOthers()`), folded at each start (`UiState.otherMetricsOpen`, not stored). A chosen line whose chip is out of view, folded away or with developer options off, stays in `visibleMetrics` but isn't plotted (`UiState.shownMetrics`, from `dashboardMetrics(developer, othersOpen)`), so it comes back with its chip; new installs show MP, Settledness and Alertness. The chips carry no values, so none changes width during a sit. Signal details carries no score bars, since the chips show the scores; until a sit is scored it shows only the live signal, the headset's own numbers and battery.
- `Settings`, on a phone in two views (a tablet shows both side by side):
  - `General`: `Feedback source` with its `Threshold` slider (the curve below), appearance, recording and sharing, mains notch, developer options (the debug loop; the choice to use it is remembered)
  - `Sound`: one panel per part, `Sound` (on or off, overall volume, calibration chime, preview), `Sea and wind`, `Drops`, `Drone`, then a reset that includes overall volume, with Undo
- `Practice`: the Guide and the three scenes. Over a running scene the controls fade `5 s` after the last touch or change of scene; the first fade on an install shows "Tap to show the controls" for `4 s` (`practice_fade_hint_seen`). The top pill stays empty until practice begins, except for Paused and Headset lost, and while a stop can be undone neither it nor Reset scene shows. In the light theme the pills over the Tower and Fern take the band's paper (`0.82`) with a hairline in `outline` at `0.5`; the Flame keeps dark pills. The band's prompt reserves the height of the tallest calibration instruction and artefact prompt (`PromptSlot`), so Pause and Stop stay put from prompt to prompt.
- `Learn`: four pages in reading order (`LearnPage`): `Foundations` (the return, key terms), `Signal` (rhythms, alpha and the eyes, calibration, artefact capture, assumptions, limits), `Metrics` (scoring, settled and sinking, each metric's meaning, what it rises (or falls) with, its formula and limits, then how the scenes respond) and `Texts` (the early texts, the wandering cycle, sources). Metrics follow the Dashboard's order (`MetricGlossary.order`) in two groups (`learnGroups()`): the six, then `Other measures` behind a fold, open while one of them is chosen. The page, the chosen metric and the Settings view are kept in `MainScreen` while the app runs.

The plot window sits under the metric plot on the Dashboard. The feedback source, which drives both the sound and the Practice scenes, is chosen in Settings (General, `Feedback source`) from `Meditation Proxy`, `Settledness` or `Alertness`. The metric explorer only toggles plot visibility (tap) and opens a metric's explainer (long-press). Tapping the tab already shown scrolls it back to its top (`LocalTabReselect`, `rememberTabLazyListState`).

## Signal intake (`ThinkGearParser.kt`, `EegStream.kt`)

Raw samples arrive at `512 Hz` as signed 16-bit values in ThinkGear packets over Bluetooth RFCOMM.

**Lost samples.** Once the parser has seen a valid packet, any byte skipped while re-synchronising, and any packet that fails its checksum, means data was lost:

- skipped bytes count as `ceil(bytes / 8)` lost samples (a raw-sample packet is 8 bytes)
- a corrupt packet counts `ceil((payload length + 4) / 8)` lost samples, because a corrupted length byte can make the parser swallow several packets as one payload
- a corrupt packet of the once-per-second eSense size (32-byte payload) loses no raw samples

Each lost sample is replaced by the last value held, so analysis windows keep real time, and is counted as missing signal (see signal gap below).

**Stream readiness.** A session can start only when the stream is healthy:

- the rate is measured over `2 s` windows, so Bluetooth delivery bursts average out
- the stream is `LIVE` (ready) only when a full window measured `512 Hz ± 10%`; otherwise it shows `CONFIRMING` (no full window yet) or `WRONG_RATE`
- no sample for `900 ms` marks it `STALLED`; the rate is measured afresh when samples resume

## Pipeline summary (`EegProcessor.kt`)

1. Keep the last `5 s` of samples (`2560`); compute features once per second.
2. Optionally remove mains hum with a streaming notch (below).
3. Detrend each window by removing its mean.
4. Estimate the power spectrum with Welch's method: `2 s` Hann segments, `50%` overlap, so `4` segments per window and `0.5 Hz` resolution.
5. Analyse `1-35 Hz` for the classifier; use `20-40 Hz` for EMG diagnostics.
6. Extract features, normalise them against the calibration baseline, then run the quality gate and the drift model.
7. Smooth the outputs and drive audio feedback, plots and recording.

**Mains.** The app compares raw power at `50 Hz` and `60 Hz` (each `±0.75 Hz`) and switches the detected mains frequency only when one is more than twice the other. The optional notch is an IIR biquad (`Q = 10`) at that frequency. Both notches run continuously, so toggling needs no warm-up. The notched signal feeds blink detection and both spectral branches. Line noise (Mains hum in the app) and clipping are always measured on the raw signal.

## Extracted features

Band powers. Bands are half-open `[low, high)`, so they share no bin and miss none: theta + alpha + beta covers `4-30 Hz` exactly.

- `P_theta`: `4-8 Hz`
- `P_alpha`: `8-13 Hz`
- `P_beta`: `13-30 Hz`
- `P_beta_low`: `13-20 Hz` (the beta input to the scores; it avoids most of the `20-40 Hz` range where muscle activity is strongest)
- `P_hf`: `20-40 Hz`
- `P_4_13`, `P_4_30`

Derived features:

- log powers `ln(P + eps)` and relative powers
- `TBR = ln((P_theta + eps)/(P_beta + eps))`, `TAR = ln((P_theta + eps)/(P_alpha + eps))`, `ABR = ln((P_alpha + eps)/(P_beta + eps))`: recorded as diagnostics, not used by the scores
- theta and alpha peak frequencies
- alpha centroid: `sum(f * P(f)) / sum(P(f))` over the `7-14 Hz` bins of the blink-cut spectrum; it resolves shifts finer than the `0.5 Hz` bins
- spectral entropy over `4-30 Hz`, normalised to `0-1`: recorded as a diagnostic, not used by the scores
- `EMG = ln((P_20_40 + eps)/(P_4_13 + eps))`, and `hfRatio = P_hf / (P_4_13 + P_hf)`
- blinks and other large transients: peaks above `median + 6 × 1.4826 × MAD` of the absolute signal, `250 ms` apart. With the person's blink height known from the artefact calibration, `45 %` of it can lower the threshold (to no less than `median + 4 × 1.4826 × MAD`) in windows so full of blinks that the robust threshold rises; it never raises it. Raising it would miss many blinks: everyday blinks are much smaller than deliberate ones (here about 330-480 against 810 raw units), and with a raised threshold half of them go uncut and theta power rises by about a third.
- **blink cutting:** each blink is masked from `0.2 s` before its peak to `0.25 s` after, with `40 ms` cosine edges, and every spectral feature above is computed from the rest: the Welch taper is multiplied by the mask, each segment's mean is the masked mean, and its power is normalised by its own effective taper (segments keeping under `30 %` are skipped). `blinkFraction` is the share of the window cut. On replayed recordings, blinks supply about 90 % of theta and 70-80 % of alpha power in windows that contain them; cutting them lowers the share of contaminated windows from 10-68 % to 0-31 %.
- clip fraction: share of samples at or beyond `±1900`
- line-noise ratio: stronger of the `50 Hz` and `60 Hz` lines over `1-70 Hz` raw power
- signal gap (ms): the larger of (a) lost samples in the window and (b) how far the window's arrival-time span exceeds what its samples explain, minus `300 ms` of Bluetooth jitter tolerance. Late but complete delivery is not a gap.

## Calibration (`CalibrationManager.kt`)

### 1. Clean baseline

The clean baseline lasts `60 s`, in two halves that start with the session's eyes state (eyes open when it switches automatically):

- `0-30 s`: that state (eyes open: sit still; eyes closed: relax the face and close the eyes)
- `30-60 s`: the other state, announced by the calibration chime (the eyes may be closed, so no countdown is shown for opening them)

Skipping after the first half leaves the baseline the session needs.

Each half produces its own baseline from the windows lying fully inside it, so no window straddles the switch or a pause. That gives about 25 windows per half. A session is scored against the half matching its **eyes setting** (`Eyes closed` by default, or `Eyes open`); the other half is never substituted. The calibration timer stops while the session is paused.

The baseline stores robust medians and MADs for `lnTheta`, `lnAlpha`, `lnBetaLow`, `alphaCentroid`, `EMG` and, for diagnostics, `TBR`, `TAR`, `ABR` and `Entropy`. The MAD floor for `alphaCentroid` is `0.1 Hz`; the log-power features share one floor:

```text
z = 0.6745 * (x - median) / max(MAD, floor)
```

Rules:

- z-scores are clamped to `[-4, 4]`
- clean windows are preferred; if fewer than 20 are clean, the least-contaminated others fill up to 20
- if the matching half has fewer than 20 windows (an early skip, or a stall), there is no baseline: z-scores stay neutral and the dashboard marks the baseline as provisional
- calibration always ends when its timer runs out, whether or not a baseline could be built

**Adaptation during the session.** Once a baseline exists, clean session windows with `S > 0.5` and `Sk < 0.35` go into a rolling 30-minute window. The baseline used is the calibration baseline blended with that window's statistics, at weight `n / (n + 600)`: 50% after 10 minutes of clean signal, at most 75%. Electrode settling is followed, while a sustained good state is not quickly re-centred to neutral, and a slow slide towards sinking is not absorbed into the baseline. Without a calibration baseline, every clean window goes into the rolling window (the scores are neutral until a baseline exists), and the session window alone is used once it holds 20 clean windows.

### 2. Optional artefact capture

With the remembered `Artefact capture after the baseline` switch on, a `42 s` artefact capture follows the clean baseline straight away, whether the baseline finished or was skipped (`finishCleanCalibration`); `Cancel` stops it and applies nothing. It takes `6 s` each of looking left/right, looking up/down, blinking about once a second, squeezing the eyes shut, jaw clench, frown, and relaxing. The calibration chime (the same single tone that marks the clean baseline's switch and end) announces each task, since the eyes may be busy. Analysis windows are `5 s` long, so a window counts towards a task only when at least `2.5 s` of it lies inside the task, after a `0.5 s` reaction time (`artefactWindowCounts`); without that, windows would mix neighbouring tasks. The blink task sets the person's blink height (the median height of the blinks detected in its windows), which the blink detector then uses (above). The muscle limit is `max(0.45, 0.6 * max(jaw, frown, eye-squeeze peak hfRatio))`; it is both the contamination gate and the top of the EMG component's scale. These windows never enter the clean baseline. Each task's sounds are rendered into one buffer so they keep exact time: the chime at its start, then (an octave lower, through a 900 Hz low-pass) ticks at `1, 2, 3, 4 s` for the look and blink tasks, or a tone held from `1` to `4.5 s` for the squeeze, clench and frown tasks.

## Stage 1: quality gate (`ScoreModel.kt`)

Component scores:

```text
contact   = clamp01(poorSignal / 50)
lineNoise = clamp01(lineNoiseRatio * 5)
emg       = clamp01((hfRatio - 0.20) / personalizedEmgSpan)
blink     = clamp01(blinkFraction / 0.5)
clip      = clamp01(clipFraction / 0.01)
stall     = clamp01(signalGapMs / 500)
```

Personalised bounds:

```text
personalizedEmgUpper   = max(0.45, artefactProfile.emgNormalizationHfRatio)   (the muscle limit)
personalizedEmgSpan    = max(0.15, personalizedEmgUpper - 0.20)
```

Total:

```text
ArtefactScore     = 0.30*contact + 0.10*lineNoise + 0.25*emg + 0.16*blink + 0.12*clip + 0.10*stall
QualityConfidence = 1 - ArtefactScore
```

A window is contaminated if any of these holds:

- `poorSignal > 25`
- `clipFraction >= 0.01`
- `signalGapMs >= 150`
- `blinkFraction >= 0.5` (half the window cut out around blinks)
- `hfRatio >= personalizedEmgUpper` (default `0.45`: with blinks cut, `hfRatio` sits near `0.3` at rest)
- `ArtefactScore > 0.45`

A contaminated window is labelled `SIGNAL_CONTAMINATED` and the reward path is suppressed. Only windows that pass stricter thresholds (e.g. `signalGapMs < 100`, `blinkFraction < 0.3`, `hfRatio < 0.7 × personalizedEmgUpper`) count as clean for calibration and adaptation. When fewer than `20` clean windows exist (for example after a skipped calibration), the least contaminated of the last `2 min` of usable windows fill in, so a baseline forms within about `20-30 s` of usable signal.

**Signal level** (`SignalStatus.kt`). The signal dot and the Signal details heading share one scale. During a scored sit, over the last `10` windows: contaminated when at least half were contaminated; else poor when `QC < 0.40`; else fair when at least a fifth were contaminated or `QC < 0.70`; else good. Outside a scored sit the headset's own `poorSignal` decides: `51` or more is poor, above `0` fair, `0` good. Poor and contaminated share the dot's colour and quarter fill; only the words differ.

## Stage 2: drift and its direction (`ScoreModel.kt`)

From one frontal channel the app estimates two things: whether attention has left the object, and, tentatively, where it went. The first rests on theta and alpha power. The second rests only on alpha frequency and is the part most in need of validation.

Inputs (robust z-scores against the baseline that matches the session's eyes state):

```text
zT  = z(ln P_theta)        4-8 Hz
zA  = z(ln P_alpha)        8-13 Hz
zBl = z(ln P_beta_low)     13-20 Hz
zFa = z(alpha centroid)    power-weighted mean frequency, 7-14 Hz
s   = -1 with eyes closed, +1 with eyes open
```

Scores:

```text
Dr = sigmoid( zT + s*zA - 0.5*zBl )    Drift: attention has left the object, towards thought or towards sleep
W  = Dr * sigmoid( zFa )                Mind wandering: the part of drift with faster alpha
Sk = Dr * sigmoid( -zFa )               Sinking: the part of drift with slower alpha
S  = sigmoid( -s*zA - 0.5*zT )          Settledness: awake and resting on the object
```

Written out per eyes state:

```text
         eyes closed (s = -1)            eyes open (s = +1)
Dr       sigmoid(zT - zA - 0.5*zBl)      sigmoid(zT + zA - 0.5*zBl)
W        Dr * sigmoid(zFa)               Dr * sigmoid(zFa)
Sk       Dr * sigmoid(-zFa)              Dr * sigmoid(-zFa)
S        sigmoid(zA - 0.5*zT)            sigmoid(-zA - 0.5*zT)
```

`W + Sk = Dr` in every window. With alpha frequency at baseline (`zFa = 0`) the drift is split evenly, which states that its direction is unknown. At baseline `Dr = S = 0.5` and `W = Sk = 0.25`.

Sessions started from the Practice tab use the eyes-open baseline and `s = +1`.

Decision rule:

- contaminated → `SIGNAL_CONTAMINATED`
- else `Dr > 0.60` and `zFa > 0.5` → `MIND_WANDERING`
- else `Dr > 0.60` and `zFa < -0.5` → `SINKING`
- else `Dr > 0.60` → `OFF_OBJECT` (direction unclear)
- else `S > 0.60` → `SETTLED`
- otherwise → `UNCERTAIN`

State probabilities (all `0` in a contaminated window): `drift = Dr`, `mindWandering = W`, `sinking = Sk`, `settled = S`, `uncertain = 1 - clamp01(max(Dr, S) / 0.60)`.

All thresholds are provisional until the validation plan below produces labelled data.

## Continuous output metrics

```text
Alertness       = 1 - Sk
Settledness     = S
MeditationProxy = sqrt(Settledness * Alertness) * QualityConfidence
Control         = sigmoid(-(zT - zBl))        display only
FrontalTension  = z(EMG)                      display only, clamped to [-4, 4] and shown as (z + 4) / 8
```

The geometric mean means MP is high only when settledness and alertness are high together. At baseline Alertness is `0.75` and MP reads about `61% × QualityConfidence`.

In band-power terms, with eyes closed MP rises when alpha power and alpha frequency are at or above baseline and theta is at or below it; with eyes open it rises when alpha and theta stay at or below baseline and alpha frequency stays at or above it. Through `Dr`, low beta has a small weight in Alertness and MP, so forehead tension can raise them slightly; QualityConfidence partly offsets this.

The chosen source's value then passes the threshold curve (`applySensitivity` in `WindowScore.kt`): `v^p` with `p = 1 + threshold/25`, the threshold `0-80%` from the Settings slider. `0%` is the identity; at `80%` a reading of `0.5` maps to about `0.05`. It is a power curve, not a cutoff, so a non-zero reading is never silenced and the sound never clicks or goes fully quiet; a reading of `0` still maps to `0`.

## Smoothing and display (`OutputSmoothing.kt`)

All outputs update once per second. They are smoothed with an exponential moving average, `smoothed = 0.3*new + 0.7*old` (time constant about 3 s). That covers the state probabilities (`Dr`, `W`, `Sk`, `S`), alertness, control, settledness, `FrontalTension`, artefact score, quality confidence and MP.

Displayed sinking:

- uses a slower smoother (`alpha = 0.15`)
- is capped at `0.45` in clean windows with `S > 0.70`, to reduce false sleepy-looking spikes

Displayed state:

- a new label must win 3 windows in a row, unless its smoothed probability is at least `0.70` (`W` for `MIND_WANDERING`, `Sk` for `SINKING`, `Dr` for `OFF_OBJECT`, `S` for `SETTLED`)
- `SINKING` is stricter still: 5 consecutive sinking windows, or one with `Dr > 0.80` and `zFa < -0.5`

**Lag.** From a change in the signal to the displayed value, expect about 2.5 s from the window (half its length), plus about 3 s of smoothing, plus up to 3 s of state hold for labels.

## Plots, audio, recording

Closing card (`SessionStats` in `WindowScore.kt`): after a sit with at least `30 s` of practice, the Dashboard shows the practice time, the time in the displayed `SETTLED` state (the interval since the previous scored window, summed over settled windows) and the number of returns: settled windows that follow a `MIND_WANDERING`, `SINKING` or `OFF_OBJECT` window with no settled window between. Lines that would read zero are omitted. The settled time is shown rounded to the nearest `10 s` (`roundedSettledSeconds`), so under `5 s` it is left out; returns read once, about twice, about three times, then about the number (`returnsWords`). The headline is set with `LineBreak.Heading`, so it fits one line at `360 dp` and breaks evenly at larger text. Practice time runs from the first scored window, so the baseline and the artefact capture don't count, and pauses are left out. The sit card's clock, the Practice pill and the notification show the same count (`UiState.practiceElapsedSec`), so they always agree with the closing card; the notification counts down the calibration and the artefact capture before it. It is said in seconds under a minute, then in minutes rounded to the nearest one, and from an hour as hours and minutes. Until the running sit scores its first window, the Dashboard shows dashes rather than values.

Dropped headset link (`LinkHold.kt`): a Bluetooth socket that closes during a sit holds the sit rather than ending it.
- The sit pauses, unless it already was. The paused time is left out of the clock, and `SessionStats` marks a gap on resume, as for any pause.
- The calibration chime plays, and the saved headset is retried every `3 s`.
- When the stream is ready again, the chime plays, and the sit resumes if the drop is what paused it.
- After `60 s` without a link, the sit ends as a Stop would.
- The baseline, the smoothing and the recording are kept through the gap. `meta.txt` gets `link_lost`, `link_restored` or `link_hold_expired`, each with the wall-clock time.
- A stream that stalls while the socket stays open is not treated as a drop.

Plots:

- the raw EEG plot shows the live signal, thinned to 800 points with min/max pairs so spikes survive
- the metric explorer uses a `0-100` scale with stable per-metric colours
- paused or stopped plots can be dragged back through history; the trace follows the finger (a drag across the whole plot moves one whole window)

Audio (`FeedbackAudio.kt`, `FeedbackSynth.kt`, `NoiseAudioEngine.kt`, `SoundscapeEngine.kt`):

- the feedback sound is the soundscape, on a streaming engine (`PcmStreamEngine`) that owns mute, fade-in and fade-out; it runs at urgent-audio priority with a `200 ms` buffer
- the engine is created for the session and muted during calibration, artefact capture and pauses
- it holds audio focus; if another app takes it (a call, a video), the sit pauses
- stop, disconnect, audio-off and app shutdown fade the noise out over `0.6 s`

- soundscape: the feedback value, eased over `3 s`, sets
  - noise-bed level `-D * (1 - (1 - v)^c)` dB, with `D` the chosen fade (default `22 dB`) and `c` the curve (default `1.3`; above `1` fades early; Settings shows it as *When it fades*, Early to Late, with the slider mirrored so its left end is the largest `c`): brown, pink or white noise (each normalised to about the same loudness) through two cascaded `2.4 kHz` low-passes, then a texture: *Still* (`900 Hz` low-pass), *Wind* (two band-pass resonances at `200-1100 Hz` and `650-1950 Hz` drifting at random, plus gusts; restlessness speeds them up and deepens the gusts) or *Waves* (swells every `6.5-12.5 s`, slower when settled, with the low-pass opening from `350 Hz` to `1.5 kHz` at each crest). A slow level control (`1.2 s`) holds the bed at a fixed perceived loudness (the geometric mean of the A-weighted and the plain power, i.e. halfway in dB), after a per-colour correction for the expected change (wind resonances weighted by `f^(0.5 - 2*tilt)`, wave openings by `(750 / cutoff)^tilt`), and the texture adds only a `0.84-1` swell: half-second levels stay within about `4 dB`, so waves and wind are heard as movement in colour. Filters are topology-preserving state-variable filters.
  - drops `1.5 + 22 * (1 - v)` per second, each a short noise burst exciting fixed-pitch resonances, with no pitch glide, through a `2.8 kHz` low-pass: *Bamboo* (a struck hollow tube: `420-800 Hz`, Q `30-40`, plus a mode at about `3x`, as in a tube closed at one end, and a short `2.4 kHz` click), *Tent* (`300-900 Hz`, Q `2.5-5`, a dry tap), *Tuned* (`3, 4, 6 or 8` times the drone root, Q `70-110`, with a kalimba-like overtone at `5.4x`); per-kind gains match their loudness
  - drops also soften by half the bed's fade in dB
  - drone: root, fifth and octave, plus the twelfth, double octave and the fifth above it, which open as `smoothstep(0.35, 0.9, v)` eased over `4 s`; detuning `0.012 * (1 - v)` per partial (beating when restless, pure intervals when settled); each partial breathes on its own slow cycle (`0.03-0.11 Hz`)
  - *Still*'s low-pass moves from `1.5 kHz` when restless to `450 Hz` when settled
  - the easing time is fixed at `3 s` (the Response setting was removed in `v0.91`)
  - overall volume is `gMaxDb`; part levels are multipliers set in whole dB (`-40` to `+6`, or off)

## Practice scenes (`practice/`)

Scenes don't read the raw metric. `NeuroSignalAdapter` (`NeuroSignal.kt`) turns the feedback value of each scored window into a scene input:

- **rescaling:** the value is the metric's mid-rank percentile among the last `180` clean windows, blended from the raw value over the first `30` windows. A typical window for this person today therefore maps near `0.5`, whatever the absolute level of the metric.
- **hysteresis:** changes smaller than `0.03` are ignored.
- **holding:** a contaminated window keeps the last clean value (quality `HELD`, shown as mist); after `10 s` of contamination the quality becomes `LOST`. Before the first clean window, during calibration and outside a session it is `LOST`.
- **trend:** least-squares slope over the last `10` values, scaled to the change across that window, clamped to `-1..1`.
- **interpolation:** `NeuroInterpolator` ramps between window values over `1 s` so scenes animate at frame rate.

Scenes step on a fixed timestep (`FixedStepClock`, at most `8` steps per frame). Sessions started from the Practice tab use the eyes-open baseline.

Fern (`fern/`): a crozier. The rachis is a fixed curve whose nodes flow along it (`CrozierFern.kt`, pure Kotlin): inside, a discrete logarithmic spiral of `17` nodes a turn, each node turning `2π/17` and `3^(-1/17)` times as long as the one outside it (each turn `3x` the one inside it), centred on the still point at `(0.5, 0.4)` of the screen with radius `0.42` short sides at depth `0`, where the chord heads `45°` (base to tip; the spiral's lower right). Outside depth `0` the stalk makes a calm S that carries it across the lower left: the turn per node (a share of `2π/17`) falls from `1` at depth `0` to `-0.6` by depth `-1.5` and eases back to `0` between depths `-4` and `-9` (smoothsteps; the angle is their closed-form integral), so the stalk leaves through the bottom edge; along it the nodes grow outward at `0.3x` the spiral's rate (eased in over `4` nodes). Node `m` (a stable integer) sits at depth `m - zoom`; the zoom runs at `2x` per `20 s` (`ln 2 / 20` per second over `ln(1/q)` per node), so every node slides outward along the curve and grows while the curve, its centre and the stalk stand still; once the zoom has eased in, the flow itself settles to half its pace over the next `12 s`, so the frond lingers and its small movements can be read against it. The curve is built each frame from the centre outward (the innermost point is placed by the closed-form geometric sum), so the centre is exact. Every node has two pinnae, not opposite each other (outer at `0.18-0.34` along its chord, inner at `0.6-0.82`): on the convex side of the bend there `2.2x` its chord, on the concave `0.7x` (at most `0.4x` inside a bend sharper than the spiral's), alike where it runs straight (`1.45x`), each `±15%`; the stalk's left side counts as concave where it runs under the spiral (depths `-3.5` to `-1.5`). A pinna never shrinks as it flows outward: its length is the longest that rule gave it further in, until its chord catches up (tabulated per side every `0.05` nodes). Pinnae leave at `1.05 ± 0.06 rad` from the rachis towards the tip; the outer ones stand up to `0.5 rad` more squarely and curve back less (none at all) out along the stalk (from depth `0` to `-5`), so they don't crowd inside its bend; a pinna is `7` links shrinking by `0.85`, each bending back `0.07-0.12 rad` towards the frond's tip, and a young pinna's last links curl a further `0.75 rad` each (and are up to `35%` shorter), youngness falling from `1` at depth `23` to `0` at depth `5`, so curls loosen as pinnae drift out. Each link carries a leaflet on each side at different points, `0.27x` the pinna (shrinking to `45%` at the tip, `±15%`, and at most `0.55x` its node's chord, the room to the next pinna), at `0.95 rad`; there are no pinnules — a leaflet is the last detail of the frond, for the CPU and for the eye. Pinnae under `3 dp` and leaflets under `1.8 dp` are left out. So branches don't cross: a test sweeps `40` nodes of zoom on five screen sizes and finds no rachis, pinna or leaflet crossing another, still or in a breeze. Beyond `0.3` short sides from the view's focus everything fades, by up to `55%` at `1` short side (the rachis by `30%`), so the busy outer turns recede and the eye rests on the centre. Calibration: the frond starts as the same rachis wound tighter, rooted where the stalk leaves the bottom edge, which stays put: from depth `-2.5` in (fully from `0.5`) each node turns a further `0.65 rad · c` and is `1 - 0.5 c` as long (its pinnae `1 - 0.45 c`, folded to `1 - 0.75 c` of their angle), while the stalk outside keeps its S but is `1 - 0.75 w` as long (its pinnae folded `0.6 w`), with `w = (1 - unfurl)^0.8` and `c = w` times that ramp; so it relaxes evenly, and the coil's centre (by the same closed-form sum) rises from low on the left into the still point, until at `unfurl = 1` it is exactly the session's curve. `unfurl` starts at `0` (also before the first session), follows the calibration's progress `1.2 s` behind and never opens faster than over `6 s`; the zoom then eases in over `4 s`. Physics (`FernSprings.kt`): the rachis bends in `4` places, each a damped angular spring (`0.22, 0.34, 0.5, 0.75 Hz`, damping ratio `0.3`, `0.05, 0.035, 0.025, 0.015 rad` in a full steady wind); open, mode `k` bends the curve around depth `2, 8, 15, 23` (a smoothstep hat `±4` nodes), built from the centre outward so the centre never moves; outside the bends the curve is only shifted, and that shift is undone from the root (all of it) to depth `12` (none), so the stalk stays rooted and the turns between flex around the centre (about `28 px` at most on a phone in a full wind, under `1 px` near the bottom edge); the outermost node fades out over the node before it is dropped, `3` nodes outside the bottom edge. Coiled, everything inside `2, 5, 10, 15` nodes from the base, so the root never moves; the bend fades out over the last `15%` of the opening and back in with the zoom. Every visible pinna is a damped angular spring (`0.7 Hz` at a fifth of the short side, `∝ 1/√length`, `0.4-3 Hz`, damping ratio `0.25`, `0.09 rad · 0.7-1.3` in a full wind), dragged by the rachis accelerating under it (`1.2 rad` per `rad/s²`). The wind is a slow (`3 s`) plus `0.6x` a quick (`0.7 s`) Ornstein-Uhlenbeck gust, each pinna feeling its own mix of two quick ones; its strength is the sway amplitude (`0.004-0.06` from calm to restless, eased over `2.5 s`) over `0.06`. A return nudges the inner bends. Springs step with sub-steps of at most `12.5 ms`. Painting (`FernInk.kt`, plain Kotlin shared with a JVM preview): the rachis and pinnae are ink stems (`5%` and `1.2%` of their length, at most `3.2` and `1.8 dp`, at `90%` and `80%` alpha). A leaflet is a rounded wash: an outline of `8` points (`6`, without the shoulders, under `7 dp`) (widest at `0.42` of its length, half-width `0.17-0.27` of its length from restless to calm, its shoulders at `0.74` filling `0.45-0.75` of that) around a centre, `100%` alpha inside, `90%` at the edge and clear over a feather of `6%` of its length (at least `1.2 px`); folded leaflets are up to `60%` narrower. Its colour is its pinna's (hue teal `±0.85` towards blue-teal or sage, depth `0.5 * own + 0.55 * lushness`) varied a little, `0.12` deeper at its base, `0.2` paler and `0.3` of a hue greener at its tip, one half paler. All leaflets go into one layer laid down at `86%`, one native `drawVertices` call per `32,000` vertices; stems and flowers are batched per (size, colour, alpha step of `1/16`) into one native `drawLines`/`drawPoints` call each. The frond is drawn at `20 fps`. Right at the centre is the muted zone: within `0.08` of the short side of the still point every detail of the frond — pinna or leaflet — is muted to the stem's ink, and nothing is decided there. A pinna's character is fixed when it first leaves that zone: lushness `smoothstep(0.3, 0.8, calm)` plus up to `±0.15` of its own, its leaflets taking it after it; and outside the zone colour is a function of place, not of time — every detail blends from the stem's ink to its own colour over the stretch from `0.08` to `0.14` of the short side, so no leaf is ever seen changing colour as it drifts out. Blossom is a level `0..1` that rises at `(v - 0.5) / 0.2` (capped at `1`) per `90 s` while above typical, falls half as fast below it, and holds while the signal is held or lost. Flowers are decided once, when a pinna first leaves the muted zone, and only in the small heart ring just past it (`0.095` of the short side from the tip, where the spiral starts): it flowers if its fixed random value is below `0.025 + 0.315 * level` at that moment, and keeps that decision as it grows (`FlowerMemory`); a flower at its tip is `5-7` translucent drops, each navy, deep blue or violet, around a heart of two small brighter ones, `12%` of its branch's length (`2.4-6.5 dp`), opening as the branch grows from `4` to `20 dp`. A branch's identity is a hash of its node `m`, its side and its place on its parent, so it lasts the whole session. A return (a `SETTLED` window after `MIND_WANDERING`, `SINKING` or `OFF_OBJECT`, as in the closing card's count) lights a radial glow at the centre (rising with `0.35 s`, at most `30%` opacity over `30%` of the short side) and, in the same frame, marks one gold flower (drops in three bright golds), `1.35x` larger with a faint halo, on the innermost pinna past the muted zone, preferring one that has not flowered — so the light and its flower appear together; gold flowers keep their colour as they drift outward. The light is also the light of settle: it holds at full while the latest scored window is settled, rides out a break shorter than `4 s`, and then eases away over `3 s`. Sinking, besides greying, gathers a soft rounded halo of mist closing in from all four edges of the screen — one elliptical wash, transparent at the centre and full at the rim, its inner edge starting just outside the view and pressing in by `0.34` of the screen as the mist thickens, at most `80%` opacity, with two slow wisps drifting over it at `40%` of its strength — following `sinkingGrey(sinking)` with `5 s` to gather and `7 s` to clear, and none at all while the signal is lost. The scene paints a small fixed mark at the still point only once the calibration is done and the frond has opened (fading in with the zoom ease-in), and centres the background's glow on the view's focus throughout (the coil's centre while it opens), so the light settles on the still point as the frond opens.

Tower physics (`tower/`): dyn4j 6.0.0 in SI units with `g = 9.81 m/s^2`, granite density, friction `0.65`, restitution `0.08`, no linear damping, angular damping `0.02`, a `1/120 s` step with `20` velocity and `10` position iterations, continuous collision detection and sleeping. Stones are convex hulls of jittered superellipse points, rescaled horizontally to a width of `0.5 m +- 9 %`; their heights vary about `0.15-0.4 m`, flatter when the signal is calm. The signal only sets initial conditions: the swing a stone is hooked with (`0.02 + 0.43 * (1 - calm)^2 m`, from the eased calm) and its flatness. Stones are lowered to `0.12 m` above the top before release. Of the stones that have landed, all but the newest one are frozen (static) as soon as they rest, oldest first, and never thaw, so a collapse can only take the live top; frozen stones are drawn with moss and vines that grow over the following minutes. Unit tests check the engine against free-fall time, the friction angle, rebound height and resting drift. Each stone hangs in a sling: two legs from points on its top at `60 %` of its half-width either side of its centre of mass, up to a ring directly above the centre of mass (`1.2 x` the leg spread above the top, at least `0.12 m`). While both legs are taut, legs and stone form a rigid triangle, so the engine models the sling as a rigid-length rope (a dyn4j `DistanceJoint`) tied to that ring point. Raising the hanging point from the stone's top to the ring is what steadies it: turning the stone over needs its centre of mass lifted by twice the ring's height above it, three to five times more than with the rope tied to its top (in tests the tilt at release fell from about `38` to about `5` degrees). The stone is hooked turning with the rope as one rigid pendulum would, so it swings without starting to rock. The rope's top is fixed above the platform centre, `0.3 m` above the top edge of the view (the view always shows `3.6 m` of height, the tower's top `1.8 m` below its top edge, so this holds on any screen) and rises with the camera; rope is paid out until the stone is `0.12 m` above the top, then the joint is removed and the stone flies on with its swing. A hanging stone has linear damping `0.045` (air and rope friction; a swing halves in about 15 s), angular damping `0.6` (friction in the sling) and never sleeps. Tests check the swing period against `2 pi sqrt(L/g)` (within 5 %) and that small swings are regular, not chaotic. The platform is a low slab, `0.6 m` wide and `0.15 m` high; a stone counts as lost once its centre is below the slab's top less `0.05 m`, or beside the slab (more than `0.05 m` beyond its edge) and no more than `0.04 m` above its top, which catches thick stones lying on the ground beside so low a slab. Stones are hooked `0.6 m` above the top.

Audio is rendered at `24 kHz` (everything above `2.8 kHz` is filtered out; Android resamples to the device rate), in `10 ms` blocks into a `200 ms` buffer, on a thread at urgent-audio priority. Noise sources keep the same power per hertz at any rate, so every layer is as loud as at `48 kHz` (tested within `1 dB`). Per-sample code avoids native calls: a seeded pure-Kotlin random generator rather than `Random.Default` (which on Android goes through `ThreadLocalRandom`, a native call per number) and a sine table rather than `Math.sin`. Together these took the audio thread from about `90 %` to `9 %` of a core on a Galaxy S21, which is what had made the sound break up whenever another app needed the CPU. The thread logs its render time and longest gap every `30 s` and with each underrun.

Flame (`kasina/`): an AGSL shader zoomed `2.4x` the screen's short side, the flame's base at `66 %` of the height. The candle is quiet: its wax is the wall's colour mixed with ivory (`12 %` on a dark wall to `35 %` on a light one), at half brightness plus the flame's light, so it never draws the eye; in the light theme the flame's light is added at `82 %` so it keeps its colour on the pale wall. Its life apart from the flicker is `CandleState`: during calibration the wick glows as an ember (brighter as calibration goes on). At `70 %` of it the wick catches: a small flame (`30 %`, time constant `0.18 s`) with a brief flare (`+12 %`, rising with `0.1 s`, fading with `0.6 s`), flickering more at first (steadiness down by `60 %`, fading with `1.8 s`); it then grows towards `smoothstep(0.7, 1, calibration)` with a time constant of `1.6 s`, which smooths the once-a-second steps of calibration's progress into steady growth (without a calibration it catches at once and grows over a few seconds). In the shader the whole flame scales about the wick, `0.15-1x` tall and `0.4-1x` wide, its noise laid out in its own proportions, so a growing flame keeps its shape instead of being revealed upward; its light comes up by `70 %` of full. A return (as on the closing card) swells the glow, wall light and body for a few seconds (rising with `0.5 s`, fading with `3.5 s`). Sustained calm gathers a still halo: its target is `smoothstep(0.72, 0.9)` of the eased steadiness, times the absence of smoke and sinking, approached with `12 s` when rising and `2.5 s` when falling. When the session ends the flame is snuffed: it dies within `0.3 s`, the wick glows on and cools over `2.2 s`, and a curl of smoke rises from it (`0.16` screen units per second) and thins away by `5.5 s`; the host keeps stepping a scene while it reports `animating`. The flame never moves from its point.

Tower drawing (`InkTowerPainter.kt`): everything textured is baked into bitmaps and only placed each frame. The backdrop (four ridge layers from `InkRidges`, fog bands) is baked per screen size and theme at `0.34` of the screen's resolution and shifted for parallax as the camera rises; its texture is value noise made by scaling small random lattices with the system's bilinear filter, so there is no per-pixel Kotlin work. The base (`TowerBase`, deterministic per seed) is baked once per size and theme at full resolution: a ground wash fading downward, `26` pebbles heaped against each side of the slab (never above its top) and `22` scattered beyond, each brushed like a stone with a soft contact shadow, the slab itself, `7` small pebbles along its foot, `30` pebbles half sunk along the ground line by the slab and heaps and `20` small ones on the ground in front, moss cushions between them and four small ferns curling at the tip. Each stone is baked once into a sprite (light-to-shade gradient, brushed pools, dabs and paper flecks from thresholded noise, an ink edge heavier underneath) and drawn rotated. Frozen stones never move, so they are baked with their contact shadows, seam and top moss and the climbing vines (`VineField`, deterministic per root) into one layer, re-baked on a low-priority background thread every `2 s` while moss or vines still grow; meanwhile the last layer stays up. Restlessness (`1 - calm`) dulls the sky, thickens the fog bands, adds fog across the tower and a veil thickest low down. Each session starts in thick mist (`72 %` at most) that lifts with the calibration's progress, `1.5 s` behind it and never faster than over `6 s`, thickening the fog as restlessness would until it clears. Nine distant birds, tiny dots, cross the sky in a V (`Flock`): the leader drifts across at `0.012` screen heights per second; bird `k` holds a place `0.012 * rank` behind it and `0.009 * rank` out on alternate arms, pulled there by a damped spring (`1.2`, damping `1.6`) with a little wander and slack of its own, so the V breathes and is never ruler-straight; past the right edge it comes round again from the left. On a Galaxy S21 in a debug build the scene runs at `60 fps` with the main thread at about `26 %` and the render thread at about `21 %` of a core; a layer bake takes `15-20 ms` off the main thread.

Sessions keep running with the screen off through a foreground service with an ongoing notification and a partial wake lock (`SessionKeepAliveService.kt`).

Recording (`SessionRecorder.kt`, `SessionExport.kt`):

- `raw.raw16le`: every sample, lost ones as the held value
- `features.csv`: per window, the eyes state (`eyes_mode`), wall-clock timestamps, raw and z-scored features, `signal_gap_ms`, `mains_hz`, artefact components and calibration profile, `zT`, `zA`, `zBl`, `zFa`, the alpha centroid, `Dr`, `W`, `Sk`, `S`, raw and smoothed probabilities, raw and displayed labels, feedback source and value
- `practice_events.csv`: Practice scene events (`timestamp_ms,scene,event,value`), only when a scene ran
- `meta.txt`: app version, start time, window length, eyes mode (and an `eyes_mode_switch` line for each switch), notch, feedback source; the baseline (median and MAD per feature, or `none_provisional`) when calibration ends; end time and duration
- *Share last sit* zips the newest session folder for Android's share sheet

## Rationale

**Log band powers.** Band ratios are differences of log powers: `ln(P_theta / P_beta) = ln P_theta - ln P_beta`, and the theta/alpha ratio equals the theta/beta ratio minus the alpha/beta ratio. Scores built from several ratios combine overlapping inputs and hide the weight on each band. Writing every score in log band powers keeps those weights visible.

**Drift with eyes closed.** In breath-focus studies, mind-wandering goes with higher theta, lower alpha and lower beta. Self-caught mind-wandering during breath counting showed higher theta and delta, lower alpha (9-11 Hz) over occipital sites and lower beta (n = 12; Braboszcz & Delorme, 2011). Probe-caught mind-wandering during breath focus showed higher theta amplitude and lower alpha (8-14 Hz) amplitude with higher alpha frequency (n = 25 novices; Rodriguez-Larios & Alaerts, 2021). Global alpha was lower in the 8-4 s before self-caught reports, independently of skin conductance (n = 37; Rout et al., 2024), and frontal theta/beta ratio was higher during self-caught episodes (n = 26; van Son et al., 2019). One dataset found a relative alpha increase during mind-wandering in novices (Rodriguez-Larios et al., 2021). `Dr` follows the majority. The samples are small, and most alpha effects were found at occipital or whole-head sites; Fp1 picks up frontal alpha only weakly.

**Sinking overlaps with mind-wandering.** Subjective sleepiness correlates with lower alpha and higher frontal theta (Strijkstra et al., 2003); falling asleep begins with a loss of alpha, followed by theta (Ogilvie, 2001); sleep-like slow waves precede mind-wandering reports (Andrillon et al., 2021); in one of the first breath-counting studies of mind-wandering, half of the participants reported drowsiness (Braboszcz & Delorme, 2011). Band power from one frontal channel cannot separate the two, so `Dr` covers both. Alpha frequency is the only candidate for the split: it rose during mind-wandering in one study (Rodriguez-Larios & Alaerts, 2021), and over an hour of eyes-open task time it fell while alpha power rose (Benwell et al., 2019). No study was found linking slower alpha to sleepiness at a frontal site. The split of `Dr` into `W` and `Sk` is a hypothesis.

**Eyes state.** With eyes open, moments of higher alpha were followed by more mind-wandering and sleepiness; with eyes closed, by more on-task focus and alertness (Thielking et al., 2026). The authors propose an inverted-U relation between alpha power and mind-wandering across eye states. Eyes-open tasks show more alpha during mind-wandering, including at frontal sites (Compton et al., 2024; Jin et al., 2019). The sign `s` encodes this reversal. The other terms keep their sign: with eyes open, theta and delta also rise during mind-wandering (Conrad & Newman, 2021; Groot et al., 2021). One lecture study found lower alpha during mind-wandering, using frequency bands selected after seeing the data (Dhindsa et al., 2019). Eyes-open support is weaker: alpha at Fp1 is small with eyes open, most eyes-open evidence comes from cognitive tasks rather than meditation, and more blinks are cut.

**Beta and muscle.** Beta was lower during mind-wandering than during breath focus (Braboszcz & Delorme, 2011), which supports a small negative beta weight in `Dr`. At the forehead, beta also picks up muscle activity: EMG is detectable even during weak contractions, above about 12 Hz on average and above 8 Hz in some people (Goncharova et al., 2003). Beta is therefore limited to 13-20 Hz and left out of `S`, where low beta would mainly reward a relaxed forehead.

**Frontal theta.** Theta at frontal sites carries a control signal as well as a drift signal. In an auditory feature-binding task (32-channel EEG, n = 79), theta at Fz and Cz rose 150-500 ms after errors, and the size of the rise correlated with overall accuracy (r = 0.48; n = 56 after excluding outliers); alpha at Pz was higher on correct trials just before an error (Molchanova, 2015). In a related sample (n = 37), lower-alpha power before the stimulus was lower before errors (Lazarev et al., 2014), so the direction of the alpha effect depended on the time window. Frontal-midline theta is also higher during focused meditation than during mind-wandering in experienced meditators (Brandmeyer & Delorme, 2018). `Dr`, and so `W` and `Sk`, read theta only as drift, a known source of error during effortful practice. Fp1 is too far from Fz to separate the two.

**Features kept out of the scores.** Spectral entropy: studies disagree on its direction during mind-wandering (Cnudde et al., 2023; Krile et al., 2025; Lu & Rodriguez-Larios, 2022), and with eyes closed 4-30 Hz entropy mostly reflects how sharply the alpha peak stands out, so it largely duplicates `zA`. Theta/beta ratio: it failed as a diagnostic marker for ADHD (Arns et al., 2013) but varies within a person with mind-wandering during breath counting (van Son et al., 2019); `Control` keeps it as a display. No study reports a forehead spectral signature of deliberate refocusing, so no focus score is computed; a beta-based one at Fp1 would mostly track muscle tension, which `FrontalTension` (Face tension in the app) shows directly.

**Weights.** Without labelled data the weights are round and close to equal. Equal-weight combinations perform almost as well as fitted ones when little data is available to fit them (Dawes, 1979).

**Baseline adaptation.** Mind-wandering becomes more frequent the longer a task goes on (Zanesco et al., 2025), and drowsiness usually deepens over a session. Adapting the baseline only to settled, non-drowsy windows follows electrode settling while keeping a slow slide towards sinking visible.

**Expected ceiling.** With research-grade EEG and leakage-free validation, within-person classifiers detect spontaneous mind-wandering with an AUC of about 0.64-0.72. The one independent comparison of NeuroSky and Emotiv headsets found NeuroSky's attention/meditation outputs highly variable (Maskeliunas et al., 2016). In consumer-neurofeedback trials the trained brain signal did not change (Treves et al., 2025).

## Validation plan

Not yet implemented in the app.

1. **Self-caught events.** A key press on noticing that the mind has wandered (Braboszcz & Delorme, 2011; van Son et al., 2019); an optional second key for drowsiness.
2. **Probes.** A soft tone at random 30-90 s intervals with three answers: on the breath, wandering, or sleepy/blank (Munoz-Musat et al., 2025; Robison et al., 2019).
3. **Label windows.** 8-4 s before a press labelled mind-wandering and 4-8 s after it on-object, keeping the press's movement and eye artefacts out (Rout et al., 2024). The only direct estimate of episode length is about 11 s (Bastian & Sackur, 2013).
4. **Blind sessions.** Feedback hidden and muted, so the displayed score cannot shape the reports (Treves et al., 2025).
5. **Evaluation.** AUC of `Dr` for drifting against on-object windows, and of `W` against `Sk` within drifting windows; all windows of a session in the same cross-validation fold; two baselines to beat, time since session start and `zT` alone; chance level by permutation (Combrisson & Jerbi, 2015).
6. **Eyes states.** Eyes-closed and eyes-open sessions evaluated separately.
7. **Fitting.** With at least 30 events per class, a per-person logistic regression on `zT`, `zA`, `zBl` and `zFa`, with session-grouped cross-validation, shrunk towards the weights above.

## Limitations

- Single dry frontal electrode recordings are fragile; EMG, blinks and contact changes can dominate the signal.
- In both eyes states, mind-wandering and sinking share their band-power pattern at Fp1; the split of drift by alpha frequency is untested.
- Frontal theta reflects control as well as drift; the scores read it only as drift.
- Eyes-open scores rest mainly on studies of cognitive tasks.
- Weights and thresholds are hand-set and still need fitting to labelled data.
- The supporting studies are small (n = 12-79) and mostly used multichannel research EEG.
- This is a non-medical training aid.

## References

- Andrillon, T., Burns, A., Mackay, T., Windt, J., & Tsuchiya, N. (2021). Predicting lapses of attention with sleep-like slow waves. *Nature Communications*, *12*(1), 3657. https://doi.org/10.1038/s41467-021-23890-7
- Arns, M., Conners, C. K., & Kraemer, H. C. (2013). A decade of EEG theta/beta ratio research in ADHD: A meta-analysis. *Journal of Attention Disorders*, *17*(5), 374–383. https://doi.org/10.1177/1087054712460087
- Bastian, M., & Sackur, J. (2013). Mind wandering at the fingertips: Automatic parsing of subjective states based on response time variability. *Frontiers in Psychology*, *4*, 573. https://doi.org/10.3389/fpsyg.2013.00573
- Benwell, C. S. Y., London, R. E., Tagliabue, C. F., Veniero, D., Gross, J., Keitel, C., & Thut, G. (2019). Frequency and power of human alpha oscillations drift systematically with time-on-task. *NeuroImage*, *192*, 101–114. https://doi.org/10.1016/j.neuroimage.2019.02.067
- Braboszcz, C., & Delorme, A. (2011). Lost in thoughts: Neural markers of low alertness during mind wandering. *NeuroImage*, *54*(4), 3040–3047. https://doi.org/10.1016/j.neuroimage.2010.10.008
- Brandmeyer, T., & Delorme, A. (2018). Reduced mind wandering in experienced meditators and associated EEG correlates. *Experimental Brain Research*, *236*(9), 2519–2528. https://doi.org/10.1007/s00221-016-4811-5
- Cnudde, K., Kim, G., Murch, W. S., Handy, T. C., Protzner, A. B., & Kam, J. W. Y. (2023). EEG complexity during mind wandering: A multiscale entropy investigation. *Neuropsychologia*, *180*, 108480. https://doi.org/10.1016/j.neuropsychologia.2023.108480
- Combrisson, E., & Jerbi, K. (2015). Exceeding chance level by chance: The caveat of theoretical chance levels in brain signal classification and statistical assessment of decoding accuracy. *Journal of Neuroscience Methods*, *250*, 126–136. https://doi.org/10.1016/j.jneumeth.2015.01.010
- Compton, R. J., Shudrenko, D., Mann, K., Turdukulov, E., Ng, E., & Miller, L. (2024). Effects of task context on EEG correlates of mind-wandering. *Cognitive, Affective, & Behavioral Neuroscience*, *24*(1), 72–86. https://doi.org/10.3758/s13415-023-01138-9
- Conrad, C., & Newman, A. (2021). Measuring mind wandering during online lectures assessed with EEG. *Frontiers in Human Neuroscience*, *15*, 697532. https://doi.org/10.3389/fnhum.2021.697532
- Dawes, R. M. (1979). The robust beauty of improper linear models in decision making. *American Psychologist*, *34*(7), 571–582. https://doi.org/10.1037/0003-066X.34.7.571
- Dhindsa, K., Acai, A., Wagner, N., Bosynak, D., Kelly, S., Bhandari, M., Petrisor, B., & Sonnadara, R. R. (2019). Individualized pattern recognition for detecting mind wandering from EEG during live lectures. *PLOS ONE*, *14*(9), e0222276. https://doi.org/10.1371/journal.pone.0222276
- Goncharova, I. I., McFarland, D. J., Vaughan, T. M., & Wolpaw, J. R. (2003). EMG contamination of EEG: Spectral and topographical characteristics. *Clinical Neurophysiology*, *114*(9), 1580–1593. https://doi.org/10.1016/S1388-2457(03)00093-2
- Groot, J. M., Boayue, N. M., Csifcsák, G., Boekel, W., Huster, R., Forstmann, B. U., & Mittner, M. (2021). Probing the neural signature of mind wandering with simultaneous fMRI-EEG and pupillometry. *NeuroImage*, *224*, 117412. https://doi.org/10.1016/j.neuroimage.2020.117412
- Jin, C. Y., Borst, J. P., & van Vugt, M. K. (2019). Predicting task-general mind-wandering with EEG. *Cognitive, Affective, & Behavioral Neuroscience*, *19*(4), 1059–1073. https://doi.org/10.3758/s13415-019-00707-1
- Krile, L., Burles, F., Chohan, K., Kelly, M., Kam, J. W. Y., & Protzner, A. B. (2025). Brain signal complexity tracks mind-wandering and visual perceptual learning. *Scientific Reports*, *15*(1), 39839. https://doi.org/10.1038/s41598-025-23562-2
- Lazarev, I., Molchanova, D., Novikov, N., Antonenko, A., Arkhipova, E., Khusyainova, G., & Chernyshev, B. (2014). *Prestimulus alpha oscillations as an index of increased cognitive control under the auditory condensation task* (Working Paper No. WP BRP 28/PSY/2014). National Research University Higher School of Economics. https://ssrn.com/abstract=2542558
- Lu, Y., & Rodriguez-Larios, J. (2022). Nonlinear EEG signatures of mind wandering during breath focus meditation. *Current Research in Neurobiology*, *3*, 100056. https://doi.org/10.1016/j.crneur.2022.100056
- Maskeliunas, R., Damasevicius, R., Martisius, I., & Vasiljevas, M. (2016). Consumer-grade EEG devices: Are they usable for control tasks? *PeerJ*, *4*, e1746. https://doi.org/10.7717/peerj.1746
- Molchanova, D. (2015). *Electrophysiological correlates of attention in an auditory feature-binding problem* [Unpublished specialist thesis]. Lomonosov Moscow State University.
- Munoz-Musat, E., Le Coz, A., Corcoran, A. W., Belloli, L., Naccache, L., & Andrillon, T. (2025). Behavioral, experiential, and physiological signatures of mind blanking. *Proceedings of the National Academy of Sciences*, *122*(52), e2510262122. https://doi.org/10.1073/pnas.2510262122
- Ogilvie, R. D. (2001). The process of falling asleep. *Sleep Medicine Reviews*, *5*(3), 247–270. https://doi.org/10.1053/smrv.2001.0145
- Robison, M. K., Miller, A. L., & Unsworth, N. (2019). Examining the effects of probe frequency, response options, and framing within the thought-probe method. *Behavior Research Methods*, *51*(1), 398–408. https://doi.org/10.3758/s13428-019-01212-6
- Rodriguez-Larios, J., & Alaerts, K. (2021). EEG alpha–theta dynamics during mind wandering in the context of breath focus meditation: An experience sampling approach with novice meditation practitioners. *European Journal of Neuroscience*, *53*(6), 1855–1868. https://doi.org/10.1111/ejn.15073
- Rodriguez-Larios, J., Bracho Montes de Oca, E. A., & Alaerts, K. (2021). The EEG spectral properties of meditation and mind wandering differ between experienced meditators and novices. *NeuroImage*, *245*, 118669. https://doi.org/10.1016/j.neuroimage.2021.118669
- Rout, T. W., Duda, A. T., De Blasio, F. M., Clarke, A. R., & Barry, R. J. (2024). Global alpha power fluctuations in a self-caught mind-wandering paradigm are independent of arousal. *International Journal of Psychophysiology*, *205*, 112428. https://doi.org/10.1016/j.ijpsycho.2024.112428
- Strijkstra, A. M., Beersma, D. G. M., Drayer, B., Halbesma, N., & Daan, S. (2003). Subjective sleepiness correlates negatively with global alpha (8–12 Hz) and positively with central frontal theta (4–8 Hz) frequencies in the human resting awake electroencephalogram. *Neuroscience Letters*, *340*(1), 17–20. https://doi.org/10.1016/S0304-3940(03)00033-8
- Thielking, E., Ramsey, H., Samaha, J., Andrillon, T., & Iemi, L. (2026). Opposite effects of alpha oscillations on mind-wandering with eyes open and closed. *The Journal of Neuroscience*, *46*(33). https://doi.org/10.1523/JNEUROSCI.0133-26.2026
- Treves, I., Bajwa, Z., Greene, K. D., Bloom, P. A., Kim, N., Wool, E., Goldberg, S. B., Whitfield-Gabrieli, S., & Auerbach, R. P. (2025). Consumer-grade neurofeedback with mindfulness meditation: Meta-analysis. *Journal of Medical Internet Research*, *27*, e68204. https://doi.org/10.2196/68204
- van Son, D., De Blasio, F. M., Fogarty, J. S., Angelidis, A., Barry, R. J., & Putman, P. (2019). Frontal EEG theta/beta ratio during mind wandering episodes. *Biological Psychology*, *140*, 19–27. https://doi.org/10.1016/j.biopsycho.2018.11.003
- Zanesco, A. P., Denkova, E., & Jha, A. P. (2025). Mind-wandering increases in frequency over time during task performance: An individual-participant meta-analytic review. *Psychological Bulletin*, *151*(2), 217–239. https://doi.org/10.1037/bul0000424
