package com.mordin.samathascope

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.dp
import com.mordin.samathascope.ui.theme.AppPanelShape
import com.mordin.samathascope.AppTextButton

// Learn tab: four pages, read in order: the practice, what the headset hears, what the app makes of
// it, and the texts and studies behind it.

/** Learn's pages, in reading order. */
internal enum class LearnPage(val label: Int) {
  FOUNDATIONS(R.string.learn_page_foundations),
  SIGNAL(R.string.learn_page_signal),
  METRICS(R.string.learn_page_metrics),
  TEXTS(R.string.learn_page_texts),
}

/**
 * The page and the chosen metric are kept by the caller, so coming back to Learn finds the page you
 * left; each page opens at its top.
 */
@Composable
internal fun LearnTab(
  page: LearnPage,
  onPageChange: (LearnPage) -> Unit,
  metric: PlotType,
  onMetricChange: (PlotType) -> Unit,
) {
  // The page row stays above the scroll, like Practice's scene picker, so the four pages are
  // reachable from anywhere in the text. No wrapping panel: the cards sit straight on the page.
  Column(modifier = Modifier.fillMaxSize().padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    // Two by two on a phone: at one row of four, "Foundations" had to shrink below the row's
    // font size to fit its bubble (measured 8 December 2026). Wider minimum, so the labels keep
    // one size; Practice's shorter scene names still fit four in one row.
    ChoiceRow(LearnPage.entries, minItemWidth = 96.dp) { option, itemModifier ->
      ChoiceButton(
        label = stringResource(option.label),
        selected = page == option,
        onClick = { onPageChange(option) },
        modifier = itemModifier.testTag("learn_page_${option.name.lowercase()}"),
      )
    }
    // A lazy column, so a card far down the page is not composed while it is off screen. At a
    // reading width on a tablet or a phone on its side, rather than lines across the screen.
    LazyColumn(
      state = rememberTabLazyListState(),
      modifier = Modifier.weight(1f).fillMaxWidth().cappedWidth(COLUMN_MAX_WIDTH),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      when (page) {
        LearnPage.FOUNDATIONS -> FoundationsPage()
        LearnPage.SIGNAL -> SignalPage()
        LearnPage.METRICS -> MetricsPage(metric, onMetricChange)
        LearnPage.TEXTS -> TextsPage()
      }
    }
  }
}

/** How to meet the wandering, then the words the rest of Learn uses. */
private fun LazyListScope.FoundationsPage() {
  item(key = "foundations_return") {
    LearnCard(R.string.insight_return_long_title, R.string.insight_return_long_body, highlighted = true)
  }
  // The term names in the body are the links, inline where they are explained.
  item(key = "foundations_terms") { LearnCard(R.string.learn_terms_title, R.string.learn_terms_body) }
}

/**
 * What the headset hears: the rhythms, why alpha turns over with the eyes, so the calibration takes
 * both, the optional capture, and the limits of one electrode.
 */
private fun LazyListScope.SignalPage() {
  // The band names in the body are the links, inline where they are explained.
  item(key = "signal_bands") { LearnCard(R.string.learn_bands_title, R.string.learn_bands_body) }
  item(key = "signal_eyes") { LearnCard(R.string.learn_eyes_state_title, R.string.learn_eyes_state_body) }
  item(key = "signal_calibration") { LearnCard(R.string.learn_calibration_title, R.string.learn_calibration_body) }
  item(key = "signal_artifact") { LearnCard(R.string.learn_artifact_calibration_title, R.string.learn_artifact_calibration_body) }
  item(key = "signal_assumptions") { LearnCard(R.string.learn_eeg_assumptions_title, R.string.learn_eeg_assumptions_body) }
  item(key = "signal_caveat") { LearnCard(R.string.learn_caveat_title, R.string.learn_caveat_body) }
}

/**
 * What the app makes of the signal: how it scores, the two questions it asks, then each metric, and
 * last what the scenes do with the feedback.
 */
