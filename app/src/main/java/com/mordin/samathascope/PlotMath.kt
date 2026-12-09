package com.mordin.samathascope

data class PlotPoint(
  val x: Float,
  val y: Float,
)

/**
 * Turns horizontal drag distance into whole pan steps (seconds), keeping the sub-step remainder so
 * slow drags still pan and fast drags pan proportionally.
 */
/**
 * Turns a horizontal drag into whole seconds of scrolling. [pixelsPerStep] is how far the finger
 * moves per second of data; the plots set it so the trace follows the finger (a drag across the
 * whole plot moves one whole window).
 */
class DragPanAccumulator(private val pixelsPerStep: Float = 18f) {
  private var carry = 0f

  fun add(dragPx: Float): Int {
    carry += dragPx
    val steps = (carry / pixelsPerStep).toInt()
    carry -= steps * pixelsPerStep
    return steps
  }
}

object PlotMath {
  fun <T> takeFixedWindow(values: List<T>, maxPoints: Int): List<T> {
    return takeWindow(values = values, maxPoints = maxPoints, offsetPoints = 0)
  }

  /** Averages [values] into at most [maxPoints] buckets, so a whole session draws quickly. */
  fun downsample(values: List<Float>, maxPoints: Int): List<Float> {
    if (values.size <= maxPoints || maxPoints < 2) return values
    val out = ArrayList<Float>(maxPoints)
    for (b in 0 until maxPoints) {
      val from = (b.toLong() * values.size / maxPoints).toInt()
      val to = ((b + 1).toLong() * values.size / maxPoints).toInt().coerceAtLeast(from + 1)
      var sum = 0f
      for (k in from until to) sum += values[k]
      out += sum / (to - from)
    }
    return out
  }

  fun <T> takeWindow(values: List<T>, maxPoints: Int, offsetPoints: Int): List<T> {
    if (maxPoints <= 0 || values.isEmpty()) return emptyList()
    val safeOffset = offsetPoints.coerceAtLeast(0)
    val endExclusive = (values.size - safeOffset).coerceAtLeast(0)
    if (endExclusive <= 0) return emptyList()
    val startInclusive = (endExclusive - maxPoints).coerceAtLeast(0)
    return values.subList(startInclusive, endExclusive)
  }

  /**
   * Places [values] across [width]. With [slots] (the points a full window holds) larger than the
   * values, the axis stays pinned to the window: the points keep their spacing and end at the right
   * edge, and the space to their left is time not yet recorded. By default they fill the width.
   */
  fun toPlotPoints(
    values: List<Float>,
    yMin: Float,
    yMax: Float,
    width: Float,
    height: Float,
    slots: Int = values.size,
  ): List<PlotPoint> {
    if (values.size < 2) return emptyList()
    val safeMax = if (yMax <= yMin) yMin + 1f else yMax
    val span = maxOf(slots, values.size)
    val step = width / (span - 1).toFloat()
    val first = span - values.size
    return values.mapIndexed { index, value ->
      val clamped = value.coerceIn(yMin, safeMax)
      val x = (first + index) * step
      val y = height - ((clamped - yMin) / (safeMax - yMin)) * height
      PlotPoint(x = x, y = y)
    }
  }

  /** A time on the plot's axis, counted back from now: "−5:00", "−1:15". Zero is now, labelled apart. */
  fun timeAgoLabel(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "−%d:%02d:%02d".format(h, m, sec) else "−%d:%02d".format(m, sec)
  }

  /**
   * Shrinks [values] to at most [maxPoints] for drawing. Each bucket contributes its minimum and
   * maximum, in the order they occur, so spikes such as blinks survive decimation.
   */
  fun minMaxDecimate(values: IntArray, maxPoints: Int): IntArray {
    if (values.size <= maxPoints || maxPoints < 2) return values
    val buckets = maxPoints / 2
    val out = IntArray(buckets * 2)
    for (b in 0 until buckets) {
      val start = (b.toLong() * values.size / buckets).toInt()
      val end = ((b + 1).toLong() * values.size / buckets).toInt()
      var minIndex = start
      var maxIndex = start
      for (i in start until end) {
        if (values[i] < values[minIndex]) minIndex = i
        if (values[i] > values[maxIndex]) maxIndex = i
      }
      out[b * 2] = values[minOf(minIndex, maxIndex)]
      out[b * 2 + 1] = values[maxOf(minIndex, maxIndex)]
    }
    return out
  }

  fun defaultRawRange(): Pair<Float, Float> = -1200f to 1200f

  fun calibratedRawRangeFromSd(sd: Double): Pair<Float, Float> {
    val amplitude = (sd * 6.0).coerceIn(300.0, 3500.0).toFloat()
    return -amplitude to amplitude
  }
}
