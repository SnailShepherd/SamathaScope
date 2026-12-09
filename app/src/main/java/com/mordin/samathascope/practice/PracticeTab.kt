package com.mordin.samathascope.practice

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import com.mordin.samathascope.SessionClosing
import com.mordin.samathascope.StopUndoRow
import com.mordin.samathascope.appHeading
import com.mordin.samathascope.secondsUntil
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import com.mordin.samathascope.COLUMN_MAX_WIDTH
import com.mordin.samathascope.ChoiceRow
import com.mordin.samathascope.LocalLayoutClass
import com.mordin.samathascope.WidthClass
import com.mordin.samathascope.cappedWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import com.mordin.samathascope.PlainProgressBar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import com.mordin.samathascope.ChevronMark
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mordin.samathascope.ARTEFACT_PROMPTS
import com.mordin.samathascope.CALIBRATION_INSTRUCTIONS
import com.mordin.samathascope.CALIBRATION_SECONDS
import com.mordin.samathascope.ChoiceButton
import com.mordin.samathascope.CompactActionButton
import com.mordin.samathascope.Panel
import com.mordin.samathascope.PracticeSceneKind
import com.mordin.samathascope.R
import com.mordin.samathascope.ReservedSlot
import com.mordin.samathascope.rememberTabLazyListState
import com.mordin.samathascope.rememberTabScrollState
import com.mordin.samathascope.UiState
import com.mordin.samathascope.ui.theme.DarkPatch
import kotlinx.coroutines.flow.StateFlow
import com.mordin.samathascope.ui.theme.AppButtonShape
import com.mordin.samathascope.ui.theme.AppPanelShape
import com.mordin.samathascope.AppTextButton

/**
 * The Practice tab: a page picker (the guide, then the scenes), the selected page, and a compact
 * session bar with the calibration controls. Sessions started here use the eyes-open baseline,
 * because the scenes are watched with open eyes.
 */
