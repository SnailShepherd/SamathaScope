package com.mordin.samathascope.practice.fern

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Ink to paint, batched by (size, colour, alpha), so a frame of thousands of washes is a few dozen
 * draw calls. Dots are filled circles (drawn as round points), lines are straight strokes. Keys index
 * plain arrays: nothing is boxed or allocated per frame once the batches have grown.
 */
internal class InkBatches {
  class Batch {
    var points = FloatArray(256)
    var count = 0

    fun add(x: Float, y: Float) {
      if (count + 2 > points.size) points = points.copyOf(points.size * 2)
      points[count++] = x
      points[count++] = y
    }
  }

  private val dots = arrayOfNulls<Batch>(DOT_KEYS)
  private val lines = arrayOfNulls<Batch>(LINE_KEYS)
  private val usedDots = IntArray(DOT_KEYS)
  private val usedLines = IntArray(LINE_KEYS)
  var dotKeyCount = 0
    private set
  var lineKeyCount = 0
    private set

  fun clear() {
    for (i in 0 until dotKeyCount) dots[usedDots[i]]!!.count = 0
    for (i in 0 until lineKeyCount) lines[usedLines[i]]!!.count = 0
    dotKeyCount = 0
    lineKeyCount = 0
  }

  /** A filled circle of [radius] px in colour [color] (an index into the scene's ink colours). */
  fun dot(x: Float, y: Float, radius: Float, color: Int, alpha: Float) {
    val step = alphaStep(alpha)
    if (step == 0) return
    val diameter = (radius * 2f).roundToInt().coerceIn(1, MAX_DIAMETER)
    val key = (diameter * COLORS + color) * ALPHAS + (step - 1)
    val batch = dots[key] ?: Batch().also { dots[key] = it }
    if (batch.count == 0) usedDots[dotKeyCount++] = key
    batch.add(x, y)
  }

  /** A straight stroke [width] px wide. */
  fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, color: Int, alpha: Float) {
    val step = alphaStep(alpha)
    if (step == 0) return
    val halfPx = (width * 2f).roundToInt().coerceIn(1, MAX_HALF_PX)
    val key = (halfPx * COLORS + color) * ALPHAS + (step - 1)
    val batch = lines[key] ?: Batch().also { lines[key] = it }
    if (batch.count == 0) usedLines[lineKeyCount++] = key
    batch.add(x0, y0)
    batch.add(x1, y1)
  }

  /** The [i]th used dot batch, with its key decoded by [diameterOf], [colorOf] and [alphaOf]. */
  fun dotKey(i: Int): Int = usedDots[i]
  fun dotBatch(key: Int): Batch = dots[key]!!
  fun lineKey(i: Int): Int = usedLines[i]
  fun lineBatch(key: Int): Batch = lines[key]!!

  companion object {
    const val COLORS = 14
    const val ALPHAS = 16
    const val MAX_DIAMETER = 160
    const val MAX_HALF_PX = 24
    const val DOT_KEYS = (MAX_DIAMETER + 1) * COLORS * ALPHAS
    const val LINE_KEYS = (MAX_HALF_PX + 1) * COLORS * ALPHAS

    private fun alphaStep(alpha: Float): Int = (alpha * ALPHAS + 0.5f).toInt().coerceIn(0, ALPHAS)

    /** Diameter in px for a dot key; width in px for a line key. */
    fun diameterOf(key: Int): Float = (key / (COLORS * ALPHAS)).toFloat()
    fun widthOf(key: Int): Float = (key / (COLORS * ALPHAS)) / 2f
    fun colorOf(key: Int): Int = (key / ALPHAS) % COLORS
    fun alphaOf(key: Int): Float = (key % ALPHAS + 1).toFloat() / ALPHAS
  }
}

