package com.mordin.samathascope.practice.fern

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Ink to paint, batched by (size, colour, alpha), so a frame of stems and flower drops is a few dozen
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
    const val COLORS = 9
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
 * Filled triangles with a colour (ARGB) per vertex, interpolated across each triangle: one native
 * drawVertices call per chunk (indices are 16-bit, so a chunk holds at most [MAX_CHUNK_VERTICES]).
 */
internal class InkMesh {
  var xy = FloatArray(8192)
    private set
  var colors = IntArray(4096)
    private set
  var indices = ShortArray(16384)
    private set
  var vertexCount = 0
    private set
  var indexCount = 0
    private set
  private val chunkVertex = IntArray(MAX_CHUNKS)
  private val chunkIndex = IntArray(MAX_CHUNKS)
  var chunkCount = 0
    private set
  private var start = 0

  fun clear() {
    vertexCount = 0
    indexCount = 0
    chunkCount = 0
  }

  /** Makes room for a shape of [vertices] and [indexes]; returns its first vertex's local index. */
  fun begin(vertices: Int, indexes: Int): Int {
    if (chunkCount == 0 || vertexCount - start + vertices > MAX_CHUNK_VERTICES) {
      if (chunkCount == MAX_CHUNKS) return -1
      start = vertexCount
      chunkVertex[chunkCount] = vertexCount
      chunkIndex[chunkCount] = indexCount
      chunkCount++
    }
    if ((vertexCount + vertices) * 2 > xy.size) {
      xy = xy.copyOf(maxOf(xy.size * 2, (vertexCount + vertices) * 2))
      colors = colors.copyOf(xy.size / 2)
    }
    if (indexCount + indexes > indices.size) indices = indices.copyOf(maxOf(indices.size * 2, indexCount + indexes))
    return vertexCount - start
  }

  /** A vertex of colour [rgb] at [alpha]. */
  fun vertex(x: Float, y: Float, rgb: Int, alpha: Float) {
    xy[vertexCount * 2] = x
    xy[vertexCount * 2 + 1] = y
    colors[vertexCount] = ((alpha * 255f + 0.5f).toInt().coerceIn(0, 255) shl 24) or rgb
    vertexCount++
  }

  /** A triangle of three vertices, by their local index within the current chunk. */
  fun triangle(a: Int, b: Int, c: Int) {
    indices[indexCount++] = a.toShort()
    indices[indexCount++] = b.toShort()
    indices[indexCount++] = c.toShort()
  }

  fun chunkFirstVertex(c: Int): Int = chunkVertex[c]
  fun chunkVertexCount(c: Int): Int = (if (c + 1 < chunkCount) chunkVertex[c + 1] else vertexCount) - chunkVertex[c]
  fun chunkFirstIndex(c: Int): Int = chunkIndex[c]
  fun chunkIndexCount(c: Int): Int = (if (c + 1 < chunkCount) chunkIndex[c + 1] else indexCount) - chunkIndex[c]

  companion object {
    const val MAX_CHUNK_VERTICES = 32_000
    const val MAX_CHUNKS = 64
  }
}

/**
 * Paints the frond as watercolour, in plain Kotlin (shared by the scene and a JVM preview):
 *
 * - The finest branches are pinnae seen from afar: a hairline midrib with a pair of leaflets near its
 *   end, leaning towards the tip. Each leaflet is a leaf: a rounded base, widest a third of the way
 *   out, narrowing to a point, its midrib curving gently towards the pinna's tip. It is painted as one
 *   translucent wash with a soft edge that fades out (no outline), its colour running from deeper at
 *   the base to paler and a little greener at the tip, one half a touch lighter, as if lit from one
 *   side. Where leaflets overlap the colour builds up. A branch's main stem carries the next pair,
 *   smaller, so a chain of them tapers into a pinna.
 * - Larger branches become thin stems, crossfading as a branch outgrows its leaflets, while its own
 *   pinnae, now large enough, take over as leaflets. Nothing pops: every change is a fade over length.
 * - Each branch has a lushness 0..1, fixed when it first appeared (from calm, with a little of its
 *   own): fuller, more upright, deeper-toned leaflets when calm; slimmer, splayed, paler ones when
 *   restless. Each leaflet also has its own colour, mixed from three hues (blue-teal, teal, sage)
 *   and from pale to deep, so neighbours differ.
 * - Flowers are drops of dark red ink (maroon, burgundy, cherry) overlapping into a denser, brighter
 *   heart; a return's are bright golds.
 */
