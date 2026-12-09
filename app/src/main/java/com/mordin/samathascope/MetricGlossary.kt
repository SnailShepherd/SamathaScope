package com.mordin.samathascope

import androidx.annotation.StringRes

data class MetricGlossaryTerm(
  /** Notation such as "α/β (ABR)"; kept in code because it is not translated. */
  val label: String,
  @StringRes val meaning: Int,
)

/**
 * How a metric card leads into its drivers line. Most metrics rise with something; Alertness only
 * falls (with sinking); the vendor's scores and the raw trace have a source instead of drivers.
 */
enum class DriversFrame(@StringRes val lead: Int) {
  RISES_WITH(R.string.metric_rises_with),
  FALLS_WITH(R.string.metric_falls_with),
  SOURCE(R.string.metric_source),
}

data class MetricGlossaryEntry(
  val type: PlotType,
  @StringRes val plainName: Int,
  val abbreviation: String,
  @StringRes val shortMeaning: Int,
  /** A lower-case clause that follows [driversFrame]'s lead: "Rises with: settledness and …". */
  @StringRes val drivers: Int,
  /** Learn's longer line, or null where the short one and the tag say it all (the vendor's scores). */
  @StringRes val longMeaning: Int?,
  /** The formula, or null where there is none to show (the vendor's scores, the raw trace). */
  @StringRes val displayFormula: Int?,
  val canBeFeedbackSource: Boolean,
  val driversFrame: DriversFrame = DriversFrame.RISES_WITH,
  /** What the metric can't say; shown after "Limits:" in Learn. */
  @StringRes val limits: Int? = null,
  val terms: List<MetricGlossaryTerm> = emptyList(),
)