private fun LazyListScope.MetricsPage(metric: PlotType, onMetricChange: (PlotType) -> Unit) {
  item(key = "metrics_score") { LearnCard(R.string.learn_score_title, R.string.learn_score_body) }
  item(key = "metrics_difference") { LearnCard(R.string.learn_metric_difference_title, R.string.learn_metric_difference_body) }

  // The six on the Dashboard; the model's steps, the signal's quality, the vendor's scores and the
  // raw trace wait behind a fold, the Dashboard's Show and Hide.
  val (core, other) = MetricGlossary.learnGroups()
  val otherChosen = other.any { it.type == metric }
  item(key = "metrics_deep") {
    var open by rememberSaveable { mutableStateOf(false) }
    // Open while one of the seven is chosen, so the chosen name is always in view.
    val showOther = open || otherChosen
    LearnBox {
      CardTitle(R.string.learn_deep_dive_title)
      Text(stringResource(R.string.learn_how_metrics_body), style = MaterialTheme.typography.bodyMedium)
      MetricChoices(core, metric, onMetricChange)
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = 4.dp))
      FoldRow(
        title = stringResource(R.string.metrics_other),
        open = showOther,
        onToggle = {
          if (showOther) {
            open = false
            // Folding away the chosen name goes back to the first of the six, so the card below
            // always belongs to a name in view.
            if (otherChosen) onMetricChange(core.first().type)
          } else {
            open = true
          }
        },
        modifier = Modifier.testTag("learn_other_measures"),
      )
      if (showOther) MetricChoices(other, metric, onMetricChange)
    }
  }

  // The same card as under the Dashboard's plot, with the longer meaning and the limits added.
  item(key = "metrics_explainer") {
    LearnBox {
      MetricExplainer(MetricGlossary.entryFor(metric), full = true)
    }
  }

  item(key = "metrics_practice") { LearnCard(R.string.learn_practice_title, R.string.learn_practice_body) }
}

/** One group of metric names to choose from. Full names: an abbreviation grid made people decode first. */
@Composable
private fun MetricChoices(options: List<MetricGlossaryEntry>, selected: PlotType, onSelect: (PlotType) -> Unit) {
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    options.forEach { option ->
      ChoiceButton(
        label = stringResource(option.plainName),
        selected = selected == option.type,
        onClick = { onSelect(option.type) },
      )
    }
  }
}

/** The early texts, the study of the wandering cycle, and further reading: every source is a link in the text. */
private fun LazyListScope.TextsPage() {
  item(key = "texts_suttas") { LearnCard(R.string.learn_suttas_title, R.string.learn_suttas_body) }
  item(key = "texts_cycle") { LearnCard(R.string.learn_cycle_title, R.string.learn_cycle_body) }
  item(key = "texts_sources") { LearnCard(R.string.learn_sources_title, R.string.learn_sources_body) }
}

@Composable
private fun LearnCard(
  title: Int,
  body: Int?,
  highlighted: Boolean = false,
) {
  LearnBox(highlighted) {
    CardTitle(title)
    body?.let { LearnBody(stringResource(it)) }
  }
}

/**
 * A Learn card's text: paragraphs split at blank lines, and each run of paragraphs that start with
 * "• " gathered into one real list. A `[text](url)` mark in the string becomes an inline link.
 */
@Composable
private fun LearnBody(text: String) {
  val blocks = remember(text) { learnBlocks(text) }
  blocks.forEach { block ->
    when (block) {
      is LearnBlock.Paragraph -> LearnLinkedText(block.text, style = MaterialTheme.typography.bodyMedium)
      is LearnBlock.Items -> LearnList(block.items)
    }
  }
}

/** A `[text](url)` mark in a Learn body: [text] becomes a link that opens the url in the browser. */
private val LINK_MARK = Regex("""\[([^\]]+)]\((https?://[^)\s]+)\)""")

/** The inline-content id of the drawn mark that follows every link's text. */
internal const val LINK_MARK_ID = "link_mark"

/**
 * Appends [raw], turning each `[text](url)` mark into a link: the text drawn in [linkStyle],
 * followed by the drawn link mark (inline content [LINK_MARK_ID], a font-sized box), the whole
 * span annotated as a url so taps open it and screen readers announce it as a link.
 */
internal fun AnnotatedString.Builder.appendLinked(raw: String, linkStyle: SpanStyle) {
  var last = 0
  for (mark in LINK_MARK.findAll(raw)) {
    if (mark.range.first > last) append(raw.substring(last, mark.range.first))
    val start = length
    append(mark.groupValues[1])
    // A no-break space, so the mark never wraps away from its link's last word.
    append(" ")
    appendInlineContent(LINK_MARK_ID, " ")
    addStyle(linkStyle, start, length)
    addStringAnnotation("url", mark.groupValues[2], start, length)
    addLink(LinkAnnotation.Url(mark.groupValues[2]), start, length)
    last = mark.range.last + 1
  }
  if (last < raw.length) append(raw.substring(last))
}

/** The one inline link style: the theme's link colour with an underline, so a link reads as one in text. */
@Composable
private fun linkStyle(): SpanStyle = SpanStyle(
  color = MaterialTheme.colorScheme.primary,
  textDecoration = TextDecoration.Underline,
)

/**
 * Body text that carries inline links where the string has `[text](url)` marks; plain text
 * renders as an ordinary Text. [boldLead] sets the part before the first ": " in SemiBold, as a
 * list item's name.
 */
