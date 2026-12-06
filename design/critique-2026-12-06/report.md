# SamathaScope UX critique — 6 December 2026

Method: design review only (detector not applicable, native platform).

The whole app again, after the eighteen fixes of the 5 December critique ([report](../critique-2026-12-05/report.md), commits `9e5fa90`, `80967ad`, `57af7f8`). Review and plan only; nothing in the code was changed. As asked, this pass reads the words hardest, Learn above all.

**Score: 30/40 (Good).** Previous runs: 24/40 on 21 November, 27/40 on 5 December.

**Update, same day:** the two P1 findings are fixed, and then the six P2 findings (3–8) with finding 12 and most of 13; finding 10 was fixed in passing. Then the P3 findings: 9, 11 and the plot windows in 13. Each has a "Fixed" note below, with after-fix screenshots 34–45 for P1, 46–68 for P2 and 69–78 for P3. The score above is from before the fixes. Nothing from this report is still open.

## Summary

The fixes held. A sit now has a beginning, a middle and an end on both tabs, Stop can be undone from anywhere including the shade, and a pause reads from across the room. Nothing the first critique called P1 is still open.

What is left falls into three groups:

1. **One control problem.** Pause and Stop jump up and down during a sit, because a hint line appears and disappears above them. Two of my taps missed.
2. **The words.** The Dashboard and Practice now speak plainly, but Learn, the metric explainer and most helper lines still read like generated documentation: intros that repeat the title, stacked qualifiers, the model's vocabulary, and grammar slips. Three Learn passages describe things the app no longer does.
3. **Small mismatches the fixes left behind.** The clock says 3:07 and the closing line says 2 minutes; the scene controls are already hidden when you arrive on a running scene; the top pills over the scenes are still a grey smudge in the light theme.

## How it was tested

- **Device:** Galaxy S21, 1080 × 2400, font scale 1.0, system dark theme; the light theme through the app's own setting.
- **Build:** the installed debug build of `57af7f8` (installed 5 December, 23:14), unchanged.
- **Signal:** the saved debug loop, no headset.
- **Flows walked:**
  - the idle Dashboard, the plot, the explainer and Signal details
  - a full sit from the Dashboard: calibration on both tabs, the Tower running, the Dashboard during the sit, Pause, Resume, Stop, the pending Undo and the closing card
  - a second sit from the Flame: calibration skipped, Stop, the closing lines over the scene
  - Settings, both views
  - Learn, both views, every card
  - the Practice guide
  - the light theme on the Dashboard, Learn and the idle Tower
- **Also read:** every string in `strings.xml` (all 486 are in use), `LearnTab.kt`, the sit card, the Practice controls and the code behind the claims Learn makes.

### Not covered

- The notification shade, the lock screen and the dropped-link hold. The first two were checked in the last run. The hold still needs the real headset.
- Landscape, large font scale, live TalkBack and the sound, for the same reasons as last time.
- **The walk ended early.** Another app came to the front while I was putting the phone back. My last three taps may have landed in it; they were plain taps near the top of the screen, and nothing was typed. I stopped touching the phone there.

## Scores

| # | Heuristic | Score | Key issue |
|---|-----------|-------|-----------|
| 1 | Visibility of System Status | 3 | Paused headline, notification and signal dot are strong. The clock disagrees with the closing line, and "Paused" and "Session ending" show at once. |
| 2 | Match System / Real World | 3 | The sit card and Practice speak plainly. Learn and the explainer still say "reward proxy", "frontal-state classifier", "median and MAD baselines". |
| 3 | User Control and Freedom | 3 | Undo on Stop, Reset and the sound reset; Back keeps the sit; the capture can be cancelled. |
| 4 | Consistency and Standards | 3 | "Sit" and "session" are mixed; the debug loop has five names; the countdown is "56s" on one tab and "56 s" on the other; metric chips are in a different order in Learn. |
| 5 | Error Prevention | 3 | Stop is guarded. Pause and Stop move under the finger. |
| 6 | Recognition Rather Than Recall | 3 | On arrival at a running scene the controls are already gone, with nothing saying a tap brings them back. |
| 7 | Flexibility and Efficiency | 3 | Notification controls, a remembered loop and capture choice; no session length or ending bell yet. |
| 8 | Aesthetic and Minimalist Design | 3 | The sit card is calm. Learn cards run to 290 words, and the explainer stacks six text styles. |
| 9 | Error Recovery | 3 | Errors name the problem and the fix; the dropped-link hold is in place. |
| 10 | Help and Documentation | 3 | Help is near where it is needed, but three Learn passages are out of date and two contradict the Guide. |
| | **Total** | **30/40** | **Good** |

**Cognitive load: moderate.** Two of eight checklist items fail:

- **Chunking:** eleven metric chips on the Dashboard, thirteen in Learn.
- **Minimal choices:** the plot asks for a window (five buttons in two uneven rows) and a set of lines (eleven chips) at one decision point.

The third failure from last time (the sit card after calibration) is fixed.

**Design specificity: authored in the scenes and the sit, generic in the reading.** The scenes, the sit card's ink wash, the closing lines over the snuffed candle and the Guide's two-column cue table could only be this app. Learn is where the product loses its voice: its cards could be from any EEG app's help pages, and in places from any chatbot's.

## What works

- **The end of a sit, on both tabs.** Stop pauses the scene, Undo drains for 5 s, the candle snuffs and its smoke rises, then "You practised for 1 minute · Settled for about 27 seconds · You came back 1 time · Each return is the practice." The peak and the end are both good now.
- **The sit card during a sit:** a label, the clock, Eyes, one reading, Pause and Stop. Nothing to read that doesn't matter now.
- **The calibration band.** One large instruction, the countdown and Skip in one line, the two halves visible in the progress bar.
- **The paused headline.** "Paused" in large teal over a dimmed clock reads at arm's length.
- **The Guide's cue table.** Cue on the left, meaning on the right, each meaning led by its category ("Restlessness:", "Sinking:", "A return:"). This is the model for the rest of the copy.

| Calibrating | The sit | The end, Practice |
|---|---|---|
| ![Calibrating on the Dashboard](shots/05-calibrating-dashboard.png) | ![Dashboard during the sit](shots/09-dashboard-running.png) | ![Closing lines over the candle](shots/16-flame-closing.png) |

## Findings

Severity: **P1** fix before release, **P2** fix in the next pass, **P3** polish. There are no P0 findings.

### P1

#### 1. Pause and Stop move under the finger

