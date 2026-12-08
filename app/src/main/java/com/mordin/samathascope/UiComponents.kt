package com.mordin.samathascope

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.ui.graphics.Shape
import com.mordin.samathascope.ui.theme.AppButtonShape
import com.mordin.samathascope.ui.theme.LocalAppFonts

// Small building blocks shared by the tabs.

/** Marks a text as a heading, so accessibility services can navigate a screen by its headings. */
internal fun Modifier.appHeading() = semantics { heading() }

/**
 * Lays a child out [by] shorter at the top and bottom than it draws, so a 48 dp touch target can
 * overhang a 32 dp heading row instead of padding it out. Touches still reach the whole target.
 */
internal fun Modifier.overhang(by: Dp) = layout { measurable, constraints ->
  val placeable = measurable.measure(constraints.copy(minHeight = 0))
  val cut = by.roundToPx()
  layout(placeable.width, (placeable.height - 2 * cut).coerceAtLeast(0)) { placeable.place(0, -cut) }
}


/** A panel's fill: the top tonal surface in the dark theme, white in the light one. */
@Composable
internal fun panelContainerColor(): Color {
  val scheme = MaterialTheme.colorScheme
  return if (scheme.background.luminance() < 0.5f) scheme.surfaceContainerHighest else scheme.surface
}

/** The hairline around a panel: a full border in the outline tint, so the card edge reads on the wash. */
@Composable
internal fun panelBorder(): BorderStroke =
  BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

/**
 * A single-line label that shrinks its font to fit instead of wrapping or clipping, but never below
 * [MIN_FITTED_FONT]: shrinking further would undo the user's text size. Rows that might not fit at
 * that size wrap instead (see [ChoiceRow]).
 */
@Composable
internal fun FittedLabel(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleSmall) {
  val max = style.fontSize
  val min = if (max.isSpecified && max.value < MIN_FITTED_FONT.value) max else MIN_FITTED_FONT
  BasicText(
    text = text,
    style = style.copy(color = LocalContentColor.current),
    maxLines = 1,
    softWrap = false,
    autoSize = TextAutoSize.StepBased(minFontSize = min, maxFontSize = max, stepSize = 0.5.sp),
    modifier = modifier,
  )
}

private val MIN_FITTED_FONT = 12.sp

/**
 * A one-of-several choice button whose label always fits on one line, at the same 40 dp height in
 * every row of the app (decided 8 December 2026): the buttons are wide, so the smaller height costs
 * no accuracy. Its selection is announced, not only drawn. While disabled, the selected choice
 * keeps its fill (so the current choice stays readable) and the others fade.
 */
@Composable
internal fun ChoiceButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val padding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
  val choiceModifier = modifier
    .heightIn(min = 40.dp)
    .semantics { this.selected = selected }
  if (selected) {
    val colors = MaterialTheme.colorScheme
    AppButton(
      onClick = onClick,
      enabled = enabled,
      contentPadding = padding,
      colors = ButtonDefaults.buttonColors(disabledContainerColor = colors.primary, disabledContentColor = colors.onPrimary),
      modifier = choiceModifier,
    ) {
      FittedLabel(label, style = MaterialTheme.typography.labelLarge)
    }
  } else {
    AppOutlinedButton(
      onClick = onClick,
      enabled = enabled,
      contentPadding = padding,
      colors = ButtonDefaults.outlinedButtonColors(disabledContentColor = disabledContent()),
      modifier = choiceModifier,
    ) {
      FittedLabel(label, style = MaterialTheme.typography.labelLarge)
    }
  }
}

/**
 * Equal-width choices in one row while each gets at least [minItemWidth] (scaled with the text
 * size), otherwise in balanced rows (five become three and two, not four and one). [item] gets the
 * modifier that shares out the row's width.
 */
/**
 * How [optionCount] choices share [maxWidth]: as many per row as fit at [minItemWidth] each
 * (never more than [optionCount]), balanced over the rows, so five become three and two, not
 * four and one. Returns rows to items-per-row.
 */
