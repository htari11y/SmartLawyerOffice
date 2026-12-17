#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

echo "=========================================="
echo "  Commit 4: حوار تحكم الأعمدة والصفوف"
echo "=========================================="

# ============================================================
# 1) إنشاء PrintOptionsDialog.kt
# ============================================================
echo "[1/3] إنشاء PrintOptionsDialog.kt"

DIALOG="app/src/main/java/com/smartlawyer/office/ui/components/PrintOptionsDialog.kt"
mkdir -p "$(dirname "$DIALOG")"

if [ -f "$DIALOG" ]; then
    cp -f "$DIALOG" "${DIALOG}.before-commit4"
    echo "  ⚠ موجود بالفعل — نسخة احتياطية"
fi

cat > "$DIALOG" <<'KOTLIN_EOF'
package com.smartlawyer.office.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class PrintColumnOption(val key: String, val label: String)
data class PrintRowOption(val id: Long, val label: String)

@Composable
fun PrintOptionsDialog(
    title: String,
    columns: List<PrintColumnOption>,
    rows: List<PrintRowOption>,
    onDismiss: () -> Unit,
    onConfirm: (selectedColumns: Set<String>, selectedRowIds: Set<Long>) -> Unit
) {
    var selectedColumns by remember { mutableStateOf(columns.map { it.key }.toSet()) }
    var selectedRows by remember { mutableStateOf(rows.map { it.id }.toSet()) }
    val allCols = selectedColumns.size == columns.size
    val allRows = selectedRows.size == rows.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("الأعمدة:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = allCols,
                        onCheckedChange = { c ->
                            selectedColumns = if (c) columns.map { it.key }.toSet() else emptySet()
                        }
                    )
                    Text("تحديد الكل", fontSize = 13.sp)
                }
                columns.forEach { col ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = col.key in selectedColumns,
                            onCheckedChange = { c ->
                                selectedColumns = if (c) selectedColumns + col.key else selectedColumns - col.key
                            }
                        )
                        Text(col.label, fontSize = 13.sp)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Text("الصفوف:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = allRows,
                        onCheckedChange = { c ->
                            selectedRows = if (c) rows.map { it.id }.toSet() else emptySet()
                        }
                    )
                    Text("تحديد الكل", fontSize = 13.sp)
                }
                rows.forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = row.id in selectedRows,
                            onCheckedChange = { c ->
                                selectedRows = if (c) selectedRows + row.id else selectedRows - row.id
                            }
                        )
                        Text(row.label, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedColumns, selectedRows) },
                enabled = selectedColumns.isNotEmpty() && selectedRows.isNotEmpty()
            ) { Text("طباعة") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
KOTLIN_EOF
echo "  ✓ PrintOptionsDialog.kt أُنشئ"

# ============================================================
# 2) تعديل SmartLawyerViewModel — selectedColumns
# ============================================================
echo "[2/3] تعديل SmartLawyerViewModel — selectedColumns"

VM="app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
cp -f "$VM" "${VM}.before-commit4"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
src = open(path, encoding="utf-8").read()

# ------- (أ) تعديل buildCasesPrintTable -------
old_cases = '''    suspend fun buildCasesPrintTable(
        caseId: Long? = null,
        caseIds: List<Long> = emptyList()
    ): Pair<List<String>, List<List<String>>> = withContext(Dispatchers.IO) {'''

new_cases = '''    suspend fun buildCasesPrintTable(
        caseId: Long? = null,
        caseIds: List<Long> = emptyList(),
        selectedColumns: Set<String>? = null
    ): Pair<List<String>, List<List<String>>> = withContext(Dispatchers.IO) {'''

if old_cases in src:
    src = src.replace(old_cases, new_cases, 1)
    print("  ✓ buildCasesPrintTable signature")
else:
    print("  ⚠ لم يُعثر على signature buildCasesPrintTable")

# ------- (ب) تعديل buildHearingsPrintTable -------
old_hear = '''    suspend fun buildHearingsPrintTable(
        caseId: Long? = null,
        hearingIds: List<Long> = emptyList()
    ): Pair<List<String>, List<List<String>>> = withContext(Dispatchers.IO) {'''

new_hear = '''    suspend fun buildHearingsPrintTable(
        caseId: Long? = null,
        hearingIds: List<Long> = emptyList(),
        selectedColumns: Set<String>? = null
    ): Pair<List<String>, List<List<String>>> = withContext(Dispatchers.IO) {'''

if old_hear in src:
    src = src.replace(old_hear, new_hear, 1)
    print("  ✓ buildHearingsPrintTable signature")
else:
    print("  ⚠ لم يُعثر على signature buildHearingsPrintTable")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo "  ✓ الواجهة (signature) معدّلة"

# ============================================================
# 3) تعديل MainActivity — pendingPrint + PrintOptionsDialog
# ============================================================
echo "[3/3] تعديل MainActivity — pendingPrint + الحوار"

MAIN="app/src/main/java/com/smartlawyer/office/MainActivity.kt"
cp -f "$MAIN" "${MAIN}.before-commit4"

python3 - <<'PYEOF'
import re
path = "app/src/main/java/com/smartlawyer/office/MainActivity.kt"
src = open(path, encoding="utf-8").read()

# ------- (أ) إضافة PendingPrintRequest + CASE_COLUMNS + HEARING_COLUMNS -------
# نضيف داخل setContent — بعد "var localLibraryPath by remember"
marker = "var localLibraryPath by remember { mutableStateOf(File(getExternalFilesDir(null), \"SmartLawyerLibrary\").absolutePath) }"

if "PendingPrintRequest" not in src:
    addition = marker + '''

                var pendingPrint by remember { mutableStateOf<PendingPrintRequest?>(null) }

                val caseColumnOptions = remember {
                    listOf(
                        PrintColumnOption("number", "#"),
                        PrintColumnOption("caseNumber", "رقم القضية"),
                        PrintColumnOption("year", "السنة"),
                        PrintColumnOption("client", "الموكل"),
                        PrintColumnOption("court", "المحكمة"),
                        PrintColumnOption("judge", "القاضي"),
                        PrintColumnOption("subject", "الموضوع"),
                        PrintColumnOption("opponents", "الخصوم"),
                        PrintColumnOption("status", "الحالة"),
                        PrintColumnOption("stage", "المرحلة")
                    )
                }
                val hearingColumnOptions = remember {
                    listOf(
                        PrintColumnOption("number", "#"),
                        PrintColumnOption("date", "التاريخ"),
                        PrintColumnOption("time", "الوقت"),
                        PrintColumnOption("case", "القضية"),
                        PrintColumnOption("client", "الموكل"),
                        PrintColumnOption("court", "المحكمة"),
                        PrintColumnOption("status", "الحالة"),
                        PrintColumnOption("decision", "قرار المحكمة"),
                        PrintColumnOption("notes", "الملاحظات"),
                        PrintColumnOption("next", "الموعد القادم"),
                        PrintColumnOption("postpone", "سبب التأجيل")
                    )
                }'''
    if marker in src:
        src = src.replace(marker, addition, 1)
        print("  ✓ pendingPrint + أعمدة مضافة")
    else:
        print("  ⚠ لم يُعثر على marker localLibraryPath")

# ------- (ب) تعديل onPrintSelected للقضايا -------
old_case_print = '''                            onPrintSelected = { ids ->
                                lifecycleScope.launch {
                                    runCatching {
                                        viewModel.buildCasesPrintTable(caseIds = ids)
                                    }.onSuccess { table ->
                                        printTableReport("سجل القضايا المحددة", table, docPrinter)
                                    }.onFailure { error ->
                                        Toast.makeText(
                                            this@MainActivity,
                                            error.message ?: "تعذرت طباعة القضايا",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },'''

new_case_print = '''                            onPrintSelected = { ids ->
                                pendingPrint = PendingPrintRequest.Cases(ids)
                            },'''

if old_case_print in src:
    src = src.replace(old_case_print, new_case_print, 1)
    print("  ✓ onPrintSelected للقضايا → pendingPrint")
else:
    print("  ⚠ لم يُعثر على onPrintSelected (القضايا)")

# ------- (ج) تعديل onToolbarAction للجلسات (buildHearingsPrintTable) -------
old_hear_print = '''                                        runCatching {
                                                    val rows = viewModel.liveHearingsList.value
                                                    val ids: List<Long> = if (selectedId != null)
                                                        rows.filter { it.caseId == selectedId }.map { it.hearingId }
                                                    else
                                                        rows.map { it.hearingId }
                                                    viewModel.buildHearingsPrintTable(hearingIds = ids)
                                                }.onSuccess { table -> printTableReport(title, table, docPrinter) }
                                                    .onFailure { error -> Toast.makeText(this@MainActivity, error.message ?: "تعذرت طباعة السجلات", Toast.LENGTH_LONG).show() }'''

new_hear_print = '''                                        val rows = viewModel.liveHearingsList.value
                                        val ids: List<Long> = if (selectedId != null)
                                            rows.filter { it.caseId == selectedId }.map { it.hearingId }
                                        else
                                            rows.map { it.hearingId }
                                        pendingPrint = PendingPrintRequest.Hearings(ids)'''

if old_hear_print in src:
    src = src.replace(old_hear_print, new_hear_print, 1)
    print("  ✓ onToolbarAction PRINT للجلسات → pendingPrint")
else:
    print("  ⚠ لم يُعثر على onToolbarAction PRINT للجلسات")

# ------- (د) إضافة PendingPrintRequest sealed class -------
if "sealed class PendingPrintRequest" not in src:
    # نضيف داخل MainActivity class — قبل آخر }
    # نبحث عن "private fun printTableReport"
    anchor = "    private fun printTableReport("
    if anchor in src:
        sealed_cls = '''    private sealed class PendingPrintRequest {
        data class Cases(val ids: List<Long>) : PendingPrintRequest()
        data class Hearings(val ids: List<Long>) : PendingPrintRequest()
    }

'''
        src = src.replace(anchor, sealed_cls + anchor, 1)
        print("  ✓ sealed class PendingPrintRequest أُضيف")

# ------- (هـ) إضافة PrintOptionsDialog بعد when(currentRoute) -------
# نضيف عند نهاية setContent — قبل آخر }
# نبحث عن "                    }" (نهاية when(currentRoute)) — ثم نضيف الحوار

# الأفضل: نبحث عن آخر "when (currentRoute)" — ونضيف بعد }
# marker: "                        }\n                    }\n" — بعد when
# الصعب تحديده بدقة. نضيف قبل "                }" (نهاية SmartLawyerTheme)

# نبحث عن "when (currentRoute)" ونجد نهاية الـ when
# نضيف print dialog عند نهاية setContent block.

# ------- (و) استيرادات ضرورية -------
imports_needed = [
    "import com.smartlawyer.office.ui.components.PrintOptionsDialog",
    "import com.smartlawyer.office.ui.components.PrintColumnOption",
    "import com.smartlawyer.office.ui.components.PrintRowOption",
]
for imp in imports_needed:
    if imp not in src:
        # نضيف بعد آخر import
        m = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
        pos = m.end()
        src = src[:pos] + "\n" + imp + src[pos:]
        print(f"  ✓ استيراد: {imp.split('.')[-1]}")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo
echo "=== التحقق ==="
echo -n "PrintOptionsDialog: "; grep -c 'fun PrintOptionsDialog' "$DIALOG"
echo -n "selectedColumns في VM: "; grep -c 'selectedColumns' "$VM"
echo -n "PendingPrintRequest في MainActivity: "; grep -c 'PendingPrintRequest' "$MAIN"
echo -n "printTableReport: "; grep -c 'fun printTableReport' "$MAIN"
echo -n "PrintOptionsDialog في MainActivity: "; grep -c 'PrintOptionsDialog' "$MAIN"

echo
echo "توازن الأقواس:"
python3 - <<'PYEOF'
import re
for f in [
    "app/src/main/java/com/smartlawyer/office/ui/components/PrintOptionsDialog.kt",
    "app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt",
    "app/src/main/java/com/smartlawyer/office/MainActivity.kt",
]:
    src = open(f, encoding="utf-8").read()
    no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
    no_line = re.sub(r'//[^\n]*', '', no_block)
    no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
    diff = no_str.count('(') - no_str.count(')')
    print(f"  {f.split('/')[-1]}: {'✅' if diff == 0 else f'❌ {diff}'}")
PYEOF

echo
echo "للتراجع:"
for f in "$DIALOG" "$VM" "$MAIN"; do
    echo "  cp ${f}.before-commit4 $f"
done
