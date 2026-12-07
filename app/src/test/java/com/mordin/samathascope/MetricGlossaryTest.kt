package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/** One order for every list of metrics, and drivers that read as a clause after their lead-in. */
class MetricGlossaryTest {

  private val stringNames: Map<Int, String> =
    R.string::class.java.fields.associate { it.getInt(null) to it.name }

  private fun text(id: Int): String = StringsXml.shown(stringNames.getValue(id))

  @Test
  fun everyMetric_appearsOnceInTheOrder_withAnEntry() {
    assertThat(MetricGlossary.order).containsNoDuplicates()
    assertThat(MetricGlossary.order).containsExactlyElementsIn(PlotType.entries)
    MetricGlossary.order.forEach { assertThat(MetricGlossary.entryFor(it).type).isEqualTo(it) }
  }

  /** The six a sitter reads, decided 7 December 2026; the rest wait behind a fold, in Learn and with developer options. */
  private val six = listOf(
    PlotType.MEDITATION_PROXY,
    PlotType.SETTLEDNESS,
    PlotType.ALERTNESS,
    PlotType.MIND_WANDERING_SCORE,
    PlotType.SINKING_SCORE,
    PlotType.FRONTAL_TENSION,
  )

  @Test
  fun dashboardAndLearn_followTheSameOrder() {
    assertThat(MetricGlossary.order.take(six.size)).containsExactlyElementsIn(six).inOrder()
    assertThat(MetricGlossary.coreMetrics()).containsExactlyElementsIn(six).inOrder()
    assertThat(MetricGlossary.learnEntries().map { it.type }).containsExactlyElementsIn(MetricGlossary.order).inOrder()
    assertThat(MetricGlossary.dashboardMetrics(developer = false)).containsExactlyElementsIn(six).inOrder()
    assertThat(MetricGlossary.dashboardMetrics(developer = true))
      .containsExactlyElementsIn(MetricGlossary.order - PlotType.QUALITY_CONFIDENCE - PlotType.RAW)
      .inOrder()
    assertThat(MetricGlossary.dashboardMetrics(developer = true, othersOpen = false)).containsExactlyElementsIn(six).inOrder()
    assertThat(MetricGlossary.dashboardOthers()).containsExactly(
      PlotType.CONTROL,
      PlotType.DRIFT_SCORE,
      PlotType.ARTEFACT_SCORE,
      PlotType.ESENSE_MEDITATION,
      PlotType.ESENSE_ATTENTION,
    ).inOrder()
  }

  @Test
  fun learn_showsTheSixThenTheOtherMeasures() {
    val (core, other) = MetricGlossary.learnGroups()
    assertThat(core.map { it.type }).containsExactlyElementsIn(six).inOrder()
    assertThat((core + other).map { it.type }).containsExactlyElementsIn(MetricGlossary.order).inOrder()
  }

  /**
   * A line chosen among the other measures is kept, but drawn only while its chip is in view:
   * developer options on and the fold open.
   */
  @Test
  fun shownMetrics_dropLinesWithoutAChip_andKeepThemForLater() {
    val chosen = linkedSetOf(PlotType.SINKING_SCORE, PlotType.DRIFT_SCORE, PlotType.CONTROL, PlotType.MEDITATION_PROXY)
    val sixOnly = listOf(PlotType.SINKING_SCORE, PlotType.MEDITATION_PROXY)
    val off = UiState(visibleMetrics = chosen, developerOptionsEnabled = false, otherMetricsOpen = true)
    assertThat(off.shownMetrics).containsExactlyElementsIn(sixOnly).inOrder()
    val folded = off.copy(developerOptionsEnabled = true, otherMetricsOpen = false)
    assertThat(folded.shownMetrics).containsExactlyElementsIn(sixOnly).inOrder()
    assertThat(folded.copy(otherMetricsOpen = true).shownMetrics).containsExactlyElementsIn(chosen).inOrder()
    assertThat(UiState().otherMetricsOpen).isFalse()
    assertThat(defaultVisibleMetrics()).containsExactly(PlotType.MEDITATION_PROXY, PlotType.SETTLEDNESS, PlotType.ALERTNESS).inOrder()
  }

  @Test
  fun feedbackSources_areTheOnesMarkedAsSuch() {
    val marked = MetricGlossary.order.filter { MetricGlossary.entryFor(it).canBeFeedbackSource }
    assertThat(MetricGlossary.feedbackSourceMetrics()).containsExactlyElementsIn(marked)
  }

  @Test
  fun drivers_readAsAClauseAfterTheirLead() {
    MetricGlossary.learnEntries().forEach { entry ->
      val drivers = text(entry.drivers)
      assertWithMessage("${entry.type} drivers end with a full stop: \"$drivers\"").that(drivers.endsWith(".")).isFalse()
      if (entry.driversFrame != DriversFrame.SOURCE) {
        // "Rises with: settledness and …", so the clause starts lower case.
        assertWithMessage("${entry.type} drivers start upper case: \"$drivers\"").that(drivers.first().isLowerCase()).isTrue()
      }
    }
    assertThat(StringsXml.raw).doesNotContain("What usually raises it")
  }

  @Test
  fun alertness_fallsWith_andTheVendorScores_giveASource() {
    assertThat(MetricGlossary.entryFor(PlotType.ALERTNESS).driversFrame).isEqualTo(DriversFrame.FALLS_WITH)
    listOf(PlotType.ESENSE_MEDITATION, PlotType.ESENSE_ATTENTION, PlotType.RAW).forEach {
      assertThat(MetricGlossary.entryFor(it).driversFrame).isEqualTo(DriversFrame.SOURCE)
      assertThat(MetricGlossary.entryFor(it).displayFormula).isNull()
    }
  }

  @Test
  fun names_areSentenceCase_exceptMeditationProxyAndTheESenseNames() {
    val keepCapitals = setOf(PlotType.MEDITATION_PROXY, PlotType.ESENSE_MEDITATION, PlotType.ESENSE_ATTENTION)
    MetricGlossary.order.filterNot { it in keepCapitals }.forEach { type ->
      val name = text(MetricGlossary.entryFor(type).plainName)
      val words = name.split(" ")
      assertWithMessage("$type is \"$name\"").that(words.drop(1).none { it.first().isUpperCase() }).isTrue()
    }
  }

  @Test
  fun formulas_useTheNamesAsShown() {
    val formulas = MetricGlossary.learnEntries().mapNotNull { it.displayFormula }.joinToString("\n") { text(it) }
    listOf("Quality Confidence", "Artefact Score", "Frontal Tension", "Face Tension", "Mind Wandering").forEach {
      assertWithMessage("a formula still says \"$it\"").that(formulas).doesNotContain(it)
    }
  }
}