@Composable
private fun LearnLinkedText(raw: String, style: TextStyle, boldLead: Boolean = false) {
  val uriHandler = LocalUriHandler.current
  val links = linkStyle()
  if (!raw.contains('[')) {
    Text(raw, style = style)
    return
  }
  val annotated = remember(raw, links) {
    buildAnnotatedString {
      if (boldLead && raw.contains(": ")) {
        val (lead, rest) = raw.split(": ", limit = 2)
        appendLinked(lead, links)
        addStyle(SpanStyle(fontWeight = FontWeight.Bold), 0, length)
        append(": ")
        appendLinked(rest, links)
      } else {
        appendLinked(raw, links)
      }
    }
  }
  var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
  BasicText(
    text = annotated,
    // BasicText, unlike material's Text, does not take the colour from LocalContentColor; the
    // styles leave it unspecified on purpose, so give it the card's content colour explicitly.
    style = style.copy(color = LocalContentColor.current),
    // Every link carries the drawn mark inline, in a box exactly the font's size.
    inlineContent = mapOf(
      LINK_MARK_ID to InlineTextContent(
        Placeholder(style.fontSize, style.fontSize, PlaceholderVerticalAlign.TextCenter),
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawExternalLinkMark(links.color) }
      },
    ),
    onTextLayout = { layout = it },
    modifier = Modifier.pointerInput(annotated) {
      detectTapGestures { position ->
        val offset = layout?.getOffsetForPosition(position) ?: return@detectTapGestures
        annotated.getStringAnnotations("url", offset, offset).firstOrNull()?.let { uriHandler.openUri(it.item) }
      }
    },
  )
}

internal sealed interface LearnBlock {
  data class Paragraph(val text: String) : LearnBlock
  data class Items(val items: List<String>) : LearnBlock
}

/** Splits a Learn body into paragraphs and lists; a list item loses its "• ". */
internal fun learnBlocks(text: String): List<LearnBlock> {
  val blocks = ArrayList<LearnBlock>()
  var items: MutableList<String>? = null
  text.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }.forEach { paragraph ->
    if (paragraph.startsWith(BULLET)) {
      val run = items ?: ArrayList<String>().also { items = it; blocks += LearnBlock.Items(it) }
      run += paragraph.removePrefix(BULLET).trim()
    } else {
      items = null
      blocks += LearnBlock.Paragraph(paragraph)
    }
  }
  return blocks
}

private const val BULLET = "• "

/**
 * A list TalkBack hears as one ("list, 5 items"), each item behind a drawn dot. When every item
 * opens with a name and ": ", the name is set in SemiBold, so the list can be scanned by it.
 */
@Composable
private fun LearnList(items: List<String>) {
  val style = MaterialTheme.typography.bodyMedium
  val named = items.all { it.contains(": ") }
  val dot = MaterialTheme.colorScheme.primary
  // The dot sits on the first line's middle, at any text size.
  val dotTop = with(LocalDensity.current) { (style.lineHeight.toDp() - LIST_DOT) / 2 }
  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.semantics { collectionInfo = CollectionInfo(rowCount = items.size, columnCount = 1) },
  ) {
    items.forEachIndexed { index, item ->
      Row(
        modifier = Modifier.semantics(mergeDescendants = true) {
          collectionItemInfo = CollectionItemInfo(rowIndex = index, rowSpan = 1, columnIndex = 0, columnSpan = 1)
        },
      ) {
        Box(
          modifier = Modifier
            .padding(top = dotTop, start = 2.dp, end = 10.dp)
            .size(LIST_DOT)
            .background(dot, CircleShape),
        )
        LearnLinkedText(item, style = style, boldLead = named)
      }
    }
  }
}

private val LIST_DOT = 5.dp

@Composable
private fun CardTitle(text: Int) {
  Text(stringResource(text), style = MaterialTheme.typography.titleLarge, modifier = Modifier.appHeading())
}

/**
 * A Learn card: the app's raised surface panel, or tinted with a border for the one card to read
 * first. The tint is light, so the body text keeps its full contrast (the theme's primaryContainer
 * left it at about 4:1).
 */
@Composable
private fun LearnBox(highlighted: Boolean = false, content: @Composable () -> Unit) {
  val colors = MaterialTheme.colorScheme
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(
      containerColor = if (highlighted) colors.primary.copy(alpha = 0.14f).compositeOver(panelContainerColor()) else panelContainerColor(),
      contentColor = colors.onSurface,
    ),
    shape = AppPanelShape,
    border = if (highlighted) BorderStroke(1.5.dp, colors.primary) else panelBorder(),
    elevation = CardDefaults.cardElevation(defaultElevation = if (highlighted) 0.dp else 1.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      content()
    }
  }
}
