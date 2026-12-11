package com.smartlawyer.office.domain.ai

import java.io.File

data class ExtractedText(
    val text: String,
    val pageNumber: Int?,
    val confidence: Float?,
    val source: ExtractionSource
)

enum class ExtractionSource { EMBEDDED_TEXT, OCR, HANDWRITING_MODEL }

data class GroundedAnswer(
    val answer: String,
    val citations: List<SourceCitation>,
    val isGrounded: Boolean
)

data class SourceCitation(
    val documentId: Long,
    val pageNumber: Int?,
    val excerpt: String
)

class AiAndOcrEngine {
    suspend fun extractText(file: File, languageTags: List<String>): List<ExtractedText> {
        require(file.isFile) { "Input file does not exist." }
        require(languageTags.isNotEmpty()) { "At least one OCR language is required." }
        throw UnsupportedOperationException(
            "Document parsers and Arabic OCR models have not been integrated."
        )
    }

    suspend fun answerFromSources(
        question: String,
        country: String,
        jurisdiction: String,
        sourceTexts: List<SourceCitation>
    ): GroundedAnswer {
        require(question.isNotBlank()) { "Question is required." }
        require(country.isNotBlank() && jurisdiction.isNotBlank()) {
            "Country and jurisdiction are required for legal questions."
        }
        if (sourceTexts.isEmpty()) {
            return GroundedAnswer(
                answer = "لا تتوفر مصادر موثقة للإجابة في المكتبة الحالية.",
                citations = emptyList(),
                isGrounded = false
            )
        }
        throw UnsupportedOperationException(
            "Retrieval, model providers, and citation verification have not been integrated."
        )
    }
}
