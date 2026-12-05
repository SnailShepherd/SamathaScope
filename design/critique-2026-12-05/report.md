# SamathaScope UX critique — 5 December 2026

Whole app, functionality and user experience. Review only: nothing in the code was changed.

**Score: 27/40 (Acceptable, one point under Good).** Previous run on 21 November: 24/40.

**Update, same day:** the three P1 findings are fixed, then the six P2 findings, then the nine P3 findings. Each has a "Fixed" note below, with after-fix screenshots (24–31 for P1, 32–48 for P2, 49–65 for P3). Finding 18, the dropped headset link, is tested by unit tests only: the phone could not reach the headset for a live test. The score above is from before the fixes.

## Summary

The app knows what it is for. The Dashboard opens on one headline and one large action, the instrumentation is folded away, and the feedback never scolds. The three practice scenes and the closing card are the best work in it.

The weak part is the edges of a sit: how it starts, what sits on top of the scene during it, and how it ends. Three problems are serious enough to fix before anything else:

1. The system Back button ends a running session silently.
2. A sit stopped from Practice has no ending, and Stop is one unguarded tap.
3. The eyes control shows a choice the app ignores.

## How it was tested

- **Device:** Galaxy S21 (SM-G991B), 1080 × 2400, font scale 1.0, system dark theme; the light theme was checked through the app's own setting.
- **Build:** the current branch (`v0.90-methodology-ux`, HEAD `893fd20`), built and installed over the copy on the phone, which was one code commit behind.
- **Signal:** the saved debug loop, no headset.
- **Flows walked:** cold launch, idle Dashboard, enabling the loop, start, the full 60 s calibration, the artefact capture, a running session on all three scenes, pause and resume, scene reset with Undo, stop from Practice, the closing card, skipping calibration, Home and return, Back and return, every Settings panel, both Learn views, the Practice guide.
- **Also read:** the Compose UI sources, `strings.xml`, the theme, and the parts of `MainViewModel` that drive these flows.

### Not covered

- Landscape and large font scale. Both need a system setting changed on the phone, which I did not do.
- Live TalkBack. The accessibility findings come from the accessibility tree the app exposes, not from listening to it.
- Real Bluetooth: connecting, a link drop mid-sit, the wrong-rate state. These were read in code only.
- How the audio sounds. I cannot hear it.
- The share sheet.

## Scores

| # | Heuristic | Score | Key issue |
|---|-----------|-------|-----------|
| 1 | Visibility of System Status | 3 | Signal dot, ready headline and countdown are strong; the plot has no axes or values; Back ends a session with no feedback |
| 2 | Match System / Real World | 2 | "Average Meditation Proxy", "Calculated state", "300s", "−35 dB", "Contact quality 0%" (which means good) |
| 3 | User Control and Freedom | 2 | Back kills the session; artefact capture cannot be cancelled; Stop has no undo |
| 4 | Consistency and Standards | 3 | Snackbar and dialogs fall back to Material lavender and mauve; the artefact offer differs between tabs |
| 5 | Error Prevention | 2 | Start is gated well; Stop is unguarded; the eyes choice is silently overridden |
| 6 | Recognition Rather Than Recall | 3 | Scene cue meanings live on a separate Guide page; hold-to-explain sits behind a hint line |
| 7 | Flexibility and Efficiency | 3 | Start from either tab, deep sound tuning; no session length, no ending bell, no notification actions |
| 8 | Aesthetic and Minimalist Design | 3 | Sit-first layout works; after calibration the sit card carries nine controls and three paragraphs |
| 9 | Error Recovery | 3 | Bluetooth and sample-rate messages are specific and actionable |
| 10 | Help and Documentation | 3 | Info buttons, Guide and Learn are good; nothing helps a first-timer pair the headset |
| | **Total** | **27/40** | **Acceptable** |

**Cognitive load: moderate.** Three of eight checklist items fail:

- **Chunking:** 11 metric chips on the Dashboard, 13 metric buttons in Learn.
- **Minimal choices:** the mid-session sit card has nine controls.
- **One thing at a time:** calibration ends into the artefact offer, a baseline warning and the eyes controls at once.

**Design specificity: authored where it matters.** The scenes, the ink-wash sit card and the closing card could not belong to another product. The chrome around them is stock Material 3 in teal: pill buttons for every kind of choice and one card style for everything. Below the sit card the Dashboard reads like a settings stack.

## What works

- **The sit card as a state machine.** "Not ready yet / Connect the headset first" becomes "Ready to practice", then a countdown, then a clock. Start stays disabled until a stream is confirmed, and the line above it says why. The headset card folds to one line once it works. Unmeasured readings show dashes, not zeros.
- **Calibration woven into the scenes.** The wick glows, the frond unfurls and the mist lifts while the baseline is measured. It turns a 60-second wait into the emotional peak of the app.
- **The closing card copy.** "You practiced for 3 minutes · Settled for about 29 seconds · You came back about 2 times · Each return is the practice." No score, and lines that would read zero are left out.
- **Undo on the resets.** Scene reset and "Reset all sound settings" both offer Undo.
- **Explanations one tap away.** Settings stays scannable because the helper text sits behind info buttons.
- **Home and return.** The session survived leaving the app, and the automatic eyes switch moved to Closed while off screen as designed.