object MetricGlossary {
  private val entries = listOf(
    MetricGlossaryEntry(
      type = PlotType.MEDITATION_PROXY,
      plainName = R.string.glossary_meditation_proxy_plain_name,
      abbreviation = "MP",
      shortMeaning = R.string.glossary_meditation_proxy_short_meaning,
      drivers = R.string.glossary_meditation_proxy_drivers,
      longMeaning = R.string.glossary_meditation_proxy_long_meaning,
      displayFormula = R.string.glossary_meditation_proxy_display_formula,
      canBeFeedbackSource = true,
      limits = R.string.glossary_meditation_proxy_limits,
    ),
    MetricGlossaryEntry(
      type = PlotType.SETTLEDNESS,
      plainName = R.string.glossary_settledness_plain_name,
      abbreviation = "S",
      shortMeaning = R.string.glossary_settledness_short_meaning,
      drivers = R.string.glossary_settledness_drivers,
      longMeaning = R.string.glossary_settledness_long_meaning,
      displayFormula = R.string.glossary_settledness_display_formula,
      canBeFeedbackSource = true,
      limits = R.string.glossary_settledness_limits,
      terms = listOf(
        MetricGlossaryTerm("zα", R.string.glossary_settledness_term_1),
        MetricGlossaryTerm("zθ", R.string.glossary_settledness_term_2),
      ),
    ),
    MetricGlossaryEntry(
      type = PlotType.CONTROL,
      plainName = R.string.glossary_control_plain_name,
      abbreviation = "C",
      shortMeaning = R.string.glossary_control_short_meaning,
      drivers = R.string.glossary_control_drivers,
      longMeaning = R.string.glossary_control_long_meaning,
      displayFormula = R.string.glossary_control_display_formula,
      canBeFeedbackSource = false,
      limits = R.string.glossary_control_limits,
      terms = listOf(
        MetricGlossaryTerm("zθ, zβ", R.string.glossary_control_term_1),
      ),
    ),
    MetricGlossaryEntry(
      type = PlotType.ALERTNESS,
      plainName = R.string.glossary_alertness_plain_name,
      abbreviation = "A",
      shortMeaning = R.string.glossary_alertness_short_meaning,
      drivers = R.string.glossary_alertness_drivers,
      longMeaning = R.string.glossary_alertness_long_meaning,
      displayFormula = R.string.glossary_alertness_display_formula,
      canBeFeedbackSource = true,
      driversFrame = DriversFrame.FALLS_WITH,
      limits = R.string.glossary_alertness_limits,
    ),
    MetricGlossaryEntry(
      type = PlotType.DRIFT_SCORE,
      plainName = R.string.glossary_drift_score_plain_name,
      abbreviation = "Dr",
      shortMeaning = R.string.glossary_drift_score_short_meaning,
      drivers = R.string.glossary_drift_score_drivers,
      longMeaning = R.string.glossary_drift_score_long_meaning,
      displayFormula = R.string.glossary_drift_score_display_formula,
      canBeFeedbackSource = false,
      limits = R.string.glossary_drift_score_limits,
      terms = listOf(
        MetricGlossaryTerm("zθ", R.string.glossary_drift_score_term_1),
        MetricGlossaryTerm("zα", R.string.glossary_drift_score_term_2),
        MetricGlossaryTerm("zβ", R.string.glossary_drift_score_term_3),
        MetricGlossaryTerm("s", R.string.glossary_drift_score_term_4),
      ),
    ),
    MetricGlossaryEntry(
      type = PlotType.MIND_WANDERING_SCORE,
      plainName = R.string.glossary_mind_wandering_score_plain_name,
      abbreviation = "W",
      shortMeaning = R.string.glossary_mind_wandering_score_short_meaning,
      drivers = R.string.glossary_mind_wandering_score_drivers,
      longMeaning = R.string.glossary_mind_wandering_score_long_meaning,
      displayFormula = R.string.glossary_mind_wandering_score_display_formula,
      canBeFeedbackSource = false,
      limits = R.string.glossary_mind_wandering_score_limits,
      terms = listOf(
        MetricGlossaryTerm("Dr", R.string.glossary_mind_wandering_score_term_1),
        MetricGlossaryTerm("zf", R.string.glossary_mind_wandering_score_term_2),
      ),
    ),
    MetricGlossaryEntry(
      type = PlotType.SINKING_SCORE,
      plainName = R.string.glossary_sinking_score_plain_name,
      abbreviation = "Sk",
      shortMeaning = R.string.glossary_sinking_score_short_meaning,
      drivers = R.string.glossary_sinking_score_drivers,
      longMeaning = R.string.glossary_sinking_score_long_meaning,
      displayFormula = R.string.glossary_sinking_score_display_formula,
      canBeFeedbackSource = false,
      limits = R.string.glossary_sinking_score_limits,
      terms = listOf(
        MetricGlossaryTerm("Dr", R.string.glossary_sinking_score_term_1),
        MetricGlossaryTerm("zf", R.string.glossary_sinking_score_term_2),
      ),
    ),
    MetricGlossaryEntry(
      type = PlotType.FRONTAL_TENSION,
      plainName = R.string.glossary_frontal_tension_plain_name,
      abbreviation = "FT",
      shortMeaning = R.string.glossary_frontal_tension_short_meaning,
      drivers = R.string.glossary_frontal_tension_drivers,
      longMeaning = R.string.glossary_frontal_tension_long_meaning,
      displayFormula = R.string.glossary_frontal_tension_display_formula,
      canBeFeedbackSource = false,
      limits = R.string.glossary_frontal_tension_limits,
    ),
    MetricGlossaryEntry(
      type = PlotType.ARTEFACT_SCORE,
      plainName = R.string.glossary_artefact_score_plain_name,
      abbreviation = "AS",
      shortMeaning = R.string.glossary_artefact_score_short_meaning,
      drivers = R.string.glossary_artefact_score_drivers,
      longMeaning = R.string.glossary_artefact_score_long_meaning,
      displayFormula = R.string.glossary_artefact_score_display_formula,
      canBeFeedbackSource = false,
      limits = R.string.glossary_artefact_score_limits,
    ),
    MetricGlossaryEntry(
      type = PlotType.QUALITY_CONFIDENCE,
      plainName = R.string.glossary_quality_confidence_plain_name,
      abbreviation = "QC",
      shortMeaning = R.string.glossary_quality_confidence_short_meaning,
      drivers = R.string.glossary_quality_confidence_drivers,
      longMeaning = R.string.glossary_quality_confidence_long_meaning,
      displayFormula = R.string.glossary_quality_confidence_display_formula,
      canBeFeedbackSource = false,
      limits = R.string.glossary_quality_confidence_limits,
    ),
    MetricGlossaryEntry(
      type = PlotType.ESENSE_MEDITATION,
      plainName = R.string.glossary_esense_meditation_plain_name,
      abbreviation = "EMed",
      shortMeaning = R.string.glossary_esense_meditation_short_meaning,
      drivers = R.string.glossary_esense_meditation_drivers,
      longMeaning = null,
      displayFormula = null,
      canBeFeedbackSource = false,
      driversFrame = DriversFrame.SOURCE,
    ),
    MetricGlossaryEntry(
      type = PlotType.ESENSE_ATTENTION,
      plainName = R.string.glossary_esense_attention_plain_name,
      abbreviation = "EAtt",
      shortMeaning = R.string.glossary_esense_attention_short_meaning,
      drivers = R.string.glossary_esense_attention_drivers,
      longMeaning = null,
      displayFormula = null,
      canBeFeedbackSource = false,
      driversFrame = DriversFrame.SOURCE,
    ),
    MetricGlossaryEntry(
      type = PlotType.RAW,
      plainName = R.string.glossary_raw_plain_name,
      abbreviation = "Raw",
      shortMeaning = R.string.glossary_raw_short_meaning,
      drivers = R.string.glossary_raw_drivers,
      longMeaning = R.string.glossary_raw_long_meaning,
      displayFormula = null,
      canBeFeedbackSource = false,
      driversFrame = DriversFrame.SOURCE,
      limits = R.string.glossary_raw_limits,
    ),
  ).associateBy { it.type }