@Composable
internal fun PracticeTab(
  ui: UiState,
  neuroInput: StateFlow<NeuroInput?>,
  generation: StateFlow<Int>,
  scenes: PracticeSceneCache,
  onSelectScene: (PracticeSceneKind) -> Unit,
  onStartSession: () -> Unit,
  onTogglePause: () -> Unit,
  onStopSession: () -> Unit,
  onUndoStop: () -> Unit,
  onDismissSummary: () -> Unit,
  onSkipCalibration: () -> Unit,
  onCancelArtefactCapture: () -> Unit,
  onOpenDashboard: () -> Unit,
  onSceneEvents: (PracticeSceneKind, List<SceneEvent>) -> Unit,
  /** The one-time "Tap to show the controls" has just shown. */
  onFadeHintSeen: () -> Unit = {},
) {
  val generationValue by generation.collectAsStateWithLifecycle()
  // Bumped by Reset: the current scene starts afresh while the session runs on.
  var resetCount by remember { mutableIntStateOf(0) }
  val kind = ui.practiceScene
  // The end of the last sit, shown in place of the controls until Done.
  val summary = ui.sessionSummary?.takeIf { !ui.sessionRunning }
  val stopUndoUntil = ui.stopUndoUntilMs

  // A tall tower can be lost to a stray tap, so a reset can be taken back: for a few seconds the
  // Reset pill itself reads Undo. No snackbar, which would cover Pause and Stop.
  var pendingUndo by remember { mutableStateOf<ResetUndo?>(null) }
  LaunchedEffect(pendingUndo) {
    if (pendingUndo != null) {
      delay(RESET_UNDO_MS)
      pendingUndo = null
    }
  }
  val resetScene: () -> Unit = {
    val previous = scenes.reset(kind)
    resetCount++
    if (ui.sessionRunning) onSceneEvents(kind, listOf(SceneEvent("scene_reset")))
    pendingUndo = previous?.let { ResetUndo(kind, it, generationValue) }
  }
  val undoReset: () -> Unit = {
    pendingUndo?.let { undo ->
      // The generation is read now, at Undo: a session started meanwhile wins.
      if (generation.value == undo.generation) {
        scenes.restore(undo.kind, undo.previous, undo.generation)
        resetCount++
      }
    }
    pendingUndo = null
  }
  // Only the scene that was reset can take it back.
  val undoOffered = pendingUndo?.kind == kind

  // The screen must not time out while the user watches a scene during a session.
  val view = LocalView.current
  DisposableEffect(ui.sessionRunning) {
    view.keepScreenOn = ui.sessionRunning
    onDispose { view.keepScreenOn = false }
  }

  val layout = LocalLayoutClass.current

  // While a sit runs and nothing needs an answer, the controls over the scene fade a few seconds
  // after the last touch, and any touch brings them back. With TalkBack on, the recommended timeout
  // is endless, so they stay.
  val mayFade = ui.sessionRunning && !ui.sessionPaused && !ui.calibrating &&
    !ui.artefactCalibrationState.running && stopUndoUntil == null && summary == null
  val accessibility = LocalAccessibilityManager.current
  val fadeAfterMs = remember(accessibility) {
    accessibility?.calculateRecommendedTimeoutMillis(
      CONTROLS_FADE_MS,
      containsIcons = false,
      containsText = true,
      containsControls = true,
    ) ?: CONTROLS_FADE_MS
  }
  var touches by remember { mutableIntStateOf(0) }
  var controlsShown by remember { mutableStateOf(true) }
  // The first fade ever shows how to bring the controls back, once per install.
  var fadeHintShown by remember { mutableStateOf(false) }
  val fadeHintSeen by rememberUpdatedState(ui.practiceFadeHintSeen)
  val markFadeHintSeen by rememberUpdatedState(onFadeHintSeen)
  // A change of scene counts as a touch: arriving on a scene mid-sit, the controls are there and the
  // fade starts afresh. (A change of tab composes this tab anew, which does the same.)
  LaunchedEffect(mayFade, touches, fadeAfterMs, kind) {
    controlsShown = true
    fadeHintShown = false
    if (mayFade && fadeAfterMs != Long.MAX_VALUE) {
      delay(fadeAfterMs)
      controlsShown = false
      if (!fadeHintSeen && kind.isScene) {
        fadeHintShown = true
        // Marked at once, so leaving mid-hint doesn't bring it back.
        markFadeHintSeen()
        delay(FADE_HINT_MS)
        fadeHintShown = false
      }
    }
  }
  // Sees every touch on its way down, consuming none: the scene and the controls behave as before.
  val noteTouches = Modifier.pointerInput(Unit) {
    awaitEachGesture {
      awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
      touches++
    }
  }

  // The page picker: four choices, two by two when the space is narrow or the text large.
  val picker: @Composable () -> Unit = {
    ChoiceRow(PracticeSceneKind.entries) { option, itemModifier ->
      ChoiceButton(
        label = stringResource(sceneLabel(option)),
        selected = option == kind,
        onClick = { onSelectScene(option) },
        modifier = itemModifier.testTag("practice_scene_${option.storageValue}"),
      )
    }
  }

  // The scene (or the guide), filling whatever room [modifier] gives it.
  val page: @Composable (Modifier) -> Unit = { modifier ->
    if (kind.isScene) {
      val scene = remember(kind, generationValue, resetCount) { scenes.get(kind, generationValue) }
      // The fern unfurls while the baseline is calibrated.
      val calibration = if (ui.sessionRunning && ui.calibrating) {
        (CALIBRATION_SECONDS - ui.calibrationRemainingSec).coerceIn(0, CALIBRATION_SECONDS) / CALIBRATION_SECONDS.toFloat()
      } else {
        1f
      }
      SideEffect { scene.onCalibration(calibration) }
      Box(
        modifier = modifier
          .clip(AppPanelShape)
          .background(Color.Black)
          .then(noteTouches),
      ) {
        SceneCanvas(
          scene = scene,
          input = neuroInput,
          active = ui.sessionRunning,
          running = ui.sessionRunning && !ui.sessionPaused,
          onEvents = { events -> if (ui.sessionRunning) onSceneEvents(kind, events) },
          modifier = Modifier
            .fillMaxSize()
            .testTag("practice_scene_canvas"),
        )
        // The status on the left; Reset, which acts on the scene rather than the sit, on the right.
        // Neither while the closing lines show: the end of a sit stays quiet.
        androidx.compose.animation.AnimatedVisibility(
          visible = summary == null && controlsShown,
          enter = fadeIn(tween(CONTROLS_FADE_IN_MS)),
          exit = fadeOut(tween(CONTROLS_FADE_OUT_MS)),
          modifier = Modifier.align(Alignment.TopStart),
        ) {
          SceneTopRow(
            ui = ui,
            dark = isDarkScene(kind),
            undoOffered = undoOffered,
            onReset = resetScene,
            onUndoReset = undoReset,
            onOpenDashboard = onOpenDashboard,
          )
        }
        // Where the band was, the first time it fades; it takes no touches itself.
        androidx.compose.animation.AnimatedVisibility(
          visible = fadeHintShown && !controlsShown,
          enter = fadeIn(tween(FADE_HINT_IN_MS, delayMillis = CONTROLS_FADE_OUT_MS)),
          exit = fadeOut(tween(CONTROLS_FADE_OUT_MS)),
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 24.dp),
        ) {
          SceneTag(
            text = stringResource(R.string.practice_fade_hint),
            dark = isDarkScene(kind),
            style = MaterialTheme.typography.bodyMedium,
            horizontalPadding = 16.dp,
            verticalPadding = 8.dp,
            modifier = Modifier.testTag("practice_fade_hint"),
          )
        }
      }
    } else {
      PracticeGuide(modifier = modifier)
    }
  }

  // Start alone before a sit; during one, Pause leads and Stop is the quieter, outlined choice. A
  // pending stop shows its Undo instead.
  val sessionButtons: @Composable () -> Unit = {
    when {
      !ui.sessionRunning -> CompactActionButton(
        label = stringResource(R.string.start_session),
        enabled = ui.eegStreamReady,
        filled = true,
        onClick = onStartSession,
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("practice_start_session"),
      )
      stopUndoUntil != null -> StopUndoRow(untilMs = stopUndoUntil, onUndo = onUndoStop)
      else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        CompactActionButton(
          label = stringResource(if (ui.sessionPaused) R.string.resume_session else R.string.pause_session),
          // Nothing to resume into while the headset is away; the sit resumes when it returns.
          enabled = ui.linkHoldUntilMs == null,
          filled = true,
          onClick = onTogglePause,
          modifier = Modifier
            .weight(2f)
            .height(48.dp)
            .testTag("practice_pause_session"),
        )
        CompactActionButton(
          label = stringResource(R.string.stop_session),
          enabled = true,
          filled = false,
          onClick = onStopSession,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("practice_stop_session"),
        )
      }
    }
  }

  val calibrationControls: @Composable () -> Unit = {
    // Nothing to calibrate while the sit is ending.
    if (stopUndoUntil == null) {
      CalibrationControls(
        ui = ui,
        onSkipCalibration = onSkipCalibration,
        onCancelArtefactCapture = onCancelArtefactCapture,
      )
    }
  }

  // The controls in the flow (beside the scene, or under the guide), or the closing lines in their place.
  val controlsInFlow: @Composable () -> Unit = {
    if (summary != null) {
      SessionClosing(summary, onDone = onDismissSummary, doneTag = "practice_summary_done")
    } else {
      calibrationControls()
      sessionButtons()
    }
  }

  if (layout.sideBySide) {
    // A phone on its side, or a tablet: the scene takes the full height, with the picker and the
    // session controls in a column beside it, so neither squeezes the other. The column covers
    // nothing, so only the scene's own top row fades.
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      page(Modifier.weight(1f).fillMaxHeight())
      LazyColumn(
        state = rememberTabLazyListState(),
        modifier = Modifier
          .width(if (layout.width == WidthClass.EXPANDED) SIDE_PANEL_WIDE else SIDE_PANEL_NARROW)
          .fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        item { picker() }
        item { controlsInFlow() }
      }
    }
  } else {
    // A phone held upright (or a tablet held upright): the scene fills the width and the whole
    // height; the calibration box and the session bar sit over its bottom edge, in a translucent
    // band from side to side, so they never take space from the scene. On the guide page they stay
    // in the flow.
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Box(modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH)) { picker() }
      if (kind.isScene) {
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            // The band follows the scene's rounded corners.
            .clip(AppPanelShape)
            // Touches on the band count too: using the controls keeps them in view.
            .then(noteTouches),
        ) {
          page(Modifier.fillMaxSize())
          if (summary != null) {
            // Once the scene has begun to settle (the candle snuffed), the end of the sit fades in
            // where the controls were.
            val shown = remember(summary) { MutableTransitionState(false).apply { targetState = true } }
            // Qualified: inside the Column, the ColumnScope variant would be picked and fail.
            androidx.compose.animation.AnimatedVisibility(
              visibleState = shown,
              enter = fadeIn(tween(durationMillis = 800, delayMillis = 1_500, easing = LinearOutSlowInEasing)),
              modifier = Modifier.align(Alignment.BottomCenter),
            ) {
              val dark = isDarkScene(kind)
              SceneBand(dark = dark, closing = true) {
                SessionClosing(summary, onDone = onDismissSummary, doneTag = "practice_summary_done", onScene = dark)
              }
            }
          } else {
            androidx.compose.animation.AnimatedVisibility(
              visible = controlsShown,
              enter = fadeIn(tween(CONTROLS_FADE_IN_MS)),
              exit = fadeOut(tween(CONTROLS_FADE_OUT_MS)),
              modifier = Modifier.align(Alignment.BottomCenter),
            ) {
              SceneBand(dark = isDarkScene(kind)) {
                calibrationControls()
                sessionButtons()
              }
            }
          }
        }
      } else {
        page(Modifier.weight(1f).fillMaxWidth())
        Column(
          modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          controlsInFlow()
        }
      }
    }
  }
}