/**
 * Paints the frond as watercolour, in plain Kotlin (shared by the scene and a JVM preview):
 *
 * - The finest branches are pinnae seen from afar: a hairline midrib with a pair of leaflets near its
 *   end, leaning towards the tip, each leaflet two overlapping translucent washes, so where they and
 *   their neighbours overlap the colour pools darker, as watercolour does. Each leaflet is laid in
 *   washes: a faint wet bleed, a body, a lobe towards the tip, and pigment pooled along one edge. A branch's main stem carries
 *   the next pair, smaller, so a chain of them tapers into a pinna.
 * - Larger branches become thin stems, crossfading as a branch outgrows its leaflets, while its own
 *   pinnae, now large enough, take over as leaflets. Nothing pops: every change is a fade over length.
 * - Each branch has a lushness 0..1, fixed when it first appeared (from calm, with a little of its
 *   own): fuller, more upright, deeper-toned leaflets when calm; slimmer, splayed, paler ones when
 *   restless. Each leaflet also has its own tone from the teal range.
 * - Flowers are drops of dark red ink (maroon, burgundy, cherry) overlapping into a denser, brighter
 *   heart; a return's are bright golds.
 */
internal class FernPainter {
  val stems = InkBatches()
  val leaves = InkBatches()
  val blooms = InkBatches()