  /**
   * The six a sitter reads on the Dashboard: the feedback, its two parts, the drift split, and the
   * face tension that can spoil the signal (decided 7 December 2026).
   */
  private val core: List<PlotType> = listOf(
    PlotType.MEDITATION_PROXY,
    PlotType.SETTLEDNESS,
    PlotType.ALERTNESS,
    PlotType.MIND_WANDERING_SCORE,
    PlotType.SINKING_SCORE,
    PlotType.FRONTAL_TENSION,
  )

  /**
   * The one order every list of metrics follows: the core six, then the model's own steps (control,
   * drift), the signal's quality, the vendor's scores and the raw trace.
   */
  val order: List<PlotType> = core + listOf(
    PlotType.CONTROL,
    PlotType.DRIFT_SCORE,
    PlotType.ARTEFACT_SCORE,
    PlotType.QUALITY_CONFIDENCE,
    PlotType.ESENSE_MEDITATION,
    PlotType.ESENSE_ATTENTION,
    PlotType.RAW,
  )

  fun entryFor(type: PlotType): MetricGlossaryEntry = entries.getValue(type)

  fun coreMetrics(): List<PlotType> = core

  /**
   * The Dashboard's other measures, behind their fold with developer options on: the model's steps,
   * the artefact score and the vendor's scores. Never quality confidence (the artefact score's mirror,
   * in the Signal details heading) or the raw trace (the live signal, in Signal details).
   */
  fun dashboardOthers(): List<PlotType> =
    order.filter { it !in core && it != PlotType.QUALITY_CONFIDENCE && it != PlotType.RAW }

  /** The Dashboard's chips in view: the core six, and the other measures while their fold is open. */
  fun dashboardMetrics(developer: Boolean, othersOpen: Boolean = true): List<PlotType> =
    if (developer && othersOpen) core + dashboardOthers() else core

  fun feedbackSourceMetrics(): List<PlotType> = listOf(
    PlotType.MEDITATION_PROXY,
    PlotType.SETTLEDNESS,
    PlotType.ALERTNESS,
  )

  fun learnEntries(): List<MetricGlossaryEntry> = order.map(::entryFor)

  /** Learn's two groups, both always shown: the core six, then the other measures. */
  fun learnGroups(): Pair<List<MetricGlossaryEntry>, List<MetricGlossaryEntry>> =
    core.map(::entryFor) to (order - core.toSet()).map(::entryFor)
}