/** How long the controls over a scene stay after the last touch during a running sit. */
private const val CONTROLS_FADE_MS = 5_000L
private const val CONTROLS_FADE_IN_MS = 200
private const val CONTROLS_FADE_OUT_MS = 600

/** How long the one-time "Tap to show the controls" stays, and how it comes in after the fade. */
private const val FADE_HINT_MS = 4_000L
private const val FADE_HINT_IN_MS = 400

/**
 * Whether a scene's ground is dark: every scene in the dark theme (by the same test the scenes use
 * to pick their palette), and the Flame in both, whose wall stays a muted teal in the light theme.
 */
@Composable
private fun isDarkScene(kind: PracticeSceneKind): Boolean =
  kind == PracticeSceneKind.KASINA || MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * The scene's top row: the status pill on the left (hidden while the band carries the calibration
 * or capture prompt), Reset on the right, which reads Undo for a few seconds after a reset
 * ([undoOffered]). With no live signal, the pill is a button to the Dashboard, where the headset
 * is connected. [dark] says which pill style suits the ground ([scenePillStyle]).
 */
@Composable
private fun SceneTopRow(
  ui: UiState,
  dark: Boolean,
  undoOffered: Boolean,
  onReset: () -> Unit,
  onUndoReset: () -> Unit,
  onOpenDashboard: () -> Unit,
) {
  val promptInBand = ui.sessionRunning && !ui.sessionPaused && (ui.calibrating || ui.artefactCalibrationState.running)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 4.dp),
  ) {
    when {
      promptInBand -> Spacer(Modifier.weight(1f))
      !ui.sessionRunning && !ui.eegStreamReady -> {
        Box(modifier = Modifier.weight(1f)) {
          ScenePill(
            text = stringResource(R.string.practice_status_no_stream),
            dark = dark,
            onClick = onOpenDashboard,
            onClickLabel = stringResource(R.string.practice_open_dashboard_label),
            leadsAway = true,
            modifier = Modifier.testTag("practice_open_dashboard"),
          )
        }
      }
      else -> {
        Box(modifier = Modifier.weight(1f)) {
          practiceStatus(ui)?.let { status ->
            SceneTag(
              text = status,
              dark = dark,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.testTag("practice_status"),
            )
          }
        }
      }
    }
    // Only while a sit runs past calibration is there a grown scene to reset (or a reset to undo);
    // and not while it is ending, when the band's Undo is the one thing to press.
    if ((undoOffered || (ui.sessionRunning && !ui.calibrating)) && ui.stopUndoUntilMs == null) {
      ScenePill(
        text = stringResource(if (undoOffered) R.string.undo else R.string.practice_reset_scene),
        dark = dark,
        onClick = if (undoOffered) onUndoReset else onReset,
        announce = true,
        modifier = Modifier
          .padding(start = 8.dp)
          .testTag(if (undoOffered) "practice_undo_reset" else "practice_reset_scene"),
      )
    }
  }
}

