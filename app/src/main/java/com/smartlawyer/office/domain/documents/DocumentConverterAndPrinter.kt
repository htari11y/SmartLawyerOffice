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
    fun renderLegalTextToPdf(title: String, bodyText: String, config: PrintPageConfig, outputPdf: File) {
        val pageWidth = config.pageWidthPoints.coerceAtLeast(300)
        val pageHeight = config.pageHeightPoints.coerceAtLeast(400)
        val margin = config.marginPoints.coerceAtLeast(16)
        val contentWidth = (pageWidth - margin * 2).coerceAtLeast(100)
        val contentHeight = (pageHeight - margin * 2).coerceAtLeast(100)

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

    fun printPdfDocument(jobName: String, pdfFile: File, config: PrintPageConfig) {
        require(pdfFile.exists() && pdfFile.length() > 0L) { "ملف PDF غير موجود أو فارغ." }
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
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
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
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
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output -> input.copyTo(output) }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (error: Exception) {
                    callback.onWriteFailed(error.message ?: "تعذرت كتابة ملف الطباعة")
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }
}
