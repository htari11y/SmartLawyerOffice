package com.smartlawyer.office.domain.ai

import com.smartlawyer.office.data.local.CaseDao

enum class AiProviderMode { LOCAL_ON_DEVICE, CLOUD_GEMINI, CLOUD_OPENAI, CLOUD_DEEPSEEK, CLOUD_CLAUDE }

class HybridLegalAssistant(
    private val ragEngine: LocalLegalRagEngine,
    private val caseDao: CaseDao,
    private val cloudClient: RealCloudAiClient? = null
) {
    suspend fun generateGroundedDraft(
        caseId: Long?,
        country: String,
        jurisdiction: String,
        docType: String,
        userPrompt: String,
        provider: AiProviderMode
    ): Pair<String, List<RetrievedLegalSource>> {
        val caseDossier = if (caseId != null) caseDao.getFullCaseDossierText(caseId) else "استشارة أو محرر عام."
        val sources = ragEngine.retrieveRelevantSources(userPrompt, country)

        val formattedSources = if (sources.isEmpty()) {
            "لا توجد نصوص مفهرسة في المكتبة المحلية تطابق هذا البحث حالياً."
        } else {
            sources.joinToString("\n---\n") {
                "المصدر: ${it.sourceTitle} | المادة: ${it.articleNumber ?: "عام"} | الحالة: ${it.effectiveStatus}\nالنص: ${it.exactExcerpt}"
            }
        }

        val systemInstruction = """
            أنت مستشار قانوني خبير في النظام القانوني لـ ($country) أمام ($jurisdiction).
            المطلوب: إعداد ($docType) بصياغة قضائية عربية رصينة ومنظمة (الوقائع -> الدفوع الشكلية -> الدفوع الموضوعية -> الأسانيد القانونية -> الطلبات الختامية).
            قواعد صارمة:
            1. التزم بالوقائع الواردة في ملف القضية ولا تختلق وقائع أو أرقام مواد غير موجودة.
            2. استند إلى المراجع المرفقة أدناه، وإذا لم تتوفر مراجع كافية فاذكر ذلك صراحة في قسم التنبيهات.
            [ملف القضية]: $caseDossier
            [المراجع المسترجعة من المكتبة المحلية]:
            $formattedSources
        """.trimIndent()

        val aiReply = if (cloudClient != null && cloudClient.getApiKey().isNotBlank()) {
            cloudClient.generateRealLegalResponse(systemInstruction, userPrompt, cloudClient.getSelectedProvider())
        } else {
            "=== الاستشارة والأسانيد القانونية من القوانين واللوائح اليمنية (وضع العمل المحلي بدون إنترنت) ===\n\n" +
                "1) موضوع الطلب: $userPrompt\n" +
                "2) المحكمة / الجهة: $jurisdiction ($country)\n\n" +
                "3) المواد والنصوص القانونية المسترجعة من مكتبتك التشريعية:\n$formattedSources\n\n" +
                "ملاحظة: لتوليد صياغة تحريرية موسّعة بالذكاء الاصطناعي السحابي مستندة إلى هذه المواد أعلاه، يمكنك إضافة مفتاح API في الإعدادات عند توفر الإنترنت."
        }

        return Pair(aiReply, sources)
    }
}
