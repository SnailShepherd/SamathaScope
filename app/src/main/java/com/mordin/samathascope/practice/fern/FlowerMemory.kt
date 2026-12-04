package com.mordin.samathascope.practice.fern

/**
 * Remembers, per branch id, whether the branch flowered, when it was first seen, and its character
 * (a trait 0..1, see FernScene). Flower and trait are decided once, when the branch is first
 * presented through [flowerAge] (normally as one of the newest, smallest twigs; the scene waits
 * until a young pinna has left the quiet heart at the still centre), from the state at that moment;
 * after that the branch keeps them as it grows and drifts outward.
 *
 * An open-addressing hash table on primitive arrays, so drawing thousands of branches a frame
 * allocates nothing. Entries not seen for [forgetAfterFrames] are dropped.
 */
internal class FlowerMemory(initialCapacity: Int = 1 shl 14, private val forgetAfterFrames: Int = 300) {
  private var ids = LongArray(initialCapacity)
  private var used = BooleanArray(initialCapacity)
  private var flowered = BooleanArray(initialCapacity)
  private var marked = BooleanArray(initialCapacity)
  private var traits = FloatArray(initialCapacity)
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

  /** The trait the branch of the last [flowerAge] call was born with. */
  var lastTrait = 0f
    private set

  /** Frames since the branch of the last [flowerAge] call was first seen. */
  var lastAge = 0
    private set

  /** Whether the branch of the last [flowerAge] call was seen for the first time. */
  var lastWasNew = false
    private set

  fun beginFrame() {
    frame++
    if (frame % PRUNE_EVERY_FRAMES == 0) rebuild(ids.size)
  }

  /**
   * Frames since branch [id] first flowered, or -1 if it has no flower. A branch seen for the first
   * time flowers when [chance] (0..1) exceeds its own fixed random value [lottery]; with [mark] its
   * flower is a return's (see [lastMarked]), for good. A new branch keeps [trait] ([lastTrait]).
   */
  fun flowerAge(id: Long, lottery: Double, chance: Double, mark: Boolean = false, trait: Float = 0f): Int {
    var i = slot(id)
    while (used[i]) {
      if (ids[i] == id) {
        lastSeen[i] = frame
        lastMarked = marked[i]
        lastTrait = traits[i]
        lastAge = frame - firstSeen[i]
        lastWasNew = false
        return if (flowered[i]) frame - firstSeen[i] else -1
      }
      i = (i + 1) and (ids.size - 1)
    }
    used[i] = true
    ids[i] = id
    flowered[i] = lottery < chance
    marked[i] = mark && lottery < chance
    lastMarked = marked[i]
    traits[i] = trait
    lastTrait = trait
    lastAge = 0
    lastWasNew = true
    firstSeen[i] = frame
    lastSeen[i] = frame
    size++
    if (size * 2 > ids.size) rebuild(ids.size * 2)
    return if (lottery < chance) 0 else -1
  }

  /** The trait branch [id] was born with, or [fallback] if it isn't remembered. */
  fun traitOf(id: Long, fallback: Float): Float {
    var i = slot(id)
    while (used[i]) {
      if (ids[i] == id) return traits[i]
      i = (i + 1) and (ids.size - 1)
    }
    return fallback
  }

  /** Whether branch [id] is remembered: seen before and not yet forgotten. */
  fun isKnown(id: Long): Boolean {
    var i = slot(id)
    while (used[i]) {
      if (ids[i] == id) return true
      i = (i + 1) and (ids.size - 1)
    }
    return false
  }

  /**
   * Frames since branch [id] was first seen, or [oldEnough] if it isn't remembered (an unremembered
   * branch is one that predates the memory, so it counts as fully grown).
   */
  fun ageOf(id: Long, oldEnough: Int): Int {
    var i = slot(id)
    while (used[i]) {
      if (ids[i] == id) return frame - firstSeen[i]
      i = (i + 1) and (ids.size - 1)
    }
    return oldEnough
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
    val oldTraits = traits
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
    traits = FloatArray(newCapacity)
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
      traits[j] = oldTraits[i]
      firstSeen[j] = oldFirst[i]
      lastSeen[j] = oldLast[i]
      size++
    }
  }

  private companion object {
    const val PRUNE_EVERY_FRAMES = 150
  }
}
