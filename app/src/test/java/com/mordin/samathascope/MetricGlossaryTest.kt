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

  @Test
  fun dashboardAndLearn_followTheSameOrder() {
    assertThat(MetricGlossary.learnEntries().map { it.type }).containsExactlyElementsIn(MetricGlossary.order).inOrder()
    assertThat(MetricGlossary.dashboardMetrics())
      .containsExactlyElementsIn(MetricGlossary.order - PlotType.QUALITY_CONFIDENCE - PlotType.RAW)
      .inOrder()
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
    listOf("Quality Confidence", "Artefact Score", "Frontal Tension", "Mind Wandering").forEach {
      assertWithMessage("a formula still says \"$it\"").that(formulas).doesNotContain(it)
    }
  }
}