internal fun choiceRowLayout(optionCount: Int, maxWidth: Dp, minItemWidth: Dp, spacing: Dp): Pair<Int, Int> {
  val count = optionCount.coerceAtLeast(1)
  val fit = ((maxWidth + spacing) / (minItemWidth + spacing)).toInt().coerceIn(1, count)
  val rows = (count + fit - 1) / fit
  val perRow = (count + rows - 1) / rows.coerceAtLeast(1)
  return rows to perRow
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ChoiceRow(
  options: List<T>,
  modifier: Modifier = Modifier,
  minItemWidth: Dp = 64.dp,
  spacing: Dp = 8.dp,
  item: @Composable (option: T, itemModifier: Modifier) -> Unit,
) {
  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val minWidth = minItemWidth * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val (rows, perRow) = choiceRowLayout(options.size, maxWidth, minWidth, spacing)
    // One group of choices for accessibility services.
    val group = Modifier
      .fillMaxWidth()
      .selectableGroup()
    if (rows == 1) {
      // One row: exact shares of the width. A FlowRow would wrap on each button's own 58 dp
      // minimum before it ever shared the width out.
      Row(horizontalArrangement = Arrangement.spacedBy(spacing), modifier = group) {
        options.forEach { option -> item(option, Modifier.weight(1f)) }
      }
    } else {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalArrangement = Arrangement.spacedBy(spacing),
        maxItemsInEachRow = perRow.coerceAtLeast(1),
        modifier = group,
      ) {
        options.forEach { option -> item(option, Modifier.weight(1f)) }
      }
    }
  }
}

/**
 * Counts taps on the tab already shown. A tab's scrolling column, from [rememberTabScrollState],
 * goes back to its top on each one; switching tabs needs nothing, since a tab opens at its top.
 */
internal val LocalTabReselect = compositionLocalOf { 0 }

/** A tab's scroll state that returns to the top when the tab is tapped again. */
@Composable
internal fun rememberTabScrollState(): ScrollState {
  val state = rememberScrollState()
  val reselect = LocalTabReselect.current
  val reduceMotion = LocalReduceMotion.current
  LaunchedEffect(reselect) {
    if (reselect > 0) {
      // No scroll animation when the system's animations are off.
      if (reduceMotion) state.scrollTo(0) else state.animateScrollTo(0)
    }
  }
  return state
}

/**
 * The lazy counterpart of [rememberTabScrollState]: same reselect-scrolls-to-top, on a
 * [LazyListState] for the tabs whose cards are composed as lazy items.
 */
@Composable
internal fun rememberTabLazyListState(): LazyListState {
  val state = rememberLazyListState()
  val reselect = LocalTabReselect.current
  val reduceMotion = LocalReduceMotion.current
  LaunchedEffect(reselect) {
    if (reselect > 0) {
      // No scroll animation when the system's animations are off.
      if (reduceMotion) state.scrollToItem(0) else state.animateScrollToItem(0)
    }
  }
  return state
}

/**
 * The header of a small fold inside a card: its name, and Show or Hide in the accent colour, the
 * whole row one touch target. Learn and the Dashboard fold their other measures with it.
 */
@Composable
internal fun FoldRow(title: String, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = MIN_TOUCH)
      .clickable(onClick = onToggle),
  ) {
    Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
    Text(
      stringResource(if (open) R.string.details_hide else R.string.details_show),
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.primary,
    )
  }
}

/** Material's minimum touch target. */
internal val MIN_TOUCH = 48.dp

/**
 * The app's buttons as small rectangles, not Material 3 pills: [AppButtonShape] corners on every
 * [Button], [OutlinedButton] and [TextButton] in the app (decided 7 December 2026).
 */
@Composable
internal fun AppButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = AppButtonShape,
  colors: ButtonColors = ButtonDefaults.buttonColors(),
  border: BorderStroke? = null,
  contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
  content: @Composable RowScope.() -> Unit,
) = Button(onClick, modifier, enabled, shape, colors, null, border, contentPadding, content = content)

