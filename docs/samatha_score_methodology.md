# Frontal-State Feedback Methodology

This document describes the EEG analysis and feedback pipeline in SamathaScope `v0.81`. It replaced the retired RAI/Samatha-score pipeline in `v0.4`. Every number here matches the code; the source file for each part is named so it can be checked.

## System intent

The app does not try to infer whole-brain meditation depth from one dry frontal electrode. It is a personalised frontal-state classifier for live feedback on the NeuroSky MindWave Mobile 2.

Design goals:

- reward relaxed alertness rather than mere quietness
- separate sinking from settled practice
- suppress reward when the signal is contaminated or incomplete
- keep formulas transparent and deterministic

## Abbreviations

- `MP`: Meditation Proxy
- `QC`: Quality Confidence
- `TBR`: theta/beta ratio
- `TAR`: theta/alpha ratio
- `ABR`: alpha/beta ratio
- `EMG`: high-frequency muscle contamination proxy
- `HF`: high-frequency band used for artefact diagnostics (`20-40 Hz`)

## App workflow

- `Dashboard`: headset connection, session control (eyes mode, feedback source), raw EEG, metric explorer, diagnostics
- `Settings`: audio, recording and sharing, mains notch, developer options (debug replay), appearance (the plot window sits under the metric plot on the Dashboard)
- `Learn`: glossary, formulas, caveats

The audio feedback source is chosen in the `Session` card from `Meditation Proxy`, `Settledness` or `Alertness`. The metric explorer only toggles plot visibility (tap) and opens a metric's explainer (long-press).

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
6. Extract features, normalise them against the calibration baseline, then run the quality gate and the sinking-first classifier.
7. Smooth the outputs and drive audio feedback, plots and recording.

**Mains.** The app compares raw power at `50 Hz` and `60 Hz` (each `±0.75 Hz`) and switches the detected mains frequency only when one is more than twice the other. The optional notch is an IIR biquad (`Q = 10`) at that frequency. Both notches run continuously, so toggling needs no warm-up. The notched signal feeds blink detection and both spectral branches. Line noise and clipping are always measured on the raw signal.

## Extracted features

Band powers. Bands are half-open `[low, high)`, so they share no bin and miss none: theta + alpha + beta covers `4-30 Hz` exactly.

- `P_theta`: `4-8 Hz`
- `P_alpha`: `8-13 Hz`
- `P_beta`: `13-30 Hz`
- `P_hf`: `20-40 Hz`
- `P_4_13`, `P_4_30`

Derived features:

- log powers `ln(P + eps)` and relative powers
- `TBR = ln((P_theta + eps)/(P_beta + eps))`
- `TAR = ln((P_theta + eps)/(P_alpha + eps))`
- `ABR = ln((P_alpha + eps)/(P_beta + eps))`
- theta and alpha peak frequencies
- spectral entropy over `4-30 Hz`, normalised to `0-1`
- `EMG = ln((P_20_40 + eps)/(P_4_13 + eps))`, and `hfRatio = P_hf / (P_4_13 + P_hf)`
- blinks and other large transients: peaks above `median + 6 × 1.4826 × MAD` of the absolute signal, `250 ms` apart. With the person's blink height known from the artefact calibration, `45 %` of it can lower the threshold (to no less than `median + 4 × 1.4826 × MAD`) in windows so full of blinks that the robust threshold rises; it never raises it. Raising it was tried: everyday blinks are much smaller than deliberate ones (here about 330-480 against 810 raw units), half of them went uncut, and theta power rose by about a third.
- **blink cutting:** each blink is masked from `0.2 s` before its peak to `0.25 s` after, with `40 ms` cosine edges, and every spectral feature above is computed from the rest: the Welch taper is multiplied by the mask, each segment's mean is the masked mean, and its power is normalised by its own effective taper (segments keeping under `30 %` are skipped). `blinkFraction` is the share of the window cut. On replayed recordings, blinks had supplied about 90 % of theta and 70-80 % of alpha power in windows that contained them; with the cut, the share of contaminated windows fell from 10-68 % to 0-31 %.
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

