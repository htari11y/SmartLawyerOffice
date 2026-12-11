package com.smartlawyer.office.domain.media

import java.io.File

data class TimedTranscriptSegment(
    val startMillis: Long,
    val endMillis: Long,
    val speaker: String?,
    val text: String,
    val confidence: Float?
)

data class MediaAnalysisResult(
    val transcript: List<TimedTranscriptSegment>,
    val visualObservations: List<String>,
    val modelConclusions: List<String>
)

class MediaEvidenceAnalyzer {
    suspend fun analyzeAudio(file: File, languageTag: String): MediaAnalysisResult {
        require(file.isFile) { "Audio file does not exist." }
        require(languageTag.isNotBlank()) { "Language tag is required." }
        throw UnsupportedOperationException(
            "Audio decoding, speech recognition, and speaker diarization are not integrated."
        )
    }

    suspend fun analyzeVideo(file: File, languageTag: String): MediaAnalysisResult {
        require(file.isFile) { "Video file does not exist." }
        require(languageTag.isNotBlank()) { "Language tag is required." }
        throw UnsupportedOperationException(
            "Video frame extraction, OCR, and speech recognition are not integrated."
        )
    }
}