/** A reset that can still be taken back: the scene it replaced, and the generation it belonged to. */
private class ResetUndo(val kind: PracticeSceneKind, val previous: PracticeScene, val generation: Int)

/** How long Reset reads Undo after a reset. */
private const val RESET_UNDO_MS = 5_000L

/**
 * How a pill over a scene is drawn. Over a dark ground, a dark scrim and white text. Over a light
 * one, the band's paper and dark text, with a hairline so the pill keeps its shape on the pale
 * Tower and Fern: part of the watercolour, not a grey blot on it.
 */
private class ScenePillStyle(val fill: Color, val content: Color, val border: BorderStroke?)

@Composable
private fun scenePillStyle(dark: Boolean): ScenePillStyle {
  val colors = MaterialTheme.colorScheme
  return if (dark) {
    ScenePillStyle(fill = Color.Black.copy(alpha = 0.45f), content = Color.White.copy(alpha = 0.92f), border = null)
  } else {
    ScenePillStyle(
      fill = colors.background.copy(alpha = PAPER_ALPHA),
      content = colors.onSurface,
      border = BorderStroke(1.dp, colors.outline.copy(alpha = HAIRLINE_ALPHA)),
    )
  }
}

/** The pill's fill and outline, on a modifier. */
private fun Modifier.scenePill(style: ScenePillStyle): Modifier =
  clip(PillShape)
    .background(style.fill)
    .then(if (style.border != null) Modifier.border(style.border, PillShape) else Modifier)

