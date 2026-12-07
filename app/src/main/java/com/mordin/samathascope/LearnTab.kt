package com.mordin.samathascope

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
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
import com.mordin.samathascope.ui.theme.Teal900

// Learn tab: a two-way switch (metrics, foundations) above a single column of cards.

private enum class LearnViewMode {
  METRICS,
  FOUNDATIONS,
}

/** An external link shown under a Learn card, with [about], a line under it on what it is. */
private data class LearnLink(val label: Int, val url: String, val about: Int? = null)

@Composable
internal fun LearnTab() {
  var viewMode by rememberSaveable { mutableStateOf(LearnViewMode.METRICS) }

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
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      ChoiceButton(
        label = stringResource(R.string.learn_mode_metrics),
        selected = viewMode == LearnViewMode.METRICS,
        onClick = { viewMode = LearnViewMode.METRICS },
        modifier = Modifier.weight(1f),
      )
      ChoiceButton(
        label = stringResource(R.string.learn_mode_foundations),
        selected = viewMode == LearnViewMode.FOUNDATIONS,
        onClick = { viewMode = LearnViewMode.FOUNDATIONS },
        modifier = Modifier.weight(1f),
      )
    }
    when (viewMode) {
      LearnViewMode.METRICS -> MetricsView()
      LearnViewMode.FOUNDATIONS -> FoundationsView()
    }
  }
}

@Composable
private fun MetricsView() {
  var selectedMetricName by rememberSaveable { mutableStateOf(PlotType.MEDITATION_PROXY.name) }
  val selectedMetric = PlotType.entries.firstOrNull { it.name == selectedMetricName } ?: PlotType.MEDITATION_PROXY
  val entry = MetricGlossary.entryFor(selectedMetric)

  LearnBox {
    CardTitle(R.string.learn_deep_dive_title)
    Text(stringResource(R.string.learn_how_metrics_body), style = MaterialTheme.typography.bodyMedium)
    // The six on the Dashboard first; then, under their own heading, the model's steps, the signal's
    // quality, the vendor's scores and the raw trace. Both groups always show.
    val (core, other) = MetricGlossary.learnGroups()
    MetricChoices(core, selectedMetric) { selectedMetricName = it.name }
    Text(
      stringResource(R.string.learn_metrics_other),
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier
        .padding(top = 8.dp)
        .semantics { heading() },
    )
    MetricChoices(other, selectedMetric) { selectedMetricName = it.name }
  }

  // The same card as under the Dashboard's plot, with the longer meaning and the limits added.
  LearnBox {
    MetricExplainer(entry, full = true)
  }

  LearnCard(R.string.learn_eyes_state_title, R.string.learn_eyes_state_body)
  LearnCard(R.string.learn_eeg_assumptions_title, R.string.learn_eeg_assumptions_body)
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

/**
 * Foundations, in three groups so the twelve cards have a shape: the practice first, then what the
 * headset measures, then the texts and papers behind both.
 */
@Composable
private fun FoundationsView() {
  LearnGroup(R.string.learn_group_practice) {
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
    LearnCard(R.string.learn_metric_difference_title, R.string.learn_metric_difference_body)
    LearnCard(R.string.learn_practice_title, R.string.learn_practice_body)
  }
  LearnGroup(R.string.learn_group_signal) {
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
    LearnCard(R.string.learn_score_title, R.string.learn_score_body)
    LearnCard(R.string.learn_calibration_title, R.string.learn_calibration_body)
    LearnCard(R.string.learn_artifact_calibration_title, R.string.learn_artifact_calibration_body)
    LearnCard(R.string.learn_caveat_title, R.string.learn_caveat_body)
  }
  LearnGroup(R.string.learn_group_texts) {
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
}

/**
 * A heading and the cards under it. The heading sits nearer its own cards than the group above, and
 * is marked as a heading so TalkBack can jump between groups.
 */
@Composable
private fun LearnGroup(title: Int, content: @Composable () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val dark = colors.background.luminance() < 0.5f
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      stringResource(title),
      style = MaterialTheme.typography.titleSmall,
      // Teal 500 is about 3:1 on the light page; the deepest teal keeps 6:1.
      color = if (dark) colors.primary else Teal900,
      modifier = Modifier
        .padding(horizontal = 4.dp)
        .semantics { heading() },
    )
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
      content()
    }
  }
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
