#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

MAIN="app/src/main/java/com/smartlawyer/office/MainActivity.kt"
cp -f "$MAIN" "${MAIN}.before-part2-v2"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/MainActivity.kt"
src = open(path, encoding="utf-8").read()

# ابحث عن النمط الحرفي — Box في سطر واحد
old = '''        if (uiState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        }
        }
        }
        }'''

new = '''        if (uiState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }

        pendingPrint?.let { req ->
            when (req) {
                is PendingPrintRequest.Cases -> PrintOptionsDialog(
                    title = "طباعة القضايا المحددة",
                    columns = caseColumnOptions,
                    rows = liveCases.filter { it.caseId in req.ids }
                        .map { PrintRowOption(it.caseId, "قضية ${it.caseNumber}/${it.year} - ${it.clientName}") },
                    onDismiss = { pendingPrint = null },
                    onConfirm = { cols, rowIds ->
                        pendingPrint = null
                        lifecycleScope.launch {
                            runCatching {
                                viewModel.buildCasesPrintTable(caseIds = rowIds.toList(), selectedColumns = cols)
                            }.onSuccess { table ->
                                printTableReport("سجل القضايا المحددة", table, docPrinter)
                            }.onFailure { e ->
                                Toast.makeText(this@MainActivity, e.message ?: "خطأ طباعة", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
                is PendingPrintRequest.Hearings -> PrintOptionsDialog(
                    title = "طباعة الجلسات المحددة",
                    columns = hearingColumnOptions,
                    rows = liveHearings.filter { it.hearingId in req.ids }
                        .map { PrintRowOption(it.hearingId, "${it.dateAndTime} - ${it.caseNumber}") },
                    onDismiss = { pendingPrint = null },
                    onConfirm = { cols, rowIds ->
                        pendingPrint = null
                        lifecycleScope.launch {
                            runCatching {
                                viewModel.buildHearingsPrintTable(hearingIds = rowIds.toList(), selectedColumns = cols)
                            }.onSuccess { table ->
                                printTableReport("سجل الجلسات المحددة", table, docPrinter)
                            }.onFailure { e ->
                                Toast.makeText(this@MainActivity, e.message ?: "خطأ طباعة", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
            }
        }
        }
        }
        }
        }'''

if old in src:
    src = src.replace(old, new, 1)
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ الحوار أُضيف (نمط حرفي)")
else:
    # جرّب مسافات مختلفة — نستخدم regex
    import re
    pat = re.compile(
        r'(\s*if \(uiState\.isLoading\) \{\s*\n'
        r'\s*Box\(modifier = Modifier\.fillMaxSize\(\), contentAlignment = Alignment\.Center\) \{ CircularProgressIndicator\(\) \}\s*\n'
        r'\s*\}\s*\n)'
        r'(\s*\}\s*\n\s*\}\s*\n\s*\}\s*\n\s*\})',
        re.DOTALL
    )
    def repl(m):
        return m.group(1) + '''

        pendingPrint?.let { req ->
            when (req) {
                is PendingPrintRequest.Cases -> PrintOptionsDialog(
                    title = "طباعة القضايا المحددة",
                    columns = caseColumnOptions,
                    rows = liveCases.filter { it.caseId in req.ids }
                        .map { PrintRowOption(it.caseId, "قضية ${it.caseNumber}/${it.year} - ${it.clientName}") },
                    onDismiss = { pendingPrint = null },
                    onConfirm = { cols, rowIds ->
                        pendingPrint = null
                        lifecycleScope.launch {
                            runCatching {
                                viewModel.buildCasesPrintTable(caseIds = rowIds.toList(), selectedColumns = cols)
                            }.onSuccess { table ->
                                printTableReport("سجل القضايا المحددة", table, docPrinter)
                            }.onFailure { e ->
                                Toast.makeText(this@MainActivity, e.message ?: "خطأ طباعة", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
                is PendingPrintRequest.Hearings -> PrintOptionsDialog(
                    title = "طباعة الجلسات المحددة",
                    columns = hearingColumnOptions,
                    rows = liveHearings.filter { it.hearingId in req.ids }
                        .map { PrintRowOption(it.hearingId, "${it.dateAndTime} - ${it.caseNumber}") },
                    onDismiss = { pendingPrint = null },
                    onConfirm = { cols, rowIds ->
                        pendingPrint = null
                        lifecycleScope.launch {
                            runCatching {
                                viewModel.buildHearingsPrintTable(hearingIds = rowIds.toList(), selectedColumns = cols)
                            }.onSuccess { table ->
                                printTableReport("سجل الجلسات المحددة", table, docPrinter)
                            }.onFailure { e ->
                                Toast.makeText(this@MainActivity, e.message ?: "خطأ طباعة", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
            }
        }
''' + m.group(2)
    new_src, n = pat.subn(repl, src, count=1)
    if n > 0:
        open(path, "w", encoding="utf-8").write(new_src)
        print(f"  ✓ الحوار أُضيف بـ regex ({n})")
    else:
        print("  ❌ فشل — تحقق يدوياً")
PYEOF

echo
echo "=== التحقق ==="
echo -n "pendingPrint?.let: "; grep -c 'pendingPrint?.let' "$MAIN"
echo -n "PrintOptionsDialog( في setContent: "; grep -c 'PrintOptionsDialog(' "$MAIN"

echo
echo "=== توازن الأقواس ==="
python3 - <<'PYEOF'
import re
src = open("app/src/main/java/com/smartlawyer/office/MainActivity.kt", encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo
echo "للتراجع: cp ${MAIN}.before-part2-v2 $MAIN"