@Composable
internal fun AppOutlinedButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = AppButtonShape,
  colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
  border: BorderStroke? = null,
  contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
  content: @Composable RowScope.() -> Unit,
) = OutlinedButton(
  onClick, modifier, enabled, shape, colors, null,
  // Unselected choices must read as buttons, not bare text: the full-strength outline, which keeps
  // 3:1 on the panel in both themes (the 0.85 alpha dropped it under that, 8 December 2026).
  border ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  contentPadding, content = content,
)

@Composable
internal fun AppTextButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = AppButtonShape,
  colors: ButtonColors = ButtonDefaults.textButtonColors(),
  border: BorderStroke? = null,
  contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
  content: @Composable RowScope.() -> Unit,
) = TextButton(onClick, modifier, enabled, shape, colors, null, border, contentPadding, content = content)

@Composable
internal fun AppFilledTonalButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = AppButtonShape,
  colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
  border: BorderStroke? = null,
  contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
  content: @Composable RowScope.() -> Unit,
) = FilledTonalButton(onClick, modifier, enabled, shape, colors, null, border, contentPadding, content = content)

/** How far a part of the sit card fades when it is on hold: the paused clock, a locked Eyes row. */
internal const val DIMMED_ALPHA = 0.55f

@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  // A softly raised card on the washed background: near-square corners, a hairline edge and, in
  // the dark theme, the top tonal surface, so the panel lifts clearly off the deepened wash.
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = panelContainerColor()),
    border = panelBorder(),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      // The same 8 dp rhythm inside every panel as in the Learn cards (8 December 2026).
      verticalArrangement = Arrangement.spacedBy(8.dp),
      content = content,
    )
  }
}

@Composable
internal fun CompactActionButton(
  label: String,
  enabled: Boolean,
  filled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  // Tight padding and a label that shrinks to fit, so four buttons in a row stay readable.
  val padding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
  if (filled) {
    AppButton(
      onClick = onClick,
      enabled = enabled,
      contentPadding = padding,
      colors = legibleButtonColors(),
      modifier = modifier.heightIn(min = MIN_TOUCH),
    ) {
      FittedLabel(label, style = MaterialTheme.typography.labelLarge)
    }
  } else {
    AppOutlinedButton(
      onClick = onClick,
      enabled = enabled,
      contentPadding = padding,
      colors = ButtonDefaults.outlinedButtonColors(disabledContentColor = disabledContent()),
      modifier = modifier.heightIn(min = MIN_TOUCH),
    ) {
      FittedLabel(label, style = MaterialTheme.typography.labelLarge)
    }
  }
}

@Composable
internal fun ValueText(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    fontFamily = LocalAppFonts.current.mono,
    maxLines = 1,
  )
}

/**
 * A checkbox and its label as one control: tapping the label toggles it too, and accessibility
 * services read the label together with the checked state.
 */
@Composable
internal fun LabeledCheckbox(
  checked: Boolean,
  label: String,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = MIN_TOUCH)
      .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
  ) {
    // The row handles the tap, so the box lines up with the text column above it.
    Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(end = 12.dp))
    Text(
      label,
      style = MaterialTheme.typography.bodyMedium,
      color = if (enabled) MaterialTheme.colorScheme.onSurface else disabledContent(),
      modifier = Modifier
        .weight(1f)
        .padding(vertical = 6.dp),
    )
  }
}

@Composable
internal fun HudRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall)
    ValueText(value)
  }
}

/**
 * A full-width slot as tall as the tallest of the lines it may hold: [reserve] lays out every
 * candidate, stacked and invisible (and silent to TalkBack), and [content] draws the one shown. So
 * swapping one line for another, or for nothing, never moves what is below, at any width or text
 * size. Each candidate in [reserve] should fill the width, so it wraps as the shown line would.
 */
