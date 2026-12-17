#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

VM="app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
cp -f "$VM" "${VM}.before-print-fix"
echo "💾 نسخة احتياطية: ${VM}.before-print-fix"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
src = open(path, encoding="utf-8").read()

# استبدال الكتلة المكسورة
old_block = '''        docs.forEachIndexed { idx, d ->
            sb.appendLine("${idx + 1}. ${d.title}")
            sb.appendLine("   التصنيف: ${d.category}")
            sb.appendLine("   القضية/الموكل: ${d.caseOrClientInfo}")
            sb.appendLine("   الامتداد: ${d.extension} | الإصدار: ${d.version}")
            sb.appendLine("-".repeat(40))
        }'''

new_block = '''        docs.forEachIndexed { idx, d ->
            sb.appendLine("${idx + 1}. ${d.title}")
            sb.appendLine("   التصنيف: ${d.docCategory}")
            sb.appendLine("   القضية/الموكل: caseId=${d.caseId ?: "—"} | clientId=${d.clientId ?: "—"}")
            sb.appendLine("   الامتداد: ${d.fileExtension} | الإصدار: ${d.version}")
            sb.appendLine("   المسار: ${d.filePath}")
            sb.appendLine("-".repeat(40))
        }'''

if old_block in src:
    src = src.replace(old_block, new_block, 1)
    print("  ✓ استبدال الكتلة المكسورة")
else:
    print("  ⚠ لم يُعثر على الكتلة الحرفية — نحاول الاستبدال الفردي")
    replacements = [
        ("${d.category}", "${d.docCategory}"),
        ('"   القضية/الموكل: ${d.caseOrClientInfo}"', '"   القضية/الموكل: caseId=${d.caseId ?: "—"} | clientId=${d.clientId ?: "—"}"'),
        ("${d.extension}", "${d.fileExtension}"),
    ]
    for old, new in replacements:
        if old in src:
            src = src.replace(old, new, 1)
            print(f"  ✓ {old[:30]}... → {new[:30]}...")
        else:
            print(f"  ❌ لم يُعثر على: {old}")

open(path, "w", encoding="utf-8").write(src)
print("  ✅ تم")
PYEOF

echo
echo "=== التحقق ==="
echo -n "  Unresolved reference للـ category/caseOrClientInfo/extension: "
COUNT=$(grep -cE 'd\.category\b|d\.caseOrClientInfo\b|d\.extension\b' "$VM" || true)
echo "$COUNT"
echo -n "  d.docCategory: "; grep -c 'd\.docCategory' "$VM" || true
echo -n "  d.fileExtension: "; grep -c 'd\.fileExtension' "$VM" || true

echo
echo "الكتلة المعدّلة:"
grep -n -A15 'buildDocumentsPrintText' "$VM" | head -20

echo
echo "للتراجع:"
echo "  cp ${VM}.before-print-fix $VM"
