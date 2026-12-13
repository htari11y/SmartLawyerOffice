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
import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.XWPFDocument
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class PrintPageConfig(
    val pageWidthPoints: Int = 595,
    val pageHeightPoints: Int = 842,
    val marginPoints: Int = 50,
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

    fun renderLegalTextToPdf(title: String, bodyText: String, config: PrintPageConfig, outputPdf: File) {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(config.pageWidthPoints, config.pageHeightPoints, 1).create()
        val page = pdf.startPage(pageInfo)
        val paint = Paint().apply { textSize = config.fontSizeSp; isAntiAlias = true }
        var y = config.marginPoints.toFloat() + 20f
        page.canvas.drawText(title, config.marginPoints.toFloat(), y, paint)
        y += 30f
        bodyText.lines().take(35).forEach { line ->
            page.canvas.drawText(line, config.marginPoints.toFloat(), y, paint)
            y += 20f
        }
        pdf.finishPage(page)
        FileOutputStream(outputPdf).use { pdf.writeTo(it) }
        pdf.close()
    }

    fun printPdfDocument(jobName: String, pdfFile: File, config: PrintPageConfig) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, cancellationSignal: CancellationSignal?, callback: LayoutResultCallback, extras: Bundle?) {
                if (cancellationSignal?.isCanceled == true) { callback.onLayoutCancelled(); return }
                val info = PrintDocumentInfo.Builder(jobName).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build()
                callback.onLayoutFinished(info, true)
            }
            override fun onWrite(pages: Array<out PageRange>, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal?, callback: WriteResultCallback) {
                FileInputStream(pdfFile).use { input -> FileOutputStream(destination.fileDescriptor).use { output -> input.copyTo(output) } }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            }
        }
        printManager.print(jobName, adapter, null)
    }
}