@Composable
internal fun ReservedSlot(
  reserve: @Composable BoxScope.() -> Unit,
  modifier: Modifier = Modifier,
  contentAlignment: Alignment = Alignment.TopStart,
  content: @Composable BoxScope.() -> Unit,
) {
  Box(modifier = modifier.fillMaxWidth(), contentAlignment = contentAlignment) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .alpha(0f)
        .clearAndSetSemantics {},
      content = reserve,
    )
    content()
  }
}

@Composable
internal fun SignedValueRow(label: String, value: Float, measured: Boolean = true) {
  HudRow(label = label, value = if (measured) String.format(Locale.US, "%+.2f", value) else "—")
}

/**
 * A metric's card, on the Dashboard under the plot and in Learn: its name with a small tag saying
 * whether it can be the feedback source, what it means, what moves it ("Rises with: …"), and its
 * formula. [full] (Learn) adds the longer meaning before the formula and its limits after.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MetricExplainer(
  entry: MetricGlossaryEntry,
  modifier: Modifier = Modifier,
  full: Boolean = false,
) {
  val body = MaterialTheme.typography.bodyMedium
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.width(12.dp).height(12.dp)) {
          drawCircle(metricColorFor(entry.type))
        }
        Text(
          "${stringResource(entry.plainName)} (${entry.abbreviation})",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
      }
      MetricTag(stringResource(if (entry.canBeFeedbackSource) R.string.metric_source_eligible else R.string.metric_source_plot_only))
    }
    Text(stringResource(entry.shortMeaning), style = body)
    LeadInText(stringResource(entry.driversFrame.lead), stringResource(entry.drivers), body)
    if (full) entry.longMeaning?.let { Text(stringResource(it), style = body) }
    entry.displayFormula?.let { formula ->
      Text(stringResource(formula), style = MaterialTheme.typography.bodySmall, fontFamily = LocalAppFonts.current.mono)
    }
    entry.terms.forEach { term ->
      LeadInText(term.label, stringResource(term.meaning), MaterialTheme.typography.bodySmall)
    }
    if (full) entry.limits?.let { LeadInText(stringResource(R.string.metric_limits), stringResource(it), body) }
  }
}

/** "Feedback source" or "Plot only": a quiet outlined label beside a metric's name. */
@Composable
private fun MetricTag(text: String) {
  Text(
    text,
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier
      .border(1.dp, MaterialTheme.colorScheme.outline, AppButtonShape)
      .padding(horizontal = 8.dp, vertical = 2.dp),
  )
}

/** "Lead: text", the lead in SemiBold: a metric's "Rises with" and "Limits", a term, a list item's name. */
@Composable
internal fun LeadInText(lead: String, text: String, style: TextStyle, modifier: Modifier = Modifier) {
  Text(
    buildAnnotatedString {
      withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(lead) }
      append(": ")
      append(text)
    },
    style = style,
    modifier = modifier,
  )
}

@Composable
internal fun MetricBar(label: String, value: Float, emphasise: Boolean = false, measured: Boolean = true) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        label,
        style = if (emphasise) {
          MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
        } else {
          MaterialTheme.typography.bodySmall
        }
      )
      ValueText(if (measured) "${(value * 100).roundToInt()}%" else "—")
    }
    PlainProgressBar(
      progress = { if (measured) value.coerceIn(0f, 1f) else 0f },
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

/**
 * A determinate bar with no end dot: on a bar that is filling or emptying, the dot reads as a marker
 * at the far end rather than as the bar's edge.
 */
@Composable
internal fun PlainProgressBar(progress: () -> Float, modifier: Modifier = Modifier) {
  LinearProgressIndicator(progress = progress, modifier = modifier, drawStopIndicator = {})
}

/**
 * A small ⓘ that opens [text] in a pop-up titled [title]. Settings keep their explanations one tap
 * away, next to the heading they explain, instead of as text under every control.
 */
@Composable
internal fun InfoButton(title: String, text: String, modifier: Modifier = Modifier) {
  var open by remember { mutableStateOf(false) }
  val description = stringResource(R.string.info_about, title)
  // A full 48 dp touch target around a small drawn icon.
  Box(
    modifier = modifier
      .size(48.dp)
      .clip(CircleShape)
      .clickable { open = true }
      .semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    InfoIcon(MaterialTheme.colorScheme.primary)
  }
  if (open) {
    AlertDialog(
      onDismissRequest = { open = false },
      confirmButton = { AppTextButton(onClick = { open = false }) { Text(stringResource(R.string.info_close)) } },
      title = { Text(title, modifier = Modifier.appHeading()) },
      text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
    )
  }
}

/** A drawn info mark: a ring with an "i" (the app bundles no icon set, and a text glyph is not an icon). */
@Composable
internal fun InfoIcon(color: Color, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.size(20.dp)) {
    val stroke = 1.6.dp.toPx()
    val r = size.minDimension / 2 - stroke
    drawCircle(color, radius = r, style = Stroke(width = stroke))
    val cx = size.width / 2
    drawCircle(color, radius = 1.3.dp.toPx(), center = Offset(cx, size.height * 0.31f))
    drawLine(color, Offset(cx, size.height * 0.44f), Offset(cx, size.height * 0.72f), strokeWidth = stroke * 1.15f, cap = StrokeCap.Round)
  }
}

