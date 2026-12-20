package com.smartlawyer.office.domain.documents

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.XWPFDocument
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.ceil

data class PrintPageConfig(
    val pageWidthPoints: Int = 595,
    val pageHeightPoints: Int = 842,
    val marginPoints: Int = 42,
    val fontSizeSp: Float = 14f
)

class DocumentConverterAndPrinter(private val context: Context) {

    fun exportTextToRtlDocx(title: String, bodyText: String, outputFile: File) {
        val doc = XWPFDocument()
        val titlePara = doc.createParagraph().apply { alignment = ParagraphAlignment.CENTER }
        titlePara.createRun().apply { isBold = true; fontSize = 16; setText(title) }
        bodyText.lines().forEach { line ->
            val p = doc.createParagraph().apply { alignment = ParagraphAlignment.RIGHT }
            p.createRun().apply { fontSize = 13; setText(line) }
        }
        FileOutputStream(outputFile).use { doc.write(it) }
        doc.close()
    }

    /** Creates a paginated PDF. StaticLayout performs Android's Arabic shaping and bidi layout. */
    fun renderLegalTextToPdf(title: String, bodyText: String, config: PrintPageConfig, outputPdf: File,
        letterhead: com.smartlawyer.office.ui.viewmodel.OfficialLetterhead? = null
    ) {
        val pageWidth = config.pageWidthPoints.coerceAtLeast(300)
        val pageHeight = config.pageHeightPoints.coerceAtLeast(400)
        val margin = config.marginPoints.coerceAtLeast(16)
        val contentWidth = (pageWidth - margin * 2).coerceAtLeast(100)
        val footerReserve = 24f
        val contentHeight = (pageHeight - margin * 2 - footerReserve.toInt()).coerceAtLeast(100)

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textSize = config.fontSizeSp.coerceIn(9f, 24f)
        }
        val printableText = "$title\n\n$bodyText"
        val layout = StaticLayout.Builder
            .obtain(printableText, 0, printableText.length, paint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(3f, 1.12f)
            .setIncludePad(true)
            .build()

        val pageCount = ceil(layout.height.toDouble() / contentHeight.toDouble()).toInt().coerceAtLeast(1)
        val pdf = PdfDocument()
        try {
            for (pageNumber in 0 until pageCount) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber + 1).create()
                val page = pdf.startPage(pageInfo)
                page.canvas.save()
                page.canvas.clipRect(
                    margin.toFloat(), margin.toFloat(),
                    (pageWidth - margin).toFloat(), (pageHeight - margin).toFloat()
                )
                page.canvas.translate(
                    margin.toFloat(),
                    margin.toFloat() - (pageNumber * contentHeight).toFloat()
                )
                layout.draw(page.canvas)
                page.canvas.restore()
                pdf.finishPage(page)
            }
            outputPdf.parentFile?.mkdirs()
            FileOutputStream(outputPdf).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
    }

    /**
     * يرسم جدولاً بصفحات PDF. يحافظ على RTL والتشكيل العربي عبر StaticLayout داخل كل خلية.
     * @param headers صف العناوين
     * @param rows الصفوف
     */
    fun renderTableToPdf(
        title: String,
        headers: List<String>,
        rows: List<List<String>>,
        config: PrintPageConfig,
        outputPdf: File,
        letterhead: com.smartlawyer.office.ui.viewmodel.OfficialLetterhead? = null,
        stRight: String? = null, stLeft: String? = null,
        stFooter: String? = null, rSig: String? = null, lSig: String? = null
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
        val minWidths = (0 until colCount).map { idx ->
            val hWords = (headers.getOrNull(idx) ?: "").split(" ")
            val maxHW = hWords.maxOfOrNull { headerPaint.measureText(it) } ?: 24f
            val maxRW = rows.maxOfOrNull { row ->
                (row.getOrNull(idx) ?: "").split(" ").maxOfOrNull { cellPaint.measureText(it) } ?: 0f
            } ?: 0f
            (maxOf(maxHW, maxRW, 22f) + cellPadding * 2 + 4f)
        }
        val desiredWidths = (0 until colCount).map { idx ->
            val hFull = headerPaint.measureText(headers.getOrNull(idx) ?: "") + cellPadding * 2 + 4f
            val rAvg = rows.maxOfOrNull { cellPaint.measureText((it.getOrNull(idx) ?: "").take(38)) } ?: 0f
            maxOf(minWidths[idx], hFull, rAvg + cellPadding * 2)
        }
        val totalMin = minWidths.sum()
        val totalDesired = desiredWidths.sum().coerceAtLeast(1f)
        val avail = contentWidth.toFloat()
        val colWidths = if (totalDesired <= avail) {
            val extra = avail - totalDesired
            desiredWidths.map { it + extra / colCount }
        } else if (totalMin < avail) {
            val flexSum = desiredWidths.indices.sumOf { (desiredWidths[it] - minWidths[it]).toDouble() }.toFloat().coerceAtLeast(1f)
            val freeSpace = avail - totalMin
            desiredWidths.indices.map { minWidths[it] + ((desiredWidths[it] - minWidths[it]) / flexSum) * freeSpace }
        } else {
            minWidths.map { (it / totalMin) * avail }
        }
        val colWidth = colWidths.firstOrNull() ?: (avail / colCount.toFloat())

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
                val lay = layoutCell(c, paint, colWidths.getOrElse(cells.indexOf(c)) { colWidth } - cellPadding * 2)
                if (lay.height > maxH) maxH = lay.height.toFloat()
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
                var rightEdge = x + contentWidth.toFloat()
        for (col in 0 until colCount) {
            val w = colWidths.getOrElse(col) { colW }
            val left = rightEdge - w
            if (drawBg && bg != null) c.drawRect(left, yTop, rightEdge, yTop + rowH, bg)
            c.drawRect(left, yTop, rightEdge, yTop + rowH, stroke)
            val text = cells.getOrElse(col) { "" }
            val lay = layoutCell(text, paint, (w - cellPadding * 2).coerceAtLeast(10f))
            rightEdge = left
                    c.save()
                    c.translate(left + cellPadding, yTop + cellPadding)
                    lay.draw(c)
                    c.restore()
                }
            }

            val printStamp = java.text.SimpleDateFormat("yyyy/MM/dd - HH:mm", java.util.Locale("ar")).format(java.util.Date())
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.DKGRAY; textSize = 9.5f }
            fun drawFooter(c: android.graphics.Canvas, pNum: Int) {
                val fy = pageHeight - margin.toFloat() - 4f
                c.drawLine(margin.toFloat(), fy - 12f, pageWidth - margin.toFloat(), fy - 12f, grid)
                val dateTxt = "تاريخ الطباعة: $printStamp"
                c.drawText(dateTxt, pageWidth - margin.toFloat() - footerPaint.measureText(dateTxt), fy, footerPaint)
                c.drawText("صفحة $pNum", margin.toFloat(), fy, footerPaint)
            }
            fun drawScaleLogo(c: android.graphics.Canvas, cx: Float, topY: Float, idx: Int) {
                val goldDark = android.graphics.Color.rgb(160, 112, 16)
                val goldFill = android.graphics.Color.rgb(212, 165, 42)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldDark; strokeWidth = 2.4f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
                val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldFill; style = Paint.Style.FILL }
                if (idx == 0) {
                    c.drawCircle(cx, topY + 2f, 3.2f, f)
                    c.drawLine(cx, topY + 3f, cx, topY + 42f, p)
                    c.drawLine(cx - 26f, topY + 11f, cx + 26f, topY + 11f, p)
                    c.drawCircle(cx, topY + 11f, 3.5f, f)
                    c.drawLine(cx - 26f, topY + 11f, cx - 34f, topY + 28f, p)
                    c.drawLine(cx - 26f, topY + 11f, cx - 18f, topY + 28f, p)
                    c.drawArc(cx - 35f, topY + 23f, cx - 17f, topY + 34f, 0f, 180f, true, f)
                    c.drawArc(cx - 35f, topY + 23f, cx - 17f, topY + 34f, 0f, 180f, true, p)
                    c.drawLine(cx + 26f, topY + 11f, cx + 18f, topY + 28f, p)
                    c.drawLine(cx + 26f, topY + 11f, cx + 34f, topY + 28f, p)
                    c.drawArc(cx + 17f, topY + 23f, cx + 35f, topY + 34f, 0f, 180f, true, f)
                    c.drawArc(cx + 17f, topY + 23f, cx + 35f, topY + 34f, 0f, 180f, true, p)
                    c.drawRoundRect(cx - 10f, topY + 40f, cx + 10f, topY + 43.5f, 1.5f, 1.5f, f)
                    c.drawRoundRect(cx - 16f, topY + 43.5f, cx + 16f, topY + 47f, 1.5f, 1.5f, f)
                } else {
                    val ic = if (idx == 1) "🏛️" else "📜"
                    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 30f }
                    c.drawText(ic, cx - tp.measureText(ic) / 2f, topY + 32f, tp)
                }
            }
            fun startNewPage() {
                if (page != null) { canvas?.restore(); drawFooter(page!!.canvas, pageIndex); pdf.finishPage(page) }
                val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, ++pageIndex).create()
                page = pdf.startPage(info)
                canvas = page!!.canvas
                canvas!!.save()
                canvas!!.translate(margin.toFloat(), margin.toFloat())
                y = 0f
                if (pageIndex == 1 && letterhead != null) {
                    val wTotal = contentWidth.toFloat()
                    val padSide = 6f
                    val rightColW = wTotal * 0.36f
                    val lhTitle = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 12f; isFakeBoldText = true }
                    val lhSub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(25, 25, 25); textSize = 10f; isFakeBoldText = true }
                    val lhBism = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 13f; isFakeBoldText = true }
                    val lhSmall = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 9.5f; isFakeBoldText = true }
                    var maxBlockH = 0f

                    // 1. المربع الأيمن: يراعي مساحة الهامش الأيمن بمحاذاة يمينية صريحة
                    if (letterhead.rightText.isNotBlank()) {
                        val rLines = letterhead.rightText.lines()
                        val topTwo = rLines.take(2).joinToString(System.lineSeparator())
                        val restLines = rLines.drop(2).joinToString(System.lineSeparator())
                        var curRightY = 0f
                        if (topTwo.isNotBlank()) {
                            val topLay = StaticLayout.Builder.obtain(topTwo, 0, topTwo.length, lhTitle, rightColW.toInt())
                                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                                .setTextDirection(TextDirectionHeuristics.RTL)
                                .setLineSpacing(2f, 1.05f).build()
                            canvas!!.save(); canvas!!.translate(wTotal - rightColW - padSide, curRightY); topLay.draw(canvas!!); canvas!!.restore()
                            curRightY += topLay.height.toFloat() + 2f
                        }
                        if (restLines.isNotBlank()) {
                            val restLay = StaticLayout.Builder.obtain(restLines, 0, restLines.length, lhSub, rightColW.toInt())
                                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                                .setTextDirection(TextDirectionHeuristics.RTL)
                                .setLineSpacing(1.5f, 1.05f).build()
                            canvas!!.save(); canvas!!.translate(wTotal - rightColW - padSide, curRightY); restLay.draw(canvas!!); canvas!!.restore()
                            curRightY += restLay.height.toFloat()
                        }
                        if (curRightY > maxBlockH) maxBlockH = curRightY
                    }

                    // 2. المربع الأوسط: محاذاة وسطية تماماً في منتصف الصفحة + الميزان الذهبي الكبير
                    val bism = letterhead.bismillah.ifBlank { "بسم الله الرحمن الرحيم" }
                    val bW = lhBism.measureText(bism)
                    val centerX = wTotal / 2f
                    canvas!!.drawText(bism, centerX - (bW / 2f), 13f, lhBism)
                    drawScaleLogo(canvas!!, centerX, 19f, letterhead.logoIconIndex)
                    if (69f > maxBlockH) maxBlockH = 69f

                    // 3. المربع الأيسر: يراعي مساحة الهامش الأيسر بمحاذاة يسارية نظيفة
                    val leftLines = listOf(
                        "الرقم: ${letterhead.autoSerial}",
                        "الموافق: ${letterhead.hijriDate}",
                        "التاريخ: \u200E${letterhead.autoGregorianDate}\u200E",
                        "المرفقات: ${letterhead.attachments}"
                    )
                    var curLeftY = 2f
                    for (line in leftLines) {
                        canvas!!.drawText(line, padSide, curLeftY + 10f, lhSmall)
                        curLeftY += 14.5f
                    }
                    if (curLeftY > maxBlockH) maxBlockH = curLeftY

                    y = maxBlockH + 6f
                    if (letterhead.addressLine.isNotBlank()) {
                        val addrP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 9.5f; isFakeBoldText = true }
                        val addrLay = StaticLayout.Builder.obtain(letterhead.addressLine, 0, letterhead.addressLine.length, addrP, contentWidth)
                            .setAlignment(Layout.Alignment.ALIGN_CENTER)
                            .setTextDirection(TextDirectionHeuristics.RTL).build()
                        canvas!!.save(); canvas!!.translate(0f, y); addrLay.draw(canvas!!); canvas!!.restore()
                        y += addrLay.height.toFloat() + 4f
                    }
                    val pThick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; strokeWidth = 2.2f }
                    val pThin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; strokeWidth = 0.8f }
                    canvas!!.drawLine(0f, y, wTotal, y, pThick)
                    canvas!!.drawLine(0f, y + 3f, wTotal, y + 3f, pThin)
                    y += 10f
                }
                if (pageIndex == 1 && (!stRight.isNullOrBlank() || !stLeft.isNullOrBlank())) {
                    val sp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 9.8f; isFakeBoldText = true }
                    val hw = (contentWidth.toFloat() / 2f) - 4f
                    var mh = 0f
                    if (!stRight.isNullOrBlank()) {
                        val rl = StaticLayout.Builder.obtain(stRight, 0, stRight.length, sp, hw.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setTextDirection(TextDirectionHeuristics.RTL).build()
                        canvas!!.save(); canvas!!.translate(contentWidth.toFloat() - hw, y); rl.draw(canvas!!); canvas!!.restore()
                        if (rl.height > mh) mh = rl.height.toFloat()
                    }
                    if (!stLeft.isNullOrBlank()) {
                        val ll = StaticLayout.Builder.obtain(stLeft, 0, stLeft.length, sp, hw.toInt()).setAlignment(Layout.Alignment.ALIGN_OPPOSITE).setTextDirection(TextDirectionHeuristics.RTL).build()
                        canvas!!.save(); canvas!!.translate(0f, y); ll.draw(canvas!!); canvas!!.restore()
                        if (ll.height > mh) mh = ll.height.toFloat()
                    }
                    y += mh + 6f
                }
                // العنوان
                val tl = layoutCell(title, titlePaint, contentWidth.toFloat(), maxLines = 2)
                canvas!!.save(); canvas!!.translate(0f, y); tl.draw(canvas!!); canvas!!.restore()
                y += tl.height + 8f
                // رأس الجدول
                drawRow(canvas!!, 0f, y, headers, colWidth, headerRowHeight, headerPaint, headerBg, grid, true)
                y += headerRowHeight
            }

            startNewPage()

            for ((i, row) in rows.withIndex()) {
                val rowH = rowHeights[i]
                if (y + rowH > contentHeight) {
                    startNewPage()
                }
                drawRow(canvas!!, 0f, y, row, colWidth, rowH, cellPaint, null, grid, false)
                y += rowH
            }

            if (page != null) {
                if (!stFooter.isNullOrBlank() || !rSig.isNullOrBlank() || !lSig.isNullOrBlank()) {
                    if (y + 68f > contentHeight - 22f) startNewPage()
                    y += 10f
                    if (!stFooter.isNullOrBlank()) {
                        val dp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 10.2f; isFakeBoldText = true }
                        val dl = StaticLayout.Builder.obtain(stFooter, 0, stFooter.length, dp, contentWidth).setAlignment(Layout.Alignment.ALIGN_CENTER).setTextDirection(TextDirectionHeuristics.RTL).build()
                        canvas!!.save(); canvas!!.translate(0f, y); dl.draw(canvas!!); canvas!!.restore()
                        y += dl.height.toFloat() + 14f
                    }
                    val sgp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 10.5f; isFakeBoldText = true }
                    if (!rSig.isNullOrBlank()) canvas!!.drawText(rSig, contentWidth.toFloat() - sgp.measureText(rSig), y + 12f, sgp)
                    if (!lSig.isNullOrBlank()) canvas!!.drawText(lSig, 0f, y + 12f, sgp)
                }
                canvas?.restore()
                drawFooter(page!!.canvas, pageIndex); pdf.finishPage(page)
            }

            outputPdf.parentFile?.mkdirs()
            FileOutputStream(outputPdf).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
    }

    fun printPdfDocument(
    jobName: String,
    baseConfig: PrintPageConfig,
    renderPdf: (PrintPageConfig, File) -> Unit
) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager

    val adapter = object : PrintDocumentAdapter() {
        private var renderedPdf: File? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }

            try {
                val media = newAttributes.mediaSize
                    ?: throw IllegalStateException("تعذر تحديد مقاس الورق")

                val width = (media.widthMils * 72f / 1000f).toInt()
                val height = (media.heightMils * 72f / 1000f).toInt()
                require(width > 0 && height > 0) { "مقاس الورق غير صالح" }

                val selectedConfig = baseConfig.copy(
                    pageWidthPoints = width,
                    pageHeightPoints = height
                )

                renderedPdf?.let { it.delete() }

                val output = File(
                    context.cacheDir,
                    "print_${System.currentTimeMillis()}.pdf"
                )

                renderPdf(selectedConfig, output)

                check(output.exists() && output.length() > 0L) {
                    "تعذر إنشاء ملف الطباعة"
                }

                renderedPdf = output

                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()

                callback.onLayoutFinished(info, true)
            } catch (e: Exception) {
                callback.onLayoutFailed(e.message ?: "تعذر تجهيز الطباعة")
            }
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            try {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }

                val pdf = renderedPdf
                    ?: throw IllegalStateException("ملف الطباعة غير جاهز")

                FileInputStream(pdf).use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }

                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message ?: "تعذرت كتابة ملف الطباعة")
            }
        }

        override fun onFinish() {
            renderedPdf?.let { it.delete() }
            renderedPdf = null
            super.onFinish()
        }
    }

    printManager.print(jobName, adapter, null)
}
}
