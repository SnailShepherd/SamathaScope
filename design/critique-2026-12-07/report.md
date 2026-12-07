# SamathaScope UX critique, 7 December 2026

Method: design review only (detector not applicable, native platform).

The whole app again, after the P1, P2 and P3 fixes of the 6 December critique ([report](../critique-2026-12-06/report.md), commits `67c242e`, `ad3d0a6`, `af0dcf6`). Review and plan only: nothing in the code was changed. The fixes followed the same day. Each finding ends with a **Fixed** note, and [After the fixes](#after-the-fixes) has the phone check. As asked, this pass hunts AI slop, runs an extra dedup over every string and screen, and shortens the information messages again. Your answers to eleven questions are folded into the plan.

**Score: 32/40 (Good).** Previous runs: 24/40 on 21 November, 27/40 on 5 December, 30/40 on 6 December.

## Summary

The 6 December fixes held on the phone. Pause and Stop stay still, the clock counts practice from 0:00, a pending stop says one thing, the five plot windows sit in one row. Nothing this pass found is P1.

What is left is mostly repetition:

1. **One thing still moves.** During a sit the metric chips re-wrap whenever a number gains or loses a digit, so a chip can move while you tap it.
2. **One thing, many names; one fact, many places.**
   - Signal quality has five names on one screen, the muscle signal four, mains hum two.
   - With the debug loop on, the open Headset card says "debug loop" six times.
   - The Sound view names each part up to three times, behind eight ⓘ buttons.
   - A metric card says "on a clean signal" twice in two lines.
   - Of the 483 strings, 20 sets are word-for-word duplicates.
3. **Lines that are still long or hedged.**
   - 28 short lines run over 45 characters; the longest error is 106.
   - Units break away from their numbers.
   - The closing card says "about 42 seconds" and "You came back 1 time".
4. **A little slop left in Learn, the Guide and the ⓘ dialogs.**
   - "the journey into its tip"
   - "a steady and bright stillness"
   - "Bamboo: like a struck bamboo tube"
   - an ⓘ that only restates its own title

## How it was tested

- **Device:** Galaxy S21, 1080 × 2400 (360 dp wide), font scale 1.0, system dark theme.
- **Build:** the installed debug build of `af0dcf6`, unchanged.
- **Signal:** the saved debug loop, no headset.
- **Flows walked:**
  - the idle Dashboard, the plot, a metric card and Signal details
  - a sit from the Dashboard: the full calibration, about two minutes of practice, the plot during the sit, Stop, the pending Undo and the closing card
  - a sit from the Flame: the full calibration, the faded controls, Stop and the closing lines over the candle
  - a sit stopped during calibration
  - the notification's title and actions, read from Android rather than the shade
  - Settings, both views, and three of the Sound ⓘ dialogs
  - the Headset card opened with the debug loop on
  - Learn, both views
- **Also read:**
  - every string in `strings.xml`: 483, all in use, scanned for exact duplicates, lines over 45 characters, dashes and stray full stops
  - in code: the chip row, the reading slot and the Practice calibration band

### Not covered

- The light theme, the Tower and the Fern (checked yesterday with P3).
- Landscape, large font scale, live TalkBack and the sound.
- The artefact capture.
- The dropped-link hold, which needs the real headset.
- The live-headset wording, read from the code only.

## Scores

| # | Heuristic | Score | Key issue |
|---|-----------|-------|-----------|
| 1 | Visibility of System Status | 4 | Every phase of a sit says where it is: on the card, over the scene and in the notification. "Now · Uncertain" is the one reading about the software rather than the sitter. |
| 2 | Match System / Real World | 3 | The sit card and Practice speak plainly. Signal details still says "EMG proxy", "Samples/s" and "Line noise (50/60 Hz, diagnostics only)". |
| 3 | User Control and Freedom | 4 | Undo on Stop and Reset, Skip calibration, cancel the capture, controls in the notification, and Back keeps the sit. Nothing found. |
| 4 | Consistency and Standards | 3 | Signal quality has five names, the muscle signal four, mains hum two. The two tabs' "Calibrating · 56 s" are separate strings, one with a no-break space. |
| 5 | Error Prevention | 3 | Stop is guarded and holds still. The metric chips move under the finger during a sit. |
| 6 | Recognition Rather Than Recall | 3 | The explorer's gesture hint shows over an empty plot. "Untick it" points at a box three rows further down. |
| 7 | Flexibility and Efficiency | 3 | Notification controls, a remembered loop and capture choice. Still no sit length or ending bell. |
| 8 | Aesthetic and Minimalist Design | 3 | The sit and the scenes are calm. The Headset card, Signal details and the Sound view repeat themselves. |
| 9 | Error Recovery | 3 | Errors name the fix, but run long: "Could not connect to the headset. Check that it is switched on, paired and worn correctly, then try again." |
| 10 | Help and Documentation | 3 | Learn is accurate and half its old length. Four places say practice sits are eyes-open, and one ⓘ only repeats its title. |
| | **Total** | **32/40** | **Good** |

**Cognitive load: moderate.** Two of the eight checklist items fail:

- **Chunking:** eleven metric chips on the Dashboard (first written as twelve) and thirteen in Learn. This is unchanged and a trade made earlier.
  - **Fixed:** six on the Dashboard, five more with developer options. Learn shows the six, then "Other measures".
- **Grouping:** the Sound view groups by aspect, so each part is split across three cards.

Minimal choices passes now that the plot windows sit in one row.

**Design specificity:** authored in the scenes, the sit and the closing lines. Generic where the app talks to a developer: the Headset card with the loop on and Signal details read like a status dump.

## What works

- **A pending stop says one thing,** on both tabs: "Sit ending" and Undo, the clock dimmed, no Paused, no pill.
- **The sit card while practising:** "Practising", the clock, "Now · Settled", Eyes, Pause and Stop.
- **The faded Flame:** nothing but the candle and the scene picker.
- **The closing lines over the snuffed candle,** with smoke rising.
- **The plot windows** in one row at 360 dp.
- **The notification** reads "Calibrating", with Pause and Stop, from the first second.

| The sit | A pending stop, Practice | The end, Practice |
|---|---|---|
| ![Sit card, settled](shots/06-sit-settled.png) | ![Sit ending over the flame](shots/15-flame-sit-ending.png) | ![Closing lines over the candle](shots/16-flame-closing.png) |

## Findings

No P0 or P1. Seven P2, five P3.

### P2

#### 1. The metric chips re-wrap during a sit

- **What I saw:** each shown chip carries its metric's latest value, and the value's width sets the chip's width.
  - When a value crosses 9 → 10 or 99 → 100, the row re-wraps.
  - In shots 07 and 08, four seconds apart, Settledness jumps from the first row to the second, and every chip below it moves down a row.
  - Earlier in the same sit, Meditation Proxy sat alone on its row at "44", then shared it with Settledness at "7" and "5".
- **Why it matters:**
  - A tap meant for Alertness lands on Drift and hides a line.
  - The card below jumps while you read the plot.
  - A practice about stillness gets a twitching legend.
- **Where:** `MetricChipRow` in [DashboardTab.kt](../../app/src/main/java/com/mordin/samathascope/DashboardTab.kt#L1355). The value has tabular figures but no reserved width. The function's KDoc also says the value sits "at the plot's right edge", which is stale.
- **Fix:**
  - Give every shown chip's value a fixed slot, as wide as "100" in tabular figures and right-aligned. A chip's width then changes only when it is shown or hidden, which is a tap the user made.
  - Correct the KDoc.
- **Command:** `/impeccable layout`
- **Fixed:**
  - Every shown chip's value sits in a slot as wide as "100" (tabular figures, SemiBold), right-aligned and reserved before the first score.
  - On the phone, three reads four seconds apart during a sit (Sinking 15 → 6 → 23, Drift 4 → 0 → 55) left every chip at the same bounds.
  - The KDoc now says what the chip does.
  - The chip cut you asked for went in with it.
    - The Dashboard shows six: Meditation Proxy, Settledness, Alertness, Mind wandering, Sinking and Face tension.
    - Developer options add Control, Drift, Artefact score and the two eSense scores. That makes eleven in all; this report first said twelve.
    - A saved line whose chip is hidden stays chosen and returns with developer options.
  - Checked by `MetricChipLayoutTest` (compiled).
  - Shots 25 (developer options on, mid-sit) and 26 (off).

| Now | Four seconds later |
|---|---|
| ![Chips, first wrap](shots/07-chips-a.png) | ![Chips, second wrap](shots/08-chips-b-4s-later.png) |

#### 2. One thing, many names: the signal words

- **Signal quality, five names on one screen:**
  - the dot: "Signal good / fair / poor"
  - the Diagnostics heading: "Signal reliability: High confidence (87%)", with "Clean signal" under it
  - "Moderate confidence" and "Low confidence"
  - "Mixed signal · don't trust quick swings" and "Weak signal · readings unsteady"
  - the reading "Signal contaminated", next to the Diagnostics line "Contaminated · feedback paused"
  - the metric "Quality confidence"
  - NeuroSky's "Poor signal (0 is best)", a few rows above the app's own "Poor contact"
- **The muscle signal, four names:**
  - the metric "Frontal tension"
  - "EMG proxy" and "Personalised EMG reference" in Signal details
  - "face tension" in the artefact capture's line, "Learns your blinks and face tension"
- **Mains hum, two names:**
  - the setting "Mains hum filter (50/60 Hz)"
  - the Signal details row "Line noise (50/60 Hz, diagnostics only)"
  - The setting's ⓘ uses both in one sentence: "Removes mains hum … Turn it on if line noise in Signal details stays high."
- **Artefacts:**
  - Signal details' "Total artefact score" is the metric "Artefact score".
  - "Blinks and transients" sits a few rows above "Personalised blink reference".
- **Why it matters:** "High confidence" beside "Signal good" asks whether these are two checks that can disagree. Each extra name is a small doubt.
- **Fix (your answers):**
  - **Signal quality:** one scale, Signal good / fair / poor / contaminated, on the dot, the Diagnostics heading ("Signal good · 87%") and the reading. The percentage keeps the name Quality confidence on its own chip and card only.
  - **The muscle signal:** "Face tension" everywhere, the metric included. Signal details reads "Face tension" and "Face tension reference"; the capture keeps "Learns your blinks and face tension". FT stays as the letters in the formula.
  - **Mains hum:** "Mains hum" everywhere. The Signal details row becomes "Mains hum".
  - **Artefacts:** "Artefact score" for the total; "Blink reference" for the blink line.
  - **The headset's own number** becomes "Headset contact (0 is best)".
  - Wording in [Appendix B](#appendix-b-short-lines-errors-and-dialog-texts).
- **Where:**
  - in [strings.xml](../../app/src/main/res/values/strings.xml): lines 37, 87–105, 134–135, 214 and 315
  - `MetricGlossaryTest` (its title-case list holds "Frontal Tension")
  - line 232 of the methodology
- **Command:** `/impeccable clarify`
- **Fixed:**
  - **Signal quality, one scale:**
    - The dot and the Diagnostics heading read the same: "Signal good · 99%" (shot 27).
    - A short line sits under fair, poor and contaminated.
    - Contaminated is a level of its own, drawn like poor.
    - Quality confidence has no Dashboard chip now, so it is named only on its card in Learn.
  - **New names:** Face tension, Mains hum, Artefact score, Blink reference, Face tension reference and Headset contact (0 is best).
  - **Old names:** `HelpTextTest` guards against their return.
  - **The methodology** names the code's terms beside the app's.

#### 3. The debug loop, said seven times

- **What I saw, with the loop on and the Headset card open (shots 22, 23):**
  - Bluetooth link: "Debug loop on"
  - Live signal stream: "Debug loop"
  - "Debug loop on · untick it to use the headset"
  - the disabled Connect button, relabelled "Debug loop on"
  - the "Use the debug loop" box
  - "Debug loop playing" under it
  - above it all, the sit card's "Debug loop · no headset needed"
- **Folded,** the card still says "Debug loop playing", under the sit card's own "Debug loop".
- **In Settings › Developer:**
  - a "Debug loop" heading over "Debug loop playing" (shot 18)
  - two ⓘ dialogs, Developer and Debug loop, that each explain the loop in one sentence of 116 and 123 characters
- **"Untick it"** points at a box three rows further down, past the disabled picker and buttons.
- **Fix (your answer):**
  - While the loop plays, the open card shows only the ticked "Use the debug loop", with "Playing · 60 s loop" under it.
  - The link rows, the device picker, Connect and Refresh devices hide until the box is unticked.
  - The folded line reads "Debug loop". The sit card's line stays.
  - In Settings, the Developer ⓘ goes (the switch says what it does), and so does the "Debug loop playing" line (the Dashboard says it).
- **The same pattern with a real headset (from the code, not tested):**
  - The sit card's "Live signal" and the folded "Headset · live signal" say the same thing.
  - While connecting, "Connecting…" shows three times: the sit card, the Headset card's helper and the button.
  - See [Appendix C](#appendix-c-duplicates).
- **Command:** `/impeccable distill`
- **Fixed:**
  - **The loop playing:**
    - Open, the Headset card shows only "Use the debug loop" and "Playing · 60 s loop" (shot 28). Folded, it reads "Debug loop".
    - Unticked, the rows, the picker and the buttons come back.
  - **Settings › Developer:**
    - No ⓘ, and no "Debug loop playing" line.
    - The capture button says why it is off: "Turn off the loop to capture" or "Connect the headset to capture".
  - **With a live headset:**
    - Folded, the card reads "Headset connected".
    - The stream values are short.
    - The Headset card's helper no longer repeats "Connecting…".
    - This wording is still untested on the phone.

| Headset card, loop on | Further down |
|---|---|
| ![Headset card with the debug loop](shots/22-headset-card-loop.png) | ![Use the debug loop, Debug loop playing](shots/23-headset-card-loop-2.png) |

#### 4. Said twice on one screen

- **The metric card (shot 09)** says "Calm and awake at once, on a clean signal." and then "Rises with: settledness and alertness both high, on a clean signal". In Learn the same card adds "It multiplies settledness by alertness, so it stays low unless both are high". That is one idea, three times.
- **The two eSense cards** are word for word the same. Their long line, "Shown on the plot only; never the feedback.", repeats the "Plot only" tag beside the title.
- **The idle explorer (shot 02)** shows the hint "Tap to show · hold to explain · drag to look back" over a plot that says "Lines appear once a sit is scored". It describes gestures that do nothing yet.
- **Idle Signal details (shot 03)** says "Readings appear once a sit is scored", then lists 17 rows of "—".
- **During a sit, Signal details' score bars** repeat the numbers on the chips above. Your answer: remove the bars.
- **Settings › Feedback (shot 17):** the card's title "Feedback" sits over the label "Feedback source".
- **Repeated facts:**
  - **"Practice sits are eyes-open",** in four places: the Practice pill, two Learn cards and Drift's fourth term.
  - **"Meditation Proxy is the default",** in three: the Feedback ⓘ, Learn's scoring card ("Meditation Proxy unless you change it") and the metric's own card ("The default feedback.").
  - **"Not a medical measure"** (Learn's first line) and "A training aid, not a medical device" (Learn's caveat card).
  - **The return, four ways:**
    - "Each return is the practice." (the closing card)
    - "Return is the practice" and "Noticing that you've wandered is the practice." (the Guide)
    - "Each return is one repetition of the exercise." (Learn)
- **Fix:**
  - Keep each fact where it is first needed. [Appendix C](#appendix-c-duplicates) names the one to keep in each case.
  - Settings' Feedback card is titled "Feedback source", with no second label.
  - **The empty states:**
    - The gesture hint appears once a line exists.
    - Idle Signal details shows the live signal, its three stream rows and one line where the readings will be.
- **Command:** `/impeccable distill`, and `/impeccable onboard` for the two empty states.
- **Fixed:**
  - **The MP card:** it opens "Calm and awake at once.", and its long line no longer repeats that.
  - **The eSense cards:** they lose their long line.
  - **The gesture hint:** it appears once a line exists.
  - **Idle Signal details:** the live signal, the headset's own numbers, battery and one waiting line.
  - **The score bars and the eSense rows:** gone (shot 27).
  - **Settings:** the card is titled "Feedback source".
  - **Repeats:** each repeated fact is cut to the place Appendix C names, and the exact duplicates are merged.

#### 5. The Sound view names each part three times

- **What I saw (shots 19–21):**
  - The view has three cards, one per aspect: Sound levels, Sound character, and How the sound follows you.
  - So "Sea and wind" heads a slider and two sub-groups, and Drops and Drone appear twice each.
  - There are eight ⓘ buttons in one view.
  - The ⓘ for "How the sound follows you" reads "When and how much the sound changes as you settle.", which is the title said again.
  - The Sea and wind ⓘ reads "When it fades: Early: it starts fading…", two colons deep, with a stray space before the paragraph break.
- **Fix (your answer): group by part.** Each part is named once, and the ⓘ count drops from eight to five (first written as four; Response keeps its own):
  - **Sound:** Sound during sits, Overall volume, Calibration chime and Preview. One ⓘ holds the levels note and the preview note.
  - **Sea and wind:** level, Movement, Noise colour, Quieter when settled by, When it fades. One ⓘ.
  - **Drops:** level and Kind. One ⓘ.
  - **Drone:** level and Key. One ⓘ.
  - **Response:** Quickly, Steadily, Slowly. Its ⓘ as now.
  - **Reset all sound settings** stays last.
- **Where:** the sound view in [SettingsTab.kt](../../app/src/main/java/com/mordin/samathascope/SettingsTab.kt#L68).
- **Command:** `/impeccable layout` for the regroup, and `/impeccable clarify` for the merged ⓘ texts in [Appendix B](#appendix-b-short-lines-errors-and-dialog-texts).
- **Fixed:**
  - **Five panels,** each named once with one ⓘ: Sound, Sea and wind, Drops, Drone, Response (shots 29, 30).
    - That makes five ⓘ, not the four this report first counted: Response keeps its own.
  - **Reset all sound settings** also resets Overall volume, and Undo restores both.
  - **`AdaptiveLayoutTest`** checks the view at font scale 2.0 and in landscape (compiled).

| Top | Middle | How the sound follows you |
|---|---|---|
| ![Audio and Sound levels](shots/19-sound-top.png) | ![Sound character](shots/20-sound-middle.png) | ![Sea and wind again](shots/21-sound-follows-you.png) |

#### 6. Information messages are still long

- **Length:**
  - 28 short lines are over 45 characters. Among the helpers the longest is 123 characters; among the errors, 106.
  - Every one is in [Appendix B](#appendix-b-short-lines-errors-and-dialog-texts), which roughly halves them. Examples:
    - "The headset isn't sending 512 samples a second, so a sit can't start. See the Headset card." becomes "Wrong sample rate · see Headset".
    - "Short calibration · scores stay neutral for about 20 s of clean signal" becomes "Short calibration · scores neutral for 20 s".
- **Units break from their numbers.**
  - Yesterday, "20 s" split across two lines in the short-calibration note.
  - Only two strings in the file use a no-break space. One is Practice's "Calibrating · 56 s"; the Dashboard's identical line is a separate string with a plain space.
  - Fix: merge the two strings, and put a no-break space before every unit (s, min, dB, Hz).
- **A status line with a full stop:** "Baseline calibration complete." becomes "Calibration done".
- **Command:** `/impeccable clarify` for the words, and `/impeccable harden` for the no-break spaces and a test that keeps them.
- **Fixed:**
  - **Appendix B's lines:** in, including the seven errors as fragments and "Calibration done".
  - **No-break spaces:** every unit now takes one, in 24 strings and two lines of code.
    - `UnitSpacingTest` keeps it so.
  - **`ShortLinesTest`:** covers the new lines.

#### 7. The closing lines hedge

- **What I saw:**
  - **The Dashboard (shot 11):** "You practised for 2 minutes / Settled for about 42 seconds / You came back about 2 times / Each return is the practice." The headline is set at display size and breaks before "minutes", leaving it alone on the second line.
  - **The Flame (shot 16):** "You came back 1 time".
- **Why it matters:**
  - "About 42" pairs a hedge with an exact number.
  - "1 time" reads like a counter, and "about 2 times" is clumsy English.
  - This is the best moment of the sit, and the orphaned word weakens it.
- **Fix (your answer): keep the sentences.**
  - Round the settled time to 10 seconds, so "about" is honest: "Settled for about 40 seconds".
  - Write the returns as words: "You came back once", "about twice", "about three times", then "about 4 times". The plural rules can't say "twice", so the code picks the string.
  - Size the headline to fit one line at 360 dp and font scale 1.0, with balanced breaks at larger text.
- **Command:** `/impeccable clarify` for the words, and `/impeccable typeset` for the headline.
- **Fixed:**
  - **On the phone:** "Settled for about 30 seconds" and "You came back about twice", with the headline on one line (shot 31).
  - **`ClosingLinesTest`:** covers the rounding and the words.
  - **`SitCardLayoutTest`:** checks the headline's line count (compiled).

| The end, Dashboard | The end, Practice |
|---|---|
| ![You practised for 2 / minutes](shots/11-closing-dashboard.png) | ![You came back 1 time](shots/16-flame-closing.png) |

### P3

#### 8. AI slop left in Learn, the Guide and the ⓘ dialogs

- **Fern, calibration:** "…while your baseline is measured, then the journey into its tip begins." "Journey" is decoration; say what the scene does.
- **Key terms:** "Samatha: tranquillity, a steady and bright stillness of mind." Three stacked qualities where one plain gloss would do.
- **Tower:** "Flatter, even stones: Calm and a rising trend." Vague, and unlike the Flame's "Rising calm."
- **Drop kinds ⓘ:** each simile repeats the name it explains:
  - "Bamboo: … like a struck bamboo tube"
  - "Tent: … like light rain on a tent"
  - "Tuned: Soft notes tuned to …"
- **Brain rhythms:** the aside "which takes a wave apart into the sine waves that add up to it", with a link to Fourier analysis right under the card.
- **The return card:** "(This is often called negative reinforcement; strictly, it is punishment.)" A correction nobody asked for.
- **The Guide's top card:** "How the scenes reflect the state". "The state" is the model's word.
- **An ⓘ that restates its title** ("How the sound follows you"), and the nested colons and stray space in the Sea and wind ⓘ (finding 5).
- **Fix:** [Appendix A](#appendix-a-learn-the-guide-and-the-metric-cards).
- **Command:** `/impeccable clarify`
- **Fixed:** Appendix A's wording, after checking it against the scenes.
  - **The Fern's guide** says the view moves slowly into its tip. It does, once the frond has opened.
  - **The Tower's** flatter stones read "Calm, and rising." The code weighs calm and its trend.

#### 9. Practice's calibration band grows mid-countdown

- **What I saw (shots 12, 13):**
  - At 58 s the band's top is at y 1758 px, with "Sit still with your eyes open." on one line.
  - At 35 s it is at 1674 px, with "Relax your face and close your eyes in 5…" on two lines.
  - So the band grows by 28 dp just as the countdown asks you to watch it.
  - Pause and Stop stay put, because the band grows upwards.
- **Where:** the Dashboard reserves the tallest instruction with `ReservedSlot`. Practice's `CalibrationControls` ([PracticeTab.kt](../../app/src/main/java/com/mordin/samathascope/practice/PracticeTab.kt#L670)) doesn't. The artefact prompts run from 26 to 57 characters and will do the same.
- **Fix:** reserve the tallest instruction's height in the band, for calibration and for the capture's prompts.
- **Command:** `/impeccable layout`
- **Fixed:**
  - **The band** reserves the height of the tallest of the five instructions and the seven prompts.
  - **On the Flame:**
    - The band's top stayed at y 1674 px, from "Sit still with your eyes open." (one line, 57 s) to "Relax your face and close your eyes in 6…" (two lines, 36 s).
    - Pause and Stop didn't move (shots 32, 33).
  - **`PracticeCalibrationLayoutTest`:** compiled.

#### 10. "Now · Uncertain"

- **What I saw:** a few seconds into a sit, the reading said "Now · Uncertain". That is the model's doubt, but it reads as if the sitter were unsure.
- **Fix (your answer):** show nothing. The slot keeps its height, as it does while paused. Signal details' "State" row can still say Uncertain.
- **Where:** `StateLabel.UNCERTAIN` in [DashboardTab.kt](../../app/src/main/java/com/mordin/samathascope/DashboardTab.kt#L1470).
- **Command:** `/impeccable clarify`
- **Fixed:**
  - **The reading slot** is blank for Uncertain. The State row keeps the word.
  - **`SitCardLayoutTest`:** covers it (compiled).
  - **Not seen on the phone:** the loop never read Uncertain during the check.

#### 11. The Eyes row stays lit

- **During calibration (shot 04),** Open and Closed are disabled but the row looks live.
- **While a stop is pending (shot 10),** the whole row is fully lit under "Sit ending".
- **Fix (your answer):** dim the row and make it untappable in both cases, keeping its height.
- **Command:** `/impeccable polish`
- **Fixed:**
  - **The row** dims to 0.55, the app's dimming value, and takes no taps during calibration or while a stop is pending. It keeps its height.
  - **Under "Sit ending":** the helper line is empty.
  - **On the phone:** a tap on Closed during calibration left Auto chosen (shots 34, 35).

#### 12. Smaller things

- **Re-tapping the tab you are on doesn't scroll back to the top.** With Signal details open, the Dashboard is four screens long.
- **The contaminated hint** says "check the headset's fit" while the debug loop is playing.
- **`MetricChipRow`'s KDoc is stale** (finding 1).
- **Left as they are:** Practice and the Dashboard rank calibration differently. On Practice the instruction is large and the countdown small; on the Dashboard it is the other way round. That reads as deliberate: Practice is for the eyes, the Dashboard for the clock.
- **Command:** `/impeccable polish`
- **Fixed:**
  - **Re-tapping a tab** scrolls it back to the top.
    - Checked on the phone for Dashboard (from Signal details), Learn and Settings.
    - Practice's scrolling panels use the same scroll state, but weren't tried.
  - **The contaminated hint** is hidden while the loop plays.
  - **The KDoc** is corrected.

## The sit as an emotional journey

| Moment | How it feels | Note |
|---|---|---|
| Ready | Clear | One headline, one button; "debug loop" twice on the folded screen |
| Calibration | **The peak** | Practice's band grows once, at 35 s |
| The sit | Calm on the card | The chips below it twitch |
| Stop | Safe and quiet | One message, Undo where Stop was |
| The end | Warm, with a hedge | "About 42 seconds", "1 time", an orphaned "minutes" |
| Settings afterwards | Busy | Sound repeats each part three times |

## Personas

**Jordan, first-timer**
- The idle Dashboard explains gestures that do nothing yet.
- "Signal reliability: High confidence (87%)" sits under a green dot that says "Signal good".
- The sit ends with "You came back 1 time".

**Sam, screen reader and low vision**
- The Sound view's eight ⓘ buttons are eight extra stops, and "About How the sound follows you" reads the title back.
- At large text, "20 s" can split across lines until the no-break spaces are in.
- The chips' growing values move their neighbours, which is harder still at 2× text.

**Casey, interrupted and one-handed**
- The chips move under the thumb during a sit.
- Stop, Undo and the notification work well for this persona.

**You, testing on the debug loop** (project-specific)
- The Headset card says "debug loop" six times, and "untick it" points three rows away.
- The contaminated hint asks you to check a headset you aren't wearing.

**A meditator reading Learn after a sit** (project-specific)
- They read that practice sits are eyes-open in two cards and a formula term.
- The return card ends on a pedantic parenthesis.

## Fix plan

**Done, 7 December:** every step below. Each finding's Fixed note says what changed.

With your answers folded in. Plan only, as you asked: nothing here starts until you say so. Names come first so that the regrouped views are built with their final words. Each step names the impeccable command that does it, and why that one.

0. ~~**`/impeccable init`: record the house style first (your answer).**~~ Done: [PRODUCT.md](../../PRODUCT.md), 7 December.
   - Why init: PRODUCT.md doesn't exist, so every command below reads the house style secondhand, from my notes and the copy tests.
   - PRODUCT.md takes the copy house style (now with errors as fragments), the terms ("sit", one name per thing, Face tension, Mains hum, the signal scale), British spelling, and the scenes being off-limits.
   - A short interview comes first; the answers in this report pre-fill most of it.
1. **`/impeccable clarify`: names first (findings 2, 10).**
   - Why clarify: these are word choices, and every later step builds on them.
   - One scale for signal quality (good / fair / poor / contaminated). Quality confidence keeps its name on its own chip and card.
   - Face tension: the metric, the glossary, Learn, Signal details and the capture line.
   - Mains hum, Artefact score, Blink reference, Headset contact.
   - "Uncertain" leaves the reading.
   - Update `MetricGlossaryTest`'s title-case list and line 232 of the methodology.
2. **`/impeccable distill`: say each thing once (3, 4).**
   - Why distill: the fix is removal, not rewording.
   - The Headset card shows only the switch while the loop plays.
   - Settings loses the Developer ⓘ and the duplicate loop line.
   - Signal details loses the score bars.
   - The Feedback card has one title.
   - Each repeated fact is cut to one place, and the exact-duplicate strings are merged ([Appendix C](#appendix-c-duplicates)).
3. **`/impeccable onboard`: the two empty states (4).**
   - Why onboard: it owns first-run and empty views.
   - The explorer's gesture hint appears once a line exists.
   - Idle Signal details shows the live signal, its stream rows and one waiting line instead of 17 dashes.
4. **`/impeccable layout`: what moves or repeats (1, 5, 9).**
   - Why layout: these are slots, grouping and rhythm.
   - The chips' fixed value slot.
   - The Sound view regrouped by part.
   - Practice's reserved instruction slot, for calibration and the capture.
5. **`/impeccable clarify`: the lines themselves (6, 7, 8).**
   - Appendix B: the short lines, the errors and the merged ⓘ texts.
   - Appendix A: Learn and the Guide.
   - The closing lines: rounded, once/twice.
   - New short lines go into `ShortLinesTest`.
6. **`/impeccable typeset`: two type fixes (6, 7).**
   - Why typeset: these are a type size and spacing, not words.
   - The closing headline on one line at 360 dp, with balanced breaks at large text.
   - A no-break space before every unit.
7. **`/impeccable harden`: edge cases for everything above.**
   - Every rewritten line and both regrouped views at font scale 2.0 and in landscape.
   - The error fragments added to `ShortLinesTest`.
   - The Headset card's other loop states: no loop yet, capturing, saved but off.
   - Returns above three ("about 4 times").
   - The tests listed below.
8. **`/impeccable polish`: the finish (11, 12).**
   - The Eyes row dimmed.
   - Re-tapping a tab scrolls to the top.
   - The stale KDoc, and the hint under the loop.
   - Then the docs (README, the methodology and a Fixed note per finding here) and a phone check with shots from 25.

**Not used this round, and why:**
- **`bolder`, `quieter`, `colorize`, `animate`, `delight` and `overdrive`:** the visual world and its motion are settled, the scene artwork is off-limits, and no finding asks for them.
- **`adapt`:** landscape and tablets weren't walked this time. Step 7 checks the two regrouped views in landscape; a full adapt pass would be its own round.
- **`audit`:** worth running after these fixes, for TalkBack on the regrouped Sound view and the chips, not before.
- **`optimize`:** nothing was slow.
- **`document`:** DESIGN.md (the visual system) can wait. Step 0 records the product and the copy rules, which is what this round's fixes lean on.

**Tests to add with the fixes** (instrumented ones compiled, not run):
- **`MetricChipLayoutTest`:** a shown chip keeps its bounds as its value goes 7 → 44 → 100.
- **`SitCardLayoutTest`:**
  - the Eyes row is disabled during calibration and while a stop is pending
  - "Uncertain" leaves the reading empty
- **`PracticeCalibrationLayoutTest`:** the band's top holds across all five instructions.
- **A unit test:** no string has a plain space between a number (or `%d`) and a unit.
- **`ShortLinesTest`:** gains the Appendix B lines.
- **`MetricGlossaryTest`:** "Face Tension" in its title-case list.
- **`HelpTextTest`:** "Practice sits … eyes open" appears in one Learn card only.

## Decisions recorded

**From your answers, 7 December:**
- **The closing lines:** sentences kept. Settled time is rounded to 10 s; returns are "once", "about twice", "about three times", then numbers. The headline fits one line at 360 dp.
- **The Sound view:** grouped by part, each part named once, five ⓘ instead of eight (first written as four).
- **The debug loop:** while it plays, the Headset card shows only its switch.
- **Signal quality:** good / fair / poor / contaminated. The percentage is Quality confidence, named only on its own chip and card.
- **"Uncertain":** the reading shows nothing.
- **The muscle signal:** "Face tension" everywhere, the metric included.
- **Signal details' score bars:** removed.
- **The Eyes row:** dimmed and untappable during calibration and while a stop is pending.
- **Errors:** fragments like the status lines, 45 characters or fewer, no closing full stop. This changes the house style, which kept errors as sentences.
- **PRODUCT.md:** `/impeccable init` ran first and recorded the house style. Your answers there: users are any meditator with the headset, the Theravada framing background only; what to protect is that sinking isn't rewarded, honesty about one electrode, and no gamification; the lasting constraints are offline always and usable with eyes half-closed. One headset and Android only are not fixed.
- **Scope:** plan only for now; no fixes start until you say so.
- **Then, the same day:** fix them all, and cut the Dashboard's chips to the ones a sitter reads.
  - **The chips:** six (Meditation Proxy, Settledness, Alertness, Mind wandering, Sinking, Face tension). Control, Drift, Artefact score and the eSense scores appear with developer options.
  - **Learn:** both groups always shown, the second headed "Other measures".
  - **Default lines for a new install:** Meditation Proxy, Settledness and Alertness.
  - **The Developer ⓘ:** removed.
  - **Reset all sound settings:** includes Overall volume; Undo restores both.

**Made while planning, open to change:**
- **"Mains hum"** for the filter and the row.
- **"Headset contact (0 is best)"** for NeuroSky's own number.
- **The drowsy-baseline note** keeps the consequence ("sinking will barely show") and drops "Sit up for a minute"; the Recalibrate button carries the action.
- **The explorer hint** keeps "drag to look back" at 49 characters, the one short line over 45, because "drag back" and "drag to rewind" both read worse. It shows only once a line exists.
- **With a live headset:** the folded line reads "Headset connected", and the rows read "Connected" and "On".

**Unchanged:**
- **Off-limits:** the artwork of the three scenes.

## What testing changed on the phone

- **The settings** were copied off first and written back at the end. The file matched the copy byte for byte.
- **The app** was reopened by an intent and left as found: on Learn's Metrics view, with the Headset card folded.
- **Three debug-loop sits were run, and recording is on, so they may be on the phone:**
  - **The first,** from the Dashboard, ran about two minutes of practice and ended with "You practised for 2 minutes".
  - **The second,** on the Flame, ran about a minute. My first tap on Stop came after the controls had faded, so it only brought them back; the next tap stopped it.
  - **The third** was stopped during calibration, with no closing card.
- **The phone** was found unlocked, with the app in front. Before each batch of taps I checked that it was the app in front.
- **Untouched:** the headset's pairing and the app's permissions.

## After the fixes

**Build:** 293 unit tests pass. The instrumented tests compile but were not run, since a run would wipe the phone's saved loop.

**Phone check:** Galaxy S21, 360 dp, font scale 1.0, dark theme, the saved debug loop.

- **The Headset card:** the open card with the loop on, the folded line, and the card with the loop off.
- **A Dashboard sit:**
  - the full calibration, with the Eyes row dimmed
  - about two minutes of practice, with the chips' bounds read three times
  - Signal details
  - Stop, then Undo
  - Stop again, and the closing card
- **Six chips:** developer options were turned off to show them, then back on.
- **Settings:** the Sound view and its first ⓘ.
- **Learn:** its two groups.
- **Re-tapping:** Dashboard, Learn and Settings.
- **A Flame sit:** through the calibration's prompt change, then stopped during calibration.

| Chips, developer options on | Six chips | Signal details |
|---|---|---|
| ![Eleven chips mid-sit](shots/25-after-chips-developer.png) | ![Six chips](shots/26-after-six-chips.png) | ![Signal good · 99%](shots/27-after-signal-details.png) |

| Headset, loop playing | Sound, top | Sound, bottom |
|---|---|---|
| ![Only the loop switch](shots/28-after-headset-loop.png) | ![Sound panel](shots/29-after-sound-top.png) | ![Drops, Drone, Response](shots/30-after-sound-bottom.png) |

| Closing card | Flame band, 57 s | Flame band, 36 s |
|---|---|---|
| ![You practised for 2 minutes](shots/31-after-closing.png) | ![One-line prompt](shots/32-after-flame-band-a.png) | ![Two-line prompt, same band](shots/33-after-flame-band-b.png) |

| Eyes, calibrating | Eyes, sit ending | Learn |
|---|---|---|
| ![Eyes row dimmed](shots/34-after-eyes-calibrating.png) | ![Eyes row dimmed under Sit ending](shots/35-after-eyes-stop.png) | ![Other measures](shots/36-after-learn.png) |

**Not checked on the phone:**
- the live-headset wording
- "Uncertain" left blank
- font scale 2.0 and landscape (covered by compiled tests only)
- the Fern and the Tower
- the light theme
- TalkBack

**What the check left on the phone:**
- **The settings:** copied off first and written back at the end. The file matched the copy byte for byte, and still did after the app was reopened.
- **Recordings:** recording is on, so the Dashboard sit is on the phone. The Flame sit was stopped during calibration, so it may be too.
- **The phone itself:** found unlocked on the home screen and left there. Before each batch of taps I checked that the app was in front.
- **Untouched:** the headset's pairing and the app's permissions.

---

## Appendix A: Learn, the Guide and the metric cards

Proposed text. Facts are unchanged.

- **Fern, calibration** (`guide_fern_unfurl_why`): "Calibration: the folded frond opens from its base while your baseline is measured, then the view rises into its tip."
  - Check on the phone what the scene does at that point before committing the wording.
- **Key terms, Samatha** (`learn_terms_body`): "Samatha: tranquillity, a mind both calm and clear. Here: relaxed and alert at once, the blend the sound and scenes reward."
- **Tower** (`guide_tower_stones_why`): "Calm, and rising."
  - It mirrors the Flame's "Rising calm.". Check it against the scene's input before committing.
- **Drop kinds ⓘ** (`drop_kind_*_helper`):
  - "Bamboo: hollow wooden knocks."
  - "Tent: dry ticks, like light rain."
  - "Tuned: soft notes in the drone's chord."
- **Brain rhythms** (`learn_bands_body`, its opening): "The app splits the signal into frequency bands (a Fourier transform) and measures how strong each band is against your baseline."
- **The return card** (`insight_return_long_body`): drop "(This is often called negative reinforcement; strictly, it is punishment.)".
- **The wandering cycle** (`learn_cycle_body`): drop "Each return is one repetition of the exercise." The closing card and the Guide say it.
- **The Guide's top card** (`practice_guide_common_title`): "What the scenes show".
- **How the scenes respond** (`learn_practice_body`): drop "Practice sits use the eyes-open baseline." "Alpha flips with the eyes" owns it.
- **Drift's fourth term** (`glossary_drift_score_term_4`): "the eyes sign: −1 with eyes closed, +1 with eyes open."
- **How the feedback is scored** (`learn_score_body`): drop "(Meditation Proxy unless you change it)".
- **How metrics work** (`learn_how_metrics_body`): "What each line measures and what moves it." The caveat card owns "not a medical device".
- **Meditation Proxy:**
  - short: "Calm and awake at once."
  - Rises with: "settledness and alertness both high, on a clean signal" (unchanged)
  - long: "The default feedback. Wandering, sinking and muscle noise each pull it down." The formula under it shows the product.
- **The eSense cards:** drop the long line "Shown on the plot only; never the feedback."; the "Plot only" tag says it.
- **Face tension's card:** the name changes. "Forehead and jaw muscle activity (EMG)." stays as its meaning.

## Appendix B: short lines, errors and dialog texts

**Short lines** (45 characters or fewer, no closing full stop):

| Key | Now | Chars | Proposed | Chars |
|---|---|---|---|---|
| `headset_status_helper_wrong_rate` | Wrong sample rate. Reconnect the headset, and check it is a MindWave Mobile 2. | 78 | Wrong sample rate · reconnect the headset | 41 |
| `session_start_blocked_wrong_rate` | The headset isn't sending 512 samples a second, so a sit can't start. See the Headset card. | 91 | Wrong sample rate · see Headset | 31 |
| `ready_step_allow_bluetooth` | Allow Bluetooth so the app can reach the headset. | 49 | Allow Bluetooth to reach the headset | 36 |
| `ready_step_pair` | No paired headset yet. Pair it in Android's Bluetooth settings, then come back. | 79 | No paired headset yet (the Bluetooth settings button under it says where) | 21 |
| `calibration_provisional_baseline` | Short calibration · scores stay neutral for about 20 s of clean signal | 70 | Short calibration · scores neutral for 20 s | 43 |
| `calibration_drowsy_baseline` | Drowsy baseline: this sit will barely show sinking. Sit up for a minute, then recalibrate. | 90 | Drowsy baseline · sinking will barely show | 42 |
| `calibration_phase_complete` | Baseline calibration complete. | 30 | Calibration done | 16 |
| `artifact_prompt_look_left_right` | Look left, right, left, right: one look per tick | 48 | Look left, right, left, right with the ticks | 44 |
| `artifact_prompt_look_up_down` | Look up, down, up, down: one look per tick | 42 | Look up, down, up, down with the ticks | 38 |
| `artifact_prompt_frown` | Frown and tense your forehead gently while the tone lasts | 57 | Frown gently while the tone lasts | 33 |
| `reliability_label` | Signal reliability: High confidence (87%) | 41 | Signal good · 87% | 17 |
| `reliability_message_medium` | Mixed signal · don't trust quick swings | 39 | Quick swings may be noise | 25 |
| `reliability_message_low` | Weak signal · readings unsteady | 31 | Readings unsteady | 17 |
| `reliability_message_contaminated` | Contaminated · feedback paused | 30 | Feedback paused (under "Signal contaminated") | 15 |
| `reliability_message_high` | Clean signal | 12 | (none: the heading says good) | – |
| `telemetry_poor_signal` | Poor signal (0 is best) | 23 | Headset contact (0 is best) | 27 |
| `telemetry_samples_per_second` | Samples/s | 9 | Samples a second | 16 |
| `diagnostic_artefacts_caption` | Artefacts: 0 is clean; higher is worse. | 39 | Artefacts · 0 is clean | 22 |
| `diagnostic_line` | Line noise (50/60 Hz, diagnostics only) | 39 | Mains hum | 9 |
| `diagnostic_emg` | EMG proxy | 9 | Face tension | 12 |
| `diagnostic_total` | Total artefact score | 20 | Artefact score | 14 |
| `personalized_blink_label` | Personalised blink reference | 28 | Blink reference | 15 |
| `personalized_emg_label` | Personalised EMG reference | 26 | Face tension reference | 22 |
| `headset_compact_replay` | Debug loop playing | 18 | Debug loop | 10 |
| `headset_status_helper_debug_replay` | Debug loop on · untick it to use the headset | 44 | (removed: the switch is the only thing shown) | – |
| `plot_none_shown` | Tap a name below to show its line. | 34 | Tap a name below to show its line | 33 |
| `summary_settled` | Settled for about 42 seconds | 28 | Settled for about 40 seconds (rounded to 10 s) | 28 |
| `summary_returns` | You came back about 2 times · You came back 1 time | – | You came back about twice · You came back once | – |

**Errors** (your answer: fragments like the status lines, 45 characters or fewer, no closing full stop):

| Key | Now | Chars | Proposed | Chars |
|---|---|---|---|---|
| `bt_error_off` | Bluetooth is off. Turn it on, then tap Refresh devices or Connect. | 66 | Bluetooth is off · turn it on, then Connect | 43 |
| `bt_error_invalid_address` | The selected device has an invalid Bluetooth address. Pick it again from the list. | 82 | Invalid device address · pick it again | 38 |
| `bt_error_connect_failed` | Could not connect to the headset. Check that it is switched on, paired and worn correctly, then try again. | 106 | Couldn't connect · check it's on and paired | 43 |
| `bt_error_connection_lost_sit_ended` | The headset connection was lost and didn't come back within a minute, so the sit ended. | 87 | Headset lost for a minute · the sit ended | 41 |
| `bt_error_connection_lost` | The headset connection was lost. | 32 | Headset lost | 12 |
| `share_failed` | Could not prepare the recording for sharing. | 44 | Couldn't prepare the recording | 30 |
| `bt_error_unavailable` | This device has no Bluetooth. | 29 | No Bluetooth on this phone | 26 |

**ⓘ texts after the Sound regroup** (full sentences):
- **Sound:** "0 dB is the designed balance; far left switches a part off. Preview plays these settings: slide from restless to settled to hear the change."
- **Sea and wind:** "Background noise that fades as you settle. Brown is the deepest, white the brightest. Quieter when settled by: how far it fades. When it fades: early starts as soon as you begin to settle; late waits until you are clearly settled, then fades fast."
- **Drops:** "Many and clearer when restless, a few soft ones when settled. Bamboo: hollow wooden knocks. Tent: dry ticks, like light rain. Tuned: soft notes in the drone's chord."
- **Drone:** "A low chord that wavers when you are restless and settles into a still fifth."
- **Response:** as now, with "(the default)" after Steadily in place of "The default."
- **Data and filters** (`notch_50_helper`): "Removes mains hum before the signal is analysed. Turn it on if mains hum in Signal details stays high."
- **Debug loop** (`debug_raw_replay_helper`, 123 → 98 characters): "Capture 60 s of live signal once, then play it in place of the headset to test without wearing it."

## Appendix C: duplicates

**Exact duplicates in strings.xml** (20 sets), with a verdict:

| Text | Keys | Verdict |
|---|---|---|
| Starting the debug loop… | `headset_status_helper_debug_replay_waiting`, `session_start_blocked_debug_replay_waiting` | Both on the Dashboard at once. Keep the sit card's; the Headset card shows only the switch (finding 3). |
| Debug loop playing | `headset_compact_replay`, `debug_raw_replay_status_active` | The folded line becomes "Debug loop"; the Settings line goes. |
| Debug loop | `eeg_stream_debug_replay`, `debug_raw_replay_title` | The stream row hides while the loop plays; keep the title. |
| Live signal | `eeg_stream_live`, `session_start_ready`, `section_raw_eeg`, `glossary_raw_plain_name` | Keep the sit card's line, the section title and the metric name. The stream row reads "On" (from the code, not tested). |
| Waiting for live signal | `eeg_stream_waiting_for_raw`, `session_start_blocked_waiting_for_stream` | On one screen. The stream row reads "Waiting". |
| Connecting… | `connecting`, `session_start_blocked_connecting` (plus "Connecting to the headset…" in the Headset card helper) | Three at once. Keep the sit card's and the button's; the Headset card helper goes while connecting. |
| Calibrating · %d s | `calibrating_countdown`, `practice_calibrating_label` (one has a no-break space) | Merge into one string, with the no-break space. |
| Paused | `sit_paused`, `practice_status_paused` | Merge: one word, one meaning. |
| Feedback source | `section_feedback_source`, `metric_source_eligible` | Keep both. The Settings card takes it as its title (finding 4). |
| NeuroSky's own score, for comparison. / NeuroSky eSense; method unpublished / Shown on the plot only; never the feedback. | the two eSense cards' short, source and long lines | Keep the short and source lines (each card is read alone); drop the long one (Appendix A). |
| drift, the model's first step (see its card). | `glossary_sinking_score_term_1`, `glossary_mind_wandering_score_term_1` | Keep: each card stands alone. |
| Mind wandering · Sinking · Settled | state, metric and preview names | Keep: the same thing under the same name is the rule working. |
| Fern · Tower | `practice_scene_fern(_long)`, `practice_scene_tower(_long)` | Keep: only the Flame has a long name. |
| Practice · Stop · Hide | tab and group; sit and preview; two panels | Keep: the same word in different places. |

**One fact in several places** (keep the first; cut the rest):

| Fact | Kept in | Cut from |
|---|---|---|
| Practice sits are eyes-open | the Practice pill; Learn "Alpha flips with the eyes" | Learn "How the scenes respond"; Drift's fourth term |
| Meditation Proxy is the default | the metric's card; the Feedback ⓘ | Learn "How the feedback is scored" |
| Not medical | Learn's caveat card | Learn's first line |
| Return is the practice | the closing card; the Guide card | Learn "The wandering cycle" |
| On a clean signal | Meditation Proxy's "Rises with" line | its short meaning |
| Plot only | the tag | the eSense long lines |
| The debug loop is on | the sit card's line; the switch | five other places (finding 3) |
| Score values | the chips | Signal details' bars |
