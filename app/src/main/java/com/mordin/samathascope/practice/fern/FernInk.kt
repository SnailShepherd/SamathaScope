package com.mordin.samathascope.practice.fern

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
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
 * A return's ink bloom: a drop of gold ink touching wet paper. It spreads fast, then slows, its edge
 * wandering as wet pigment does; as it dries the pigment gathers at its rim into a faint tide line,
 * and then it fades away. One mesh: a centre, a ring half way, the rim and a clear feather.
 */
internal object InkBloom {
  /** The spread's time constant, and when it has dried away. */
  const val SPREAD_SEC = 1.1f
  const val DRY_FROM_SEC = 3f
  const val LIFE_SEC = 10f
  /** Full radius, as a share of the screen's short side. */
  const val RADIUS = 0.12f
  const val ALPHA = 0.42f
  private const val POINTS = 64
  const val VERTICES = 1 + POINTS * 3
  const val INDICES = POINTS * 3 + POINTS * 12

  /** Adds the bloom at ([x], [y]), [age] seconds old, to [mesh]; [seed] shapes its edge. */
  fun paint(mesh: InkMesh, x: Float, y: Float, radius: Float, age: Float, seed: Long, rgb: Int, feather: Float) {
    if (age < 0f || age >= LIFE_SEC) return
    val spread = 1f - exp(-age / SPREAD_SEC)
    val alpha = ALPHA * FernPainter.smooth(0f, 0.3f, age) * (1f - FernPainter.smooth(DRY_FROM_SEC, LIFE_SEC, age))
    if (alpha < 0.005f) return
    val first = mesh.begin(VERTICES, INDICES)
    if (first < 0) return
    // The tide line: the pigment gathers at the rim as the bloom dries.
    val rim = 0.5f + 0.5f * FernPainter.smooth(0.6f, 3.5f, age)
    val r0 = radius * (0.2f + 0.8f * spread)
    val p1 = FernPainter.unit(seed, 1) * TAU
    val p2 = FernPainter.unit(seed, 2) * TAU
    val p3 = FernPainter.unit(seed, 3) * TAU
    mesh.vertex(x, y, rgb, alpha * 0.26f)
    for (k in 0 until POINTS) {
      val a = k * TAU / POINTS
      // Many small wanderings, none dominant, so the edge is irregular, as a wet bloom's is.
      val wander = 1f + 0.05f * sin(2f * a + p1) + 0.06f * sin(5f * a + p2 + age * 0.1f) +
        0.045f * sin(7f * a + p3) + 0.035f * sin(11f * a + p1 * 1.7f) + 0.025f * sin(17f * a + p2 * 2.3f)
      val r = r0 * wander
      val c = cos(a)
      val s = sin(a)
      mesh.vertex(x + c * r * 0.72f, y + s * r * 0.72f, rgb, alpha * 0.34f)
      mesh.vertex(x + c * r, y + s * r, rgb, alpha * rim)
      mesh.vertex(x + c * (r + feather), y + s * (r + feather), rgb, 0f)
    }
    for (k in 0 until POINTS) {
      val a = first + 1 + 3 * k
      val b = first + 1 + 3 * ((k + 1) % POINTS)
      mesh.triangle(first, a, b)
      for (o in 0..1) {
        mesh.triangle(a + o, a + o + 1, b + o + 1)
        mesh.triangle(a + o, b + o + 1, b + o)
      }
    }
  }

  private const val TAU = (2.0 * Math.PI).toFloat()
}