/**
 * A pill button over the scene, styled for its ground by [dark]. [onClickLabel] tells TalkBack what
 * a tap does when the text alone doesn't; [leadsAway] adds a chevron for a pill that opens another
 * tab; [announce] makes a change of its text heard (Reset turning into Undo).
 */
@Composable
private fun ScenePill(
  text: String,
  dark: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  onClickLabel: String? = null,
  leadsAway: Boolean = false,
  announce: Boolean = false,
) {
  val style = scenePillStyle(dark)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
      .minimumInteractiveComponentSize()
      .scenePill(style)
      .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
      .then(if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
      .padding(horizontal = 14.dp, vertical = 6.dp),
  ) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = style.content)
    if (leadsAway) ChevronMark(style.content)
  }
}

/** A pill over the scene that only says something: the status, or the one-time fade hint. */
@Composable
private fun SceneTag(
  text: String,
  dark: Boolean,
  style: TextStyle,
  modifier: Modifier = Modifier,
  horizontalPadding: Dp = 12.dp,
  verticalPadding: Dp = 6.dp,
) {
  val pill = scenePillStyle(dark)
  Text(
    text = text,
    style = style,
    color = pill.content,
    modifier = modifier
      .scenePill(pill)
      .padding(horizontal = horizontalPadding, vertical = verticalPadding),
  )
}

/**
 * A translucent band across the bottom of a scene, edge to edge; on a wide screen its content keeps
 * to the column width, centred. Dark over a dark ground ([dark], from [isDarkScene]); over a light
 * one it is the page's own paper, so it reads as part of the watercolour rather than a grey smudge
 * on it. A dark band in the light theme lends its controls the dark palette, so they keep their
 * contrast. [closing] makes it a little denser for the closing lines.
 */
@Composable
private fun SceneBand(
  dark: Boolean,
  modifier: Modifier = Modifier,
  closing: Boolean = false,
  content: @Composable ColumnScope.() -> Unit,
) {
  val lightTheme = MaterialTheme.colorScheme.background.luminance() >= 0.5f
  val scrim = if (dark) {
    Color.Black.copy(alpha = if (closing) 0.55f else 0.35f)
  } else {
    MaterialTheme.colorScheme.background.copy(alpha = if (closing) 0.9f else PAPER_ALPHA)
  }
  val band: @Composable () -> Unit = {
    Box(
      modifier = modifier
        .fillMaxWidth()
        .background(scrim)
        .padding(12.dp),
    ) {
      CompositionLocalProvider(LocalContentColor provides if (dark) Color.White else MaterialTheme.colorScheme.onSurface) {
        Column(
          modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          content = content,
        )
      }
    }
  }
  if (dark && lightTheme) DarkPatch(band) else band()
}

private val PillShape = AppButtonShape

/** The page's paper over a light scene: the band and the pills share it. */
private const val PAPER_ALPHA = 0.82f

/** The pills' outline over a light scene. */
private const val HAIRLINE_ALPHA = 0.5f

/**
 * The prompt while the baseline is calibrated, or while the artefact capture runs: said once, large,
 * in the band (the top pill steps aside), with its Skip or Cancel.
 */
