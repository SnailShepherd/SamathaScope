package com.mordin.samathascope.practice.fern

/**
 * Remembers, per branch id, whether the branch flowered and when it was first seen. A branch's
 * flower is decided once, when it first appears (normally as one of the newest, smallest twigs), from
 * the blossom level at that moment; after that it keeps its flower as it grows and drifts outward.
 *
 * An open-addressing hash table on primitive arrays, so drawing thousands of branches a frame
 * allocates nothing. Entries not seen for [forgetAfterFrames] are dropped.
 */
internal class FlowerMemory(initialCapacity: Int = 1 shl 14, private val forgetAfterFrames: Int = 300) {
  private var ids = LongArray(initialCapacity)
  private var used = BooleanArray(initialCapacity)
  private var flowered = BooleanArray(initialCapacity)
  private var marked = BooleanArray(initialCapacity)
  private var firstSeen = IntArray(initialCapacity)
  private var lastSeen = IntArray(initialCapacity)
  private var size = 0

  /** Frames counted by [beginFrame]. */
  var frame = 0
    private set

  val remembered: Int get() = size

  /** Whether the branch of the last [flowerAge] call carries a return's (gold) flower. */
  var lastMarked = false
    private set

  fun beginFrame() {
    frame++
    if (frame % PRUNE_EVERY_FRAMES == 0) rebuild(ids.size)
  }

  /**
   * Frames since branch [id] first flowered, or -1 if it has no flower. A branch seen for the first
   * time flowers when [chance] (0..1) exceeds its own fixed random value [lottery]; with [mark] its
   * flower is a return's (see [lastMarked]), for good.
   */
  fun flowerAge(id: Long, lottery: Double, chance: Double, mark: Boolean = false): Int {
    var i = slot(id)
    while (used[i]) {
      if (ids[i] == id) {
        lastSeen[i] = frame
        lastMarked = marked[i]
        return if (flowered[i]) frame - firstSeen[i] else -1
      }
      i = (i + 1) and (ids.size - 1)
    }
    used[i] = true
    ids[i] = id
    flowered[i] = lottery < chance
    marked[i] = mark && lottery < chance
    lastMarked = marked[i]
    firstSeen[i] = frame
    lastSeen[i] = frame
    size++
    if (size * 2 > ids.size) rebuild(ids.size * 2)
    return if (lottery < chance) 0 else -1
  }

  fun clear() {
    used.fill(false)
    size = 0
  }

  private fun slot(id: Long): Int {
    val h = id xor (id ushr 29) xor (id ushr 47)
    return (h.toInt() * -0x61c88647) ushr 1 and (ids.size - 1)
  }

  /** Re-inserts the entries seen recently into tables of [capacity] slots. */
  private fun rebuild(capacity: Int) {
    val oldIds = ids
    val oldUsed = used
    val oldFlowered = flowered
    val oldMarked = marked
    val oldFirst = firstSeen
    val oldLast = lastSeen
    var keep = 0
    for (i in oldIds.indices) if (oldUsed[i] && frame - oldLast[i] <= forgetAfterFrames) keep++
    var newCapacity = capacity
    while (keep * 2 > newCapacity) newCapacity *= 2
    ids = LongArray(newCapacity)
    used = BooleanArray(newCapacity)
    flowered = BooleanArray(newCapacity)
    marked = BooleanArray(newCapacity)
    firstSeen = IntArray(newCapacity)
    lastSeen = IntArray(newCapacity)
    size = 0
    for (i in oldIds.indices) {
      if (!oldUsed[i] || frame - oldLast[i] > forgetAfterFrames) continue
      var j = slot(oldIds[i])
      while (used[j]) j = (j + 1) and (newCapacity - 1)
      used[j] = true
      ids[j] = oldIds[i]
      flowered[j] = oldFlowered[i]
      marked[j] = oldMarked[i]
      firstSeen[j] = oldFirst[i]
      lastSeen[j] = oldLast[i]
      size++
    }
  }

  private companion object {
    const val PRUNE_EVERY_FRAMES = 150
  }
}
