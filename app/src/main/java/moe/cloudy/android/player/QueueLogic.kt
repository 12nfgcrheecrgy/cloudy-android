package moe.cloudy.android.player

/** The four playback modes, as the desktop's single mode button cycles them. */
enum class PlayMode(val label: String) {
    ORDER("顺序播放"),
    LOOP("列表循环"),
    ONE("单曲循环"),
    SHUFFLE("随机播放"),
}

/** What pressing next (or the queue ending) should do. */
internal sealed interface QueueStep {
    data object ReplayCurrent : QueueStep
    data object Stop : QueueStep
    data class Play(val index: Int) : QueueStep
}

private fun randomOtherIndex(size: Int, index: Int, random: (IntRange) -> Int): Int {
    if (size <= 1) return index.coerceIn(0, (size - 1).coerceAtLeast(0))
    val pick = random(0 until size - 1).coerceIn(0, size - 2)
    return if (pick >= index) pick + 1 else pick
}

internal fun modeOf(repeatMode: Int, shuffle: Boolean): PlayMode = when {
    repeatMode == 2 -> PlayMode.ONE
    shuffle -> PlayMode.SHUFFLE
    repeatMode == 1 -> PlayMode.LOOP
    else -> PlayMode.ORDER
}

/** Normalizes the old separate repeat/shuffle flags to the four desktop modes. */
internal fun normalizeMode(repeatMode: Int, shuffle: Boolean): Pair<Int, Boolean> = when {
    repeatMode == 2 -> 2 to false
    shuffle -> 1 to true
    else -> repeatMode.coerceIn(0, 2) to false
}

internal fun modeFields(mode: PlayMode): Pair<Int, Boolean> = when (mode) {
    PlayMode.ORDER -> 0 to false
    PlayMode.LOOP -> 1 to false
    PlayMode.ONE -> 2 to false
    PlayMode.SHUFFLE -> 1 to true
}

internal fun nextMode(mode: PlayMode): PlayMode = when (mode) {
    PlayMode.ORDER -> PlayMode.LOOP
    PlayMode.LOOP -> PlayMode.ONE
    PlayMode.ONE -> PlayMode.SHUFFLE
    PlayMode.SHUFFLE -> PlayMode.ORDER
}

/**
 * The target of the next button, or of a track ending.
 *
 * Manual next under 单曲循环 must leave the current song (the bug this exists
 * to prevent); repeat-one only replays when the song played out by itself.
 * Manual next wraps at the end like the desktop's Next; an ended queue in
 * order mode stops.
 */
internal fun nextQueueStep(
    repeatMode: Int,
    shuffle: Boolean,
    size: Int,
    index: Int,
    selfEnded: Boolean,
    random: (IntRange) -> Int = { it.random() },
): QueueStep {
    if (size <= 0 || index !in 0 until size) return QueueStep.Stop
    if (selfEnded && repeatMode == 2) return QueueStep.ReplayCurrent
    if (shuffle) return QueueStep.Play(randomOtherIndex(size, index, random))
    if (!selfEnded) return QueueStep.Play((index + 1) % size)
    return when {
        index + 1 < size -> QueueStep.Play(index + 1)
        repeatMode == 1 -> QueueStep.Play(0)
        else -> QueueStep.Stop
    }
}

/** Previous always goes to the previous track, as on the desktop. */
internal fun previousQueueIndex(
    shuffle: Boolean,
    size: Int,
    index: Int,
    random: (IntRange) -> Int = { it.random() },
): Int? {
    if (size <= 0 || index !in 0 until size) return null
    if (shuffle) return randomOtherIndex(size, index, random)
    return (index - 1 + size) % size
}