  /**
   * Fills the batches for [segments]. Per segment: [ages] of its flower (-1 none), [golden] for a
   * return's flower, [lush] its lushness. [dp] is pixels per dp.
   */
  fun paint(
    segments: List<FractalFern.Segment>,
    ages: IntArray,
    golden: BooleanArray,
    lush: FloatArray,
    dp: Float,
  ) {
    stems.clear()
    leaves.clear()
    blooms.clear()
    val lo = LEAF_LO_DP * dp
    val hi = LEAF_HI_DP * dp
    val stemMax = STEM_MAX_DP * dp
    val leafMax = LEAF_MAX_DP * dp
    val flowerMin = FLOWER_MIN_DP * dp
    val flowerMax = FLOWER_MAX_DP * dp
    for (i in segments.indices) {
      val s = segments[i]
      val length = s.lengthPx
      val dx = s.x1 - s.x0
      val dy = s.y1 - s.y0
      val chord = sqrt(dx * dx + dy * dy)
      if (chord < 1e-3f) continue
      val ux = dx / chord
      val uy = dy / chord
      val nx = -uy
      val ny = ux
      val id = s.id

      // A stem, for branches that have outgrown their leaflets: a curve in short straight pieces.
      val stemAlpha = smooth(hi * 0.5f, hi, length) * s.growth
      if (stemAlpha > 0.03f) {
        val width = (length * STEM_RATIO).coerceIn(0.9f, stemMax)
        val pieces = (length / STEM_PIECE_PX).toInt().coerceIn(1, 28)
        var px = s.x0
        var py = s.y0
        for (k in 1..pieces) {
          val t = k.toFloat() / pieces
          val u = 1f - t
          val x = u * u * s.x0 + 2f * u * t * s.cx + t * t * s.x1
          val y = u * u * s.y0 + 2f * u * t * s.cy + t * t * s.y1
          stems.line(px, py, x, y, width, STEM, stemAlpha * STEM_ALPHA)
          px = x
          py = y
        }
      }

      // Leaflets, for branches in the leaf range, fading in as they grow. A branch's pair stands in for
      // its side pinnae while those are too small to paint, so it fades out exactly as they fade in:
      // no branch carries both, and the main stem keeps no leftover leaflets.
      val leafAlpha = smooth(lo * 0.5f, lo, length) * (1f - smooth(hi * 0.5f, hi, length)) * s.growth
      if (leafAlpha > 0.02f) {
        val l = lush[i]
        stems.line(s.x0, s.y0, s.x1, s.y1, maxOf(0.8f, length * MIDRIB_RATIO), STEM, leafAlpha * MIDRIB_ALPHA)
        // Capped, so a branch outgrowing its leaflets doesn't inflate them on its way to a stem.
        val size = minOf(length * (LEAF_SIZE_SPARSE + (LEAF_SIZE_LUSH - LEAF_SIZE_SPARSE) * l), leafMax) *
          (0.88f + 0.24f * unit(id, 41))
        val lean = LEAN_SPLAYED + (LEAN_UPRIGHT - LEAN_SPLAYED) * l
        // Where the pair leaves the midrib, near the branch's end, as pinnules do.
        val px = s.x0 + dx * PAIR_AT
        val py = s.y0 + dy * PAIR_AT
        for (side in SIDES) {
          val own = unit(id, 42L + side)
          val a = lean + (own - 0.5f) * 0.32f
          val ca = cos(a)
          val sa = sin(a) * side
          val lx = ux * ca + nx * sa
          val ly = uy * ca + ny * sa
          val tone = toneOf(id, side, l)
          val alpha = leafAlpha * LEAF_ALPHA * (0.78f + 0.44f * unit(id, 44L + side))
          // A leaflet is laid in washes, as with a brush: a faint wet bleed around it, a body, a lobe
          // beyond it towards the tip, and pigment pooled along its forward edge, a tone deeper. Where
          // they overlap the colour builds up; the body's centre stays the lightest.
          val bx = px + lx * size * 0.5f
          val by = py + ly * size * 0.5f
          leaves.dot(bx, by, size * 0.6f, tone, alpha * BLEED_ALPHA)
          leaves.dot(bx, by, size * 0.44f, tone, alpha * BODY_ALPHA)
          leaves.dot(
            px + lx * size * 0.88f + ux * size * 0.1f,
            py + ly * size * 0.88f + uy * size * 0.1f,
            size * 0.32f, tone, alpha * BODY_ALPHA,
          )
          val pool = (tone + 1).coerceAtMost(LEAF_TONES - 1)
          leaves.dot(
            bx + ux * size * 0.2f + lx * size * 0.12f,
            by + uy * size * 0.2f + ly * size * 0.12f,
            size * 0.26f, pool, alpha * POOL_ALPHA,
          )
        }
        // The pinna's tip: where the main stem is too small to carry the next pair, one last leaflet.
        val tipAlpha = leafAlpha * (1f - smooth(lo * 0.9f, lo * 1.25f, length * MAIN_RATIO_GUESS))
        if (tipAlpha > 0.02f) {
          val tone = toneOf(id, 0, l)
          leaves.dot(s.x1 + ux * size * 0.35f, s.y1 + uy * size * 0.35f, size * 0.52f, tone, tipAlpha * LEAF_ALPHA * BLEED_ALPHA)
          leaves.dot(s.x1 + ux * size * 0.35f, s.y1 + uy * size * 0.35f, size * 0.38f, tone, tipAlpha * LEAF_ALPHA * BODY_ALPHA)
        }
      }

      // Flowers: bright ink drops overlapping into a denser heart, blooming as their branch grows.
      val age = ages[i]
      if (age >= 0) {
        val open = smooth(lo * 0.6f, hi, length)
        val alpha = FLOWER_ALPHA * minOf(1f, age / 30f) * s.growth * (1f - smooth(hi * 4f, hi * 6f, length))
        if (alpha > 0.03f && open > 0.02f) {
          val isGold = golden[i]
          val radius = (length * 0.32f).coerceIn(flowerMin, flowerMax) * (0.45f + 0.55f * open) *
            (if (isGold) GOLD_SCALE else 1f)
          val side = if (unit(id, 15) < 0.5f) -1f else 1f
          val fx = s.x1 + nx * side * radius * 0.25f
          val fy = s.y1 + ny * side * radius * 0.25f
          // Each drop is one of three shades: dark reds (maroon, burgundy, cherry) or bright golds.
          val shades = if (isGold) GOLD else BLOOM
          val heart = if (isGold) GOLD_HEART else BLOOM_HEART
          if (isGold) blooms.dot(fx, fy, radius * 2.4f, GOLD + 1, alpha * 0.18f)
          val drops = 5 + (unit(id, 16) * 3f).toInt()
          val spin = unit(id, 14) * TWO_PI
          for (k in 0 until drops) {
            val a = spin + k * TWO_PI / drops + (unit(id, 50L + k) - 0.5f) * 0.7f
            val reach = radius * (0.28f + 0.22f * unit(id, 60L + k)) * open
            val r = radius * (0.36f + 0.2f * unit(id, 70L + k))
            val shade = shades + (unit(id, 80L + k) * SHADES).toInt().coerceAtMost(SHADES - 1)
            blooms.dot(fx + cos(a) * reach, fy + sin(a) * reach, r, shade, alpha * DROP_ALPHA)
          }
          // The heart: where the drops overlap they already deepen; two small bright drops crown it.
          blooms.dot(fx, fy, radius * 0.26f, heart, alpha * 0.7f)
          blooms.dot(fx + radius * 0.08f, fy - radius * 0.06f, radius * 0.15f, heart, alpha * 0.55f)
        }
      }
    }
  }

