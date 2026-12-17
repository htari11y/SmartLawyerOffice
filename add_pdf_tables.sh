#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

DOC="app/src/main/java/com/smartlawyer/office/domain/documents/DocumentConverterAndPrinter.kt"
VM="app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
MAIN="app/src/main/java/com/smartlawyer/office/MainActivity.kt"

for f in "$DOC" "$VM" "$MAIN"; do
  cp -f "$f" "${f}.before-pdf-tables"
done
echo "💾 نسخ احتياطية: .before-pdf-tables"

# ============================================================
# 1) DocumentConverterAndPrinter.kt — renderTableToPdf
# ============================================================
echo "[1/3] DocumentConverterAndPrinter.kt: renderTableToPdf"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/domain/documents/DocumentConverterAndPrinter.kt"
src = open(path, encoding="utf-8").read()

if "fun renderTableToPdf" in src:
    print("    ⚠ موجود بالفعل — تخطي")
else:
    # نبحث عن "fun printPdfDocument" لنُدخل قبله
    idx = src.find("    fun printPdfDocument(")
    if idx == -1:
        print("    ❌ لم يُعثر على fun printPdfDocument")
        raise SystemExit(1)

    new_fn = '''    /**
     * يرسم جدولاً بصفحات PDF. يحافظ على RTL والتشكيل العربي عبر StaticLayout داخل كل خلية.
     * @param headers صف العناوين
     * @param rows الصفوف
     */
    fun renderTableToPdf(
        title: String,
        headers: List<String>,
        rows: List<List<String>>,
        config: PrintPageConfig,
        outputPdf: File
    ) {
        val pageWidth = config.pageWidthPoints.coerceAtLeast(300)
        val pageHeight = config.pageHeightPoints.coerceAtLeast(400)
        val margin = config.marginPoints.coerceAtLeast(16)
        val contentWidth = (pageWidth - margin * 2).coerceAtLeast(100)
        val contentHeight = (pageHeight - margin * 2).coerceAtLeast(100)
        val fontSize = config.fontSizeSp.coerceIn(9f, 14f)
        val headerFontSize = fontSize + 1f
        val cellPadding = 4f

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textSize = fontSize + 4f
            isFakeBoldText = true
        }
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = headerFontSize
            isFakeBoldText = true
        }
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textSize = fontSize
        }
        val headerBg = Paint().apply { color = android.graphics.Color.rgb(47, 133, 90) }
        val grid = Paint().apply {
            color = android.graphics.Color.DKGRAY
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }

        // عدد الأعمدة
        val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
        val colWidth = contentWidth.toFloat() / colCount

        fun layoutCell(text: String, paint: TextPaint, width: Float, maxLines: Int = 6): StaticLayout {
            val truncated = if (text.length > 220) text.substring(0, 220) + "…" else text
            val layout = StaticLayout.Builder
                .obtain(truncated, 0, truncated.length, paint, width.toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(2f, 1.05f)
                .setIncludePad(false)
                .setMaxLines(maxLines)
                .setEllipsize(android.text.TextUtils.TruncateAt.END)
                .build()
            return layout
        }

        // قياس ارتفاع كل صف
        fun measureRow(cells: List<String>, paint: TextPaint): Float {
            var maxH = 0f
            for (c in cells) {
                val lay = layoutCell(c, paint, colWidth - cellPadding * 2)
                if (lay.height > maxH) maxH = lay.height
            }
            return maxH + cellPadding * 2
        }

        val titleHeight = 28f
        val headerRowHeight = measureRow(headers, headerPaint)
        val rowHeights = rows.map { measureRow(it, cellPaint) }

        val pdf = PdfDocument()
        try {
            var pageIndex = 0
            var y = 0f
            var page: PdfDocument.Page? = null
            var canvas: android.graphics.Canvas? = null

            fun startNewPage() {
                if (page != null) { pdf.finishPage(page) }
                val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, ++pageIndex).create()
                page = pdf.startPage(info)
                canvas = page!!.canvas
                canvas!!.save()
                canvas!!.translate(margin.toFloat(), margin.toFloat())
                // العنوان
                val tl = layoutCell(title, titlePaint, contentWidth.toFloat(), maxLines = 2)
                tl.draw(canvas!!)
                y = tl.height + 8f
                // رأس الجدول
                drawRow(canvas!!, 0f, y, headers, colWidth, headerRowHeight, headerPaint, headerBg, grid, true)
                y += headerRowHeight
            }

            fun drawRow(
                c: android.graphics.Canvas,
                x: Float, yTop: Float,
                cells: List<String>,
                colW: Float,
                rowH: Float,
                paint: TextPaint,
                bg: Paint?,
                stroke: Paint,
                drawBg: Boolean
            ) {
                for (col in 0 until colCount) {
                    val left = x + col * colW
                    if (drawBg && bg != null) {
                        c.drawRect(left, yTop, left + colW, yTop + rowH, bg)
                    }
                    c.drawRect(left, yTop, left + colW, yTop + rowH, stroke)
                    val text = cells.getOrElse(col) { "" }
                    val lay = layoutCell(text, paint, colW - cellPadding * 2)
                    c.save()
                    c.translate(left + cellPadding, yTop + cellPadding)
                    lay.draw(c)
                    c.restore()
                }
            }

            startNewPage()

            for ((i, row) in rows.withIndex()) {
                val rowH = rowHeights[i]
                if (y + rowH > contentHeight) {
                    canvas?.restore()
                    startNewPage()
                }
                drawRow(canvas!!, 0f, y, row, colWidth, rowH, cellPaint, null, grid, false)
                y += rowH
            }

            canvas?.restore()
            if (page != null) pdf.finishPage(page)

            outputPdf.parentFile?.mkdirs()
            FileOutputStream(outputPdf).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
    }

'''
    src = src[:idx] + new_fn + src[idx:]
    open(path, "w", encoding="utf-8").write(src)
    print("    ✓ renderTableToPdf أُضيف")
