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
    colors[vertexCount] = (clampByte((alpha * 255f + 0.5f).toInt()) shl 24) or rgb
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
 * - The rachis, pinnae and pinnules are thin ink stems, the rachis the thickest.
 * - Leaflets are small rounded washes, a soft feathered edge and no outline, all painted nearly
 *   opaque into one layer laid down translucent ([LAYER_ALPHA]), so the frond is one ink wash and
 *   leaflets may overlap freely. A leaflet is deeper at its base, paler and a little greener at its
 *   tip, one half a touch lighter, as if lit from one side.
 * - Each pinna has a lushness 0..1, fixed when it first appeared (from calm, with a little of its
 *   own): broad, round leaflets when calm; narrow, pointed, paler ones when restless. Each pinna
 *   also has its own colour, mixed from three hues (blue-teal, teal, sage) and from pale to deep;
 *   its leaflets share it, each varying a little.
 * - Folded leaflets (a fiddlehead, or a young pinna's curled tip) are narrow, hugging their stem.
 * - Flowers open at the tips of pinnae and pinnules: drops of deep blue and violet ink overlapping
 *   into a denser, brighter heart; a return's are bright golds.
 */
internal class FernPainter {
  val stems = InkBatches()
  val leaves = InkMesh()
  /** The leaf hues (RGB), blue-teal, teal and sage: pale, and deep. Set by the scene each frame. */
  val leafPale = IntArray(LEAF_HUES)
  val leafDeep = IntArray(LEAF_HUES)
  /** The stem ink (RGB): a newborn pinna starts in this colour and takes on its own as it opens. */
  var stemInk = 0
  val blooms = InkBatches()

  /**
   * Fills the batches for [segments]. Per segment: [ages] of its flower (-1 none; read at a chain's
   * tip), [golden] for a return's flower, [lush] its own lushness and [parentLush] its parent's,
   * and [youth] how far it has coloured in from the stem ink to its own colour (1 = fully). [dp]
   * is pixels per dp.
   */
  fun paint(
    segments: List<CrozierFern.Segment>,
    ages: IntArray,
    golden: BooleanArray,
    lush: FloatArray,
    parentLush: FloatArray,
    youth: FloatArray,
    dp: Float,
  ) {
    stems.clear()
    leaves.clear()
    blooms.clear()
    val flowerMin = FLOWER_MIN_DP * dp
    val flowerMax = FLOWER_MAX_DP * dp
    val openLo = FLOWER_OPEN_LO_DP * dp
    val openHi = FLOWER_OPEN_HI_DP * dp
    lightBelowPx = LIGHT_BELOW_DP * dp
    for (i in segments.indices) {
      val s = segments[i]
      if (s.kind == CrozierFern.LEAFLET) {
        leaflet(s, lush[i], parentLush[i], youth[i])
        continue
      }
      stem(s)
      val age = ages[i]
      if (!s.tip || age < 0) continue
      // Flowers: bright ink drops overlapping into a denser heart, opening as their branch grows.
      val open = smooth(openLo, openHi, s.sizePx)
      val alpha = FLOWER_ALPHA * minOf(1f, age / 30f) * s.growth
      if (alpha <= 0.03f || open <= 0.02f) continue
      val isGold = golden[i]
      val id = s.id
      val radius = (s.sizePx * FLOWER_SIZE).coerceIn(flowerMin, flowerMax) * (0.45f + 0.55f * open) *
        (if (isGold) GOLD_SCALE else 1f)
      val shades = if (isGold) GOLD else BLOOM
      val heart = if (isGold) GOLD_HEART else BLOOM_HEART
      val fx = s.x1
      val fy = s.y1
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

  /** A stem: the segment's curve in short straight pieces. */
  private fun stem(s: CrozierFern.Segment) {
    val kindAlpha = when (s.kind) {
      CrozierFern.RACHIS -> RACHIS_ALPHA
      CrozierFern.PINNA -> PINNA_ALPHA
      else -> PINNULE_ALPHA
    }
    val alpha = kindAlpha * s.growth
    if (alpha <= 0.03f) return
    val pieces = (s.lengthPx / STEM_PIECE_PX).toInt().coerceIn(1, 28)
    var px = s.x0
    var py = s.y0
    for (k in 1..pieces) {
      val t = k.toFloat() / pieces
      val u = 1f - t
      val x = u * u * s.x0 + 2f * u * t * s.cx + t * t * s.x1
      val y = u * u * s.y0 + 2f * u * t * s.cy + t * t * s.y1
      stems.line(px, py, x, y, s.widthPx, STEM, alpha)
      px = x
      py = y
    }
  }

  /**
   * A leaflet along segment [s] (its midrib, base to tip): a rounded wash widest a little below its
   * middle, a ring of outline points around a centre, and a clear feather ring outside them so the
   * edge is soft. Lushness [lushness] sets its breadth and how round its tip is; [youth] is how far
   * it has coloured in from the stem ink to its own colour.
   */
  private fun leaflet(s: CrozierFern.Segment, lushness: Float, parentLushness: Float, youth: Float) {
    val length = s.lengthPx
    if (length < 0.6f || s.growth < 0.02f) return
    // Small leaflets (most of them) get a six-point outline: at a few pixels it looks the same.
    val light = length < lightBelowPx
    val ring = if (light) RING_LIGHT else RING
    val ringT = if (light) RING_T_LIGHT else RING_T
    val ringW = if (light) RING_W_LIGHT else RING_W
    val ringSide = if (light) RING_SIDE_LIGHT else RING_SIDE
    val first = leaves.begin(1 + 2 * ring, 9 * ring)
    if (first < 0) return
    val l = 0.7f * lushness + 0.3f * parentLushness
    val half = length * (WIDTH_SPARSE + (WIDTH_LUSH - WIDTH_SPARSE) * l) * (1f - FOLDED_NARROWER * s.coil)
    val shoulder = SHOULDER_SPARSE + (SHOULDER_LUSH - SHOULDER_SPARSE) * l
    val feather = maxOf(FEATHER_MIN_PX, length * FEATHER_RATIO)
    // A pinna's leaflets share its colour, each a little its own.
    val hue = hueOf(s.parentId) + (unit(s.id, 48L) - 0.5f) * LEAF_HUE_JITTER
    val depth = depthOf(s.parentId, l) + (unit(s.id, 47L) - 0.5f) * LEAF_DEPTH_JITTER
    setHue(hue)
    // A newborn leaflet starts in the stem's colour and takes on its own over its first seconds.
    val coloured = youth.coerceIn(0f, 1f)
    val baseRgb = mix(stemInk, depthColor(depth + BASE_DEEPER), coloured)
    setHue(hue + TIP_GREENER)
    val tipRgb = mix(stemInk, depthColor(depth - TIP_PALER), coloured)
    val alpha = s.growth * (0.86f + 0.14f * unit(s.id, 44L))

    // The centre, then the outline ring, then the feather ring.
    axis(s, CENTRE_T)
    val ox = axisX
    val oy = axisY
    leaves.vertex(ox, oy, mix(baseRgb, tipRgb, CENTRE_T * 0.5f), alpha * CENTRE_ALPHA)
    for (k in 0 until ring) {
      val t = ringT[k]
      axis(s, t)
      // A negative width marks a shoulder, set by lushness.
      val w = half * (if (ringW[k] < 0f) shoulder else ringW[k])
      val side = ringSide[k]
      val x = axisX + axisNx * side * w
      val y = axisY + axisNy * side * w
      ringX[k] = x
      ringY[k] = y
      // One half a touch paler, as if lit from one side.
      ringRgb[k] = mix(baseRgb, tipRgb, clamp01(t + if (side > 0f) SIDE_PALER else 0f))
      leaves.vertex(x, y, ringRgb[k], alpha * EDGE_ALPHA)
    }
    for (k in 0 until ring) {
      val dx = ringX[k] - ox
      val dy = ringY[k] - oy
      val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-3f)
      leaves.vertex(ringX[k] + dx / d * feather, ringY[k] + dy / d * feather, ringRgb[k], 0f)
    }
    for (k in 0 until ring) {
      val j = if (k + 1 == ring) 0 else k + 1
      leaves.triangle(first, first + 1 + k, first + 1 + j)
      leaves.triangle(first + 1 + k, first + 1 + ring + k, first + 1 + ring + j)
      leaves.triangle(first + 1 + k, first + 1 + ring + j, first + 1 + j)
    }
  }

  /** Leaflets shorter than this (px) use the light outline; set by [paint]. */
  private var lightBelowPx = 0f

  // The last [axis] point: position and unit normal (to the left of the midrib).
  private var axisX = 0f
  private var axisY = 0f
  private var axisNx = 0f
  private var axisNy = 0f
  private val ringX = FloatArray(RING)
  private val ringY = FloatArray(RING)
  private val ringRgb = IntArray(RING)

  private fun axis(s: CrozierFern.Segment, t: Float) {
    val u = 1f - t
    axisX = u * u * s.x0 + 2f * u * t * s.cx + t * t * s.x1
    axisY = u * u * s.y0 + 2f * u * t * s.cy + t * t * s.y1
    var tx = u * (s.cx - s.x0) + t * (s.x1 - s.cx)
    var ty = u * (s.cy - s.y0) + t * (s.y1 - s.cy)
    var tl = sqrt(tx * tx + ty * ty)
    if (tl < 1e-4f) {
      tx = s.x1 - s.x0
      ty = s.y1 - s.y0
      tl = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-4f)
    }
    axisNx = -ty / tl
    axisNy = tx / tl
  }

  /** A branch's hue, 0 (blue-teal) to 2 (sage), mostly near teal. */
  private fun hueOf(id: Long): Float = 1f + (unit(id, 48L) * 2f - 1f) * HUE_SPREAD

  /** A branch's depth, 0 (pale) to 1 (deep): its own, leaning deeper when it grew in calm. */
  private fun depthOf(id: Long, lushness: Float): Float = 0.5f * unit(id, 47L) + 0.55f * lushness - 0.03f

  // A leaf colour (RGB) is a hue 0..2 between the leaf hues ([setHue]) and a depth 0..1 from pale
  // to deep ([depthColor]). The pale and deep ends at the hue last given to [setHue]:
  private var huePale = 0
  private var hueDeep = 0

  private fun setHue(hue: Float) {
    val h = clamp(hue, 0f, (LEAF_HUES - 1).toFloat())
    val i = minOf(h.toInt(), LEAF_HUES - 2)
    val f = h - i
    huePale = mix(leafPale[i], leafPale[i + 1], f)
    hueDeep = mix(leafDeep[i], leafDeep[i + 1], f)
  }

  /** The colour at [depth] 0..1 from pale to deep, at the hue last given to [setHue]. */
  private fun depthColor(depth: Float): Int = mix(huePale, hueDeep, clamp01(depth))

  companion object {
    // Ink colour indices; the scene maps them to its theme's colours.
    const val STEM = 0
    /** Three shades each, then a heart: deep blues and violet from [BLOOM], bright golds from [GOLD]. */
    const val SHADES = 3
    const val BLOOM = 1
    const val BLOOM_HEART = 4
    const val GOLD = 5
    const val GOLD_HEART = 8
    /** Leaf hues: blue-teal, teal, sage. */
    const val LEAF_HUES = 3

    const val STEM_PIECE_PX = 16f
    const val RACHIS_ALPHA = 0.9f
    const val PINNA_ALPHA = 0.8f
    const val PINNULE_ALPHA = 0.7f
    /**
     * The leaves are painted nearly opaque into one layer, laid down at this alpha: one translucent
     * silhouette, as an ink wash is, so leaflets may overlap without darkening.
     */
    const val LAYER_ALPHA = 0.86f

    /**
     * A leaflet's outline: points along its midrib (t, base to tip), out from it (a share of its
     * half-width; -1 for a shoulder, set by lushness) and on which side. The light outline, for
     * leaflets under [LIGHT_BELOW_DP], drops the shoulders.
     */
    const val RING = 8
    private val RING_T = floatArrayOf(0f, 0.16f, 0.42f, 0.74f, 1f, 0.74f, 0.42f, 0.16f)
    private val RING_W = floatArrayOf(0f, 0.8f, 1f, -1f, 0f, -1f, 1f, 0.8f)
    private val RING_SIDE = floatArrayOf(0f, -1f, -1f, -1f, 0f, 1f, 1f, 1f)
    const val RING_LIGHT = 6
    private val RING_T_LIGHT = floatArrayOf(0f, 0.18f, 0.5f, 1f, 0.5f, 0.18f)
    private val RING_W_LIGHT = floatArrayOf(0f, 0.85f, 1f, 0f, 1f, 0.85f)
    private val RING_SIDE_LIGHT = floatArrayOf(0f, -1f, -1f, 0f, 1f, 1f)
    const val LIGHT_BELOW_DP = 7f
    const val CENTRE_T = 0.4f
    /** Half-width as a share of length, restless to calm, and how full the shoulders are towards the tip. */
    const val WIDTH_SPARSE = 0.13f
    const val WIDTH_LUSH = 0.34f
    const val SHOULDER_SPARSE = 0.40f
    const val SHOULDER_LUSH = 0.85f
    const val FOLDED_NARROWER = 0.6f
    const val CENTRE_ALPHA = 1f
    const val EDGE_ALPHA = 0.9f
    /** A leaflet's gradient, in depth (0..1) and hue (0..2), from base to tip and across. */
    const val BASE_DEEPER = 0.12f
    const val TIP_PALER = 0.2f
    const val TIP_GREENER = 0.3f
    const val SIDE_PALER = 0.15f
    const val LEAF_HUE_JITTER = 0.3f
    const val LEAF_DEPTH_JITTER = 0.15f
    /** How far a pinna's hue strays from teal, towards blue-teal or sage. */
    const val HUE_SPREAD = 0.85f
    const val FEATHER_MIN_PX = 1.2f
    const val FEATHER_RATIO = 0.06f

    const val FLOWER_MIN_DP = 2.4f
    const val FLOWER_MAX_DP = 6.5f
    /** Flower radius as a share of its pinna's or pinnule's length, and the sizes it opens over (dp). */
    const val FLOWER_SIZE = 0.12f
    const val FLOWER_OPEN_LO_DP = 4f
    const val FLOWER_OPEN_HI_DP = 20f
    const val FLOWER_ALPHA = 0.95f
    const val DROP_ALPHA = 0.45f
    const val GOLD_SCALE = 1.35f
    private const val TWO_PI = (2.0 * Math.PI).toFloat()

    fun unit(id: Long, salt: Long): Float = FernMath.unit(id, salt).toFloat()

    /** RGB [a] to [b] by [f]. */
    fun mix(a: Int, b: Int, f: Float): Int =
      mixChannel(a, b, f, 16) or mixChannel(a, b, f, 8) or mixChannel(a, b, f, 0)

    private fun mixChannel(a: Int, b: Int, f: Float, shift: Int): Int {
      val x = a shr shift and 0xFF
      val y = b shr shift and 0xFF
      return clampByte((x + (y - x) * f + 0.5f).toInt()) shl shift
    }

    fun smooth(edge0: Float, edge1: Float, x: Float): Float {
      val t = clamp01((x - edge0) / (edge1 - edge0))
      return t * t * (3f - 2f * t)
    }
  }
}

// Clamps for the per-vertex paths, where they run hundreds of thousands of times a second: the
// library's coerceIn is a call ART does not inline here (it also checks its range), and it cost about
// a sixth of the fern's frame. Same results as coerceIn for every input, NaN included.
@Suppress("NOTHING_TO_INLINE")
internal inline fun clamp(x: Float, lo: Float, hi: Float): Float = if (x < lo) lo else if (x > hi) hi else x

@Suppress("NOTHING_TO_INLINE")
internal inline fun clamp01(x: Float): Float = if (x < 0f) 0f else if (x > 1f) 1f else x

@Suppress("NOTHING_TO_INLINE")
internal inline fun clamp(x: Double, lo: Double, hi: Double): Double = if (x < lo) lo else if (x > hi) hi else x

@Suppress("NOTHING_TO_INLINE")
internal inline fun clampByte(x: Int): Int = if (x < 0) 0 else if (x > 255) 255 else x