- **What I saw:** During a sit on the debug loop, the reading flips between "Signal contaminated" and other states every few seconds. When it is contaminated, the line "Soften the face and jaw, and check the headset sits snugly." appears above the buttons and pushes Pause and Stop down by 35 dp (from y 1037 to 1142 px in the accessibility tree); when it clears they jump back up. Two of my taps on Stop landed on empty card instead.
- **Also moving the buttons:** the "Calibration ended before it collected enough data…" note, the drowsy-baseline note with its two buttons, and the artefact capture's lines.
- **Why it matters:** These are the two controls a meditator reaches for with half-open eyes. A tap that misses Stop is a sit that doesn't end; with a real headset contamination comes and goes all the time.
- **Where:** [`SitCard`](../../app/src/main/java/com/mordin/samathascope/DashboardTab.kt#L605): the hint is added only while contaminated.
- **Fix:** Give the reading a fixed slot. "Now · Settled" on one line, and under it one line that is always present: the contaminated hint when there is one, blank otherwise. Move the provisional and drowsy notes below the buttons, or into that same slot. The buttons then never move during a sit.
- **Command:** `/impeccable layout`

| Reading: Sinking | Reading: contaminated (paused, so the headline adds height too) |
|---|---|
| ![Buttons higher](shots/09-dashboard-running.png) | ![Hint line above the buttons](shots/11-paused-contaminated.png) |

> **Fixed.** Pause and Stop now hold still within each phase of a sit.
> - **Every line above them keeps one height.** Each sits in a slot as tall as the tallest thing it may show (`ReservedSlot` in [UiComponents.kt](../../app/src/main/java/com/mordin/samathascope/UiComponents.kt)):
>   - the line over the clock: "Practising", or a large "Paused" or "Headset lost"
>   - the reading under the clock
>   - the Eyes line
>   - while calibrating, the countdown and the instruction; the bar now stays, frozen, through a pause
> - **The reading is one phrase under the clock,** "Now · Settled". The line under it holds the hint ("Soften face and jaw · check the headset's fit") or nothing.
> - **While paused, the reading goes.** The space says why when the pause wasn't by hand: "Another app played sound", or "Reconnecting · the sit ends in 45 s" over "Switch the headset back on if it went off." This also fixes three points of finding 13.
> - **The notes sit below the buttons:** the drowsy baseline with Recalibrate and Keep, and the short calibration. The artefact capture was already there.
> - **Undo comes up where Stop was,** also while calibrating: Skip calibration's place is kept while a stop is pending.
> - **On the phone, with the debug loop:**
>   - **Calibrating:** Pause stayed at y 1205 px for the whole 60 s, through every instruction, a pause and a resume.
>   - **Sitting:** it was at y 1163 px at every read for the rest of the sit, about five minutes. It was read every 3 s for 90 s, then after each action. The reads covered Sinking, Settled and Signal contaminated with its hint (each several times), Pause and Resume, Eyes Open and back, and the light theme.
>   - **Stop, then Undo:** tapped in the same spot, Undo kept the sit going.
>   - **The one move left:** 42 px (16 dp) at the chime that ends calibration, as decided.
> - **Tests:**
>   - `SitCardLayoutTest` checks that Pause and Stop keep their exact bounds through each of these changes, at 100 % and 150 % text, and that Undo takes Stop's place.
>   - It also covers the link hold and the audio-focus pause, which the phone can't cause.
>   - It is written and compiled, but not run: a connected run uninstalls the app and its data.
>
> | Calibrating | Paused while calibrating | Stop pressed while calibrating |
> |---|---|---|
> | ![Calibrating](shots/34-fixed-calibrating.png) | ![Paused, bar frozen, countdown dimmed](shots/35-fixed-calibrating-paused.png) | ![Undo where Stop was](shots/36-fixed-undo-where-stop-was.png) |
>
> | Settled | Contaminated: the hint takes its own line | Paused: the reading goes |
> |---|---|---|
> | ![Now · Settled](shots/37-fixed-sit-settled.png) | ![Hint under the reading](shots/38-fixed-sit-contaminated.png) | ![Paused over the dimmed clock](shots/39-fixed-sit-paused.png) |
>
> The light theme: ![Contaminated, light](shots/40-fixed-light-contaminated.png)

#### 2. Learn and the Guide say things the app no longer does

Help that is wrong teaches the user not to trust the app, and this app asks to be trusted about what their mind is doing. Each claim was checked against the code.

| Where | What it says | What is true |
|---|---|---|
| Learn → How the Practice scenes respond | Blossom's "speed is set in Settings" | That setting was removed ([SettingsStores.kt](../../app/src/main/java/com/mordin/samathascope/SettingsStores.kt#L276)). |
| Learn → How the Practice scenes respond | "only a few top stones can still fall" | One: `LIVE_STONES = 1` ([TowerGame.kt](../../app/src/main/java/com/mordin/samathascope/practice/tower/TowerGame.kt#L325)). The Guide says "only the top stone", which is right. |
| Learn → Frontal-state feedback proxy | "Dashboard audio uses the source chosen in the Session card" | There is no Session card. It is Settings → General → Session, and it drives the scenes as well as the sound. |
| Metric explainer | "Eligible as a dashboard audio feedback source." | Same: it drives the scenes too. |
| Learn → Brain rhythms | "the old ratios (θ/α, θ/β, α/β) are kept only as recorded diagnostics" | True, but it describes the app's history. A reader never saw the old ratios. |
| Guide, top card, during a sit | "Start a session to bring the scene to life." | A sit is already running ([shot 06](shots/06-guide-while-calibrating.png)). |
| Learn and Guide, on what a scene is measured against | Learn: "against your own last three minutes". Guide: "against the calibration baseline and your current session". | Both are partly right: the source is scored against the baseline, and the scene scales it against the last 180 s. Say it once, the same way. |

- **Fix:** Correct each line as part of the Learn rewrite (finding 4). Add a check to the docs list: when a setting or rule changes, search Learn and the Guide for it.
- **Command:** `/impeccable clarify`

| The scenes card | The feedback card |
|---|---|
| ![Blossom speed "set in Settings"](shots/25-learn-scenes-card.png) | !["Session card"](shots/26-learn-frontal-proxy.png) |

> **Fixed.** The cards with wrong claims now carry their Appendix A text. The rest of Learn waits for finding 4.
> - **How the scenes respond** (was "How the Practice scenes respond"):
>   - It keeps only the shared rules: the disturbed signal and sinking, as two points, then "What each scene shows is in the Guide on the Practice tab."
>   - The Blossom setting and "a few top stones" went with the per-scene detail.
>   - So did a claim this report missed: the fern "zooms at one slow, steady pace… its shape never changes". In fact its leaflets now grow broader or narrower with your state.
> - **How the feedback is scored** (was "Frontal-state feedback proxy"):
>   - It says the source chosen in Settings drives both the sound and the scenes.
>   - It says "in Settings" without naming the section, since finding 6 renames Session.
> - **Brain rhythms:** the five bands as a list. The old-ratios sentence is gone.
> - **The Guide's top card:** "Each scene follows your feedback source. Pick one above to sit with it."
> - **The metric explainer:** "Can drive the sound and scenes" or "Plot only".
> - **What a scene is measured against:**
>   - Learn says "scaled against your last three minutes" (the last 180 clean windows, in [NeuroSignal.kt](../../app/src/main/java/com/mordin/samathascope/practice/NeuroSignal.kt)).
>   - The Guide no longer gives a second account.
> - **Keeping it true:**
>   - [docs/README.md](../../docs/README.md) now asks for a search of Learn and the Guide whenever a setting or rule changes.
>   - `HelpTextTest` fails if any of these claims comes back.
>
> | Guide, during a sit | How the scenes respond | Brain rhythms |
> |---|---|---|
> | ![Guide top card](shots/41-fixed-guide-top-card.png) | ![Scenes card](shots/42-fixed-learn-scenes.png) | ![Bands as a list](shots/43-fixed-learn-bands.png) |
>
> | How the feedback is scored | The metric explainer |
> |---|---|
> | ![Feedback card](shots/44-fixed-learn-feedback.png) | !["Can drive the sound and scenes"](shots/45-fixed-metric-line.png) |

### P2

#### 3. The clock and the closing line disagree

- **What I saw:** The sit card's clock read 3:07 when I pressed Stop; the closing card said "You practised for 2 minutes". The clock counts from Start, including the 60 s calibration (and the 42 s capture when it runs). The closing line counts practice only, as decided last time.
- **Why it matters:** It is the last number of the sit and it looks like a bug. "I sat for three minutes; why does it say two?"
- **Where:** the clock is `sessionElapsedSec` on both tabs ([DashboardTab.kt](../../app/src/main/java/com/mordin/samathascope/DashboardTab.kt#L474), [PracticeTab.kt](../../app/src/main/java/com/mordin/samathascope/practice/PracticeTab.kt#L739)); the closing line is `sessionElapsedSec − practiceStartElapsedSec`.
- **Fix (your decision):** Start the clock at 0:00 when practice begins. Calibration and the capture already show their own countdowns, so the clock only needs to exist once practice does. The paused clock, the notification's chronometer and the Practice pill follow the same count.
- **Command:** `/impeccable clarify`

| Stop pressed at 3:07 | "You practised for 2 minutes" |
|---|---|
| ![Clock at 3:07](shots/12-stop-pending-dashboard.png) | ![Closing card](shots/13-closing-dashboard.png) |

> **Fixed.** The clock counts practice: it starts at 0:00 with the first scored window. The closing line reads the same count (`practiceElapsedSec` in [UiState.kt](../../app/src/main/java/com/mordin/samathascope/UiState.kt)), so the two can't disagree.
> - **Calibration** keeps its own countdown, "Calibrating · 56 s", now written the same way on both tabs.
> - **The artefact capture** reads "Artefact capture" over its own countdown: the time left in all seven tasks. Its task box under the buttons no longer repeats the heading.
> - **Then "Practising", from 0:00.**
> - **The notification** shows "Calibrating" or "Artefact capture" over a countdown, then "Practising" counting up from 0:00. Paused reads "Paused · 1:59" from the practice clock, or just "Paused" before practice.
> - **Practice's top pill** shows nothing until practice begins, except Paused or Headset lost; then the practice clock.
> - **On the phone, one sit with the capture ticked:**
>   - "Calibrating · 56 s", then "Artefact capture" counting down: 0:29 at task 3 of 7 with 5 s left.
>   - "Practising 0:02" at the first read after the capture. Pause and Stop kept their bounds through the switch.
>   - Stopped at 2:06: "You practised for 2 minutes".
>   - The notification read "Calibrating 00:41", "Artefact capture 00:09", "Practising 00:58" (the card said 0:58 at the same moment), and "Paused · 1:59".
>   - A second sit, stopped during the capture, had no practice time and showed no closing card, as before.
> - **Tests:**
>   - `PracticeClockTest` covers the practice count (null until scored, never negative) and the capture's time left.
>   - `SitCardLayoutTest` gains the capture: the countdown, then 0:00 when practice starts, with Pause and Stop holding still throughout, at 100 % and 150 % text.
>
> | Calibrating, notification | Practice while calibrating: no pill | The capture (light) | Capture, notification |
> |---|---|---|---|
> | ![Calibrating 00:40](shots/49-fixed-notice-calibrating.png) | ![No pill, no Reset](shots/50-fixed-practice-calibrating.png) | ![Artefact capture over its countdown](shots/51-fixed-light-capture.png) | ![Artefact capture 00:08](shots/52-fixed-notice-capture.png) |
>
> | Practising | Practising, notification | Paused, notification | The end |
> |---|---|---|---|
> | ![Practising 0:38](shots/53-fixed-practising.png) | ![Practising 00:58](shots/54-fixed-notice-practising.png) | ![Paused · 1:59](shots/55-fixed-notice-paused.png) | ![You practised for 2 minutes](shots/56-fixed-closing-2-minutes.png) |

#### 4. Learn reads like generated documentation

This is the largest finding. The same patterns recur across the twelve Foundations cards, the four Metrics cards and the thirteen metric entries:

- **An intro that repeats the title.**
  - "Deep dive: choose a metric" over "Choose any metric to see the formula and practical interpretation used by the live model for educational transparency."
  - "Sources" over "The app includes short offline summaries and optional links for deeper reading."
  - "EEG model assumptions" opening with "All computed metrics share a common set of constraints:".
- **Filler words and phrases that carry no meaning:**
  - "perfectly normal and expected behaviour"
  - "simply", twice in one card
  - "It is intentionally conservative"
  - "for educational transparency"
  - "practical interpretation"
  - "real physics"
  - "to achieve the meditation state"
- **The model's words where the reader's would do:**
  - "a default reward proxy"
  - "a personalised frontal-state classifier built from 5-second raw EEG windows"
  - "personal median and MAD baselines"
  - "log powers"
  - "geometric mean"
  - "z-score"
  - "Quality Confidence" mid-sentence as if it were a word
- **Grammar slips:**
  - "A default reward proxy for relaxed, alert, clean state" (no article)
  - "using open-eyed calibration baseline"
  - "personalised settings and calibration session conducted under the same conditions"
  - "give you a hint where the locus of your attention might be"
  - "the process when your attention slips off"
  - "like a light rain on a tent"
- **A doubled frame on every metric.** "What usually raises it:" is followed by "It rises when…". On screen this reads "What usually raises it: It rises when settledness, alertness, and signal quality all stay strong together." This happens 13 times. For eSense it reads "What usually raises it: This value comes from NeuroSky's proprietary eSense pipeline."
- **Walls of text.**
  - "Reward the return" runs to 290 words in four paragraphs.
  - "How the Practice scenes respond" runs to 190 words.
  - "Optional artefact capture" is one 130-word paragraph.
  - The bullet lists are "•" characters inside one text block, with a blank line between items, so they read as separate paragraphs and TalkBack hears no list.
- **Said twice, or two ways:**
  - "Interpretation limits" is both a Foundations card and the sub-heading inside every metric card, with different content.
  - "Return is the practice" (Guide), "Reward the return" (Learn) and "Each return is the practice" (closing lines) say one thing in three places, which is fine. They should agree on the noun, though.
  - The scenes card repeats most of the Guide.
- **Small typography.** Em dashes appear in two sutta lines and the fern guide, where the rest of the app uses colons and semicolons. Values mix "−35 dB" and "-35 dB".

**Fix:** Rewrite Learn, the metric glossary and the Guide to one standard:

- one idea per sentence
- the reader's words first, then the model's term in brackets once
- no intro that restates the title
- real lists
- each card about half its current length

[Appendix A](#appendix-a-learn-rewritten) has the proposed text for every card and metric. Fold in the corrections from finding 2.

**Command:** `/impeccable clarify`

| Metrics: the intro | A metric card | Assumptions |
|---|---|---|
| ![Deep dive intro](shots/20-learn-metrics.png) | ![Meditation Proxy card](shots/21-learn-mp-card.png) | ![EEG model assumptions](shots/22-learn-assumptions.png) |

| Reward the return | Key terms | Calibration and capture |
|---|---|---|
| ![290-word card](shots/23-learn-reward.png) | ![Key terms](shots/24-learn-key-terms.png) | ![Calibration and capture cards](shots/27-learn-calibration-artefact.png) |

> **Fixed.** Learn, the metric glossary and the Guide carry the Appendix A text, with the changes listed here.
> - **Real lists.** A Learn body splits on blank lines, and paragraphs that start with "•" become one list ([`LearnList`](../../app/src/main/java/com/mordin/samathascope/LearnTab.kt)):
>   - a drawn dot, and list semantics, so TalkBack hears "list, 5 items"
>   - the lead-in before the colon in semibold, but only when every item has one, so "What the readings assume" stays plain
> - **The metric card** is one component on the Dashboard and in Learn ([`MetricExplainer`](../../app/src/main/java/com/mordin/samathascope/UiComponents.kt)). In order:
>   1. name, abbreviation and a small outlined tag
>   2. the meaning
>   3. "Rises with: …"; for Alertness "Falls with: …"; for the eSense scores and Live signal "Source: …"
>   4. in Learn, the longer meaning
>   5. the formula and its terms
>   6. in Learn, "Limits: …"
> - **The tag** reads "Feedback source" or "Plot only" (your decision). Appendix A's "Drives the sound and scenes" became the line under the dropdown in Settings.
> - **Formulas** use the names as shown: "QC = 1 − Artefact score", "… × Quality confidence".
> - **The two sutta lines were checked against their pages** before they shipped, and both changed:
>   - **AN 11.2 (Ṭhānissaro's "An Act of Will"):** "No act of will is needed: virtue leads to freedom from remorse, then joy, rapture, calm, ease and concentration, and on to release." Appendix A started the chain at gladness and ended it at stillness; the sutta runs from virtue to release.
>   - **AN 4.41:** "Four ways to develop concentration; one is knowing feelings, perceptions and thoughts as they arise, stay and pass." Appendix A named thoughts only.
> - **The link labels are shorter,** such as "With Each and Every Breath, Ṭhānissaro Bhikkhu (dhammatalks.org)".
> - **The score card** says "Settings → Feedback", after the rename in finding 12.
> - **The Guide:**
>   - "leaflets" throughout the fern, as in "Leaflets stirring in the wind", whose line reads "Restlessness: the leaflets go still as you settle."
>   - the Tower's three mists named apart
>   - the new "Return is the practice" line
>   - the Flame's unlit line says "No sit running"
> - **Typography:** no string has an em dash, and dB values use a true minus ("−35 dB").
> - **On the phone:** both Learn views, every card, read through. Checked closely:
>   - the Meditation Proxy card (tag, "Rises with", formula, "Limits")
>   - eSense Meditation's "Source" line
>   - Key terms and the texts as lists
>   - Sources, each link with its line
>   - the Guide in the light theme
> - **Tests:**
>   - `HelpTextTest` now also fails if anything a person reads says any of these: "session", "simply", "perfectly normal", "for educational transparency", "deep dive", "pinna", "replay", "saved EEG", "this repo", or has an em dash.
>   - `MetricGlossaryTest` fails if:
>     - a "Rises with" clause starts upper case or ends with a full stop
>     - "What usually raises it" comes back
>     - a name isn't in sentence case
>     - a formula uses an old name
>   - `LearnBlocksTest` checks the list splitting, and that no Learn body leaves a bullet inside a paragraph.
>
> | A metric card | eSense: "Source" | Key terms |
> |---|---|---|
> | ![Meditation Proxy card](shots/59-fixed-learn-mp-card.png) | ![eSense Meditation card](shots/60-fixed-learn-esense.png) | ![Key terms as a list](shots/61-fixed-learn-key-terms.png) |
>
> | From the early texts | Sources | Metrics, light |
> |---|---|---|
> | ![The texts as a list](shots/62-fixed-learn-texts.png) | ![Each source says what it is](shots/63-fixed-learn-sources.png) | ![Choose a metric](shots/67-fixed-light-learn-metrics.png) |

#### 5. Short status and helper lines are written as prose

You asked for this: short information should be one line in the interface, with grammar cut where it adds nothing. Most helper lines are two sentences where one fragment would do, and many wrap to a second line on a phone:

- "Open while the app is on screen, closed when it isn't." wraps its last word ("isn't.") onto a line of its own.
- "Saved EEG is looping. You can start the session without the headset." says what the Headset card below already says.
- "Tap a name to show or hide its line. Hold a name to read what it means below. Drag the plot to look back in time." is three sentences for three gestures.
- "Start a session to bring the scene to life. Practice sessions use the eyes-open baseline." is three lines in a pill over the art, above a Start button that already says the first sentence.

**Proposed house style for short lines.** It applies to status lines, helper lines under controls, pills and the Headset card. Learn and the ⓘ dialogs keep full sentences.

- One line at phone width (about 45 characters at 14 sp), as a fragment.
- Two facts are joined by " · ", which the app already uses ("Calibrating · 56 s", "Paused · 1:21").
- No closing full stop. Keep the full stop where the line is a whole sentence of advice or an error.
- Lead with the state, then the consequence or the action ("Signal stalled · wait for it to recover").

[Appendix B](#appendix-b-short-lines-rewritten) lists every short line with a proposed one-liner (about 60 strings).

**Command:** `/impeccable clarify`

| Ready, with the debug loop | Idle Flame |
|---|---|
| ![Two-sentence ready line](shots/01-ready-debug.png) | ![Three-line pill over the art](shots/14-flame-idle.png) |

> **Fixed.** Every row of Appendix B is in, written to the house style.
> - **Some lines differ from Appendix B,** for one of three reasons:
>   - the line still ran past 45 characters
>   - it met a name from finding 6
>   - it lives in an ⓘ dialog, which keeps whole sentences
>
>   They are listed under [Lines changed from Appendix B](#lines-changed-from-appendix-b).
> - **Every short line fits one line.** The longest is 45 characters: "Soften face and jaw · check the headset's fit".
> - **Kept longer on purpose:**
>   - the plot hint, at 49 characters; it fits one line on the phone at its small size
>   - the short-calibration and drowsy notes below the buttons, which are advice
>   - the wrong-rate error
> - **On the phone:** the ready line, the Eyes lines, the artefact switch, the Headset card and the plot hint each sat on one line, in both themes.
> - **Tests:** `ShortLinesTest` checks 67 short lines, with their placeholders filled. Each must:
>   - fit in 45 characters, on one line
>   - have no closing full stop
>   - not join two sentences with a full stop
>
> | Ready, with the debug loop |
> |---|
> | ![Debug loop · no headset needed](shots/46-fixed-dashboard-idle.png) |

#### 6. One thing, many names

A short glossary, applied everywhere a person reads:

| Thing | Names in use now | Proposed |
|---|---|---|
| A meditation from Start to Done | sit, session, "Practice sessions", "Meditation session" (notification channel) | **sit** (your decision); "session" only in exported files and data names |
| The developer loop | "Saved EEG is looping", "Looped debug", "Debug raw replay", "Saved debug loop", "Debug replay active", "replay" | **debug loop** |
| The live headset stream | "Live signal" (a section title, a stream state and a glossary entry), "live stream", "Bluetooth link" | **live signal** for the stream; **link** for Bluetooth |
| What drives the sound and scenes | feedback source, "the value", "reward", "Session feedback source", "the live reward" | **feedback source** in Settings; **the feedback** in prose |
| Metric names | Title Case on chips ("Frontal Tension", "Quality Confidence") next to sentence case ("Total artefact score", "Poor contact") | Sentence case throughout ("Frontal tension", "Quality confidence"), as the rest of the app |
| The calibration countdown | "Calibrating: 56s" (Dashboard), "Calibrating · 56 s" (Practice) | "Calibrating · 56 s" |

- **Why it matters:** Each extra name is a small doubt: is "the session" the same thing as "the sit"?
- **Command:** `/impeccable clarify`

> **Fixed.** One name per thing, everywhere a person reads.
> - **Sit.** No string a person reads says "session"; it stays in exported files and in the code. On screen:
>   - "Start" on both tabs
>   - "Sit ending" while a stop is pending
>   - "Share last sit", and the share sheet's "Share a SamathaScope sit"
>   - the notification channel "Sits in progress", with the same channel id, so Android keeps your notification settings
> - **Debug loop.** It names the Headset card's line, the Settings section and its checkbox ("Use the debug loop"). Its states read "Debug loop playing", "Loop saved · 60 s" and "Debug loop on · untick it to use the headset".
> - **Live signal** for the stream; "Linked" for the Bluetooth link ("Linked · waiting for signal").
> - **Feedback source** in Settings (Feedback › Feedback source) and on the explainer's tag; "the feedback" in prose.
> - **Metric names in sentence case:** "Frontal tension", "Quality confidence", "Artefact score", "Mind wandering". This holds on the chips, in Signal details, in Learn and in the formulas. Meditation Proxy and the eSense names keep their capitals (your decision).
> - **"Calibrating · 56 s"** on both tabs.
> - **Tests:**
>   - `HelpTextTest` fails on "session", "replay" or "saved EEG" in anything a person reads.
>   - `MetricGlossaryTest` fails on a Title Case name.
>
> | Settings: Feedback | Settings: the debug loop |
> |---|---|
> | ![Feedback › Feedback source](shots/64-fixed-settings-feedback.png) | ![Debug loop, with the reason under Capture](shots/65-fixed-settings-debug-loop.png) |

#### 7. Arriving on a running scene, the controls are already gone

- **What I saw:** After calibration ended on the Guide, I tapped Tower. The scene showed no clock, no Pause or Stop, and no hint that a tap brings them back. The 5 s fade had started when calibration ended, and the tap on the scene chip didn't count as a touch.
- **Why it matters:** Someone who opens Practice mid-sit for the first time sees no way to stop.
- **Where:** the fade timer in [`PracticeTab`](../../app/src/main/java/com/mordin/samathascope/practice/PracticeTab.kt#L165) restarts on touches to the scene, not on a change of scene or tab.
- **Fix:** Restart the fade when the scene or tab changes, so the controls are always there on arrival. Once per install, show "Tap to show the controls" in the band the first time it fades.
- **Command:** `/impeccable onboard`

| Arriving on the Tower mid-sit | After a tap |
|---|---|
| ![No controls](shots/07-tower-arrival-no-controls.png) | ![Controls back](shots/08-tower-controls.png) |

> **Fixed.**
> - **A change of scene counts as a touch.** Arriving on a scene mid-sit, the clock, Reset scene, Pause and Stop are there, and the 5 s fade starts afresh. A change of tab already did this, because the tab is composed anew.
> - **The first fade ever** shows "Tap to show the controls" where the band was, for 4 s, then never again on this install.
>   - The flag is `practice_fade_hint_seen`. It is set as the hint shows, so leaving mid-hint doesn't bring it back.
>   - The hint doesn't show on the Guide. Nor does it show with TalkBack, where the controls never fade.
> - **On the phone:** past calibration on the Guide, I tapped Tower.
>   - The controls and the practice clock (1:15) were there.
>   - About 6 s later they had faded and the hint was showing, and the flag was saved.
>   - After a tap and a second fade, there was no hint.
> - **Tests:** `PracticeControlsFadeTest` drives the clock by hand. It is instrumented, so it is compiled but not run.
>   - The controls fade, come back on a change of scene, and the fade restarts.
>   - The hint shows on the first fade and not on the second.
>
> | Arriving on the Tower mid-sit | The first fade |
> |---|---|
> | ![Controls and the practice clock](shots/57-fixed-tower-arrival.png) | ![Tap to show the controls](shots/58-fixed-tower-hint.png) |

#### 8. The metric explainer and Signal details read as a dump

- **The explainer** stacks six text blocks in four styles: name, meaning, the doubled "What usually raises it: It rises when…", the source line at 12 sp, the formula in mono, and the terms. On the Dashboard it sits under eleven chips.
- **Signal details, idle:**
  - Every reading is "—", but "eSense Attention: 50 eSense Meditation: 50" shows values (the vendor's idle defaults) with no separator between them.
  - The sixteen bars show Material's end-stop dot at the far right even when empty, which reads as a marker at 100.
  - The bars sit tight under their labels.
- **The chip order differs.** The Dashboard lists Meditation Proxy, Settledness, Control, Alertness, Drift…; Learn lists Drift, Mind Wandering, Sinking, Settledness….
- **Fix:**
  - Explainer: meaning, then "Rises with: …", then the formula with its terms. Make "Drives the sound and scenes" a small tag beside the name rather than a sentence.
  - Signal details: show "—" for eSense until a sit scores, and turn off the progress bars' stop indicator.
  - Put the chips in one order everywhere: the model's order, which is the feedback first, then its parts, then quality, then the vendor's.
- **Command:** `/impeccable distill`

| The explainer | Signal details, idle |
|---|---|
| ![Doubled frame](shots/03-explainer-doubled.png) | ![Dashes and a 50/50](shots/04-signal-details-idle.png) |

> **Fixed.**
> - **The explainer** is a row, then two or three lines:
>   - the row: the colour dot, "Alertness (A)" and the outlined tag
>   - the meaning
>   - "Falls with: sinking, and nothing else"
>   - the formula
>
>   The Dashboard shows this short card. Learn adds the longer meaning and the limits (finding 4).
> - **One metric order everywhere,** the model's:
>   1. Meditation Proxy, then its parts: Settledness, Control, Alertness
>   2. the drift split: Drift, Mind wandering, Sinking
>   3. the signal's quality: Frontal tension, Artefact score, Quality confidence
>   4. the vendor's scores: eSense Meditation, eSense Attention
>   5. Live signal
>
>   The Dashboard's chips are the same list without Quality confidence and Live signal (`MetricGlossary.order`, checked by `MetricGlossaryTest`).
> - **Signal details:**
>   - eSense Attention and eSense Meditation are two rows that read "—" until a sit scores.
>   - The bars have no end dot and sit 4 dp under their labels.
>   - The waiting badge is one line: "Readings appear once a sit is scored".
>
> | The explainer | Signal details, idle |
> |---|---|
> | ![Alertness (A), Feedback source, Falls with](shots/47-fixed-explainer-alertness.png) | ![Dashes, no end dots](shots/48-fixed-signal-details.png) |

### P3

#### 9. Light theme: the top pills over the scenes are a grey smudge

The bottom band got paper in the light theme last time, but the clock pill, the status pill and Reset still use a fixed black scrim at 45 % ([`ScenePill`](../../app/src/main/java/com/mordin/samathascope/practice/PracticeTab.kt#L487)). On the pale Tower that is a dark grey blot with white text. **Fix:** in the light theme give the pills the band's paper and dark text (the Flame keeps the dark pills, as its band does).

![Grey pills on the light Tower](shots/31-light-tower-idle.png)

> **Fixed,** as you decided: in the light theme, the pills over the Tower and Fern take the band's paper, with dark text and a hairline edge.
> - **Which pills:** the practice clock and the other status lines, Reset scene and its Undo, Connect the headset ›, and the one-time "Tap to show the controls".
> - **The style:** one `scenePillStyle` in [PracticeTab.kt](../../app/src/main/java/com/mordin/samathascope/practice/PracticeTab.kt).
>   - The fill is the background at 0.82, the same paper as the band, from a shared constant.
>   - The text is `onSurface`.
>   - The hairline is `outline` at 0.5. On the phone that held the pill's shape on the palest sky of the Tower, so it needed no tuning.
> - **The Flame keeps its dark pills,** as its band does.
>
> | Tower, in a sit | Tower, idle | Fern | Flame |
> |---|---|---|---|
> | ![Paper pills on the Tower](shots/73-fixed-light-tower-pills.png) | ![Status pill on the idle Tower](shots/74-fixed-light-tower-idle.png) | ![Paper pills on the Fern](shots/75-fixed-light-fern.png) | ![Dark pills on the Flame](shots/76-fixed-light-flame.png) |

#### 10. A wrapping link squeezes its mark to a sliver

"With Each and Every Breath (modern practical guide)" wraps to two lines and the drawn "opens in browser" mark beside it shrinks to a vertical bar. The mark has no minimum width inside the `TextButton` row ([`LearnCard`](../../app/src/main/java/com/mordin/samathascope/LearnTab.kt#L241)). **Fix:** give the mark a fixed size that the row cannot shrink, and shorten the label (Appendix A).

![Squashed mark](shots/29-link-mark-squashed.png)

> **Fixed in passing,** with the Sources rewrite in finding 4. A long label now wraps beside the mark, which keeps its 12 dp ([`LearnCard`](../../app/src/main/java/com/mordin/samathascope/LearnTab.kt)). The label is shorter too, and under it a line says what the source is. See shot 63 under finding 4.

#### 11. "Paused" and "Session ending" at the same time

While a stop can be undone, the Dashboard's label reads "Paused" and the row under it "Session ending"; Practice shows a "Paused" pill over the "Session ending" band. **Fix:** while a stop is pending, the label reads "Ending" (or nothing), so the card says one thing.

| Dashboard | Practice |
|---|---|
| ![Paused and Session ending](shots/12-stop-pending-dashboard.png) | ![Paused pill over the band](shots/15-flame-stop-pending.png) |

> **Fixed,** as you decided: while a stop can be undone, "Sit ending" and Undo are the only message.
> - **Dashboard,** in [DashboardTab.kt](../../app/src/main/java/com/mordin/samathascope/DashboardTab.kt):
>   - The line over the clock is empty; it no longer reads "Paused".
>   - The clock stays, dimmed.
>   - The reading slot is empty too, so no pause reason shows.
>   - Every slot keeps its height, so Undo still comes up where Stop was.
> - **Its twin during calibration,** found while planning (shot 36): the instruction "…close your eyes in 8…" still showed over "Sit ending". The instruction line is now empty and the countdown dims as the clock does.
> - **Practice:** no top pill and no Reset scene until Undo or the end of the sit. The notification already said "Sit ending" first.
> - **Tests:**
>   - `SitCardLayoutTest` checks every pending stop, both mid-sit and in calibration: no "Paused", no reading and no instruction.
>   - `PracticeControlsFadeTest` checks that the pill and Reset scene go.
>
> | Calibrating | Practising | Flame |
> |---|---|---|
> | ![Dimmed countdown, Sit ending](shots/70-fixed-calibrating-sit-ending.png) | ![Dimmed clock, Sit ending](shots/71-fixed-sit-ending.png) | ![Only the band speaks](shots/72-fixed-flame-sit-ending.png) |

#### 12. Settings labels that repeat or don't scale

- **Repeated words:**
  - "Session" (heading) over "Session feedback source" (label).
  - "How the sound follows you" (panel) over "How closely it follows you" (group).
  - "Sound" as the label of the drop kind, inside the Sound view.
- **Not a scale:**
  - "Quickly / Gently / Slowly" mixes a speed with a manner.
  - The ⓘ text explains Quickly and Slowly but not Gently, the default.
- **Odd order:** "When it fades" runs Late → Early, left to right.
- **Long checkbox labels:**
  - "Record raw data and feature values locally"
  - "Enable optional mains notch (50/60 Hz, auto-detected)"
  - "Enable audio feedback"
- **A disabled button with no reason:** "Capture 60s from live signal" is disabled while the loop plays, and nothing says why.
- **Developer text talks about the repository:** "bundled in this repo for fresh debug installs".
- **Fix:** Appendix B, plus Quickly / Steadily / Slowly, Early → Late, and one line under the disabled capture ("Turn off the loop to capture").
- **Command:** `/impeccable clarify`

| General | Sound character | How it follows you |
|---|---|---|
| ![General](shots/17-settings-general.png) | ![Drops: Sound](shots/18-settings-sound-character.png) | ![Two near-identical titles](shots/19-settings-sound-follows.png) |

> **Fixed,** with P2's words, as you decided.
> - **Feedback › Feedback source,** with "Drives the sound and scenes" under the dropdown.
> - **How the sound follows you › Response:** Quickly / Steadily / Slowly, with Steadily the default. The ⓘ explains all three.
> - **The drop kind's label** is "Kind".
> - **"When it fades" runs Early → Late.**
>   - The slider shows the stored curve mirrored. The stored value keeps its meaning, so saved settings are unchanged.
>   - On the phone, dragging towards Early raised the stored `soundscape_bed_curve` from 1.3 to 2.3. A larger value fades earlier (`bedLevelDb` in [SoundscapeEngine.kt](../../app/src/main/java/com/mordin/samathascope/SoundscapeEngine.kt)).
> - **The checkboxes:** "Record each sit on this phone", "Mains hum filter (50/60 Hz)", "Sound during sits".
> - **The disabled capture button** has the line "Turn off the loop to capture" under it.
> - **The storage hint** says "kept with debug builds".
> - **The Sound ⓘ texts are whole sentences,** as the house style asks of the ⓘ dialogs.
> - **Tests:** `SettingsFormatTest` checks that the slider's left end is Early, and the true minus. `UserSettingsStoreTest` round-trips the hint flag from finding 7.
> - **Noticed on the phone:** the Movement choice "Steady" sits in the same view as the response "Steadily". They are different settings, but they sound alike. *Fixed with P3: Movement reads Waves · Wind · **Still**. The stored value is unchanged. Shot 77.*
>
> | General | How the sound follows you |
> |---|---|
> | ![Feedback › Feedback source](shots/64-fixed-settings-feedback.png) | ![Early → Late, Steadily](shots/66-fixed-settings-follows.png) |

#### 13. Smaller things

- **The one reading during a sit is the smallest text on the card.** "Now" sits at the far left and "Settled" at the far right, both 12–14 sp, like a settings row. "Now · Settled" as one phrase under the clock would read as the card's second line. This goes with finding 1. *Fixed with finding 1.*
- **While paused, the reading and its hint stay.** "Now: Signal contaminated · Soften the face and jaw…" shows under a paused clock, where no feedback is being given. Hide the reading while paused. *Fixed with finding 1.*
- **The audio-focus pause note is in the error colour.** Another app playing audio is not an error; use the normal helper colour. *Fixed with finding 1: it now reads "Another app played sound", under the clock, in the helper colour.*
- **The plot windows wrap three and two,** with the last row's buttons wider than the first's. Five compact buttons fit one row at 360 dp.
- **Practice's Reset shows when idle and while calibrating,** and doesn't say what it resets. Your decision: show it only while a sit runs, labelled "Reset scene", with Undo in the pill as now. *Fixed with P2: "Reset scene" shows once calibration is over, and Undo is unchanged. Shots 50 and 57.*
- **"Pinnae" in the Guide** is a botanist's word. Say "leaflets" (or "leaflets (pinnae)" once). *Fixed with P2: "leaflets" throughout.*
- **The Tower has three different mists in the Guide:** at the start (calibration), "rolling in" (restlessness) and a "veil" (disturbed signal). Name them so they can be told apart (Appendix A). *Fixed with P2: "Mist at the start", "Low cloud rolling in" and "A veil over everything". Shot 68.*
- **The Sources card's first two links** (AN 11.2, AN 4.41) are cited nowhere in the cards, and "(canonical reference)" doesn't say what they are. Your decision: keep them and say what each is (Appendix A). *Fixed with P2, each line checked against its source (finding 4).*

![The Guide's Tower, light](shots/68-fixed-light-guide-tower.png)

> **The plot windows, fixed with P3:** five in one row on the 360 dp phone, each about 56 dp wide, with "10 min" at full size.
> - **Lowering `ChoiceRow`'s minimum to 52 dp** wasn't enough. On the phone the buttons then wrapped four and one: in a `FlowRow`, each Material button keeps its own 58 dp minimum width.
> - **The fix:** `ChoiceRow` now lays out one row as a plain `Row`, so the buttons take exact shares of the width. Two rows still use the `FlowRow`.
> - **Large text** still wraps three and two.
> - **Tests:** `AdaptiveLayoutTest` checks the one row at 360 dp. Its 320 dp, 2× text test still checks the wrap.
> - **Also with P3:** every determinate bar has lost its end dot, as the Signal-details bars did in P2. That covers the calibration and capture bars on both tabs and the "Sit ending" bar; a new `PlainProgressBar` draws them all.
>
> | Plot windows | Capture bar |
> |---|---|
> | ![Five in one row](shots/69-fixed-plot-windows-one-row.png) | ![No end dot](shots/78-fixed-capture-bar.png) |

## The session as an emotional journey

| Moment | How it feels | Note |
|---|---|---|
| Ready | Clear | One headline, one button; the helper repeats the Headset card |
| Calibration | **The peak** | Unchanged, and better for the one large instruction |
| The sit | Calm, with a twitch | The buttons jump when contamination comes and goes |
| Arriving in Practice mid-sit | **A small valley** | No controls, no clock, no hint |
| Stop | Safe | Undo on both tabs and in the shade |
| The end | Warm, with a sour note | "You practised for 2 minutes" after a clock that read 3:07 |
| Reading Learn afterwards | Long | The best idea in the app (reward the return) is buried in its longest card |

## Personas

**Jordan, first-timer**
- Learn's first Metrics card asks them to "choose any metric to see the formula and practical interpretation used by the live model for educational transparency".
- The explainer says Meditation Proxy is "a default reward proxy"; nothing says in plain words what it is.
- On the closing card, the minutes don't match the clock.

**Sam, screen reader and low vision**
- Learn's bullet lists are one text block with "•" characters, so no list is announced.
- The squashed link mark is still announced, but it is invisible.
- The faded controls stay for TalkBack users (good); the "Now" reading is the smallest text in the card.

**Casey, interrupted and one-handed**
- Pause and Stop jump while they reach for them.
- Opening Practice mid-sit shows no way to stop.
- The notification's Pause and Stop work well for this persona.

**A meditator reading Learn after a sit** (project-specific: the app's own reader)
- The highlighted card is the right message and four paragraphs long.
- "Key terms" opens with "the steady and bright stillness", then calls mind wandering "perfectly normal and expected behaviour".
- They read that blossom speed is set in Settings and can't find it.

## Suggested order for the next run of fixes

The plan, with your answers folded in:

1. ~~**`/impeccable layout`: the sit card's fixed reading slot.** The buttons stop moving (1). Fold in "Now · Settled" as one phrase, and hide the reading while paused (13).~~ Done.
2. ~~**`/impeccable clarify`: the words, in three passes.**~~ Done.
   1. ~~Learn, the metric glossary and the Guide, rewritten from Appendix A, with the stale claims corrected (2, 4).~~
   2. ~~Every short line rewritten to the house style, from Appendix B (5).~~
   3. ~~One name per thing (6), and the Settings labels (12).~~
3. ~~**`/impeccable clarify`: the clock** (3) starts at 0:00 when practice begins.~~ Done.
4. ~~**`/impeccable onboard`: controls on arrival** at a running scene, and the one-time hint (7).~~ Done.
5. ~~**`/impeccable distill`: the explainer and Signal details** (8).~~ Done.
6. ~~**`/impeccable polish`: the remaining polish.**~~ Done.
   - ~~the light-theme pills (9)~~
   - ~~the squashed link mark (10)~~ done with the Sources rewrite
   - ~~"Paused" with "Sit ending" (11)~~
   - ~~the plot windows (13); Reset~~ (Reset done with P2)
7. ~~**Docs, as before:** README, `docs/samatha_score_methodology.md` and a "Fixed" note per finding here.~~ Done for P1 (shots 34–45), P2 (shots 46–68) and P3 (shots 69–78).

Tests to add with the fixes:
- ~~a unit test that every metric's "rises with" line starts with a lower-case clause, so the doubled frame can't come back~~ Done: `MetricGlossaryTest`.
- ~~an instrumented check that Pause keeps its bounds when the state flips to contaminated~~ Done: `SitCardLayoutTest`, which covers every in-sit change at two text sizes.
- ~~a string-length check that the short lines in Appendix B fit 45 characters~~ Done: `ShortLinesTest`.

## Decisions recorded

- **Short lines:** fragments, " · " between two facts, no closing full stop. Full stops stay on whole sentences of advice and on errors. Learn and the ⓘ dialogs keep full sentences.
- **Learn:** rewritten in place to about half its length, same cards, real lists, stale claims corrected (Appendix A).
- **The clock:** starts at 0:00 when practice begins, so it agrees with the closing line.
- **"Sit" everywhere a person reads;** "session" stays only in exported files and data names.
- **"Meditation Proxy" keeps its name;** Learn's one-line meaning explains it.
- **Sources:** AN 11.2 and AN 4.41 stay, each with one line on what it is.
- **Per-scene detail lives in the Guide only;** Learn keeps the shared rules and points to the Guide.
- **Reset in Practice:** shown only while a sit runs, labelled "Reset scene", Undo in the pill as now.
- **P1, decided before the fixes:**
  - **Pause and Stop hold still within each phase of a sit.** They move once, at the chime that ends calibration. Holding them still from Start to Stop would have meant pulling in the clock (3).
  - **The reading goes under the clock,** and is hidden while paused.
  - **The cards with wrong claims took their Appendix A text now,** rather than a minimal correction to be rewritten again in finding 4.
  - **While the link is lost the headline reads "Headset lost".** The line under it carries "Reconnecting" and the countdown. The notification and the Practice pill keep "Headset lost · reconnecting".
- **P2, decided before the fixes:**
  - **The capture:** the sit card reads "Artefact capture" over the capture's own countdown, then "Practising" from 0:00. Practice starts at the first scored window.
  - **The notification:** a countdown during calibration and the capture, then the clock from 0:00.
  - **Practice's top pill:** nothing until practice begins, except Paused or Headset lost.
  - **The explainer's tag:** "Feedback source" or "Plot only".
  - **Metric names:** sentence case. Meditation Proxy and the eSense names keep their capitals.
  - **Settings:** its lines and the finding-12 labels came with P2, including Quickly / Steadily / Slowly and Early → Late.
  - **The fade hint:** "Tap to show the controls", once per install. A change of scene restarts the fade.
  - **Appendix B:** used as written, with every change listed under [Lines changed from Appendix B](#lines-changed-from-appendix-b).
- **P3, decided before the fixes:**
  - **While a stop is pending:** nothing over the dimmed clock. On Practice, no top pill and no Reset scene until Undo or the end.
  - **Light-theme pills:** the band's paper, dark text and a hairline. The Flame keeps its dark pills.
  - **Movement:** Waves · Wind · Still, so it no longer sounds like Response's "Steadily".
- **Made while fixing, open to change:**
  - The Dashboard's capture box lost its "Artefact capture" heading, since the line over the clock now says it.
  - The Headset card's helper reads "Ready to start" and "In use by the sit" rather than a second "Live signal", which its state line already shows.
  - A pending stop during calibration dims the countdown, as the clock is dimmed, and empties the instruction line.
  - Every determinate bar lost its end dot, not only the Practice calibration bar that was noticed.
- **Off-limits, as before:** the artwork of the three scenes.
- **Scope:** the report was review and plan only; the P1, P2 and P3 fixes followed the same day.

## What testing changed on the phone

- Two debug-loop sits were run and recorded (recording is on); "Last recording" now points at the second.
- The theme was set to Light and back to System.
- Practice's remembered view is now Tower rather than the Guide it was left on. Putting it back was interrupted when another app came to the front (see "Not covered"). Every other setting matches the copy taken first, apart from the raw plot's auto-scaled range.
- The headset's pairing and the app's permissions were not touched.

**Checking the P1 fixes:**
- Two more debug-loop sits were run.
  - The first ended in calibration, when my Undo tap came after the 5 s.
  - The second ran six minutes and is now the "Last recording".
- The theme was set to Light and back to System.
- Practice is back on the Guide.
- Every other setting matches the copy taken before, apart from the raw plot's auto-scaled range.
- The phone was found locked. It was unlocked by you, not by me. The app was opened by an intent, not a tap. Before each batch of taps I checked that it was the app in front.

**Checking the P2 fixes:**
- The settings were copied off the phone first and written back at the end. Afterwards the file matched the copy byte for byte.
  - That undid the test changes: the Light theme, the fade slider moved to 2.3, the artefact switch ticked and the Meditation Proxy line shown on the plot.
  - It also cleared the hint flag, so "Tap to show the controls" will show you once.
- Two debug-loop sits were run, both with the artefact capture.
  - The first ran 2:06 of practice and was stopped. Settings showed it as "Last recording: 6 Dec, 19:02".
  - The second was stopped during the capture.
  - Recording is on, so the second may be on the phone too.
- The phone was found locked and was unlocked by you. The app was opened by an intent. Before each batch of taps I checked that it was the app in front.
- After your interruption, Android's USB settings screen was in front and no sit was running.
  - I didn't touch that screen and brought the app back by an intent.
  - The USB mode is file transfer, as the shade showed before.
- The shade shots are cropped to the app's own notification.
- The headset's pairing and the app's permissions were not touched.

**Checking the P3 fixes:**
- **The settings** were copied off the phone first and written back at the end. The file matched the copy byte for byte, and again after the app was reopened.
  - That undid the Light theme and the ticked artefact capture.
  - It also cleared the hint flag again, which the first fade had set, so "Tap to show the controls" will show you once.
- **Four debug-loop sits were run, and recording is on, so they may be on the phone:**
  - **The first** ended in calibration: as in the P1 check, my Undo tap came after the 5 s. That tap landed on Start and began the second sit.
  - **The second** ended on the Flame after about 35 s of practice. The controls had faded, so my first tap only brought them back and my second pressed Stop. Undo came too late. My last tap probably closed the closing card, since none was showing.
  - **The third** ran about two minutes of practice across the Flame, Tower and Fern, and was stopped on the Flame. It ended with "You practised for 2 minutes".
  - **The fourth** had the artefact capture and was stopped during it, with no closing card.
- **The phone** was found unlocked, with Android's USB settings screen in front. I didn't touch that screen, and the app was opened by an intent. Before each batch of taps I checked that it was the app in front.
- **Untouched:** the headset's pairing and the app's permissions.
- **Noticed, not fixed:**
  - The short-calibration note under the buttons, "Short calibration · scores stay neutral for about 20 s of clean signal", is two lines long.
  - It breaks between "20" and "s"; a no-break space there would keep them together.

---

## Appendix A: Learn rewritten

The proposed text, card by card. Facts are unchanged unless finding 2 says they were wrong. Formulas stay as they are.

### Metrics view

**Choose a metric** *(was "Deep dive: choose a metric")*
> What each line measures and what moves it. Not a medical measure.

**The metric card**, for every metric, in this order:
1. name, abbreviation and a tag ("Drives the sound and scenes" or "Plot only")
2. the meaning, one line
3. "Rises with: …"
4. the longer meaning
5. the formula and its terms
6. "Limits: …"

| Metric | Meaning | Rises with | Longer meaning | Limits |
|---|---|---|---|---|
| Meditation Proxy (MP) | Calm and awake at once, on a clean signal. | settledness and alertness both high, on a clean signal | The default feedback. Wandering, sinking and muscle noise each pull it down. It multiplies settledness by alertness, so it stays low unless both are high. | Not a clinical score. At your baseline it reads about 61, scaled down by poor signal. |
| Settledness (S) | Calm, awake attention on the object. | alpha moving the settled way for your eyes (up with eyes closed, down with eyes open), without a theta rise | Relaxed but awake. Low beta earns nothing here: at the forehead it mostly tracks relaxed muscles, not attention. | Scored against the baseline for your eyes state; less steady in the first minutes. |
| Control (C) | The balance of theta and low beta. | low beta holding up against theta, compared with your baseline | Shown for reference: the theta/beta ratio in log band power. | Sleepiness lowers it too. It doesn't measure willpower. |
| Alertness (A) | Awake rather than sinking. | *(as "Falls with:")* sinking, and nothing else | 100 minus Sinking. Sinking is half of drift at baseline, so alertness reads 75 there, not 100. | One frontal channel can't prove you are awake. |
| Drift (Dr) | Attention leaving the object, towards thought or sleep. | theta above baseline, alpha moving the drifting way for your eyes, low beta slightly down | The model's first step: attention has left, but not where to. Mind wandering + sinking = drift. | Band power at one frontal channel can't tell wandering from sinking, and frontal theta can also mean effort. |
| Mind wandering (W) | The part of drift that looks like thinking. | drift with faster alpha than your baseline | The restless half of drift. | The split by alpha frequency rests on one study and is experimental. |
| Sinking (Sk) | The part of drift that looks like dozing. | drift with slower alpha than your baseline | The dull, heavy half of drift: laxity, in the texts, as against restless wandering. | Experimental: at Fp1, sinking and deep relaxation can look alike. |
| Frontal tension (FT) | Forehead and jaw muscle activity (EMG). | frowning, a clenched jaw, a tense forehead | Muscle, not brain: the electrical activity of the muscles under the electrode, against your baseline. | Muscle can leak into beta and nudge the drift scores; the quality gate catches part of it. |
| Artefact score (AS) | How contaminated the signal is. | poor contact, blinks, muscle activity, clipping, lost samples | The gate. When it is high the app stops trusting the reading and holds back the feedback, even if the trace looks quiet. | Sit still and seat the headset well. A clenched jaw, a tense forehead and a loose electrode are the usual causes. |
| Quality confidence (QC) | How usable this window is. | a low artefact score | 100 minus the artefact score. | It means only that the window passed the artefact checks; correct readings also need a good baseline. |
| eSense Meditation / Attention *(the vendor's names keep their capitals)* | NeuroSky's own score, for comparison. | *(replace the line with)* Source: NeuroSky eSense; method unpublished | Shown on the plot only; never the feedback. | *(drop: the source line says it)* |
| Live signal | The raw trace, before scoring. | *(replace with)* Source: Fp1, 512 samples a second | For spotting clipping, stalls, movement or a loose electrode. Not normalised; never the feedback. | At Fp1 it mixes brain activity with muscle, eye and contact artefacts. |

**Alpha flips with the eyes** *(was "The alpha sign depends on the eyes")*
> With eyes closed, alpha above your baseline means settled and low alpha means drifting. With eyes open it is the other way round.
>
> So every score that uses alpha flips that term with the eyes state (s in the formulas), and each eyes state has its own baseline. Practice sits always count as eyes open.

**What the readings assume** *(was "EEG model assumptions")*
> - One dry electrode at Fp1, referenced to the ear
> - A MindWave Mobile 2 at 512 samples a second
> - 5-second windows, scored every second
> - A baseline taken the way you are sitting now: same eyes, same headset position
>
> Change one of these mid-sit, such as moving the headset or closing your eyes on an eyes-open sit, and every reading gets less reliable.

### Foundations: Practice

**Reward the return, don't punish the wandering** *(highlighted; 290 → about 150 words)*
> Minds wander, dozens or hundreds of times a sit, for beginners and long-time meditators alike. The moment you notice is itself mindfulness, and how you meet it trains the habit.
>
> Meet it with a sigh or an inner "not again" and you pair noticing with something unpleasant. The mind learns to notice less, and the sit turns into a struggle with frustration, itself a hindrance. (This is often called negative reinforcement; strictly, it is punishment.)
>
> Meet it with a quiet "welcome back" and a softer face and you reward the skill itself: catching the drift sooner and coming back gently. Then rest on the object again.
>
> The feedback works the same way. Flicker, mist or a rising tone only hint at where attention is. The moment it marks is the turn back, when the signal settles again.

**Key terms** *(a real list; each term one or two lines)*
> - **Samatha:** tranquillity, a steady and bright stillness of mind. Here: relaxed and alert at once, the blend the sound and scenes reward.
> - **Mind wandering:** attention slipping into thought. It happens many times a sit, to everyone, and goes with the default mode network, the brain areas busiest when we aren't on a task.
> - **Sinking:** losing the object towards sleep, heavy and foggy. The early texts count it among the five hindrances, as sloth and torpor.
> - **Artefacts:** anything in the signal that isn't brain: blinks, glances, a clenched jaw, a frown. At the forehead, muscle (EMG) easily drowns the fainter brain waves (EEG).
> - **Neurofeedback:** learning from a live mirror of your brain signal, here as sound and pictures.

**Settled is not sinking**
> The app asks two things: has attention left the object (drift, from theta, alpha and low-beta power), and, tentatively, where did it go (wandering or sinking, from the alpha frequency)?
>
> Sinking is never rewarded: the settled scores need you awake and on the object.

**How the scenes respond** *(190 → about 90 words; the per-scene detail moves to the Guide, which already has it)*
> Each scene follows the feedback source chosen in Settings, scaled against your last three minutes. Practice sits use the eyes-open baseline.
>
> - **Disturbed signal** (blinks, a clenched jaw, a frown): the scene holds its last clean state under a veil of mist, or the flame smokes. After 10 seconds it rests until the signal clears.
> - **Sinking:** colours fade towards grey once sinking passes 55, and are grey at 85. It reads about 25 at your baseline, so grey means real drowsiness, not ordinary quiet.
>
> What each scene shows is in the Guide on the Practice tab.

### Foundations: Brain and signal

**Brain rhythms**
> The app splits the signal into frequency bands with a Fourier transform, which takes a wave apart into the sine waves that add up to it, and measures how strong each band is against your baseline.
>
> - **Delta, 0.5–4 Hz:** deep sleep; at the forehead, eye movements too
> - **Theta, 4–8 Hz:** drowsiness, but also inward attention, memory and absorption
> - **Alpha, 8–13 Hz:** relaxed wakefulness, strongest with eyes closed
> - **Beta, 13–30 Hz:** thinking and effort; at the forehead, muscle tension too
> - **Gamma, above 30 Hz:** at the forehead mostly muscle noise, so left out

**How the feedback is scored** *(was "Frontal-state feedback proxy")*
> Every second, the app scores the last 5 seconds of signal against your baseline. The feedback source you choose in Settings → Session (Meditation Proxy unless you change it) drives both the sound and the scenes.

**How the calibration works**
> One minute: half with eyes open, half with a relaxed face and eyes closed. It starts with the eyes the sit will use (open, under Auto), so you can skip the second half.
>
> Each half sets its own baseline, and the sit is scored against the one that matches its eyes. During the sit the baseline follows the electrode's slow drift over 30 minutes, too slowly to erase a good stretch.

**Optional artefact capture**
> Tick Artefact capture before a sit and seven short tasks follow the baseline, each started by a chime: look left and right, look up and down, blink, squeeze your eyes shut, clench your jaw, frown, relax. Ticks mark each look or blink; a held tone marks how long to hold.
>
> The blinks teach the app the size of yours. The squeeze, clench and frown set how much muscle noise counts as contamination for you. Your baseline is untouched, the thresholds last for that sit, and Cancel keeps the defaults.

**What it can't tell you** *(was "Interpretation limits", which is also the name of a section in every metric card)*
> A training aid, not a medical device. One dry electrode at Fp1 can't see the whole brain, how its regions connect, where a signal comes from, or how deep a meditation goes.

### Foundations: Texts and sources

**From the early texts**
> - **MN 20 (Vitakkasaṇṭhāna Sutta):** five ways to handle distracting thoughts, gentlest first: turn to a wholesome theme, see the thought's drawbacks, stop attending to it, calm what drives it, and only last, restrain the mind firmly.
> - **MN 19 (Dvedhāvitakka Sutta):** whatever you often think about becomes the mind's inclination.
> - **MN 118 (Ānāpānasati Sutta):** breath meditation step by step, gladdening the mind before steadying it. Gladness is part of the way to stillness.

**The wandering cycle** *(was "Academic research")*
> Hasenkamp and colleagues (2012) asked experienced meditators to follow the breath and press a button whenever they noticed their mind had wandered. Brain scans showed a cycle of four phases, each with its own network activity: wandering, noticing, turning back, staying. Each return is one repetition of the exercise.
>
> Brewer and colleagues (2011) found lower activity in the default mode network, linked with mind wandering, in experienced meditators.

**Sources** *(drop the intro sentence; each link says what it is; the two sutta titles and summaries to be checked against their pages before they ship)*
> - **AN 11.2, Cetanā Sutta** (Access to Insight): each good state leads to the next without being willed, gladness to joy, joy to calm, calm to stillness.
> - **AN 4.41, Samādhibhāvanā Sutta** (SuttaCentral): four ways to develop concentration, one of them knowing thoughts as they arise, stay and pass.
> - ***With Each and Every Breath*, Ṭhānissaro Bhikkhu** (dhammatalks.org): a practical guide to breath meditation.

### The Guide (Practice tab)

- **Top card, "How the scenes reflect the state":** "Each scene follows your feedback source. Pick one above to sit with it." Drop "Start a session to bring the scene to life", which the pinned Start button already says, and which is wrong during a sit.
- **"Return is the practice":** "Noticing that you've wandered is the practice. Come back gently."
- **Fern:**
  - "A frond unfolding": "Calibration: the folded frond opens from its base while your baseline is measured, then the journey into its tip begins."
  - "Broader, deeper leaflets": "Calm: new leaflets grow broader, more upright and deeper green; restless ones narrower, more cut and paler. Grown leaflets keep their shape." This drops the sentence about the centre's muted colour, which describes rendering.
  - "Golden flowers": "A return: a soft golden light rises at the tip and a leaflet at the centre flowers in gold, one flower for each return. The light holds while you stay settled."
  - "Grey and mist at the edges": "Sinking: colour drains and mist closes in from the edges, clearing as attention returns."
- **Tower, three mists told apart:** "Mist at the start" (calibration), "Low cloud rolling in" (restlessness), "A veil over everything" (disturbed signal).

---

## Appendix B: short lines, rewritten

To the house style in finding 5: one line, fragments, " · " between two facts, no closing full stop unless the line is a whole sentence of advice or an error.

| Where | Now | Proposed |
|---|---|---|
| Ready line, debug loop | Saved EEG is looping. You can start the session without the headset. | Debug loop · no headset needed |
| Ready line, debug loop starting | Preparing the saved debug loop. | Starting the debug loop… |
| Ready line, live | Live signal detected. You can start the session. | Live signal |
| Ready line, connecting | The app is still connecting to the headset. | Connecting… |
| Ready line, waiting | Wait for live signal before starting the session. | Waiting for live signal |
| Eyes, Auto | Open while the app is on screen, closed when it isn't. | Open on screen · closed off screen |
| Eyes, Auto, now open | Open now. Switches to closed when the app leaves the screen. | Open now · closed once off screen |
| Eyes, Auto, now closed | Closed now. Switches to open when the app is back on screen. | Closed now · open once back on screen |
| Eyes, fixed | You can switch during the sit. | *(drop: the buttons are live)* |
| Eyes, calibrating | Calibration records both. Your choice applies when it ends. | Calibration records both · your choice applies after |
| Artefact switch | Artefact capture after the baseline (42 s) | Artefact capture · 42 s |
| Artefact switch line | Learns your blinks and face tension for that sit. Your baseline isn't affected. | Learns your blinks and face tension · baseline unaffected |
| Artefact saved | Artefact capture saved: the blink and muscle thresholds now fit you. | Artefact capture saved · thresholds fitted to you |
| Contaminated hint | Soften the face and jaw, and check the headset sits snugly. | Soften face and jaw · check the headset's fit |
| Short calibration | Calibration ended before it collected enough data. Scores stay neutral for about 20 seconds of clean signal while a baseline builds. | Short calibration · scores stay neutral for about 20 s of clean signal |
| Drowsy baseline | Your baseline came out drowsy: … Sitting a minute, awake and upright, then recalibrating usually fixes it. | Drowsy baseline: this sit will barely show sinking. Sit up for a minute, then recalibrate. |
| Audio-focus pause | Paused because another app started playing audio. Tap Resume when you are ready. | Paused: another app played sound |
| Link hold | Switch it back on if it went off. The sit carries on when it's back, or ends in 45 s. | Switch it back on · the sit ends in 45 s without it |
| Plot hint | Tap a name to show or hide its line. Hold a name to read what it means below. Drag the plot to look back in time. | Tap a name to show it · hold to explain · drag to look back |
| Plot, idle | Lines appear here once a session is scoring. | Lines appear once a sit is scored |
| Signal details, waiting | Waiting for the session / Readings appear once a running session has scored its first window. | *(one line, no title)* Readings appear once a sit is scored |
| Reliability, contaminated | Input quality is contaminated (blinking, muscle tension, poor contact); reward and state labels are paused. | Contaminated: blinks, tension or poor contact · feedback paused |
| Reliability, low | Input quality is weak; interpretation may be unstable. | Weak signal · readings unsteady |
| Reliability, medium | Input quality is mixed; treat short-term swings with caution. | Mixed signal · don't trust quick swings |
| Reliability, high | Input quality is strong enough for educational interpretation and audio feedback. | Clean signal |
| Reliability, none | No live signal from the headset. | No live signal |
| Metric source, eligible | Eligible as a dashboard audio feedback source. | *(tag)* Drives the sound and scenes |
| Metric source, plot only | Plot-only metric for context and diagnostics. | *(tag)* Plot only |
| Explainer frame | What usually raises it: %s | Rises with: %s *(and every driver string rewritten to a clause, Appendix A)* |
| Headset, waiting for raw | The Bluetooth link is up, but the app has not received live signal yet. | Linked · waiting for signal |
| Headset, confirming | Live signal just started arriving. The session button unlocks soon. | Signal arriving · Start unlocks in a moment |
| Headset, live | Live signal is flowing. You can start the session. | Live signal |
| Headset, live in a sit | Live signal is flowing. | Live signal |
| Headset, disconnected | Connect the headset and wait for live signal before starting a session. | Connect the headset, then wait for live signal |
| Headset, stalled | The headset stopped sending live signal. Wait for the stream to recover before starting. | Signal stalled · wait for it to recover |
| Headset, debug loop starting | Preparing the saved 60-second debug loop. The session button unlocks after it starts streaming. | Starting the debug loop… |
| Headset, debug loop | Using the saved 60-second debug loop instead of the live headset. Disable replay in Settings to reconnect the headset. | Debug loop in place of the headset · untick it to reconnect |
| Headset compact, loop | Saved debug loop playing | Debug loop playing |
| Headset compact, live | Headset connected, live stream | Headset · live signal |
| Practice pill, idle | Start a session to bring the scene to life. Practice sessions use the eyes-open baseline. | Practice sits are eyes-open |
| Guide top card | Each scene follows the chosen feedback source, measured against … Start a session to bring the scene to life. | Each scene follows your feedback source. Pick one above to sit with it. |
| Settings, Session | Session › Session feedback source | Feedback › Feedback source, with "Drives the sound and scenes" as its line |
| Settings, recording | Record raw data and feature values locally | Record each sit on this phone |
| Settings, share helper | Zips the most recent recording (raw signal, features and metadata) and opens the share sheet. | Zips the last recording and opens Share |
| Settings, share busy | Available after the current recording stops. | Available once the sit ends |
| Settings, nothing to share | No recorded sessions yet. Turn on local recording, then run a session. | Nothing recorded yet · turn on recording first |
| Settings, notch | Enable optional mains notch (50/60 Hz, auto-detected) | Mains hum filter (50/60 Hz) |
| Settings, notch helper | Removes mains hum from the signal before blink detection and spectral analysis. Turn it on if line noise in Diagnostics stays high. | For when line noise in Signal details stays high |
| Settings, audio | Enable audio feedback | Sound during sits |
| Settings, soundscape | The feedback is a complex soundscape. Tune any part under Sound levels. | Tune each part under Sound levels |
| Settings, preview | Plays the soundscape with these settings. Move the slider to hear how it reflects the state changes. | Hear these settings · slide from restless to settled |
| Settings, preview in a sit | A session is running, so you are hearing the sound live. | A sit is running · you're hearing it live |
| Settings, levels | How loud each part is. 0 dB is the designed balance; drag to the left to switch the sound off completely. | 0 dB is the designed balance · far left is off |
| Settings, sea and wind | A base noise background. It fades down as you settle in. | Background noise · fades as you settle |
| Settings, drone | A low chord. It beats and wavers when restless; as you settle it becomes a pure, still fifth with open upper harmonics. | A low chord · wavers when restless, a still fifth when settled |
| Settings, drop kind label | Sound | Kind |
| Settings, drop kinds | …, like a light rain on a tent. | …, like light rain on a tent. |
| Settings, follow groups | How the sound follows you › How closely it follows you | How the sound follows you › Response |
| Settings, response choices | Quickly / Gently / Slowly | Quickly / Steadily / Slowly, each with its line in the ⓘ |
| Settings, fade curve | Late ← → Early | Early ← → Late |
| Settings, developer status | Saved debug loop is currently feeding the app. | Debug loop playing |
| Settings, loop ready | Saved 60-second loop ready. | Loop saved · 60 s |
| Settings, no loop | No saved loop yet. Connect the headset and wait for live signal to capture one. | No loop yet · capture one from live signal |
| Dashboard, no loop | Capture a saved debug loop in Settings to unlock quick replay switching here. | No debug loop · capture one in Settings |
| Settings, capture button | Capture 60s from live signal | Capture 60 s of live signal |
| Settings, capture disabled | *(no line)* | Turn off the loop to capture |
| Settings, storage hint | … and bundled in this repo for fresh debug installs. | … and kept with debug builds. |
| Dashboard countdown | Calibrating: 56s | Calibrating · 56 s |
| Start button (both tabs) | Start session | Start |
| Stop pending | Session ending | Sit ending |
| Notification channel | Meditation session | Sits in progress |
| Share button | Share last session | Share last sit |
| Share sheet title | Share SamathaScope session | Share a SamathaScope sit |
| Learn, eyes card | Sessions started from the Practice tab always count as eyes open. | Practice sits always count as eyes open. *(Appendix A)* |
| Practice reset | Reset *(idle, calibrating and running)* | Reset scene *(running only)* |

### Lines changed from Appendix B

Every other row shipped as written. These differ, each for the reason given.

| Where | Appendix B | Shipped | Why |
|---|---|---|---|
| Eyes, calibrating | Calibration records both · your choice applies after | Calibration records both · then your choice | 51 characters; wrapped |
| Artefact switch line | Learns your blinks and face tension · baseline unaffected | Learns your blinks and face tension | 57 characters; Learn says the baseline is untouched |
| Artefact saved | Artefact capture saved · thresholds fitted to you | Capture saved · thresholds fitted to you | 49 characters |
| Audio-focus pause | Paused: another app played sound | Another app played sound | P1: it sits under the large "Paused" |
| Link hold | Switch it back on · the sit ends in 45 s without it | Reconnecting · the sit ends in 45 s, over "Switch the headset back on if it went off." | P1: the countdown and the advice are two lines |
| Plot hint | Tap a name to show it · hold to explain · drag to look back | Tap to show · hold to explain · drag to look back | 59 characters; the shipped line is 49 and fits one line at its small size |
| Reliability, contaminated | Contaminated: blinks, tension or poor contact · feedback paused | Contaminated · feedback paused | 63 characters; the hint under the reading names the causes |
| Metric source, eligible | *(tag)* Drives the sound and scenes | *(tag)* Feedback source | Your decision; the Settings line keeps "Drives the sound and scenes" |
| Headset, live | Live signal | Ready to start | The card's state line already says "Live signal" |
| Headset, live in a sit | Live signal | In use by the sit | The same |
| Headset, disconnected | Connect the headset, then wait for live signal | Connect the headset · wait for live signal | 46 characters |
| Headset, debug loop | Debug loop in place of the headset · untick it to reconnect | Debug loop on · untick it to use the headset | 59 characters |
| Settings, nothing to share | Nothing recorded yet · turn on recording first | No recordings yet · turn on recording first | 46 characters |
| Settings, share helper | Zips the last recording and opens Share | Zips the last recording and opens Share. | An ⓘ text, so a sentence |
| Settings, notch helper | For when line noise in Signal details stays high | Removes mains hum before the signal is analysed. Turn it on if line noise in Signal details stays high. | An ⓘ text; it also says what the filter does |
| Settings, soundscape | Tune each part under Sound levels | Tune each part under Sound levels. | An ⓘ text |
| Settings, preview | Hear these settings · slide from restless to settled | Plays these settings. Slide from restless to settled to hear the change. | An ⓘ text |
| Settings, levels | 0 dB is the designed balance · far left is off | 0 dB is the designed balance. Far left switches a part off. | An ⓘ text |
| Settings, sea and wind | Background noise · fades as you settle | Background noise that fades as you settle. | An ⓘ text |
| Settings, drone | A low chord · wavers when restless, a still fifth when settled | A low chord that wavers when you are restless and becomes a still fifth as you settle. | An ⓘ text |
| Settings, response choices | Quickly / Steadily / Slowly, each with its line in the ⓘ | As proposed, and the ⓘ marks Steadily as the default | |

Not in Appendix B, changed with it:

- **The notification's titles:** "Calibrating", "Artefact capture", "Practising" and "Paused · 1:59" (finding 3).
- **The Dashboard's capture box** lost its "Artefact capture" heading (finding 3).
- **The one-time hint:** "Tap to show the controls" (finding 7).