internal class FernPainter {
  val stems = InkBatches()
  val leaves = InkMesh()
  /** The leaf hues (RGB), blue-teal, teal and sage: pale, and deep. Set by the scene each frame. */
  val leafPale = IntArray(LEAF_HUES)
  val leafDeep = IntArray(LEAF_HUES)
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
          val alpha = leafAlpha * LEAF_ALPHA * (0.78f + 0.44f * unit(id, 44L + side))
          // Its midrib curves towards the pinna's tip, as pinnules do; one side a little fuller.
          val towardsTip = if (-ly * ux + lx * uy >= 0f) 1f else -1f
          leaf(
            px + lx * size * 0.04f, py + ly * size * 0.04f, lx, ly,
            length = size * LEAF_LENGTH,
            half = size * LEAF_LENGTH * (HALF_SPARSE + (HALF_LUSH - HALF_SPARSE) * l),
            bend = towardsTip * (BEND_MIN + BEND_RANGE * unit(id, 45L + side)),
            skew = (unit(id, 46L + side) - 0.5f) * 0.3f,
            hue = hueOf(id, side), depth = depthOf(id, side, l), alpha = alpha,
          )
        }
        // The pinna's tip: where the main stem is too small to carry the next pair, one last leaflet.
        val tipAlpha = leafAlpha * (1f - smooth(lo * 0.9f, lo * 1.25f, length * MAIN_RATIO_GUESS))
        if (tipAlpha > 0.02f) {
          leaf(
            s.x1 - ux * size * 0.08f, s.y1 - uy * size * 0.08f, ux, uy,
            length = size * LEAF_LENGTH * 0.9f,
            half = size * LEAF_LENGTH * 0.9f * (HALF_SPARSE + (HALF_LUSH - HALF_SPARSE) * l),
            bend = (unit(id, 45L) - 0.5f) * BEND_RANGE,
            skew = 0f,
            hue = hueOf(id, 0), depth = depthOf(id, 0, l), alpha = tipAlpha * LEAF_ALPHA,
          )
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

  /**
   * One leaflet from its base ([bx], [by]) along the unit axis ([ax], [ay]): [length] px long, [half]
   * px half-width at its widest, its midrib bowed sideways by [bend] of its length, one side [skew]
   * fuller; its colour is [hue] and [depth] (see [leafColor]), deeper at the base and paler and
   * greener towards the tip. Rings of vertices from the midrib out: the middle, half way, the edge
   * (a little thinner) and a feather (clear), so the edge is soft, with no outline, and needs no
   * antialiasing.
   */
  private fun leaf(
    bx: Float, by: Float, ax: Float, ay: Float,
    length: Float, half: Float, bend: Float, skew: Float, hue: Float, depth: Float, alpha: Float,
  ) {
    val first = leaves.begin(LEAF_VERTICES, LEAF_INDICES)
    if (first < 0) return
    val feather = maxOf(FEATHER_MIN_PX, length * FEATHER_RATIO)
    val px = -ay
    val py = ax
    val last = LEAF_T.size - 1
    for (j in 0..last) {
      val t = LEAF_T[j]
      val off = bend * length * 4f * t * (1f - t)
      val cx = bx + ax * length * t + px * off
      val cy = by + ay * length * t + py * off
      val w = half * LEAF_W[j]
      // The feather runs past the leaf's base and point too.
      val ext = if (j == 0) -feather else if (j == last) feather else 0f
      // The gradient: deeper at the base, paler and greener towards the tip; one half a touch lighter.
      val rowHue = hue + TIP_GREENER * t
      val rowDepth = depth + BASE_DEEPER * (1f - t) - TIP_PALER * t
      leaves.vertex(cx, cy, leafColor(rowHue, rowDepth - SIDE_PALER * 0.5f), alpha * CENTRE_ALPHA)
      for (side in SIDES) {
        val ws = w * (1f + skew * side)
        val rgb = leafColor(rowHue, if (side > 0) rowDepth - SIDE_PALER else rowDepth)
        leaves.vertex(cx + px * side * ws * 0.6f, cy + py * side * ws * 0.6f, rgb, alpha * MID_ALPHA)
        leaves.vertex(cx + px * side * ws, cy + py * side * ws, rgb, alpha * EDGE_ALPHA)
        val wf = ws + feather * (if (ext == 0f) 1f else 0.6f)
        leaves.vertex(cx + px * side * wf + ax * ext, cy + py * side * wf + ay * ext, rgb, 0f)
      }
    }
    // Each row is the midrib vertex, then (middle, rim, feather) for one side, then for the other.
    for (j in 0 until last) {
      val a = first + j * ROW
      val b = a + ROW
      for (o in RING_OFFSETS) {
        var inner = 0
        for (outer in (1 + o)..(3 + o)) {
          leaves.triangle(a + inner, a + outer, b + outer)
          leaves.triangle(a + inner, b + outer, b + inner)
          inner = outer
        }
      }
    }
  }

  /** A leaflet's hue, 0 (blue-teal) to 2 (sage): its branch's, nudged by its own. */
  private fun hueOf(id: Long, side: Int): Float =
    (LEAF_HUES - 1) * unit(id, 48L) + (unit(id, 49L + side) - 0.5f) * HUE_JITTER

  /** A leaflet's depth, 0 (pale) to 1 (deep): its own, leaning deeper when it grew in calm. */
  private fun depthOf(id: Long, side: Int, lushness: Float): Float =
    0.5f * unit(id, 47L + side) + 0.55f * lushness - 0.03f

  /** The colour (RGB) at [hue] 0..2 between the leaf hues and [depth] 0..1 from pale to deep. */
  private fun leafColor(hue: Float, depth: Float): Int {
    val h = hue.coerceIn(0f, (LEAF_HUES - 1).toFloat())
    val i = minOf(h.toInt(), LEAF_HUES - 2)
    val f = h - i
    val pale = mix(leafPale[i], leafPale[i + 1], f)
    val deep = mix(leafDeep[i], leafDeep[i + 1], f)
    return mix(pale, deep, depth.coerceIn(0f, 1f))
  }

  companion object {
    // Ink colour indices; the scene maps them to its theme's colours.
    const val STEM = 0
    /** Three shades each, then a heart: dark reds from [BLOOM], bright golds from [GOLD]. */
    const val SHADES = 3
    const val BLOOM = 1
    const val BLOOM_HEART = 4
    const val GOLD = 5
    const val GOLD_HEART = 8
    /** Leaf hues: blue-teal, teal, sage. */
    const val LEAF_HUES = 3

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
    /** A leaflet's length as a share of its size, and its half-width as a share of its length. */
    const val LEAF_LENGTH = 1.12f
    const val HALF_SPARSE = 0.19f
    const val HALF_LUSH = 0.27f
    /** How far a leaflet's midrib bows, as a share of its length. */
    const val BEND_MIN = 0.03f
    const val BEND_RANGE = 0.07f
    /** The wash's alpha from the midrib out, thinning a little at the edge before the feather. */
    const val CENTRE_ALPHA = 0.7f
    const val MID_ALPHA = 0.72f
    const val EDGE_ALPHA = 0.56f
    /** A leaflet's gradient, in depth (0..1) and hue (0..2) from base to tip and across. */
    const val BASE_DEEPER = 0.14f
    const val TIP_PALER = 0.24f
    const val TIP_GREENER = 0.35f
    const val SIDE_PALER = 0.08f
    const val HUE_JITTER = 0.7f
    const val FEATHER_MIN_PX = 1.4f
    const val FEATHER_RATIO = 0.07f
    /** Where the leaf outline is sampled along its midrib (denser at the base and point). */
    private val LEAF_T = floatArrayOf(0f, 0.08f, 0.2f, 0.36f, 0.54f, 0.72f, 0.88f, 1f)
    /** The outline: a rounded base, widest about a third of the way out, narrowing to a point. */
    private val LEAF_W = FloatArray(LEAF_T.size) { j ->
      val t = LEAF_T[j].toDouble()
      Math.pow(Math.sin(Math.PI * Math.pow(t, 0.7)), 0.85).toFloat()
    }
    private const val ROW = 7
    private val RING_OFFSETS = intArrayOf(0, 3)
    private val LEAF_VERTICES = LEAF_T.size * ROW
    private val LEAF_INDICES = (LEAF_T.size - 1) * 2 * 3 * 6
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

    /** RGB [a] to [b] by [f]. */
    fun mix(a: Int, b: Int, f: Float): Int {
      fun ch(shift: Int): Int {
        val x = a shr shift and 0xFF
        val y = b shr shift and 0xFF
        return (x + (y - x) * f + 0.5f).toInt().coerceIn(0, 255) shl shift
      }
      return ch(16) or ch(8) or ch(0)
    }

    fun smooth(edge0: Float, edge1: Float, x: Float): Float {
      val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
      return t * t * (3f - 2f * t)
    }
  }
}
