package com.smartlawyer.office.domain.ai

import com.smartlawyer.office.data.local.CaseDao

enum class AiProviderMode { LOCAL_ON_DEVICE, CLOUD_GEMINI, CLOUD_OPENAI, CLOUD_DEEPSEEK, CLOUD_CLAUDE }

class HybridLegalAssistant(
    private val ragEngine: LocalLegalRagEngine,
    private val caseDao: CaseDao,
    private val cloudClient: RealCloudAiClient? = null
) {
    private fun stripBoilerplate(prompt: String): String = prompt
        .replace(Regex("^(?:قدّم لي رأياً قانونياً مفصلاً مدعماً بالمواد القانونية حول:|صغ عريضة دعوى قضائية رسمية متكاملة الأركان حول:|أعد مذكرة دفاع ورد قانوني رصين حول:|صغ طلباً رسمياً موجهاً لرئيس المحكمة لاستخراج صورة طبق الأصل من الحكم في:)\\s*"), "")
        .trim()

    suspend fun generateGroundedDraft(
        caseId: Long?,
        country: String,
        jurisdiction: String,
        docType: String,
        userPrompt: String,
        provider: AiProviderMode
    ): Pair<String, List<RetrievedLegalSource>> {
        val coreTopic = stripBoilerplate(userPrompt).ifBlank { userPrompt.trim() }
        val caseDossier = if (caseId != null) caseDao.getFullCaseDossierText(caseId) else ""
        val sources = ragEngine.retrieveRelevantSources(coreTopic, country, topK = 8)

        val formattedSources = if (sources.isEmpty()) {
            "لم يُعثر على مواد مطابقة في قاعدة البيانات المحلية حالياً. تأكد من وضع ملفات القوانين (PDF / DOCX / TXT) داخل مجلد Documents أو مجلداته الفرعية (حتى 10 مستويات) ثم اضغط زر (فهرسة المكتبة)."
        } else {
            sources.mapIndexed { idx, s ->
                "【${idx + 1}】 ${s.sourceTitle} — المادة (${s.articleNumber ?: "نص عام"}) [صفحة ${s.pageNumber}]:\n${s.exactExcerpt.trim()}"
            }.joinToString("\n\n")
        }

        val systemInstruction = """
            أنت مستشار قانوني وقضائي خبير في تشريعات ($country) أمام ($jurisdiction).
            المطلوب: تقديم تحليل قانوني معمّق وتفسير واضح أو صياغة ($docType) بحسب طلب المحامي.
            قواعد صارمة:
            1. لا تكرر سؤال المحامي كما هو؛ ابدأ مباشرة بالتحليل القانوني والتكييف الشرعي والنظامي وشرح الأحكام والمدد والشروط.
            2. استند بدقة إلى النصوص القانونية المسترجعة أدناه من مكتبة المحامي في مجلد Documents، واذكر رقم المادة واسم القانون صراحة.
            3. نظّم الإجابة في فقرات واضحة: (أولاً: التكييف والتحليل القانوني — ثانياً: الأسانيد والمواد القانونية — ثالثاً: الخلاصة والتوصية العملية).
            ${if (caseDossier.isNotBlank()) "[بيانات ملف القضية المرتبطة]:\n$caseDossier" else ""}
            [المواد القانونية المسترجعة من مكتبة Documents]:
            $formattedSources
        """.trimIndent()

        val activeKey = cloudClient?.getApiKey()?.takeIf { it.isNotBlank() && it != "LOCAL" }
            ?: cloudClient?.getApiKeyFor(AiProviderMode.CLOUD_GEMINI)?.takeIf { it.isNotBlank() }
            ?: cloudClient?.getApiKeyFor(AiProviderMode.CLOUD_OPENAI)?.takeIf { it.isNotBlank() }
            ?: cloudClient?.getApiKeyFor(AiProviderMode.CLOUD_DEEPSEEK)?.takeIf { it.isNotBlank() }
            ?: ""
        val hasCloudKey = cloudClient != null && activeKey.isNotBlank()

        val cloudText = if (hasCloudKey) cloudClient!!.generateRealLegalResponse(systemInstruction, coreTopic) else ""
        val cloudFailed = cloudText.isBlank() || cloudText.startsWith("خطأ من خادم") || cloudText.startsWith("تعذر الاتصال")
        val aiReply = if (!cloudFailed) {
            cloudText
        } else {
            buildString {
                appendLine("⚖️ التحليل القانوني والاستدلال التشريعي ($country)")
                appendLine("الجهة المختصة: $jurisdiction • التصنيف: $docType")
                appendLine("────────────────────────────────")
                appendLine()
                appendLine("أولاً: التكييف القانوني لموضوع البحث:")
                if (caseDossier.isNotBlank()) {
                    appendLine("بمراجعة ملف القضية المرتبطة ($caseDossier)، يتبين ارتباط المسألة المعروضة بالنصوص المنظمة لاختصاص ($jurisdiction).")
                } else {
                    appendLine("بفحص المسألة القانونية المتعلقة بـ «$coreTopic» في ضوء التشريعات النافذة في ($country)، تم استدعاء المواد ذات الصلة المباشرة من مكتبتك القانونية في مجلد Documents:")
                }
                appendLine()
                appendLine("ثانياً: النصوص والمواد القانونية المستدعاة من مكتبة Documents:")
                appendLine(formattedSources)
                appendLine()
                appendLine("ثالثاً: الخلاصة والتطبيق العملي:")
                if (sources.isNotEmpty()) {
                    val topRef = sources.first()
                    appendLine("• يُبنى الدفع أو الطلب على نص المادة (${topRef.articleNumber ?: "المشار إليها"}) من (${topRef.sourceTitle})، مع مراعاة إثبات الوقائع بالمستندات الرسمية والالتزام بالمواعيد الإجرائية المقررة قانوناً.")
                    appendLine("• لتوليد صياغة تحريرية موسّعة بالذكاء الاصطناعي السحابي (Gemini / ChatGPT / DeepSeek) فوق هذه المواد، يمكنك تفعيل مفتاح API في الإعدادات.")
                } else {
                    appendLine("• ضع ملفات القوانين واللوائح بصيغة PDF أو Word داخل مجلد Documents (أو أي مجلد فرعي داخله حتى 10 طبقات) واضغط زر «فهرسة المكتبة» ليقوم المساعد باستخراج المواد وتفسيرها تلقائياً.")
                }
            }.trim()
        }

        return Pair(aiReply, sources)
    }
}
