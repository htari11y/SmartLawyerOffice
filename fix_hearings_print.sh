#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

MAIN="app/src/main/java/com/smartlawyer/office/MainActivity.kt"
cp -f "$MAIN" "${MAIN}.before-hearings-table"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/MainActivity.kt"
src = open(path, encoding="utf-8").read()

old = '''                                        runCatching {
                                                    if (selectedId != null) viewModel.buildHearingsPrintText(selectedId)
                                                    else viewModel.buildHearingsPrintText(null)
                                                }.onSuccess { body -> printReport(title, body, docPrinter) }
                                                    .onFailure { error -> Toast.makeText(this@MainActivity, error.message ?: "تعذرت طباعة السجلات", Toast.LENGTH_LONG).show() }'''

new = '''                                        runCatching {
                                                    val rows = viewModel.liveHearingsList.value
                                                    val ids: List<Long> = if (selectedId != null)
                                                        rows.filter { it.caseId == selectedId }.map { it.hearingId }
                                                    else
                                                        rows.map { it.hearingId }
                                                    viewModel.buildHearingsPrintTable(hearingIds = ids)
                                                }.onSuccess { table -> printTableReport(title, table, docPrinter) }
                                                    .onFailure { error -> Toast.makeText(this@MainActivity, error.message ?: "تعذرت طباعة السجلات", Toast.LENGTH_LONG).show() }'''

if old in src:
    src = src.replace(old, new, 1)
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ تحديث onPrintSelected للجلسات → جدول")
else:
    print("  ⚠ لم يُعثر على الكتلة")
PYEOF

echo "=== التحقق ==="
echo -n "buildHearingsPrintTable في MainActivity: "; grep -c 'buildHearingsPrintTable' "$MAIN"
echo -n "buildHearingsPrintText في MainActivity: "; grep -c 'buildHearingsPrintText' "$MAIN"
