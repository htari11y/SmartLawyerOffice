#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

VM="app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
cp -f "$VM" "${VM}.before-commit4-part3"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
src = open(path, encoding="utf-8").read()

# ============================================================
# 1) buildCasesPrintTable — استبدال headers + rows
# ============================================================
old_cases = '''        val headers = listOf(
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
        headers to rows'''

new_cases = '''        val allCols: List<Triple<String, String, (Int, com.smartlawyer.office.data.local.CaseWithClientInfo) -> String>> = listOf(
            Triple("number", "#") { idx, _ -> (idx + 1).toString() },
            Triple("caseNumber", "رقم القضية") { _, row -> row.caseEntity.caseNumber },
            Triple("year", "السنة") { _, row -> row.caseEntity.registrationYear.toString() },
            Triple("client", "الموكل") { _, row -> row.clientName },
            Triple("court", "المحكمة") { _, row -> row.caseEntity.courtOrProsecution },
            Triple("judge", "القاضي") { _, row -> row.caseEntity.judgeName.orEmpty() },
            Triple("subject", "الموضوع") { _, row -> row.caseEntity.subject },
            Triple("opponents", "الخصوم") { _, row -> row.caseEntity.opponentsInfo },
            Triple("status", "الحالة") { _, row -> row.caseEntity.status },
            Triple("stage", "المرحلة") { _, row -> row.caseEntity.litigationStage }
        )
        val activeCols = if (selectedColumns == null) allCols
            else allCols.filter { it.first in selectedColumns }
        val headers = activeCols.map { it.second }
        val rows = cases.mapIndexed { idx, row ->
            activeCols.map { it.third(idx, row) }
        }
        headers to rows'''

if old_cases in src:
    src = src.replace(old_cases, new_cases, 1)
    print("  ✓ buildCasesPrintTable — selectedColumns")
else:
    print("  ⚠ buildCasesPrintTable — لم يُعثر على الكتلة الحرفية")

# ============================================================
# 2) buildHearingsPrintTable — استبدال headers + data
# ============================================================
old_hear = '''        val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale("ar"))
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
        headers to data'''

new_hear = '''        val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale("ar"))
        val allCols: List<Triple<String, String, (Int, com.smartlawyer.office.data.local.HearingWithCaseAndClient) -> String>> = listOf(
            Triple("number", "#") { idx, _ -> (idx + 1).toString() },
            Triple("date", "التاريخ") { _, r -> dateFmt.format(Date(r.hearing.hearingDate)) },
            Triple("time", "الوقت") { _, r -> r.hearing.hearingTime },
            Triple("case", "القضية") { _, r -> "${r.caseNumber}/${r.registrationYear}" },
            Triple("client", "الموكل") { _, r -> r.clientName },
            Triple("court", "المحكمة") { _, r -> r.hearing.courtName ?: r.caseCourt },
            Triple("status", "الحالة") { _, r -> r.hearing.decisionCategory },
            Triple("decision", "قرار المحكمة") { _, r -> r.hearing.courtDecision.orEmpty() },
            Triple("notes", "الملاحظات") { _, r -> r.hearing.notes.orEmpty() },
            Triple("next", "الموعد القادم") { _, r -> r.hearing.nextHearingDate?.let { dateFmt.format(Date(it)) } ?: "—" },
            Triple("postpone", "سبب التأجيل") { _, r -> r.hearing.postponementReason.orEmpty() }
        )
        val activeCols = if (selectedColumns == null) allCols
            else allCols.filter { it.first in selectedColumns }
        val headers = activeCols.map { it.second }
        val data = rows.mapIndexed { idx, r ->
            activeCols.map { it.third(idx, r) }
        }
        headers to data'''

if old_hear in src:
    src = src.replace(old_hear, new_hear, 1)
    print("  ✓ buildHearingsPrintTable — selectedColumns")
else:
    print("  ⚠ buildHearingsPrintTable — لم يُعثر على الكتلة الحرفية")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo
echo "=== التحقق ==="
echo -n "activeCols: "; grep -c 'activeCols' "$VM"
echo -n "selectedColumns: "; grep -c 'selectedColumns' "$VM"

echo
echo "=== توازن الأقواس ==="
python3 - <<'PYEOF'
import re
src = open("app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt", encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo
echo "للتراجع: cp ${VM}.before-commit4-part3 $VM"
