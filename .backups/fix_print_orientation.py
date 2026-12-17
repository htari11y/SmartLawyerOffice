from pathlib import Path
import re
import sys

printer = Path("app/src/main/java/com/smartlawyer/office/domain/documents/DocumentConverterAndPrinter.kt")
main = Path("app/src/main/java/com/smartlawyer/office/MainActivity.kt")

src = printer.read_text()
msrc = main.read_text()

if "fun printPdfDocument(jobName: String, pdfFile: File, config: PrintPageConfig)" not in src:
    sys.exit("توقيع دالة الطباعة غير مطابق. لم يتم تعديل الملفات.")

patterns = [
    re.compile(r'val pdfFile = File\(cacheDir, "\$title\.pdf"\)\s*val config = PrintPageConfig\(\)\s*docPrinter\.renderLegalTextToPdf\(title, body, config, pdfFile\)\s*docPrinter\.printPdfDocument\(title, pdfFile, config\)'),
    re.compile(r'val pdfFile = File\(cacheDir, "legal_report_\$\{System\.currentTimeMillis\(\)\}\.pdf"\)\s*val config = PrintPageConfig\(\)\s*printer\.renderLegalTextToPdf\(title, body, config, pdfFile\)\s*printer\.printPdfDocument\(title, pdfFile, config\)'),
    re.compile(r'val pdfFile = File\(cacheDir, "legal_table_\$\{System\.currentTimeMillis\(\)\}\.pdf"\)\s*val config = PrintPageConfig\(\)\s*printer\.renderTableToPdf\(title, headers, rows, config, pdfFile\)\s*printer\.printPdfDocument\(title, pdfFile, config\)')
]

if not all(p.search(msrc) for p in patterns):
    sys.exit("لم أجد مواضع الطباعة الثلاثة المتوقعة. لم يتم تعديل الملفات.")

function = r'''fun printPdfDocument(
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
}'''

start = src.index("fun printPdfDocument(jobName: String, pdfFile: File, config: PrintPageConfig)")
brace = src.index("{", start)
depth = 0
end = None

for i in range(brace, len(src)):
    if src[i] == "{":
        depth += 1
    elif src[i] == "}":
        depth -= 1
        if depth == 0:
            end = i + 1
            break

if end is None:
    sys.exit("تعذر تحديد نهاية دالة الطباعة.")

new_src = src[:start] + function + src[end:]

replacements = [
    '''val config = PrintPageConfig()
    docPrinter.printPdfDocument(title, config) { selectedConfig, outputPdf ->
        docPrinter.renderLegalTextToPdf(title, body, selectedConfig, outputPdf)
    }''',
    '''val config = PrintPageConfig()
        printer.printPdfDocument(title, config) { selectedConfig, outputPdf ->
            printer.renderLegalTextToPdf(title, body, selectedConfig, outputPdf)
        }''',
    '''val config = PrintPageConfig()
        printer.printPdfDocument(title, config) { selectedConfig, outputPdf ->
            printer.renderTableToPdf(title, headers, rows, selectedConfig, outputPdf)
        }'''
]

new_msrc = msrc
for p, replacement in zip(patterns, replacements):
    new_msrc, count = p.subn(replacement, new_msrc, count=1)
    if count != 1:
        sys.exit("فشل تحديث أحد استدعاءات الطباعة. لم تُكتب التعديلات.")

printer.write_text(new_src)
main.write_text(new_msrc)

print("نجح تعديل دالة الطباعة.")
print("نجحت تحديثات مواضع الطباعة الثلاثة.")