| Not ready | Ready | Closing card |
|---|---|---|
| ![Dashboard, not ready](shots/01-not-ready.png) | ![Dashboard, ready](shots/02-ready.png) | ![Closing card](shots/15-closing-card.png) |

## Findings

Severity: **P1** fix before release, **P2** fix in the next pass, **P3** polish. There are no P0 findings; every task can be completed.

### P1

#### 1. The system Back button ends the session silently

- **What I saw:** With a session running, Home kept it alive: the keep-alive service stayed up and the clock read 0:21 on return. Back destroyed the activity, the service count went to zero, and reopening showed "Not ready yet / Connect the headset first". No closing card, no message, and the connection was gone too.
- **Why it matters:** Back is a reflex gesture. A 40-minute sit can vanish without a word, and the baseline with it.
- **Cause:** There is no back handling anywhere in the app. Back finishes [MainActivity](../../app/src/main/java/com/mordin/samathascope/MainActivity.kt), and [`onCleared`](../../app/src/main/java/com/mordin/samathascope/MainViewModel.kt#L1719) stops the session, the recorder, the Bluetooth client and the service.
- **Fix:** While a session runs (or a headset is connected), intercept Back and move the task to the background, as Home does.
- **Command:** `/impeccable harden`

| After Home (session alive) | After Back (session gone) |
|---|---|
| ![Session still running after Home](shots/23-after-home.png) | ![Not ready after Back](shots/19-after-back.png) |

> **Fixed.** Back now does what Home does while a sit runs or a headset is connected ([App.kt](../../app/src/main/java/com/mordin/samathascope/App.kt)).
>
> A check before the fix narrowed the finding. My original test opened the app over adb, not from its icon. Opened from its icon, Back already kept the sit: since Android 12, Android sends such an app to the background instead of closing it. The sit was lost when the app had been opened another way, such as by Assistant, from App info, or by a development install.
>
> After the fix, I opened the app over adb again and pressed Back during calibration. The keep-alive service stayed up, and on return the countdown had carried on.

#### 2. A sit has no ending in Practice, and Stop is unguarded

- **What I saw:** Stopping from Practice snapped the scene straight back to "Start a session to bring the game to life". The closing card was waiting on the Dashboard, where the eyes-open flow never looks. Stop took effect on a single tap.
- **Why it matters:** People remember the peak and the end. The eyes-open flow ends on nothing. Stop sits between Pause and Reset at equal size and weight; Reset has Undo, the session does not.
- **Where:** The closing card exists only in the Dashboard's [`SitCard`](../../app/src/main/java/com/mordin/samathascope/DashboardTab.kt#L563). The Practice buttons are in [`sessionButtons`](../../app/src/main/java/com/mordin/samathascope/practice/PracticeTab.kt#L152).
- **Fix (your decision: closing lines over the scene):** When a sit stops in Practice, let the scene settle as it already does and show the same lines as the Dashboard card over it, with Done. Give Stop a few seconds of "Session ended · Undo" before teardown, and make it visually distinct from Pause and Reset. The scenes' artwork stays untouched; this is an overlay.
- **Command:** `/impeccable shape`

| Running | One tap on Stop later |
|---|---|
| ![Flame running](shots/12-flame-running.png) | ![Practice after stop](shots/14-practice-after-stop.png) |

> **Fixed.**
> - **Stop is guarded, on both tabs.** Stop pauses the sit at once: the sound fades and the scene stills. For 5 s, "Session ending" shows with a draining line and Undo, then the sit ends. Undo carries on from where it was, and the pending seconds do not count towards the sit.
> - **The Practice bar.** Pause/Resume is the filled, wider button and Stop is outlined beside it. Reset moved off the bar to a small button in the scene's top-right corner, because it acts on the scene, not the sit.
> - **The band sits flush.** It spans the scene's full width and its bottom edge, with no gaps.
> - **A sit stopped in Practice ends there.** The scene settles first (the candle snuffs and its smoke rises). About 1.5 s later the closing lines fade in where the controls were, and Done brings back Start.
> - **Where the code is:** the shared pieces are in [SessionEnding.kt](../../app/src/main/java/com/mordin/samathascope/SessionEnding.kt).
>
> | Practice, running | Stop pressed | The end of the sit |
> |---|---|---|
> | ![Docked band](shots/24-fixed-practice-band.png) | ![Session ending, Undo](shots/25-fixed-practice-stop-pending.png) | ![Closing lines over the snuffed candle](shots/26-fixed-practice-closing.png) |
>
> | Dashboard, Stop pressed | Light theme, running | Light theme, the end |
> |---|---|---|
> | ![Dashboard Undo row](shots/27-fixed-dashboard-stop-pending.png) | ![Light band](shots/30-fixed-light-practice-band.png) | ![Light closing lines](shots/31-fixed-light-practice-closing.png) |
>
> **Then fixed under P2 #4:** in the light theme, the band's grey scrim left Stop and the calibration text dark on grey.

#### 3. The eyes control shows a choice the app ignores

- **What I saw:** With "Switch automatically" ticked I selected Closed. The button filled and the tick stayed. The session started Open.
- **Why it matters:** The control promises something the app does not do. A user who sits with eyes closed and the screen on gets scored against the wrong baseline for the first seconds, and sees no reason why.
- **Cause:** [`startSession`](../../app/src/main/java/com/mordin/samathascope/MainViewModel.kt#L534) uses eyes open whenever automatic switching is on, whatever is selected.
- **Related:**
  - During calibration both buttons dim identically, so the active state disappears.
  - The rule ("Open while the app is on screen, Closed otherwise") is only behind the info button.
  - The label "Eyes state during the session" is long for what it says.
- **Fix:** One three-way control, Auto / Open / Closed, labelled "Eyes", with one line under it saying what Auto does.
- **Command:** `/impeccable clarify`

| Closed selected, automatic ticked | Calibrating: which one is active? |
|---|---|
| ![Closed with automatic on](shots/03-eyes-closed-with-auto.png) | ![Both dimmed during calibration](shots/04-calibrating-dashboard.png) |

> **Fixed.**
> - **One control.** "Eyes" is a single Auto / Open / Closed choice, with one line under it saying what the choice does now. During a sit in Auto, the line reads "Open now…" or "Closed now…".
> - **The sit starts as shown.** Closed starts closed: calibration opened with "Relax your face and close your eyes."
> - **The choice stays visible while calibrating.** The selected one keeps its fill and the others fade. The line explains that calibration records both.
> - **A change during a sit lasts for that sit only.** I switched Open mid-sit, and after Stop the control was back on Closed.
> - **Auto** switched to closed after 8 s off screen.
> - **Screen readers** now hear the selection: the buttons report checked or not checked, announced as "Selected". This also covers the theme, scene and plot-window pickers, which is part of P2 #5.
> - **Storage is unchanged**, so remembered settings carry over.
>
> | Before a sit | Calibrating |
> |---|---|
> | ![Eyes: Auto, Open, Closed](shots/28-fixed-eyes-control.png) | ![Closed stays selected while calibrating](shots/29-fixed-eyes-calibrating.png) |

### P2

#### 4. The floating controls sit on top of what you are meant to watch

- **What I saw:**
  - The bar covers the lower quarter of the scene, including the candle body and the fern stem.
  - The calibration prompt appears twice: in a small pill at the top, and in the bar as "Calibrating your baseline. Follow the prompt on the screen."
  - The artefact offer lays a three-line paragraph and five controls over the artwork; its "Skip" is teal text over leaves.
  - During artefact capture the prompt is again shown top and bottom.
  - In the light theme the scrim is a grey smudge on the watercolour and "Reset" is dark text on grey.
- **Why it matters:** These are scenes to rest the eyes on. The one moment the user must read (close your eyes in 3…) is set in the smallest text on the screen.
- **Where:** The [floating column](../../app/src/main/java/com/mordin/samathascope/practice/PracticeTab.kt#L256), the [status pill](../../app/src/main/java/com/mordin/samathascope/practice/PracticeTab.kt#L136) and [`CalibrationControls`](../../app/src/main/java/com/mordin/samathascope/practice/PracticeTab.kt#L285).
- **Fix:** Fade the controls a few seconds after the last touch and bring them back on tap. Show the calibration prompt once, large. Reduce the artefact offer to one line. Give the light theme its own scrim.
- **Command:** `/impeccable distill`

| Calibrating | Artefact offer | Light theme |
|---|---|---|
| ![Calibrating on Flame](shots/05-calibrating-flame.png) | ![Artefact offer over Fern](shots/06-artefact-offer-fern.png) | ![Light theme Practice](shots/17-light-practice.png) |

> **Fixed.**
> - **The controls step aside.** During a running sit the band and the top row fade 5 s after the last touch. A tap anywhere on the scene brings them back. That tap only shows them, so it can't press Pause by accident.
> - **When they stay:** while paused, calibrating or capturing, while Stop can still be undone, and always with TalkBack on (Android's recommended timeout comes back as "never").
> - **The prompt is said once, large.** While calibrating, the band holds "Calibrating · 56 s" with Skip calibration, then the instruction in large type and its progress. The top pill steps aside. The artefact capture shows the same way, with Cancel.
> - **No offer over the art.** The capture is chosen before the sit (finding 8), so nothing appears mid-sit.
> - **The light theme has its own band.** Over the Tower and the Fern it is the page's own paper, with dark text.
> - **The Flame keeps the dark band** in both themes, because its wall stays a muted teal in the light theme. There its controls take the dark palette, so they keep their contrast.
> - **Where:** `SceneBand`, `CalibrationControls` and `SceneTopRow` in [PracticeTab.kt](../../app/src/main/java/com/mordin/samathascope/practice/PracticeTab.kt).
>
> | The prompt, once, in the band | 5 s after the last touch | Light theme: paper band |
> |---|---|---|
> | ![Calibrating, large prompt](shots/32-fixed-calibration-band.png) | ![Controls faded](shots/33-fixed-controls-faded.png) | ![Light Tower band](shots/34-fixed-light-tower-band.png) |
>
> | Light theme, Flame | Light theme, capture | Light theme, Flame's end |
> |---|---|---|
> | ![Light Flame keeps the dark band](shots/35-fixed-light-flame-band.png) | ![Capture task in the band](shots/36-fixed-light-capture.png) | ![Closing lines on the Flame](shots/37-fixed-light-flame-closing.png) |

#### 5. Accessibility semantics are missing where state matters

- **What I saw in the accessibility tree:**
  - Every checkbox is exposed with no label; its text is a separate, non-clickable sibling. Tapping the label does nothing (tested on "Use saved debug loop").
  - Choice buttons (System / Light / Dark, Closed / Open, the scene picker, plot windows) expose no selected state.
  - Metric chips show selection only as a 2 dp coloured border.
- **What I saw on screen:**
  - Control (`#B56A00`) and Alertness (`#E08A1E`) are both orange and cannot be told apart on the plot.
  - The highlighted Learn card in the light theme is about 4.0:1 (dark teal on mid teal) at 12 sp, below the 4.5:1 minimum.
  - All body copy is 12 sp, including the long Learn essays.
  - The signal dot's three live levels differ by colour alone.
- **Where:** [`LabeledCheckbox`](../../app/src/main/java/com/mordin/samathascope/UiComponents.kt#L199), [`ChoiceButton`](../../app/src/main/java/com/mordin/samathascope/UiComponents.kt#L92), [`MetricChipRow`](../../app/src/main/java/com/mordin/samathascope/DashboardTab.kt#L985), [metric colours](../../app/src/main/java/com/mordin/samathascope/Plots.kt#L25), [`LearnBox`](../../app/src/main/java/com/mordin/samathascope/LearnTab.kt#L221).
- **Fix:** Make each checkbox row one toggleable element. Add selected semantics to choice buttons and chips, and a non-colour mark to selected chips. Separate the two oranges. Darken the highlighted card's text. Raise reading text to 14 sp or more.
- **Command:** `/impeccable audit`

| Chips: selected by border only | Highlighted Learn card |
|---|---|
| ![Metric chips](shots/21-metric-chips-idle.png) | ![Learn highlighted card, light](shots/18-light-learn-highlight.png) |

> **Fixed.**
> - **Each checkbox row is one element.** The whole row toggles and is announced as a checkbox with its label, so tapping the label works. This covers the debug loop, Settings and the new artefact switch.
> - **Chips report checked or not checked.** They also carry a mark that isn't colour: a filled dot when the line is shown, a hollow ring when it is hidden. The choice buttons were already covered under finding 3.
> - **Control is olive** (`#8A8A1C`), clear of Alertness's orange on the plot.
> - **The highlighted Learn card** is the primary colour at 14 % over the surface, with the normal text colour. It measured 14.5:1 on the phone in the light theme.
> - **Reading text is 14 sp:** the Learn bodies and notes, the Practice guide and the metric explainer. One-line captions under controls stay 12 sp.
> - **The signal dot reads by its fill as well as its colour:** full when good, half when fair, a quarter when poor, and an empty ring with no signal.
>
> | Chips: dot or ring, with values | Highlighted card, light | Signal dot: good, fair, poor, none |
> |---|---|---|
> | ![Chips and plot](shots/38-fixed-plot-and-chips.png) | ![Learn highlighted card](shots/40-fixed-light-learn-highlight.png) | ![Signal dot fills](shots/41-fixed-signal-dot.png) |

#### 6. The words on the sit card are the model's, not the meditator's

- **What I saw:**
  - "Calculated state" and "Average Meditation Proxy 15%" are the two readings shown during a sit.
  - "Signal contaminated" appears as the state with no hint of what to do; the advice ("soften the face") lives in the Guide and in Signal details.
  - Plot windows are "60s, 180s, 300s, 600s" where "1, 3, 5, 10 min" is how people say it.
  - Sound settings speak in dB ("Quieter when settled by −35 dB").
  - In diagnostics, "Contact quality 0%" and "Poor signal 0" both mean good.
  - "Games" and "scenes" name the same thing; spelling mixes "practice / color" with "artefact / personalise".
- **Why it matters:** The Guide and Learn speak plainly and warmly. The Dashboard, seen far more often, speaks in the vocabulary of the scoring model.
- **Fix:** Rename the two sit-card readings in plain words. Put a short next step beside "Signal contaminated". Use minutes for plot windows. Relabel the artefact bars so higher clearly means worse. Pick one word for scenes and one spelling.
- **Command:** `/impeccable clarify`

> **Fixed.**
> - **One reading on the sit card:** "Now", with the state ("Now: Settled").
> - **The average Meditation Proxy moved to Signal details.** It shows the running sit's average, then the last sit's while its closing lines are up, and "—" otherwise. The closing lines keep no score.
> - **"Signal contaminated" now has a next step under it:** "Soften the face and jaw, and check the headset sits snugly."
> - **Plot windows read 1 min, 3 min, 5 min, 10 min and Whole.**
> - **The diagnostics read the same way round:**
>   - "Poor contact" replaces "Contact quality".
>   - "Poor signal (0 is best)".
>   - "Artefacts: 0 is clean; higher is worse." heads the artefact bars.
> - **"Scene" everywhere, and British spelling in everything users see:** practise as the verb, colour, behaviour, artefact. Resource names are unchanged.
> - **Left as it was, by decision:** dB stays in the Sound settings.
>
> | The sit card | Signal details during the sit |
> |---|---|
> | ![Now: Sinking](shots/42-fixed-sit-card-now.png) | ![Average in Signal details](shots/43-fixed-signal-details-average.png) |

#### 7. Nothing helps a first-timer reach "Ready to practice"

- **What I saw:** First launch opens on "Not ready yet / Connect the headset first". The steps (pair in Android's Bluetooth settings, pick the device, Connect, wait for live signal) are in the README only. No string in the app mentions pairing except the generic connect error. With no paired devices, "Select paired device" opens an empty menu (read in code).
- **Also:** On Practice with no stream, "Connect the headset on the Dashboard, then start a session here" is plain text, not a link, above a disabled Start.
- **Why it matters:** The first five minutes are the hardest part of this product: hardware, pairing, contact, calibration.
- **Fix:** When no device is paired, say so and offer a button to Bluetooth settings. Turn the not-ready line into the next step with its action. Make the Practice pill tappable.
- **Command:** `/impeccable onboard`

> **Fixed.**
> - **The not-ready line names the next step and carries its button:**
>   - No permission: "Allow Bluetooth so the app can reach the headset." with **Grant permissions**.
>   - Nothing paired: "No paired headset yet. Pair it in Android's Bluetooth settings, then come back." with **Bluetooth settings**.
>   - None chosen: "Choose your headset under Headset."
>   - Chosen: "Switch the headset on, then connect." with **Connect**.
> - **With nothing paired, the Headset card says so too.** Its empty menu is replaced by the same line and button. Coming back from Android's settings refreshes the list.
> - **The Practice pill is a button.** With no stream it reads "Connect the headset ›" and opens the Dashboard; TalkBack hears "double tap to open the Dashboard".
> - **What was tested where:** the Connect step and the pill on the phone. The permission and nothing-paired steps by unit test only (`ReadyStepTest`): the phone's pairing and permissions were left alone.
> - **Where:** [ReadyStep.kt](../../app/src/main/java/com/mordin/samathascope/ReadyStep.kt).
>
> | First run, headset off | Practice with no stream |
> |---|---|
> | ![Next step with Connect](shots/46-fixed-not-ready.png) | ![Connect the headset pill](shots/47-fixed-practice-no-stream.png) |

#### 8. The sit card overloads right after calibration

- **What I saw:** After a skipped calibration the card held the clock, the eyes label with its info button, Closed, Open, the automatic checkbox, a three-line baseline warning, two readings, Pause, Stop, a four-line artefact paragraph, and Run now, Later, Skip. That is nine controls and three paragraphs at the moment the user should be settling.
- **Related:**
  - "Later" and "Skip" are indistinguishable without trying them.
  - The Practice version of the offer has only Skip and Run now.
  - Once started, the artefact capture (seven tasks, 42 s) cannot be cancelled without stopping the session.
  - "Artefact calibration saved…" then stays in the card for the rest of the session.
- **Where:** [`SitCard`](../../app/src/main/java/com/mordin/samathascope/DashboardTab.kt#L363) and [`ArtefactCalibrationCallout`](../../app/src/main/java/com/mordin/samathascope/DashboardTab.kt#L931).
- **Fix:** Offer the artefact capture before the sit, or as one line. Drop one of Later and Skip. Add Cancel to a running capture. Let the "saved" line fade after a few seconds.
- **Command:** `/impeccable distill`

| Sit card after a skipped calibration | Artefact capture running |
|---|---|
| ![Sit card overloaded](shots/09-sit-card-after-skip.png) | ![Artefact capture](shots/07-artefact-running.png) |

> **Fixed.**
> - **The capture is chosen before the sit.** Under Eyes, "Artefact capture after the baseline (42 s)" sits with one line on what it does, and the choice is remembered.
> - **With it on,** the capture follows the baseline at once, whether the baseline finished or was skipped. With it off, nothing is offered. Run now, Later and Skip are gone.
> - **A running capture can be cancelled** from either tab, and a cancelled capture applies nothing.
> - **"Artefact capture saved" fades** after 5 s.
> - **During a sit the card holds** the clock, Eyes, "Now", and Pause and Stop.
>
> | Before the sit | Capture running, with Cancel | During the sit |
> |---|---|---|
> | ![The switch under Eyes](shots/44-fixed-ready-switch.png) | ![Capture on the Dashboard](shots/45-fixed-dashboard-capture.png) | ![Sit card](shots/42-fixed-sit-card-now.png) |

#### 9. The metric plot cannot be read as a measurement

- **What I saw:**
  - No y-axis labels, no time axis, no current values.
  - With the window set to 300 s and about 75 s of data, the lines filled the full width. The data is stretched to fit, so the window label is only true once the session is longer than the window.
  - When idle the plot is an empty box with no message.
  - Eleven chips sit under it; hold-to-explain is announced only in the hint line.
- **Cause:** [`toPlotPoints`](../../app/src/main/java/com/mordin/samathascope/PlotMath.kt#L56) spreads whatever points exist across the width.
- **Fix:** Pin the time axis to the chosen window. Label 0, 50 and 100 % and the two ends of the time axis. Show the latest value beside each visible chip. Add an idle message.
- **Command:** `/impeccable layout`

| Plot at about 75 s, window 300 s | Diagnostics |
|---|---|
| ![Metric plot](shots/10-plot.png) | ![Diagnostics](shots/11-diagnostics.png) |

> **Fixed.**
> - **The time axis is pinned to the window.** Early in a sit, a 5-minute window shows the lines starting part-way across, with the newest point at the right edge. Whole still spreads the session across the width.
> - **The axes are labelled:** 100, 50 and 0 inside the left edge, and "−5:00 … now" under the plot. Dragging back shifts both ends (seen: "−1:36 … −0:36").
> - **Each shown chip carries its latest value,** the one at the plot's right edge.
> - **When idle the box says why it is empty:** "Lines appear here once a session is scoring." With every line hidden: "Tap a name below to show its line."
> - **Also fixed:** the plot's background no longer shows past its rounded corners.
>
> | 5 min window, about 2 min of scores | Dragged back, 1 min window | Idle |
> |---|---|---|
> | ![Plot with axes and values](shots/38-fixed-plot-and-chips.png) | ![Labels shift when dragged](shots/48-fixed-plot-dragged-back.png) | ![Idle message](shots/39-fixed-plot-idle.png) |

### P3

#### 10. Material defaults leak through the palette

The snackbar is lavender with a purple Undo and the info dialog is mauve-grey, because [the theme](../../app/src/main/java/com/mordin/samathascope/ui/theme/Theme.kt#L12) leaves `inverseSurface`, `inversePrimary` and the `surfaceContainer` roles unset. The snackbar also covers Pause, Stop and Reset while it shows.

> **Fixed.**
> - **Every colour role is set, in both themes,** so nothing falls back to Material's purple baseline. That covers the inverse roles (the snackbar), the five surface containers (dialogs and menus), `surfaceBright`, `surfaceDim`, `surfaceTint` and `outlineVariant`. Checking this fix on the phone found the last one: the Learn chips' borders were still lavender.
> - **The snackbar** is deep teal ink with a teal Undo in the light theme, and pale teal with a deep-teal Undo in the dark. In the light theme its text is 12.3:1 and its Undo 5.7:1. In the dark theme they are 15.5:1 and 6.0:1.
> - **The ⓘ dialog and the menus** are teal surfaces in both themes.
> - **Reset in Practice no longer raises a snackbar.** Its own pill reads Undo for 5 s, then Reset again, and TalkBack announces the change. Nothing covers Pause or Stop. Settings' sound reset keeps its snackbar, which covers nothing there.
>
> | Snackbar, dark | Snackbar, light | Practice: Reset becomes Undo |
> |---|---|---|
> | ![Teal snackbar, dark](shots/55-fixed-snackbar-dark.png) | ![Teal snackbar, light](shots/56-fixed-snackbar-light.png) | ![Undo in the Reset pill](shots/54-fixed-reset-undo-pill.png) |
>
> | Info dialog | Feedback-source menu |
> |---|---|
> | ![Teal dialog](shots/57-fixed-dialog-teal.png) | ![Teal menu](shots/58-fixed-menu-teal.png) |

#### 11. The closing card counts calibration as practice

"You practiced for 3 minutes" included the 60 s calibration and the 42 s artefact capture.

> **Fixed.**
> - **Practice starts at the first scored window,** after the baseline and any artefact capture. Pauses were already left out. The closing card shows only when that practice time reaches 30 s.
> - **Minutes are rounded, not cut,** so 119 s reads "2 minutes". From an hour it reads "1 hour 25 minutes". "Settled for about…" uses the same wording. Unit-tested in `SpokenDurationTest`.
> - **On the phone:** a sit stopped at 3:53, whose scoring began at about 1:02, closed with "You practised for 3 minutes". Counting the whole sit, rounded, would have said 4.
>
> ![You practised for 3 minutes](shots/53-fixed-closing-practice-time.png)

#### 12. Paused is easy to miss

A small grey "Paused" label on the Dashboard and a small pill in Practice; the scene simply stops.

> **Fixed on the Dashboard, by decision.**
> - **While paused, the sit card's headline is "Paused"** in large teal type, with the stopped clock dimmed under it.
> - **Paused wins over calibrating.** A pause during calibration reads "Paused", with the frozen countdown dimmed.
> - **Practice and the sound are unchanged:** the scene stills and the sound fades, as before.
> - **Contrast:** on the light wash the headline uses Teal 700 (4.8:1) rather than Teal 500 (3.4:1). The dimmed clock is large type at 55 % strength, 3.5:1 or more on either wash.
>
> | Paused | Paused while calibrating |
> |---|---|
> | ![Paused over a dimmed clock](shots/49-fixed-paused-headline.png) | ![Paused over the countdown](shots/50-fixed-paused-calibrating.png) |

#### 13. The session notification has no actions

It only opens the app ([service](../../app/src/main/java/com/mordin/samathascope/SessionKeepAliveService.kt#L119)); Pause and Stop from the lock screen would suit eyes-closed sits.

> **Fixed.**
> - **The notification follows the sit:**
>   - **Running:** "Calibrating" or "Practising", with the sit's own clock in its header, and Pause and Stop.
>   - **Paused:** "Paused · 1:21", with Resume and Stop.
>   - **Stop pressed:** "Session ending", with Undo for the same 5 s.
>   - **Headset lost:** "Headset lost · reconnecting", counting down the minute, with Stop (finding 18).
> - **The buttons are the app's own Pause and Stop.** A press goes through the same code as the buttons, so Stop from the shade can be undone, and a Pause pressed a moment late changes nothing.
> - **It shows in full on the lock screen.** It holds only the clock and the controls.
> - **On the phone, from the shade:** Pause, Resume, Stop then Undo, and Stop left to run out all worked. The lock screen was not checked, as that would mean locking the phone.
> - **Where:** [SessionControl.kt](../../app/src/main/java/com/mordin/samathascope/SessionControl.kt) carries the commands and the state between the notification and the app; [SessionKeepAliveService.kt](../../app/src/main/java/com/mordin/samathascope/SessionKeepAliveService.kt) draws it.
>
> | Running | Paused |
> |---|---|
> | ![Practising, with Pause and Stop](shots/51-fixed-notification-practising.png) | ![Paused, with Resume and Stop](shots/52-fixed-notification-paused.png) |

#### 14. External links are unmarked

Wikipedia chips and sutta links open the browser with no sign they leave the app.

> **Fixed.**
> - **Every link in Learn carries a small drawn mark** after its text: a square with an arrow out of its corner. That covers the chips and the sutta and paper links.
> - **TalkBack hears "opens in browser"** after each link's name.
>
> | Chips | Links |
> |---|---|
> | ![Chips with the mark](shots/63-fixed-link-mark-chips.png) | ![Sutta links with the mark](shots/64-fixed-link-mark-text.png) |

#### 15. Settings is six screens long and four of its eight panels are sound

Appearance and Data sit at the very bottom.

> **Fixed.**
> - **On a phone, Settings has two views, General | Sound,** switched at the top, as in Learn.
>   - **General:** Session (the feedback source), Appearance, Data and filters, and Developer. It fits in under two screens.
>   - **Sound:** Audio with its Preview, Sound levels, Sound character, How the sound follows you, and Reset all sound settings.
> - **Each view opens at its top.**
> - **A tablet keeps both side by side,** with no switch.
>
> | General | Sound |
> |---|---|
> | ![General view](shots/59-fixed-settings-general.png) | ![Sound view](shots/60-fixed-settings-sound.png) |

#### 16. Learn → Foundations is twelve cards in one scroll with no index

> **Fixed.** The cards sit under three headings, with no folding:
> - **Practice:** Reward the return; Key terms; Settled is not sinking; How the Practice scenes respond.
> - **Brain and signal:** Brain rhythms; Frontal-state feedback proxy; How the calibration works; Optional artefact capture; Interpretation limits.
> - **Texts and sources:** From the early texts; Academic research; Sources.
>
> The headings are marked as headings, so TalkBack can jump between groups. Each sits nearer its own cards than the group above.
>
> | Practice | Brain and signal |
> |---|---|
> | ![Practice heading](shots/61-fixed-learn-group-practice.png) | ![Brain and signal heading](shots/62-fixed-learn-group-signal.png) |

#### 17. Developer only: the debug loop

The debug loop choice is not remembered across a restart, and ticking it collapses the Headset card so the page jumps under the finger.

> **Fixed.**
> - **The loop choice is remembered.** After a force-stop and relaunch, the loop played again by itself as soon as its file had loaded.
> - **It only starts when** developer options are on, no sit is running and the headset isn't connecting. Turning developer options off turns it off.
> - **Ticking it keeps the Headset card open,** with the box where it was, until Hide.
> - **Ticking it also clears a failed connect's message.** Found during the headset test: after "Could not connect to the headset…", turning the loop on left that warning under a working stream, and the card had no Hide. Checked on the phone after the fix.
>
> ![The card stays open after ticking](shots/65-fixed-loop-card-stays.png)

#### 18. A Bluetooth drop mid-sit ends the session at once

Read in code, not tested. A short reconnect grace would save the sit and its baseline.

> **Fixed in code.** Tested by unit tests only. A test with the real headset was tried and skipped: the phone could not reach the MindWave in three minutes of retrying, so no live sit could be started.
> - **A dropped link no longer ends the sit.** The sit pauses (unless it already was), the calibration chime sounds, and the app retries the saved headset every 3 s.
> - **While it waits:**
>   - The sit card reads "Headset lost · reconnecting" over the stopped clock, with "Switch it back on if it went off. The sit carries on when it's back, or ends in 45 s."
>   - Practice's pill reads "Headset lost · reconnecting (45 s)".
>   - Resume is disabled. Stop still works, with its Undo.
> - **When the stream is back,** the chime sounds again, and the sit resumes if the drop is what paused it. A sit you had paused stays paused.
> - **After a minute with no link,** the sit ends as before, with its closing lines and "The headset connection was lost and didn't come back within a minute, so the sit ended."
> - **The recording stays open through the gap,** with `link_lost`, `link_restored` or `link_hold_expired` lines in its metadata. The baseline and the sit's statistics are kept.
> - **Not covered:** a stream that stalls without the Bluetooth socket closing. That is not treated as a drop.
> - **Where:** the rules are in [LinkHold.kt](../../app/src/main/java/com/mordin/samathascope/LinkHold.kt) (tested by `LinkHoldTest`); the retrying is in `MainViewModel`.

**Before the fixes:**

| Snackbar | Info dialog | Settings |
|---|---|---|
| ![Snackbar](shots/13-snackbar.png) | ![Info dialog](shots/16-info-dialog.png) | ![Settings](shots/20-settings.png) |

## The session as an emotional journey

| Moment | How it feels | Note |
|---|---|---|
| Cold launch | Clear, slightly cold | "Not ready yet" with a disabled button; no welcome, no next step beyond one line |
| Connecting | Calm | The folded headset line removes the fiddly part once it works |
| Calibration | **The peak** | The scene comes alive with the countdown |
| First seconds after calibration | **A valley** | Red dot, "Signal contaminated", a warning paragraph and an offer, all at once |
| The sit | Good | The scenes hold attention; the bar sits on them |
| Stop from Practice | **A drop** | The scene resets to its idle text; nothing marks the end |
| Stop from Dashboard | Warm | The closing card is the right ending; it is just in one place only |

## Personas

**Jordan, first-timer**
- Nothing in the app says the headset must be paired in Android settings first.
- "Average Meditation Proxy 15%" and "Signal contaminated" arrive with no hint of what to do.
- "Later" and "Skip" cannot be told apart.

**Sam, screen reader and low vision**
- Unlabelled checkboxes; selection not announced on any choice button or chip.
- The plot and the scenes have no text alternative.
- 12 sp body text throughout; one card below contrast minimum in the light theme.

**Casey, interrupted and one-handed**
- Back loses the sit.
- Stop is a thumb-width from Pause, with no undo.
- Home and return works well.
- Tabs are at the top of the screen; the Practice controls are well placed at the bottom.

## Decisions recorded

- **How a sit ends in Practice:** closing lines over the scene. They appear in the bottom band, in place of the controls.
- **Stop:** pauses at once, with 5 s to undo, on both tabs. Pause leads in the Practice bar, and Reset moved to the scene's corner.
- **Eyes:** one Auto / Open / Closed control. A change during a sit lasts for that sit only.
- **The Practice band:** flush with the scene's edges, with no gaps.
- **Controls over a scene:** they fade 5 s after the last touch during a running sit, and a tap brings them back.
- **The calibration prompt:** shown once, large, in the bottom band; the top pill hides meanwhile.
- **The artefact capture:** chosen before the sit with a remembered switch. It runs straight after the baseline, and the mid-sit offer is gone.
- **The sit card's readings:** the state only ("Now"). The average Meditation Proxy is in Signal details only; the closing lines keep no score.
- **Spelling:** British throughout.
- **Made during the fixes, open to change:**
  - "Scene" is the one word; "game" is gone.
  - Only reading text moved to 14 sp.
  - The plot's newest point sits at the right edge.
  - The not-ready line names the next step and carries its button.
  - dB stays in the Sound settings.
  - The Flame keeps the dark band in the light theme.
- **P3, by your choice:**
  - The closing card counts practice time only.
  - Paused gets a Dashboard headline only; Practice and the sound are unchanged.
  - The notification has Pause/Resume, Stop with its Undo, and a running clock.
  - A dropped headset link holds the sit for 60 s and resumes by itself, with the calibration chime when it drops and again when it returns.
  - Settings has two views, General | Sound.
  - Foundations is in three groups, with no folding.
  - Practice Reset's Undo is in the Reset pill.
- **Made during the P3 fixes, open to change:**
  - The teal values for the colour roles that were unset.
  - The drawn link mark.
  - The debug loop is remembered and starts once its file has loaded.
  - The Headset card stays open after the loop is ticked.
  - Which Foundations cards go in which group.
- **Off-limits:** the artwork of the three scenes. Fixes change only the controls and text over them.
- **Scope:** report only at first. The P1 findings were then fixed on request, the same day, then the P2 findings, then the P3 findings.

## Suggested order when you do fix

1. `/impeccable harden` — ~~Back handling during a session (finding 1)~~ and ~~the reconnect grace (18)~~ done.
2. `/impeccable shape` — ~~the sit's ending in Practice and a guarded Stop (2)~~ done.
3. `/impeccable clarify` — ~~the eyes control (3)~~ and ~~the sit-card vocabulary (6)~~ done.
4. `/impeccable distill` — ~~the floating controls (4) and the post-calibration sit card (8)~~ done.
5. `/impeccable audit` — ~~accessibility semantics, colour and contrast (5)~~ done.
6. `/impeccable onboard` — ~~first run and pairing (7)~~ done.
7. `/impeccable layout` — ~~the metric plot (9)~~ done.
8. `/impeccable polish` — ~~the P3 list~~ done.

## Questions worth answering before the fixes

- What if a sit ended itself, with a bell and the scene settling, instead of a Stop button?
- Does someone who came to sit need the metric explorer on the same screen, or is that a separate review after the sit?
- Half of this product is used with eyes closed. What does it say by sound when it pauses, loses signal or stops?
- After Done, the sit is gone. Is there a place for yesterday's sit?

## What testing changed on the phone

- The app was replaced by the current branch's debug build; settings and data were kept.
- Recording was on, so three debug-loop sessions were recorded. "Last recording" now points at one of them.
- Theme, eyes state, scene and the debug loop were put back as found.
- Checking the fixes installed the new build over the old one, again keeping settings and data. It recorded more debug-loop sits (recording is on), and the phone was put back as found: theme System, Eyes Auto, scene Tower, debug loop on.
- Checking the P2 fixes did the same: new builds over the old, settings and data kept, more debug-loop sits recorded. The phone was put back as found: theme System, Eyes Auto, scene Tower, plot window 5 min, debug loop on, and the new artefact switch off. The headset's pairing and the app's permissions were not touched.
- **Checking the P3 fixes** did the same: new builds over the old, settings and data kept, and more debug-loop sits recorded.
  - Sound settings were reset twice, once per theme, to see the snackbar. Undo brought them back each time, checked against a copy of the saved settings taken first.
  - One sit was ended from the notification shade while testing Stop.
  - For the link-drop test the loop was turned off and Connect retried for three minutes; the headset was not reached, and the test was skipped.
  - The phone was put back as found: theme System, Eyes Auto, scene Tower, plot window 5 min, artefact switch off, debug loop on (now remembered), and the Headset card folded.
  - The headset's pairing and the app's permissions were not touched.
