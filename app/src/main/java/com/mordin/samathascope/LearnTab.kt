package com.mordin.samathascope

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Learn tab: four pages, read in order: the practice, what the headset hears, what the app makes of
// it, and the texts and studies behind it.

/** Learn's pages, in reading order. */
internal enum class LearnPage(val label: Int) {
  PRACTICE(R.string.learn_page_practice),
  SIGNAL(R.string.learn_page_signal),
  METRICS(R.string.learn_page_metrics),
  TEXTS(R.string.learn_page_texts),
}

/** An external link shown under a Learn card, with [about], a line under it on what it is. */
private data class LearnLink(val label: Int, val url: String, val about: Int? = null)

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
  key(page) {
    // No wrapping panel: the cards sit straight on the page, as on Settings and the Practice guide.
    // At a reading width on a tablet or a phone on its side, rather than lines across the screen.
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberTabScrollState())
        .padding(16.dp)
        .cappedWidth(COLUMN_MAX_WIDTH),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Four in one row on a phone, like the Practice scenes; with large text, two and two.
      ChoiceRow(LearnPage.entries) { option, itemModifier ->
        ChoiceButton(
          label = stringResource(option.label),
          selected = page == option,
          onClick = { onPageChange(option) },
          modifier = itemModifier.testTag("learn_page_${option.name.lowercase()}"),
        )
      }
      when (page) {
        LearnPage.PRACTICE -> PracticePage()
        LearnPage.SIGNAL -> SignalPage()
        LearnPage.METRICS -> MetricsPage(metric, onMetricChange)
        LearnPage.TEXTS -> TextsPage()
      }
    }
  }
}

/** How to meet the wandering, then the words the rest of Learn uses. */
@Composable
private fun PracticePage() {
  LearnCard(R.string.insight_return_long_title, R.string.insight_return_long_body, highlighted = true)
  LearnCard(
    R.string.learn_terms_title,
    R.string.learn_terms_body,
    chips = listOf(
      LearnLink(R.string.link_samatha, wiki("Samatha")),
      LearnLink(R.string.link_mind_wandering, wiki("Mind-wandering")),
      LearnLink(R.string.link_default_mode_network, wiki("Default_mode_network")),
      LearnLink(R.string.link_five_hindrances, wiki("Five_hindrances")),
      LearnLink(R.string.link_emg, wiki("Electromyography")),
      LearnLink(R.string.link_neurofeedback, wiki("Neurofeedback")),
    ),
  )
}

/**
 * What the headset hears: the rhythms, why alpha turns over with the eyes, so the calibration takes
 * both, the optional capture, and the limits of one electrode.
 */
@Composable
private fun SignalPage() {
  LearnCard(
    R.string.learn_bands_title,
    R.string.learn_bands_body,
    chips = listOf(
      LearnLink(R.string.link_eeg, wiki("Electroencephalography")),
      LearnLink(R.string.link_fourier, wiki("Fourier_analysis")),
      LearnLink(R.string.link_delta, wiki("Delta_wave")),
      LearnLink(R.string.link_theta, wiki("Theta_wave")),
      LearnLink(R.string.link_alpha, wiki("Alpha_wave")),
      LearnLink(R.string.link_beta, wiki("Beta_wave")),
      LearnLink(R.string.link_gamma, wiki("Gamma_wave")),
    ),
  )
  LearnCard(R.string.learn_eyes_state_title, R.string.learn_eyes_state_body)
  LearnCard(R.string.learn_calibration_title, R.string.learn_calibration_body)
  LearnCard(R.string.learn_artifact_calibration_title, R.string.learn_artifact_calibration_body)
  LearnCard(R.string.learn_eeg_assumptions_title, R.string.learn_eeg_assumptions_body)
  LearnCard(R.string.learn_caveat_title, R.string.learn_caveat_body)
}

/**
 * What the app makes of the signal: how it scores, the two questions it asks, then each metric, and
 * last what the scenes do with the feedback.
 */
@Composable
private fun MetricsPage(metric: PlotType, onMetricChange: (PlotType) -> Unit) {
  LearnCard(R.string.learn_score_title, R.string.learn_score_body)
  LearnCard(R.string.learn_metric_difference_title, R.string.learn_metric_difference_body)

  // The six on the Dashboard; the model's steps, the signal's quality, the vendor's scores and the
  // raw trace wait behind a fold, the Dashboard's Show and Hide.
  val (core, other) = MetricGlossary.learnGroups()
  val otherChosen = other.any { it.type == metric }
  var open by rememberSaveable { mutableStateOf(false) }
  // Open while one of the seven is chosen, so the chosen name is always in view.
  val showOther = open || otherChosen
  LearnBox {
    CardTitle(R.string.learn_deep_dive_title)
    Text(stringResource(R.string.learn_how_metrics_body), style = MaterialTheme.typography.bodyMedium)
    MetricChoices(core, metric, onMetricChange)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = 4.dp))
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = MIN_TOUCH)
        .clickable {
          if (showOther) {
            open = false
            // Folding away the chosen name goes back to the first of the six, so the card below
            // always belongs to a name in view.
            if (otherChosen) onMetricChange(core.first().type)
          } else {
            open = true
          }
        }
        .testTag("learn_other_measures"),
    ) {
      Text(
        stringResource(R.string.learn_metrics_other),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.weight(1f),
      )
      Text(
        stringResource(if (showOther) R.string.details_hide else R.string.details_show),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
    }
    if (showOther) MetricChoices(other, metric, onMetricChange)
  }

  // The same card as under the Dashboard's plot, with the longer meaning and the limits added.
  LearnBox {
    MetricExplainer(MetricGlossary.entryFor(metric), full = true)
  }

  LearnCard(R.string.learn_practice_title, R.string.learn_practice_body)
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

