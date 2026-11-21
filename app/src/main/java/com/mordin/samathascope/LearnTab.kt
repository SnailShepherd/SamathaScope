package com.mordin.samathascope

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Learn tab: one "Learn focus" panel whose two views (metrics, foundations) sit inside it.

private enum class LearnViewMode {
  METRICS,
  FOUNDATIONS,
}

/** An external link shown under a Learn card. */
private data class LearnLink(val label: Int, val url: String)

@Composable
internal fun LearnTab() {
  var viewMode by rememberSaveable { mutableStateOf(LearnViewMode.METRICS) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(12.dp),
  ) {
    Panel {
      Text(stringResource(R.string.learn_mode_title), fontWeight = FontWeight.SemiBold)
      Spacer(Modifier.height(4.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CompactActionButton(
          label = stringResource(R.string.learn_mode_metrics),
          enabled = true,
          filled = viewMode == LearnViewMode.METRICS,
          onClick = { viewMode = LearnViewMode.METRICS },
        )
        CompactActionButton(
          label = stringResource(R.string.learn_mode_foundations),
          enabled = true,
          filled = viewMode == LearnViewMode.FOUNDATIONS,
          onClick = { viewMode = LearnViewMode.FOUNDATIONS },
        )
      }
      Spacer(Modifier.height(8.dp))
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (viewMode) {
          LearnViewMode.METRICS -> MetricsView()
          LearnViewMode.FOUNDATIONS -> FoundationsView()
        }
      }
    }
  }
}

@Composable
private fun MetricsView() {
  var selectedMetricName by rememberSaveable { mutableStateOf(PlotType.MEDITATION_PROXY.name) }
  val selectedMetric = PlotType.entries.firstOrNull { it.name == selectedMetricName } ?: PlotType.MEDITATION_PROXY
  val entry = MetricGlossary.entryFor(selectedMetric)

  LearnBox {
    Text(stringResource(R.string.learn_deep_dive_title), fontWeight = FontWeight.SemiBold)
    Text(stringResource(R.string.learn_how_metrics_body), style = MaterialTheme.typography.bodySmall)
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      MetricGlossary.learnEntries().forEach { option ->
        CompactActionButton(
          label = option.abbreviation,
          enabled = true,
          filled = selectedMetric == option.type,
          onClick = { selectedMetricName = option.type.name },
        )
      }
    }
    Spacer(Modifier.height(4.dp))
    Text(
      stringResource(R.string.learn_metric_details_title, stringResource(entry.plainName), entry.abbreviation),
      fontWeight = FontWeight.SemiBold,
    )
    MetricExplainer(entry)
    Text(stringResource(entry.longMeaning), style = MaterialTheme.typography.bodySmall)
    entry.interpretiveNote?.let { note ->
      Text(
        stringResource(R.string.learn_interpretive_note_title),
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.bodySmall,
      )
      Text(stringResource(note), style = MaterialTheme.typography.bodySmall)
    }
  }

  LearnCard(R.string.learn_eeg_assumptions_title, R.string.learn_eeg_assumptions_body)
}

@Composable
private fun FoundationsView() {
  LearnCard(R.string.insight_return_long_title, R.string.insight_return_long_body, highlighted = true)
  LearnCard(
    R.string.learn_samatha_title,
    R.string.learn_samatha_body,
    chips = listOf(LearnLink(R.string.link_samatha, wiki("Samatha"))),
  )
  LearnCard(
    R.string.learn_bands_title,
    R.string.learn_bands_body,
    chips = listOf(
      LearnLink(R.string.link_eeg, wiki("Electroencephalography")),
      LearnLink(R.string.link_delta, wiki("Delta_wave")),
      LearnLink(R.string.link_theta, wiki("Theta_wave")),
      LearnLink(R.string.link_alpha, wiki("Alpha_wave")),
      LearnLink(R.string.link_beta, wiki("Beta_wave")),
      LearnLink(R.string.link_gamma, wiki("Gamma_wave")),
    ),
  )
  LearnCard(
    R.string.learn_terms_title,
    R.string.learn_terms_body,
    chips = listOf(
      LearnLink(R.string.link_mind_wandering, wiki("Mind-wandering")),
      LearnLink(R.string.link_default_mode_network, wiki("Default_mode_network")),
      LearnLink(R.string.link_five_hindrances, wiki("Five_hindrances")),
      LearnLink(R.string.link_emg, wiki("Electromyography")),
      LearnLink(R.string.link_neurofeedback, wiki("Neurofeedback")),
    ),
  )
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
  LearnCard(R.string.learn_score_title, R.string.learn_score_body)
  LearnCard(R.string.learn_metric_difference_title, R.string.learn_metric_difference_body)
  LearnCard(R.string.learn_calibration_title, R.string.learn_calibration_body)
  LearnCard(R.string.learn_practice_title, R.string.learn_practice_body)
  LearnCard(R.string.learn_artifact_calibration_title, R.string.learn_artifact_calibration_body)
  LearnCard(R.string.learn_caveat_title, R.string.learn_caveat_body)
  LearnCard(
    R.string.learn_sources_title,
    R.string.learn_sources_intro,
    links = listOf(
      LearnLink(R.string.learn_source_1, "https://www.accesstoinsight.org/tipitaka/an/an11/an11.002.than.html"),
      LearnLink(R.string.learn_source_2, "https://suttacentral.net/an4.41/en/sujato"),
      LearnLink(R.string.learn_source_3, "https://www.dhammatalks.org/books/WithEachAndEveryBreath/Section0005.html"),
    ),
  )
}

@Composable
private fun LearnCard(
  title: Int,
  body: Int,
  highlighted: Boolean = false,
  links: List<LearnLink> = emptyList(),
  /** Short one-tap links (e.g. to Wikipedia), wrapped as small chips under the text. */
  chips: List<LearnLink> = emptyList(),
) {
  val uriHandler = LocalUriHandler.current
  LearnBox(highlighted) {
    Text(stringResource(title), fontWeight = FontWeight.SemiBold)
    Text(stringResource(body), style = MaterialTheme.typography.bodySmall)
    links.forEach { link ->
      TextButton(onClick = { uriHandler.openUri(link.url) }) {
        Text(stringResource(link.label), style = MaterialTheme.typography.bodySmall)
      }
    }
    if (chips.isNotEmpty()) {
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach { link ->
          AssistChip(
            onClick = { uriHandler.openUri(link.url) },
            label = { Text(stringResource(link.label), style = MaterialTheme.typography.labelSmall) },
          )
        }
      }
    }
  }
}

/** A Wikipedia article in English; opens in the browser when online. */
private fun wiki(article: String) = "https://en.wikipedia.org/wiki/$article"

/** A card nested inside the Learn focus panel, on the plain surface colour so it stands out. */
@Composable
private fun LearnBox(highlighted: Boolean = false, content: @Composable () -> Unit) {
  val colors = MaterialTheme.colorScheme
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = if (highlighted) colors.primaryContainer else colors.surface),
    shape = RoundedCornerShape(4.dp),
    border = BorderStroke(if (highlighted) 2.dp else 1.dp, if (highlighted) colors.primary else colors.outline.copy(alpha = 0.6f)),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      content()
    }
  }
}
