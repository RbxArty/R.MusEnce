package ru.rbarty.ymusence.media

/**
 * Estimates the current playback position from Android's last reported position.
 * Uses saturating arithmetic so long-running sessions or unusual player values
 * cannot wrap the position into a negative number.
 */
internal fun estimatePlaybackPositionMs(
    basePositionMs: Long,
    lastUpdateElapsedRealtimeMs: Long,
    nowElapsedRealtimeMs: Long,
    playbackSpeed: Float,
    isPlaying: Boolean
): Long {
    val base = basePositionMs.coerceAtLeast(0L)
    if (!isPlaying || lastUpdateElapsedRealtimeMs <= 0L) return base

    val elapsed = (nowElapsedRealtimeMs - lastUpdateElapsedRealtimeMs).coerceAtLeast(0L)
    val speed = if (playbackSpeed.isFinite()) playbackSpeed.coerceAtLeast(0f) else 0f
    val advance = elapsed.toDouble() * speed.toDouble()
    if (!advance.isFinite() || advance >= (Long.MAX_VALUE - base).toDouble()) {
        return Long.MAX_VALUE
    }
    return base + advance.toLong()
}


/**
 * Resolves the next item after natural completion. The library is ordered newest
 * to oldest, so normal forward playback moves toward index zero. Repeat-all is
 * the only mode allowed to wrap the queue.
 */
internal fun selectNextTrackAfterCompletion(
    trackIds: List<String>,
    completedTrackId: String,
    shuffle: Boolean,
    repeatAll: Boolean,
    shuffledTrackId: String?
): String? {
    if (trackIds.isEmpty()) return null
    val currentIndex = trackIds.indexOf(completedTrackId)
    if (currentIndex < 0) return null

    if (shuffle) {
        val candidate = shuffledTrackId?.takeIf {
            it != completedTrackId && it in trackIds
        }
        return candidate ?: if (repeatAll) completedTrackId else null
    }

    return trackIds.getOrNull(currentIndex - 1)
        ?: if (repeatAll) trackIds.lastOrNull() else null
}