/** A drawn chevron, for a control that takes you to another tab. Same stroke as [InfoIcon]. */
@Composable
internal fun ChevronMark(color: Color, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.size(width = 8.dp, height = 12.dp)) {
    val stroke = 1.6.dp.toPx()
    val path = Path().apply {
      moveTo(stroke, stroke)
      lineTo(size.width - stroke, size.height / 2)
      lineTo(stroke, size.height - stroke)
    }
    drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
  }
}

/**
 * Draws the "leaves the app" mark (an arrow out of the corner of a square) filling this scope.
 * The stroke scales with the box, so the mark keeps its proportions at any size, including
 * inline in text at the font's own size. Same stroke weight as [InfoIcon] at 12 dp.
 */
internal fun DrawScope.drawExternalLinkMark(color: Color) {
  val stroke = size.minDimension * (1.4f / 12f)
  val w = size.width
  val h = size.height
  val gap = w * 0.42f
  // The square, open at its top-right corner where the arrow leaves it.
  val box = Path().apply {
    moveTo(gap, stroke / 2)
    lineTo(stroke / 2, stroke / 2)
    lineTo(stroke / 2, h - stroke / 2)
    lineTo(w - stroke / 2, h - stroke / 2)
    lineTo(w - stroke / 2, h - gap)
  }
  drawPath(box, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
  val tip = Offset(w - stroke / 2, stroke / 2)
  drawLine(color, Offset(w * 0.45f, h * 0.55f), tip, strokeWidth = stroke, cap = StrokeCap.Round)
  val head = Path().apply {
    moveTo(w * 0.58f, tip.y)
    lineTo(tip.x, tip.y)
    lineTo(tip.x, h * 0.42f)
  }
  drawPath(head, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * A drawn "leaves the app" mark: an arrow out of the corner of a square, for links that open the
 * browser. Same stroke as [InfoIcon].
 */
@Composable
internal fun ExternalLinkMark(color: Color, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.size(12.dp)) { drawExternalLinkMark(color) }
}

/** A drawn dropdown arrow, for controls that open a list. */
@Composable
internal fun DropdownArrow(color: Color, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.size(width = 12.dp, height = 7.dp)) {
    val path = Path().apply {
      moveTo(0f, 0f)
      lineTo(size.width, 0f)
      lineTo(size.width / 2, size.height)
      close()
    }
    drawPath(path, color)
  }
}

/** Disabled text that stays readable: Material's default fades it to about 1.5:1 on these surfaces. */
@Composable
internal fun disabledContent(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

@Composable
internal fun legibleButtonColors() = ButtonDefaults.buttonColors(
  // Opaque, so a disabled button on the sit card's ink wash never shows the ridges through it.
  disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
  disabledContentColor = disabledContent(),
)

/** Where transient confirmations with Undo appear; provided by the app's scaffold. */
internal val LocalSnackbarHost = staticCompositionLocalOf<SnackbarHostState?> { null }