@Composable
private fun CalibrationControls(
  ui: UiState,
  onSkipCalibration: () -> Unit,
  onCancelArtefactCapture: () -> Unit,
) {
  val artefact = ui.artefactCalibrationState
  val quiet = LocalContentColor.current.copy(alpha = 0.78f)
  when {
    !ui.sessionRunning -> Unit
    ui.calibrating -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          stringResource(R.string.calibrating_countdown, ui.calibrationRemainingSec),
          style = MaterialTheme.typography.labelLarge,
          color = quiet,
          modifier = Modifier.weight(1f),
        )
        AppTextButton(onClick = onSkipCalibration, modifier = Modifier.testTag("practice_skip_calibration")) {
          Text(stringResource(R.string.skip_calibration))
        }
      }
      PromptSlot(ui.calibrationInstruction, tag = "practice_calibration_prompt")
      PlainProgressBar(
        progress = { (CALIBRATION_SECONDS - ui.calibrationRemainingSec).coerceIn(0, CALIBRATION_SECONDS) / CALIBRATION_SECONDS.toFloat() },
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 6.dp),
      )
    }
    artefact.running -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          stringResource(R.string.artefact_task_progress, artefact.completedPrompts + 1, artefact.totalPrompts, artefact.remainingSec),
          style = MaterialTheme.typography.labelLarge,
          color = quiet,
          modifier = Modifier.weight(1f),
        )
        AppTextButton(onClick = onCancelArtefactCapture, modifier = Modifier.testTag("practice_cancel_artefact")) {
          Text(stringResource(R.string.artefact_cancel))
        }
      }
      PromptSlot(artefact.promptLabel, tag = "practice_artefact_prompt")
      PlainProgressBar(
        progress = { artefact.progress },
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 6.dp),
      )
    }
    else -> Unit
  }
}

/**
 * The band's one large prompt, in room for the tallest of every calibration instruction and every
 * capture prompt, so the band holds its size as the prompts change, and from the capture into the
 * calibration (critique of 7 December 2026, finding 9). The band grows upwards, so a changing
 * height would move its top under the eyes just as the countdown asks you to watch it.
 */
@Composable
private fun PromptSlot(text: String, tag: String) {
  val style = MaterialTheme.typography.titleLarge
  ReservedSlot(
    reserve = {
      CALIBRATION_INSTRUCTIONS.forEach { Text(stringResource(it, 9), style = style, modifier = Modifier.fillMaxWidth()) }
      ARTEFACT_PROMPTS.forEach { Text(stringResource(it), style = style, modifier = Modifier.fillMaxWidth()) }
      Text(text, style = style, modifier = Modifier.fillMaxWidth())
    },
  ) {
    Text(
      text,
      style = style,
      modifier = Modifier
        .fillMaxWidth()
        .appHeading()
        .semantics { liveRegion = LiveRegionMode.Polite }
        .testTag(tag),
    )
  }
}