/** The early texts, the study of the wandering cycle, and further reading. */
@Composable
private fun TextsPage() {
  LearnCard(
    R.string.learn_suttas_title,
    R.string.learn_suttas_body,
    links = listOf(
      LearnLink(R.string.learn_link_mn20, "https://suttacentral.net/mn20/en/sujato"),
      LearnLink(R.string.learn_link_mn19, "https://suttacentral.net/mn19/en/sujato"),
      LearnLink(R.string.learn_link_mn118, "https://suttacentral.net/mn118/en/sujato"),
    ),
  )
  LearnCard(
    R.string.learn_cycle_title,
    R.string.learn_cycle_body,
    links = listOf(
      LearnLink(R.string.learn_link_hasenkamp, "https://doi.org/10.1016/j.neuroimage.2011.07.008"),
      LearnLink(R.string.learn_link_brewer, "https://doi.org/10.1073/pnas.1112029108"),
    ),
  )
  // No intro: each link says what it is.
  LearnCard(
    R.string.learn_sources_title,
    body = null,
    links = listOf(
      LearnLink(
        R.string.learn_source_1,
        "https://www.accesstoinsight.org/tipitaka/an/an11/an11.002.than.html",
        about = R.string.learn_source_1_about,
      ),
      LearnLink(R.string.learn_source_2, "https://suttacentral.net/an4.41/en/sujato", about = R.string.learn_source_2_about),
      LearnLink(
        R.string.learn_source_3,
        "https://www.dhammatalks.org/books/WithEachAndEveryBreath/Section0005.html",
        about = R.string.learn_source_3_about,
      ),
    ),
  )
}

@Composable
private fun LearnCard(
  title: Int,
  body: Int?,
  highlighted: Boolean = false,
  links: List<LearnLink> = emptyList(),
  /** Short one-tap links (e.g. to Wikipedia), wrapped as small chips under the text. */
  chips: List<LearnLink> = emptyList(),
) {
  val uriHandler = LocalUriHandler.current
  // Every link here leaves the app, so each carries the drawn mark, and TalkBack hears where it goes.
  val leaves = stringResource(R.string.link_opens_in_browser)
  LearnBox(highlighted) {
    CardTitle(title)
    body?.let { LearnBody(stringResource(it)) }
    links.forEach { link ->
      Column {
        TextButton(onClick = { uriHandler.openUri(link.url) }) {
          // The label may wrap; the mark keeps its size beside it rather than being squeezed.
          Text(stringResource(link.label), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f, fill = false))
          ExternalLinkMark(
            color = LocalContentColor.current,
            modifier = Modifier
              .padding(start = 6.dp)
              .semantics { contentDescription = leaves },
          )
        }
        link.about?.let { about ->
          Text(
            stringResource(about),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // Under the button's label, past its inner padding.
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 4.dp),
          )
        }
      }
    }
    if (chips.isNotEmpty()) {
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach { link ->
          AssistChip(
            onClick = { uriHandler.openUri(link.url) },
            label = { Text(stringResource(link.label), style = MaterialTheme.typography.labelSmall) },
            trailingIcon = {
              ExternalLinkMark(
                color = LocalContentColor.current,
                modifier = Modifier.semantics { contentDescription = leaves },
              )
            },
          )
        }
      }
    }
  }
}

/**
 * A Learn card's text: paragraphs split at blank lines, and each run of paragraphs that start with
 * "• " gathered into one real list.
 */
@Composable
private fun LearnBody(text: String) {
  val blocks = remember(text) { learnBlocks(text) }
  blocks.forEach { block ->
    when (block) {
      is LearnBlock.Paragraph -> Text(block.text, style = MaterialTheme.typography.bodyMedium)
      is LearnBlock.Items -> LearnList(block.items)
    }
  }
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
        if (named) {
          val (name, rest) = item.split(": ", limit = 2)
          LeadInText(name, rest, style)
        } else {
          Text(item, style = style)
        }
      }
    }
  }
}

private val LIST_DOT = 5.dp

/** A Wikipedia article in English; opens in the browser when online. */
private fun wiki(article: String) = "https://en.wikipedia.org/wiki/$article"

@Composable
private fun CardTitle(text: Int) {
  Text(stringResource(text), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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
      containerColor = if (highlighted) colors.primary.copy(alpha = 0.14f).compositeOver(colors.surface) else colors.surface,
      contentColor = colors.onSurface,
    ),
    shape = RoundedCornerShape(16.dp),
    border = if (highlighted) BorderStroke(1.5.dp, colors.primary) else null,
    elevation = CardDefaults.cardElevation(defaultElevation = if (highlighted) 0.dp else 1.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      content()
    }
  }
}