  /** A leaflet's tone, 0 (faint) to 4 (strong): its own, leaning stronger when it grew in calm. */
  private fun toneOf(id: Long, side: Int, lushness: Float): Int {
    val t = 0.55f * unit(id, 47L + side) + 0.6f * lushness - 0.05f
    return (t * LEAF_TONES).toInt().coerceIn(0, LEAF_TONES - 1)
  }

  companion object {
    // Ink colour indices; the scene maps them to its theme's colours.
    const val LEAF_TONES = 5
    const val STEM = 5
    /** Three shades each, then a heart: dark reds from [BLOOM], bright golds from [GOLD]. */
    const val SHADES = 3
    const val BLOOM = 6
    const val BLOOM_HEART = 9
    const val GOLD = 10
    const val GOLD_HEART = 13

    /** Branches this long (dp) on screen are painted as leaflets; longer ones as stems. */
    const val LEAF_LO_DP = 7f
    /** Where a branch's side pinnae (about 0.33 of it) reach [LEAF_LO_DP] and take over. */
    const val LEAF_HI_DP = 21f
    const val STEM_RATIO = 0.03f
    const val STEM_MAX_DP = 2.2f
    const val STEM_PIECE_PX = 10f
    const val STEM_ALPHA = 0.85f
    const val MIDRIB_RATIO = 0.035f
    const val MIDRIB_ALPHA = 0.5f
    /** Leaflet size as a share of the branch length, restless to calm. */
    const val LEAF_SIZE_SPARSE = 0.5f
    const val LEAF_SIZE_LUSH = 0.74f
    const val LEAF_MAX_DP = 13f
    /** Leaflet angle from the midrib, radians: splayed when restless, upright when calm. */
    const val LEAN_SPLAYED = 1.15f
    const val LEAN_UPRIGHT = 0.62f
    const val PAIR_AT = 0.7f
    const val LEAF_ALPHA = 0.8f
    /** The washes of a leaflet, as shares of its alpha: the wet bleed, the body, the pooled edge. */
    const val BLEED_ALPHA = 0.22f
    const val BODY_ALPHA = 0.62f
    const val POOL_ALPHA = 0.5f
    /** Roughly how long a branch's main stem is relative to it (see FractalFern.childOf). */
    const val MAIN_RATIO_GUESS = 0.82f
    const val FLOWER_MIN_DP = 2.4f
    const val FLOWER_MAX_DP = 6.5f
    const val FLOWER_ALPHA = 0.95f
    const val DROP_ALPHA = 0.45f
    const val GOLD_SCALE = 1.35f
    private const val TWO_PI = (2.0 * Math.PI).toFloat()
    private val SIDES = intArrayOf(-1, 1)

    fun unit(id: Long, salt: Long): Float = FractalFern.unit(id, salt).toFloat()

    fun smooth(edge0: Float, edge1: Float, x: Float): Float {
      val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
      return t * t * (3f - 2f * t)
    }
  }
}