/** The Guide page: how the scenes listen, the return insight, and what drives each visual. */
@Composable
private fun PracticeGuide(
  modifier: Modifier = Modifier,
) {
  val intro: @Composable () -> Unit = {
    Panel {
      GuideTitle(R.string.practice_guide_common_title)
      Text(stringResource(R.string.practice_guide_common_body), style = MaterialTheme.typography.bodyMedium)
    }
    Panel {
      GuideTitle(R.string.insight_return_title)
      Text(stringResource(R.string.insight_return_short), style = MaterialTheme.typography.bodyMedium)
    }
  }
  val kasina: @Composable () -> Unit = {
    GuideScene(
      title = R.string.practice_scene_kasina_long,
      rows = listOf(
        R.string.guide_kasina_ember to R.string.guide_kasina_ember_why,
        R.string.guide_kasina_flicker to R.string.guide_kasina_flicker_why,
        R.string.guide_kasina_bright to R.string.guide_kasina_bright_why,
        R.string.guide_kasina_swell to R.string.guide_kasina_swell_why,
        R.string.guide_kasina_halo to R.string.guide_kasina_halo_why,
        R.string.guide_kasina_grey to R.string.guide_kasina_grey_why,
        R.string.guide_kasina_smoke to R.string.guide_kasina_smoke_why,
        R.string.guide_kasina_resting to R.string.guide_kasina_resting_why,
        R.string.guide_kasina_unlit to R.string.guide_kasina_unlit_why,
      ),
    )
  }
  val fern: @Composable () -> Unit = {
    GuideScene(
      title = R.string.practice_scene_fern_long,
      rows = listOf(
        R.string.guide_fern_unfurl to R.string.guide_fern_unfurl_why,
        R.string.guide_fern_sway to R.string.guide_fern_sway_why,
        R.string.guide_fern_leaves to R.string.guide_fern_leaves_why,
        R.string.guide_fern_blossom to R.string.guide_fern_blossom_why,
        R.string.guide_fern_return to R.string.guide_fern_return_why,
        R.string.guide_fern_grey to R.string.guide_fern_grey_why,
        R.string.guide_mist to R.string.guide_mist_why,
      ),
    )
  }
  val tower: @Composable () -> Unit = {
    GuideScene(
      title = R.string.practice_scene_tower_long,
      rows = listOf(
        R.string.guide_tower_start to R.string.guide_tower_start_why,
        R.string.guide_tower_sway to R.string.guide_tower_sway_why,
        R.string.guide_tower_stones to R.string.guide_tower_stones_why,
        R.string.guide_tower_sky to R.string.guide_tower_sky_why,
        R.string.guide_tower_line to R.string.guide_tower_line_why,
        R.string.guide_tower_moss to R.string.guide_tower_moss_why,
        R.string.guide_mist to R.string.guide_mist_why,
      ),
    )
  }

  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val spacing = Arrangement.spacedBy(16.dp)
    if (maxWidth >= GUIDE_TWO_COLUMNS) {
      // On a tablet, two columns: the introduction and the kasina, then the fern and the tower.
      Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberTabScrollState())) {
        Row(horizontalArrangement = spacing) {
          Column(verticalArrangement = spacing, modifier = Modifier.weight(1f)) {
            intro()
            kasina()
          }
          Column(verticalArrangement = spacing, modifier = Modifier.weight(1f)) {
            fern()
            tower()
          }
        }
      }
    } else {
      LazyColumn(
        state = rememberTabLazyListState(),
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = spacing,
      ) {
        item(key = "guide_intro") { intro() }
        item(key = "guide_kasina") { kasina() }
        item(key = "guide_fern") { fern() }
        item(key = "guide_tower") { tower() }
      }
    }
  }
}

/** Width of the controls column beside a scene: a phone on its side, and a tablet. */
private val SIDE_PANEL_NARROW = 264.dp
private val SIDE_PANEL_WIDE = 320.dp

/** The guide splits into two columns from this width. */
private val GUIDE_TWO_COLUMNS = 720.dp

@Composable
private fun GuideScene(title: Int, rows: List<Pair<Int, Int>>, extra: @Composable () -> Unit = {}) {
  Panel {
    GuideTitle(title)
    rows.forEach { (what, why) ->
      // Each sign and its meaning is one unit, stacked rather than side by side: on a phone the
      // two columns wrapped the sign onto two lines and broke the row rhythm (8 December 2026).
      // A little air between pairs, none inside them.
      Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 6.dp)) {
        Text(
          stringResource(what),
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(stringResource(why), style = MaterialTheme.typography.bodyMedium)
      }
    }
    extra()
  }
}

@Composable
private fun GuideTitle(text: Int) {
  Text(
    stringResource(text),
    style = MaterialTheme.typography.titleLarge,
    modifier = Modifier.padding(bottom = 2.dp).appHeading(),
  )
}

/**
 * The status pill's text, or null for none: nothing during a sit until practice begins (the band
 * carries the lead-in), apart from a pause or a lost headset, and nothing while a stop is pending.
 * Then the practice clock, from 0:00.
 */
@Composable
private fun practiceStatus(ui: UiState): String? {
  val practised = ui.practiceElapsedSec
  return when {
    !ui.sessionRunning && !ui.eegStreamReady -> stringResource(R.string.practice_status_no_stream)
    !ui.sessionRunning -> stringResource(R.string.practice_status_ready)
    // A stop that can still be undone: the band's "Sit ending" is the one message.
    ui.stopUndoUntilMs != null -> null
    ui.linkHoldUntilMs != null -> stringResource(R.string.link_hold_countdown, secondsUntil(ui.linkHoldUntilMs))
    ui.sessionPaused -> stringResource(R.string.sit_paused)
    practised == null -> null
    else -> stringResource(R.string.practice_status_running, practised / 60, practised % 60)
  }
}

private fun sceneLabel(kind: PracticeSceneKind): Int = when (kind) {
  PracticeSceneKind.GUIDE -> R.string.practice_scene_guide
  PracticeSceneKind.KASINA -> R.string.practice_scene_kasina
  PracticeSceneKind.FERN -> R.string.practice_scene_fern
  PracticeSceneKind.TOWER -> R.string.practice_scene_tower
}