/**
 * Paints the frond as watercolour, in plain Kotlin (shared by the scene and a JVM preview):
 *
 * - The finest pinnae are painted as feathers, as in a watercolour fern: each branch in the leaf
 *   range is one link of a blade, a lamina with two lobes on each side leaning towards the tip (each
 *   with a small notch), standing in for its side pinnae while those are too small to paint. Width,
 *   colour and alpha are functions of the local scale, which runs on smoothly from a branch into its
 *   main stem, so a chain of links reads as one serrated pinna, tapering to a point where it gets too
 *   small to see.
 * - All blades are painted nearly opaque into one layer laid down translucent ([LAYER_ALPHA]), so the
 *   frond is one ink wash and lobes may lean over each other freely. A blade has a soft edge that
 *   fades out (no outline) and is deeper where the pinna is broad, paler and a little greener towards
 *   its tip, one half a touch lighter, as if lit from one side.
 * - Larger branches become thin stems, crossfading as a branch outgrows its blade, while its own
 *   pinnae, now large enough, become blades. Nothing pops: every change is a fade over length.
 * - Each branch has a lushness 0..1, fixed when it first appeared (from calm, with a little of its
 *   own): broad, full pinnae when calm; narrow, deeply cut, paler ones when restless. Each branch
 *   also has its own colour, mixed from three hues (blue-teal, teal, sage) and from pale to deep;
 *   along a pinna one link's colour flows into the next, so a pinna's colour drifts as a wash does.
 * - Flowers are drops of deep blue and violet ink overlapping into a denser, brighter heart; a
 *   return's are bright golds.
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
   * return's flower, [lush] its lushness and [parentLush] its parent's. [dp] is pixels per dp.
   */
  fun paint(
    segments: List<FractalFern.Segment>,
    ages: IntArray,
    golden: BooleanArray,
    lush: FloatArray,
    parentLush: FloatArray,
    dp: Float,
  ) {
    stems.clear()
    leaves.clear()
    blooms.clear()
    val lo = LEAF_LO_DP * dp
    val hi = LEAF_HI_DP * dp
    val stemMax = STEM_MAX_DP * dp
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

      // A stem, for branches that have outgrown their blade: a curve in short straight pieces.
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

      // A link of a pinna's blade, for branches in the leaf range (see [blade]).
      // A coiled branch (a fiddlehead) is leafy at any size: its folded pinnae make a thick lobed coil.
      if (length >= lo * 0.3f && (length * MAIN_RATIO_GUESS <= hi || s.coil > 0.3f)) blade(s, lo, hi, lush[i], parentLush[i])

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
          // Each drop is one of three shades: deep blues and violet, or bright golds.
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
   * One link of a pinna's blade along segment [s]: a lamina with two lobes on each side, leaning
   * towards the tip, each with a small notch on its lower edge. Everything is a function of the local
   * scale, the branch's length at its base shrinking towards its main stem's ([MAIN_RATIO_GUESS]) at
   * its end, so it runs on smoothly into that next link: width, and alpha, which fades in as a pinna
   * grows into view and out as it becomes a stem. Character (lushness [l0] to [l1], hue, depth, skew)
   * flows from the parent's at the base to the branch's own at the end. Rings of vertices from the
   * midrib out: the middle, half way, the edge and a clear feather, so the edge is soft, with no
   * outline, and needs no antialiasing.
   */
  private fun blade(s: FractalFern.Segment, lo: Float, hi: Float, l1: Float, l0: Float) {
    val length = s.lengthPx
    val first = leaves.begin(BLADE_VERTICES, BLADE_INDICES)
    if (first < 0) return
    val feather = maxOf(FEATHER_MIN_PX, length * FEATHER_RATIO)
    val id0 = s.parentId
    val id1 = s.id
    val hue0 = hueOf(id0)
    val hue1 = hueOf(id1)
    val depth0 = depthOf(id0, l0)
    val depth1 = depthOf(id1, l1)
    val ink0 = unit(id0, 44L)
    val ink1 = unit(id1, 44L)
    val skew0 = (unit(id0, 46L) - 0.5f) * SKEW
    val skew1 = (unit(id1, 46L) - 0.5f) * SKEW
    val logLo = ln(lo * 0.5f)
    val logSpan = ln(hi * 2f) - logLo
    val last = BLADE_T.size - 1
    for (j in 0..last) {
      val t = BLADE_T[j]
      val u = 1f - t
      val x = u * u * s.x0 + 2f * u * t * s.cx + t * t * s.x1
      val y = u * u * s.y0 + 2f * u * t * s.cy + t * t * s.y1
      var tx = u * (s.cx - s.x0) + t * (s.x1 - s.cx)
      var ty = u * (s.cy - s.y0) + t * (s.y1 - s.cy)
      var tl = sqrt(tx * tx + ty * ty)
      if (tl < 1e-4f) {
        tx = s.x1 - s.x0
        ty = s.y1 - s.y0
        tl = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-4f)
      }
      tx /= tl
      ty /= tl
      val nx = -ty
      val ny = tx
      val natural = length * BLADE_SCALE[j]
      // Coiled, a branch keeps its leafy blade however large it is, no wider than a leaf-sized one.
      val leafy = smooth(0.3f, 0.85f, s.coil)
      val scale = natural + (minOf(natural, hi * COIL_BLADE) - natural) * leafy
      val l = l0 + (l1 - l0) * t
      val alpha = maxOf(smooth(lo * 0.3f, lo * 0.7f, natural) * (1f - smooth(hi * 0.5f, hi, natural)), leafy) * s.growth *
        (0.86f + 0.14f * (ink0 + (ink1 - ink0) * t))
      // Lobes lean towards the tip, more upright when calm: the further out, the further forward.
      val lean = LEAN_SPLAYED + (LEAN_UPRIGHT - LEAN_SPLAYED) * l
      // A pinna narrows to a point where it gets too small to see.
      val taper = smooth(lo * 0.5f, lo * 1.1f, scale)
      val valley = VALLEY_SPARSE + (VALLEY_LUSH - VALLEY_SPARSE) * l
      val reach = REACH_SPARSE + (REACH_LUSH - REACH_SPARSE) * l
      val skew = skew0 + (skew1 - skew0) * t
      // Deeper where the pinna is broad, paler and greener towards its tip.
      val broad = ((ln(scale) - logLo) / logSpan).coerceIn(0f, 1f)
      val hue = hue0 + (hue1 - hue0) * t + TIP_GREENER * (1f - broad)
      val depth = depth0 + (depth1 - depth0) * t + BASE_DEEPER * broad - TIP_PALER * (1f - broad)
      // A lobe's point: its feather runs on past it, towards the tip.
      val ahead = if (BLADE_P[j] == 1f) feather * 0.8f else 0f
      val lobe = BLADE_LOBE[j]
      leaves.vertex(x, y, leafColor(hue, depth - SIDE_PALER * 0.5f), alpha * CENTRE_ALPHA)
      for (side in SIDES) {
        // Each lobe a little different: only the lobe is scaled, so links still meet at the lamina.
        val own = LOBE_MIN + LOBE_RANGE * unit(id1, 90L + lobe * 2 + (side + 1) / 2)
        val ws = scale * (valley + (reach - valley) * BLADE_P[j] * own) * taper * (1f + skew * side)
        val rgb = leafColor(hue, if (side > 0) depth - SIDE_PALER else depth)
        val wm = ws * 0.6f
        leaves.vertex(x + nx * side * wm + tx * wm * lean, y + ny * side * wm + ty * wm * lean, rgb, alpha * MID_ALPHA)
        leaves.vertex(x + nx * side * ws + tx * ws * lean, y + ny * side * ws + ty * ws * lean, rgb, alpha * EDGE_ALPHA)
        val wf = ws + feather
        val af = wf * lean + ahead
        leaves.vertex(x + nx * side * wf + tx * af, y + ny * side * wf + ty * af, rgb, 0f)
      }
    }
    // Each row is the midrib vertex, then (middle, edge, feather) for one side, then for the other.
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

  /** A branch's hue, 0 (blue-teal) to 2 (sage), mostly near teal. */
  private fun hueOf(id: Long): Float = 1f + (unit(id, 48L) * 2f - 1f) * HUE_SPREAD

  /** A branch's depth, 0 (pale) to 1 (deep): its own, leaning deeper when it grew in calm. */
  private fun depthOf(id: Long, lushness: Float): Float = 0.5f * unit(id, 47L) + 0.55f * lushness - 0.03f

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
    /** Three shades each, then a heart: deep blues and violet from [BLOOM], bright golds from [GOLD]. */
    const val SHADES = 3
    const val BLOOM = 1
    const val BLOOM_HEART = 4
    const val GOLD = 5
    const val GOLD_HEART = 8
    /** Leaf hues: blue-teal, teal, sage. */
    const val LEAF_HUES = 3

    /** Branches this long (dp) on screen are painted as pinna blades; longer ones as stems. */
    const val LEAF_LO_DP = 7f
    /** Where a branch's side pinnae (about 0.33 of it) reach [LEAF_LO_DP] and take over. */
    const val LEAF_HI_DP = 21f
    /** A coiled branch's blade is drawn as wide as a branch this share of [LEAF_HI_DP] long. */
    const val COIL_BLADE = 0.7f
    const val STEM_RATIO = 0.03f
    const val STEM_MAX_DP = 2.2f
    const val STEM_PIECE_PX = 10f
    const val STEM_ALPHA = 0.85f
    /**
     * The leaves are painted nearly opaque into one layer, laid down at this alpha: one translucent
     * silhouette, as an ink wash is, so lobes may lean over each other without darkening.
     */
    const val LAYER_ALPHA = 0.86f
    /** How far a lobe leans forward per unit of its reach: splayed when restless, upright when calm. */
    const val LEAN_SPLAYED = 0.45f
    const val LEAN_UPRIGHT = 1.05f
    /**
     * A blade's half-width as a share of the local scale, restless to calm: between the lobes (the
     * lamina) and at a lobe's point. Calm pinnae are broad and full, restless ones narrow and deeply cut.
     */
    const val VALLEY_SPARSE = 0.1f
    const val VALLEY_LUSH = 0.2f
    const val REACH_SPARSE = 0.38f
    const val REACH_LUSH = 0.48f
    /** A lobe's own size, as a share of the reach beyond the lamina. */
    const val LOBE_MIN = 0.82f
    const val LOBE_RANGE = 0.36f
    /** How much fuller one side of a blade may be. */
    const val SKEW = 0.24f
    /** The wash's alpha from the midrib out, thinning a little at the edge before the feather. */
    const val CENTRE_ALPHA = 1f
    const val MID_ALPHA = 1f
    const val EDGE_ALPHA = 0.9f
    /** A pinna's gradient, in depth (0..1) and hue (0..2), from its broad base to its tip and across. */
    const val BASE_DEEPER = 0.14f
    const val TIP_PALER = 0.24f
    const val TIP_GREENER = 0.35f
    const val SIDE_PALER = 0.08f
    /** How far a branch's hue strays from teal, towards blue-teal or sage. */
    const val HUE_SPREAD = 0.85f
    const val FEATHER_MIN_PX = 1.4f
    const val FEATHER_RATIO = 0.07f
    /**
     * A blade link's outline, along it (t) and out from the midrib (0 at the lamina between lobes, 1
     * at a lobe's point): two lobes, each rising along its lower edge (with a small notch) to a point
     * near its end, then dropping back to the lamina.
     */
    private val LOBE_T = floatArrayOf(0f, 0.1f, 0.2f, 0.23f, 0.34f, 0.43f, 0.47f)
    private val LOBE_P = floatArrayOf(0f, 0.3f, 0.52f, 0.47f, 0.8f, 1f, 0.72f)
    private val BLADE_T = FloatArray(LOBE_T.size * 2 + 1) { j -> if (j == LOBE_T.size * 2) 1f else LOBE_T[j % LOBE_T.size] + 0.5f * (j / LOBE_T.size) }
    private val BLADE_P = FloatArray(LOBE_T.size * 2 + 1) { j -> if (j == LOBE_T.size * 2) 0f else LOBE_P[j % LOBE_T.size] }
    /** Which lobe (0, 1) a row belongs to, for each lobe's own size. */
    private val BLADE_LOBE = IntArray(LOBE_T.size * 2 + 1) { j -> minOf(j / LOBE_T.size, 1) }
    /** The local scale along a link, shrinking towards its main stem's length. */
    private val BLADE_SCALE = FloatArray(BLADE_T.size) { j -> Math.pow(0.82, BLADE_T[j].toDouble()).toFloat() }
    private const val ROW = 7
    private val RING_OFFSETS = intArrayOf(0, 3)
    private val BLADE_VERTICES = BLADE_T.size * ROW
    private val BLADE_INDICES = (BLADE_T.size - 1) * 2 * 3 * 6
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