The baseline stores robust medians and MADs for `logBeta`, `TBR`, `TAR`, `ABR`, `Entropy` and `EMG`:

```text
z = 0.6745 * (x - median) / max(MAD, floor)
```

Rules:

- z-scores are clamped to `[-4, 4]`
- clean windows are preferred; if fewer than 20 are clean, the least-contaminated others fill up to 20
- if the matching half has fewer than 20 windows (an early skip, or a stall), there is no baseline: z-scores stay neutral and the dashboard marks the baseline as provisional
- calibration always ends when its timer runs out, whether or not a baseline could be built

**Adaptation during the session.** Clean session windows go into a rolling 30-minute window. The baseline used is the calibration baseline blended with that window's statistics, at weight `n / (n + 600)`: 50% after 10 minutes of clean signal, at most 75%. Slow drift (electrode settling, fatigue) is followed, while a sustained good state is not quickly re-centred to neutral. Without a calibration baseline, the session window alone is used once it holds 20 clean windows.

### 2. Optional artefact calibration

After the clean baseline, the app offers a `42 s` artefact capture: `6 s` each of looking left/right, looking up/down, blinking about once a second, squeezing the eyes shut, jaw clench, frown, and relaxing. The calibration chime (the same single tone that marks the clean baseline's switch and end) announces each task, since the eyes may be busy. Analysis windows are `5 s` long, so a window counts towards a task only when at least `2.5 s` of it lies inside the task, after a `0.5 s` reaction time (`artefactWindowCounts`); without that, windows would mix neighbouring tasks. The blink task sets the person's blink height (the median height of the blinks detected in its windows), which the blink detector then uses (above). The muscle limit is `max(0.45, 0.6 * max(jaw, frown, eye-squeeze peak hfRatio))`; it is both the contamination gate and the top of the EMG component's scale. These windows never enter the clean baseline. Each task's sounds are rendered into one buffer so they keep exact time: the chime at its start, then (an octave lower, through a 900 Hz low-pass) ticks at `1, 2, 3, 4 s` for the look and blink tasks, or a tone held from `1` to `4.5 s` for the squeeze, clench and frown tasks.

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

## Stage 2: sinking-first classification

```text
Sk = sigmoid(1.3*z(TAR) + 0.9*z(TBR) - 0.7*z(Entropy) - 0.4*z(ABR))
M = sigmoid(1.0*z(ABR) - 0.6*z(TAR) + 0.4*z(Entropy) - 0.3*z(EMG))
F = sigmoid(-0.9*z(ABR) - 0.7*z(TBR) + 0.4*z(logBeta) - 0.2*z(Entropy))
W = sigmoid(0.9*z(TBR) - 0.4*z(ABR) - 0.2*z(Entropy))
```

Decision rule:

- contaminated → `SIGNAL_CONTAMINATED`
- else `Sk > 0.65` → `SINKING`
- else the largest of `M` (`SETTLED`), `F` (`EFFORTFUL_FOCUS`), `W` (`MIND_WANDERING`) if it is `> 0.55`
- otherwise → `UNCERTAIN`

## Continuous output metrics

```text
Alertness       = 1 - Sk
Control         = sigmoid(-z(TBR))
Settledness     = sigmoid(z(ABR) - 0.5*z(TAR))
MeditationProxy = sqrt(Settledness * Alertness) * QualityConfidence
```

The geometric mean means MP reads about `50% × QualityConfidence` at baseline, and a high reading needs settledness and alertness high together.

## Smoothing and display (`OutputSmoothing.kt`)

All outputs update once per second. They are smoothed with an exponential moving average, `smoothed = 0.3*new + 0.7*old` (time constant about 3 s). That covers state probabilities, alertness, control, settledness, artefact score, quality confidence and MP.

Displayed sinking:

- uses a slower smoother (`alpha = 0.15`)
- is capped at `0.45` in clean, strongly settled windows whose entropy is not suppressed, to reduce false sleepy-looking spikes

Displayed state:

- a new label must win 3 windows in a row, unless its smoothed probability is at least `0.70`
- `SINKING` is stricter still: 5 consecutive sinking windows, or one with `Sk > 0.80`

**Lag.** From a change in the signal to the displayed value, expect about 2.5 s from the window (half its length), plus about 3 s of smoothing, plus up to 3 s of state hold for labels.

## Plots, audio, recording

Closing card (`SessionStats` in `WindowScore.kt`): after a session of at least `30 s`, the Dashboard shows its length, the time in the displayed `SETTLED` state (the interval since the previous scored window, summed over settled windows) and the number of returns: settled windows that follow a `MIND_WANDERING` or `SINKING` window with no settled window between. Lines that would read zero are omitted. Until the running session scores its first window, the Dashboard shows dashes rather than values.

Plots:

- the raw EEG plot shows the live signal, thinned to 800 points with min/max pairs so spikes survive
- the metric explorer uses a `0-100` scale with stable per-metric colours
- paused or stopped plots can be dragged back through history; the trace follows the finger (a drag across the whole plot moves one whole window)

Audio (`FeedbackAudio.kt`, `FeedbackSynth.kt`, `NoiseAudioEngine.kt`, `SoundscapeEngine.kt`):

- the feedback sound is the soundscape, on a streaming engine (`PcmStreamEngine`) that owns mute, fade-in and fade-out; it runs at urgent-audio priority with a `200 ms` buffer
- the engine is created for the session and muted during calibration, artefact capture and pauses
- it holds audio focus; if another app takes it (a call, a video), the session pauses
- stop, disconnect, audio-off and app shutdown fade the noise out over `0.6 s`

- soundscape: the feedback value, eased over `3 s`, sets
  - noise-bed level `-D * (1 - (1 - v)^c)` dB, with `D` the chosen fade (default `22 dB`) and `c` the curve (default `1.3`; above `1` fades early): brown, pink or white noise (each normalised to about the same loudness) through two cascaded `2.4 kHz` low-passes, then a texture: *Steady* (`900 Hz` low-pass), *Wind* (two band-pass resonances at `200-1100 Hz` and `650-1950 Hz` drifting at random, plus gusts; restlessness speeds them up and deepens the gusts) or *Waves* (swells every `6.5-12.5 s`, slower when settled, with the low-pass opening from `350 Hz` to `1.5 kHz` at each crest). A slow level control (`1.2 s`) holds the bed at a fixed perceived loudness (the geometric mean of the A-weighted and the plain power, i.e. halfway in dB), after a per-colour correction for the expected change (wind resonances weighted by `f^(0.5 - 2*tilt)`, wave openings by `(750 / cutoff)^tilt`), and the texture adds only a `0.84-1` swell: half-second levels stay within about `4 dB`, so waves and wind are heard as movement in colour. Filters are topology-preserving state-variable filters.
  - drops `1.5 + 22 * (1 - v)` per second, each a short noise burst exciting fixed-pitch resonances, with no pitch glide, through a `2.8 kHz` low-pass: *Bamboo* (a struck hollow tube: `420-800 Hz`, Q `30-40`, plus a mode at about `3x`, as in a tube closed at one end, and a short `2.4 kHz` click), *Tent* (`300-900 Hz`, Q `2.5-5`, a dry tap), *Tuned* (`3, 4, 6 or 8` times the drone root, Q `70-110`, with a kalimba-like overtone at `5.4x`); per-kind gains match their loudness
  - drops also soften by half the bed's fade in dB
  - drone: root, fifth and octave, plus the twelfth, double octave and the fifth above it, which open as `smoothstep(0.35, 0.9, v)` eased over `4 s`; detuning `0.012 * (1 - v)` per partial (beating when restless, pure intervals when settled); each partial breathes on its own slow cycle (`0.03-0.11 Hz`)
  - *Steady*'s low-pass moves from `1.5 kHz` when restless to `450 Hz` when settled
  - the easing time is `1.5`, `3` or `6 s` (follows quickly, gently or slowly)
  - overall volume is `gMaxDb`; part levels are multipliers set in whole dB (`-40` to `+6`, or off)

## Practice scenes (`practice/`)

Scenes don't read the raw metric. `NeuroSignalAdapter` (`NeuroSignal.kt`) turns the feedback value of each scored window into a scene input:

- **rescaling:** the value is the metric's mid-rank percentile among the last `180` clean windows, blended from the raw value over the first `30` windows. A typical window for this person today therefore maps near `0.5`, whatever the absolute level of the metric.
- **hysteresis:** changes smaller than `0.03` are ignored.
- **holding:** a contaminated window keeps the last clean value (quality `HELD`, shown as mist); after `10 s` of contamination the quality becomes `LOST`. Before the first clean window, during calibration and outside a session it is `LOST`.
- **trend:** least-squares slope over the last `10` values, scaled to the change across that window, clamped to `-1..1`.
- **interpolation:** `NeuroInterpolator` ramps between window values over `1 s` so scenes animate at frame rate.

Scenes step on a fixed timestep (`FixedStepClock`, at most `8` steps per frame). Sessions started from the Practice tab use the eyes-open baseline.

Fern (`fern/`): a pinnate frond. Every branch has three children: the main stem (length `0.84-0.88`, bending `0.05-0.09 rad` the same way each node, so the frond arches and its tip hooks) and a pinna on each side (length `0.34-0.39`, at `1.0-1.28 rad`, bending back towards the tip). Each branch's shape comes from a hashed key, and the key of the grandchild reached along the main stem twice returns to the root's key, so that subtree is an exact scaled, rotated copy of the whole frond, related by one similarity map `T`. The camera zooms towards `T`'s fixed point (the tip, placed at `(0.2, 0.2)` of the screen) at `2x` per `20 s` while counter-rotating by `T`'s angle; after one cycle (`ln(1/scale) / rate`) the picture is identical and the cycle restarts, so the zoom is seamless and needs no rebasing. The start zoom is deep enough that branches outside the loop's subtree can't reach the screen (the farthest corner is at most `2` short sides from the tip). Only branches shorter than about `110 dp` on screen sway, which keeps the loop seamless. The frond is drawn at `20 fps`, and branches shorter than `6.5 dp` on screen are left out. Painting (`FernInk.kt`, plain Kotlin shared with a JVM preview): each branch up to `21 dp` long is one link of a pinna's blade, a triangle mesh along its curve with two lobes on each side (each rising along its lower edge, with a small notch, to a point near its end, then dropping back to the lamina), standing in for its side pinnae while those are too small to paint. Its width, colour and alpha are functions of the local scale `s`, the branch's length at its base shrinking by `0.82^t` towards its end (about its main stem's length), so each link runs on smoothly into the next: half-width `s * (lamina + (lobe - lamina) * outline)` with lamina `0.14-0.24` and lobe `0.46-0.56` from restless to calm, each lobe `0.82-1.18` of its own size and one side up to `12%` fuller; lobes lean forward by `0.45-1.05` of their reach from restless to calm; the blade narrows to a point as `s` falls from `7.7` to `3.5 dp` and is opaque from `4.9 dp`, fading in from `2.1 dp` and out between `10.5` and `21 dp` as its side pinnae take over. Lushness, hue (teal `±0.85` towards blue-teal or sage), depth (`0.5 * own + 0.55 * lushness`), opacity and skew flow from the parent branch's at a link's base to its own at its end. Each vertex's colour is mixed from the three hues and from pale to deep, `+0.14` deeper where the pinna is broad and up to `0.24` paler and `0.35` of a hue greener towards its tip (by `ln s` between `3.5` and `42 dp`), the half on one side `0.08` paler; alpha is `100%` inside, `90%` at the edge and clear over a feather of `7%` of the link (at least `1.4 px`), so the edge is soft with no outline. All blades go into one layer, laid down at `86%`, so the frond is one translucent wash and lobes lean over each other without darkening; they are one native `drawVertices` call per `32,000` vertices. Longer branches are thin stems (`3%` of their length, at most `2.2 dp`). Lushness is fixed per branch when it first appears: `smoothstep(0.3, 0.8, calm)` plus up to `±0.15` of its own; it sets a pinna's breadth, cut and lean and leans its colour deeper. Stems and flowers are batched per (size, colour, alpha step of `1/16`) into one native `drawLines`/`drawPoints` call each. Blossom is a level `0..1` that rises at `(v - 0.5) / 0.2` (capped at `1`) per `90 s` while above typical, falls half as fast below it, and holds while the signal is held or lost. Flowers are decided per branch when it first appears: it flowers if its fixed random value is below `0.025 + 0.315 * level` at that moment, and keeps that decision as it grows (`FlowerMemory`); a flower is `5-7` translucent drops, each navy, deep blue or violet, around a heart of two small brighter ones, opening as its branch grows (and fading only once the branch is `84-126 dp` long). A branch's identity is its key plus its loop depth plus the completed zoom cycles, which is unchanged across the loop restart. A return (a `SETTLED` window after `MIND_WANDERING` or `SINKING`, as in the closing card's count) lights a radial glow at the painted tip (rising with `0.35 s`, fading with `3 s`, at most `30%` opacity over `30%` of the short side) and gives one gold flower (drops in three bright golds), `1.35x` larger with a faint halo, to a new branch within `22%` of the short side of the tip (if none appears within `8 s`, it lapses); gold flowers keep their colour as they drift outward. Sinking, besides greying, gathers a low mist: five soft banks drifting `2-6 dp/s` along the bottom, at most `50%` opacity, following `sinkingGrey(sinking)` with `5 s` to gather and `7 s` to clear. Fiddlehead start: each session's frond starts slightly uncoiled (`FractalFern.unfurl = 0.3`, also before the first session), a young crozier rather than a tight ball. While coiled, a branch shorter on screen than `1.6 * (1 - unfurl)^1.5` of the short side (over `+-0.6` in `ln` length) is coiled: a main shoot turns a further `1.6 rad` per node the way it already bends, so the rachis winds into the fiddlehead's major spiral and every pinna's own stem into a spiral of its own, while a pinna folds in along its parent towards the tip (`80 %` of its angle); coiled branches are also shorter (pinnae and stems to `0.45` of their open size, relative to the parent's full size, so it never compounds) and grow as they open, so the branches pack tightly together — the distance between them is minimal while coiled and returns to normal only as the calibration ends. The root is coiled too, so no straight stalk sticks out of the coil. Coiled branches are drawn leafy at any size (a blade whose width is capped at `0.7 * 21 dp`), so the coil is a thick lobed mass of folded pinnae, as a real fiddlehead is. The coil's centre (the main shoot walked 70 nodes in) is what the camera looks at while coiled, framed near the middle of the screen at `(0.5, 0.4)`; as `unfurl` rises that anchor eases to the zoom's fixed point at `(0.2, 0.2)` while the walked centre eases to the fixed point on its own, so the fiddlehead uncurls in place around its own centre and only once open does the fern have its fixed point. The scene paints a small fixed mark at the view's focus — the frond's fixed point — only once the calibration is done and the frond has opened (fading in with the zoom ease-in), and centres the background's glow on the view's focus throughout, so the light settles on the fixed point as the frond opens; while the fiddlehead uncurls there is no mark. As `unfurl` rises the coil's reach shrinks and the walked centre eases to the fixed point on its own, so the frond opens from the base (the tip last) exactly into the zoom's starting picture. `unfurl` follows the calibration's progress `1.2 s` behind, never opening faster than over `6 s` (so without a calibration it takes `6 s`); at `1` the picture is exactly the zoom's start, and the zoom then eases in over `4 s`.

Tower physics (`tower/`): dyn4j 6.0.0 in SI units with `g = 9.81 m/s^2`, granite density, friction `0.65`, restitution `0.08`, no linear damping, angular damping `0.02`, a `1/120 s` step with `20` velocity and `10` position iterations, continuous collision detection and sleeping. Stones are convex hulls of jittered superellipse points, rescaled horizontally to a width of `0.5 m +- 9 %`; their heights vary about `0.15-0.4 m`, flatter when the signal is calm. The signal only sets initial conditions: the swing a stone is hooked with (`0.02 + 0.43 * (1 - calm)^2 m`, from the eased calm) and its flatness. Stones are lowered to `0.12 m` above the top before release. Of the stones that have landed, all but the newest one are frozen (static) as soon as they rest, oldest first, and never thaw, so a collapse can only take the live top; frozen stones are drawn with moss and vines that grow over the following minutes. Unit tests check the engine against free-fall time, the friction angle, rebound height and resting drift. Each stone hangs in a sling: two legs from points on its top at `60 %` of its half-width either side of its centre of mass, up to a ring directly above the centre of mass (`1.2 x` the leg spread above the top, at least `0.12 m`). While both legs are taut, legs and stone form a rigid triangle, so the engine models the sling as a rigid-length rope (a dyn4j `DistanceJoint`) tied to that ring point. Raising the hanging point from the stone's top to the ring is what steadies it: turning the stone over needs its centre of mass lifted by twice the ring's height above it, three to five times more than with the rope tied to its top (in tests the tilt at release fell from about `38` to about `5` degrees). The stone is hooked turning with the rope as one rigid pendulum would, so it swings without starting to rock. The rope's top is fixed above the platform centre, `0.3 m` above the top edge of the view (the view always shows `3.6 m` of height, the tower's top `1.8 m` below its top edge, so this holds on any screen) and rises with the camera; rope is paid out until the stone is `0.12 m` above the top, then the joint is removed and the stone flies on with its swing. A hanging stone has linear damping `0.045` (air and rope friction; a swing halves in about 15 s), angular damping `0.6` (friction in the sling) and never sleeps. Tests check the swing period against `2 pi sqrt(L/g)` (within 5 %) and that small swings are regular, not chaotic. The platform is a low slab, `0.6 m` wide and `0.15 m` high; a stone counts as lost once its centre is below the slab's top less `0.05 m`, or beside the slab (more than `0.05 m` beyond its edge) and no more than `0.04 m` above its top, which catches thick stones lying on the ground beside so low a slab. Stones are hooked `0.6 m` above the top.

Audio is rendered at `24 kHz` (everything above `2.8 kHz` is filtered out; Android resamples to the device rate), in `10 ms` blocks into a `200 ms` buffer, on a thread at urgent-audio priority. Noise sources keep the same power per hertz at any rate, so every layer is as loud as at `48 kHz` (tested within `1 dB`). Per-sample code avoids native calls: a seeded pure-Kotlin random generator rather than `Random.Default` (which on Android goes through `ThreadLocalRandom`, a native call per number) and a sine table rather than `Math.sin`. Together these took the audio thread from about `90 %` to `9 %` of a core on a Galaxy S21, which is what had made the sound break up whenever another app needed the CPU. The thread logs its render time and longest gap every `30 s` and with each underrun.

Flame (`kasina/`): an AGSL shader zoomed `2.4x` the screen's short side, the flame's base at `66 %` of the height. The candle is quiet: its wax is the wall's colour mixed with ivory (`12 %` on a dark wall to `35 %` on a light one), at half brightness plus the flame's light, so it never draws the eye; in the light theme the flame's light is added at `82 %` so it keeps its colour on the pale wall. Its life apart from the flicker is `CandleState`: during calibration the wick glows as an ember (brighter as calibration goes on) and the flame catches at `70 %` of it, growing to full by its end (never faster than over `2.5 s`; without a calibration it lights at once over `2.5 s`). A return (as on the closing card) swells the glow, wall light and body for a few seconds (rising with `0.5 s`, fading with `3.5 s`). Sustained calm gathers a still halo: its target is `smoothstep(0.72, 0.9)` of the eased steadiness, times the absence of smoke and sinking, approached with `12 s` when rising and `2.5 s` when falling. When the session ends the flame is snuffed: it dies within `0.3 s`, the wick glows on and cools over `2.2 s`, and a curl of smoke rises from it (`0.16` screen units per second) and thins away by `5.5 s`; the host keeps stepping a scene while it reports `animating`. The flame never moves from its point.

Tower drawing (`InkTowerPainter.kt`): everything textured is baked into bitmaps and only placed each frame. The backdrop (four ridge layers from `InkRidges`, fog bands) is baked per screen size and theme at `0.34` of the screen's resolution and shifted for parallax as the camera rises; its texture is value noise made by scaling small random lattices with the system's bilinear filter, so there is no per-pixel Kotlin work. The base (`TowerBase`, deterministic per seed) is baked once per size and theme at full resolution: a ground wash fading downward, `26` pebbles heaped against each side of the slab (never above its top) and `22` scattered beyond, each brushed like a stone with a soft contact shadow, the slab itself, `7` small pebbles along its foot, `30` pebbles half sunk along the ground line by the slab and heaps and `20` small ones on the ground in front, moss cushions between them and four small ferns curling at the tip. Each stone is baked once into a sprite (light-to-shade gradient, brushed pools, dabs and paper flecks from thresholded noise, an ink edge heavier underneath) and drawn rotated. Frozen stones never move, so they are baked with their contact shadows, seam and top moss and the climbing vines (`VineField`, deterministic per root) into one layer, re-baked on a low-priority background thread every `2 s` while moss or vines still grow; meanwhile the last layer stays up. Restlessness (`1 - calm`) dulls the sky, thickens the fog bands, adds fog across the tower and a veil thickest low down. Each session starts in thick mist (`72 %` at most) that lifts with the calibration's progress, `1.5 s` behind it and never faster than over `6 s`, thickening the fog as restlessness would until it clears. Nine distant birds, tiny dots, cross the sky in a V (`Flock`): the leader drifts across at `0.012` screen heights per second; bird `k` holds a place `0.012 * rank` behind it and `0.009 * rank` out on alternate arms, pulled there by a damped spring (`1.2`, damping `1.6`) with a little wander and slack of its own, so the V breathes and is never ruler-straight; past the right edge it comes round again from the left. On a Galaxy S21 in a debug build the scene runs at `60 fps` with the main thread at about `26 %` and the render thread at about `21 %` of a core; a layer bake takes `15-20 ms` off the main thread.

Sessions keep running with the screen off through a foreground service with an ongoing notification and a partial wake lock (`SessionKeepAliveService.kt`).

Recording (`SessionRecorder.kt`, `SessionExport.kt`):

- `raw.raw16le`: every sample, lost ones as the held value
- `features.csv`: per window, the eyes state (`eyes_mode`), wall-clock timestamps, raw and z-scored features, `signal_gap_ms`, `mains_hz`, artefact components and calibration profile, sinking terms, raw and smoothed probabilities, raw and displayed labels, feedback source and value
- `practice_events.csv`: Practice scene events (`timestamp_ms,scene,event,value`), only when a scene ran
- `meta.txt`: app version, start time, window length, eyes mode (and an `eyes_mode_switch` line for each switch), notch, feedback source; the baseline (median and MAD per feature, or `none_provisional`) when calibration ends; end time and duration
- *Share last session* zips the newest session folder for Android's share sheet

## Limitations

- Single dry frontal electrode recordings are fragile.
- EMG, blinks and contact changes can dominate the signal.
- The classifier is personalised, heuristic and session-oriented; its weights are hand-set, not fitted to labelled data.
- This is a non-medical training aid.