PYEOF

# ============================================================
# 2) ViewModel — buildCasesPrintTable + buildHearingsPrintTable
# ============================================================
echo "[2/3] SmartLawyerViewModel.kt: table builders"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
src = open(path, encoding="utf-8").read()

if "suspend fun buildCasesPrintTable" in src:
    print("    ⚠ موجود بالفعل — تخطي")
else:
    # نضيف قبل "fun clearStatusMessage"
    idx = src.find("    fun clearStatusMessage()")
    if idx == -1:
        print("    ❌ لم يُعثر على fun clearStatusMessage")
        raise SystemExit(1)

    new_fns = '''    /**
     * يبني جدول القضايا (عناوين + صفوف) للطباعة.
     * @param caseIds قائمة معرّفات القضايا المحددة (فارغة = الكل)
     */
    suspend fun buildCasesPrintTable(
        caseId: Long? = null,
        caseIds: List<Long> = emptyList()
    ): Pair<List<String>, List<List<String>>> = withContext(Dispatchers.IO) {
        val allCases = db.caseDao().getAllCasesWithClientsForPrint(
            if (caseIds.isEmpty()) caseId else null
        )
        val cases = when {
            caseIds.isNotEmpty() -> allCases.filter { it.caseEntity.caseId in caseIds }
            caseId != null -> allCases.filter { it.caseEntity.caseId == caseId }
            else -> allCases
        }
        if (cases.isEmpty()) return@withContext (emptyList<String>() to emptyList<List<String>>())

        val headers = listOf(
            "#", "رقم القضية", "السنة", "الموكل", "المحكمة", "القاضي",
            "الموضوع", "الخصوم", "الحالة", "المرحلة"
        )
        val rows = mutableListOf<List<String>>()
        cases.forEachIndexed { idx, row ->
            val c = row.caseEntity
            rows.add(listOf(
                (idx + 1).toString(),
                c.caseNumber,
                c.registrationYear.toString(),
                row.clientName,
                c.courtOrProsecution,
                c.judgeName.orEmpty(),
                c.subject,
                c.opponentsInfo,
                c.status,
                c.litigationStage
            ))
        }
        headers to rows
    }

    /**
     * يبني جدول الجلسات (عناوين + صفوف) للطباعة.
     * يشمل: التاريخ، الوقت، القضية، الموكل، المحكمة، الحالة، قرار المحكمة، الملاحظات، الموعد القادم، سبب التأجيل.
     */
    suspend fun buildHearingsPrintTable(
        caseId: Long? = null,
        hearingIds: List<Long> = emptyList()
    ): Pair<List<String>, List<List<String>>> = withContext(Dispatchers.IO) {
        val allRows = db.hearingDao().getAllHearingsForPrint(
            if (hearingIds.isEmpty()) caseId else null
        )
        val rows = when {
            hearingIds.isNotEmpty() -> allRows.filter { it.hearing.hearingId in hearingIds }
            caseId != null -> allRows.filter { it.hearing.caseId == caseId }
            else -> allRows
        }
        if (rows.isEmpty()) return@withContext (emptyList<String>() to emptyList<List<String>>())

        val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale("ar"))
        val headers = listOf(
            "#", "التاريخ", "الوقت", "القضية", "الموكل", "المحكمة",
            "الحالة", "قرار المحكمة", "الملاحظات", "الموعد القادم", "سبب التأجيل"
        )
        val data = mutableListOf<List<String>>()
        rows.forEachIndexed { idx, r ->
            val h = r.hearing
            data.add(listOf(
                (idx + 1).toString(),
                dateFmt.format(Date(h.hearingDate)),
                h.hearingTime,
                "${r.caseNumber}/${r.registrationYear}",
                r.clientName,
                h.courtName ?: r.caseCourt,
                h.decisionCategory,
                h.courtDecision.orEmpty(),
                h.notes.orEmpty(),
                h.nextHearingDate?.let { dateFmt.format(Date(it)) } ?: "—",
                h.postponementReason.orEmpty()
            ))
        }
        headers to data
    }

'''
    src = src[:idx] + new_fns + src[idx:]
    open(path, "w", encoding="utf-8").write(src)
    print("    ✓ buildCasesPrintTable + buildHearingsPrintTable أُضيفا")
