package dev.nex11.localaivoice.metrics

/** Timing uses Android's monotonic clock. PSS is a snapshot, not a peak measurement. */
data class InferenceMetrics(
    val audioDurationMs: Long,
    val preprocessingMs: Long,
    val initializationMs: Long,
    val firstOutputMs: Long?,
    val inferenceMs: Long,
    val totalRequestMs: Long,
    val postStopMs: Long?, // Includes any manual wait before pressing Transcribe.
    val approximatePssKb: Long,
)