PYEOF

# ============================================================
# 3) MainActivity — printReport يدعم الجداول
# ============================================================
echo "[3/3] MainActivity.kt: printReport للجداول"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/MainActivity.kt"
src = open(path, encoding="utf-8").read()

if "fun printTableReport" in src:
    print("    ⚠ printTableReport موجود بالفعل — تخطي")
else:
    # نضيف دالة جديدة قبل نهاية class
    idx = src.rfind("\n}")
    if idx == -1:
        print("    ❌ لم يُعثر على نهاية class")
        raise SystemExit(1)

    new_fn = '''
    private fun printTableReport(
        title: String,
        table: Pair<List<String>, List<List<String>>>,
        printer: DocumentConverterAndPrinter
    ) {
        val (headers, rows) = table
        if (headers.isEmpty() || rows.isEmpty()) {
            Toast.makeText(this, "لا توجد بيانات للطباعة", Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            val pdfFile = File(cacheDir, "legal_table_${System.currentTimeMillis()}.pdf")
            val config = PrintPageConfig()
            printer.renderTableToPdf(title, headers, rows, config, pdfFile)
            printer.printPdfDocument(title, pdfFile, config)
            Toast.makeText(this, "تم تجهيز الجدول؛ اختر الطابعة أو احفظ PDF", Toast.LENGTH_LONG).show()
        }.onFailure { error ->
            Toast.makeText(this, error.message ?: "تعذرت معالجة الطباعة", Toast.LENGTH_LONG).show()
        }
    }
'''
    src = src[:idx] + new_fn + src[idx:]
    open(path, "w", encoding="utf-8").write(src)
    print("    ✓ printTableReport أُضيف")
PYEOF

# ============================================================
# 4) MainActivity — استدعاء الجداول عند الطباعة
# ============================================================
echo "[4/4] MainActivity.kt: تحديث onPrintSelected للقضايا"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/MainActivity.kt"
src = open(path, encoding="utf-8").read()

old = """                                    runCatching {
                                        viewModel.buildCasesPrintText(caseIds = ids)
                                    }.onSuccess { body ->
                                        printReport("سجل القضايا المحددة", body, docPrinter)
                                    }.onFailure { error ->
                                        Toast.makeText(
                                            this@MainActivity,
                                            error.message ?: "تعذرت طباعة القضايا",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }"""

new = """                                    runCatching {
                                        viewModel.buildCasesPrintTable(caseIds = ids)
                                    }.onSuccess { table ->
                                        printTableReport("سجل القضايا المحددة", table, docPrinter)
                                    }.onFailure { error ->
                                        Toast.makeText(
                                            this@MainActivity,
                                            error.message ?: "تعذرت طباعة القضايا",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }"""

if old in src:
    src = src.replace(old, new, 1)
    open(path, "w", encoding="utf-8").write(src)
    print("    ✓ onPrintSelected للقضايا → جدول")
else:
    print("    ⚠ لم يُعثر على الكتلة الحرفية — تحقق يدوياً")
PYEOF

echo
echo "=== التحقق ==="
echo -n "renderTableToPdf: "; grep -c 'fun renderTableToPdf' "$DOC"
echo -n "buildCasesPrintTable: "; grep -c 'buildCasesPrintTable' "$VM"
echo -n "buildHearingsPrintTable: "; grep -c 'buildHearingsPrintTable' "$VM"
echo -n "printTableReport: "; grep -c 'fun printTableReport' "$MAIN"
echo -n "onPrintSelected → table: "; grep -c 'buildCasesPrintTable(caseIds' "$MAIN"

echo
echo "توازن الملفات:"
for f in "$DOC" "$VM" "$MAIN"; do
  echo "  $f:"
  echo "    '('=$(grep -o '(' "$f" | wc -l), ')'=$(grep -o ')' "$f" | wc -l)"
  echo "    '{'=$(grep -o '{' "$f" | wc -l), '}'=$(grep -o '}' "$f" | wc -l)"
done

echo
echo "للتراجع:"
for f in "$DOC" "$VM" "$MAIN"; do
  echo "  cp ${f}.before-pdf-tables $f"
done
