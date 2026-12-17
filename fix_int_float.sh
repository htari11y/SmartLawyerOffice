#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

DOC="app/src/main/java/com/smartlawyer/office/domain/documents/DocumentConverterAndPrinter.kt"
cp -f "$DOC" "${DOC}.before-int-float"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/domain/documents/DocumentConverterAndPrinter.kt"
src = open(path, encoding="utf-8").read()

old = "if (lay.height > maxH) maxH = lay.height"
new = "if (lay.height > maxH) maxH = lay.height.toFloat()"

if old in src:
    src = src.replace(old, new, 1)
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ إصلاح: maxH = lay.height.toFloat()")
else:
    print("  ⚠ لم يُعثر على الكتلة الحرفية — تحقق يدوياً")

# تحقق من عدم وجود حالات مشابهة
import re
matches = re.findall(r'maxH = \w+\.height\b', src)
if matches:
    print(f"  ⚠ حالات مشابهة متبقية: {matches}")
else:
    print("  ✓ لا حالات مشابهة متبقية")
PYEOF

echo
echo "=== التحقق ==="
grep -n 'maxH = ' "$DOC" | head -5
grep -n 'lay.height' "$DOC" | head -5

echo
echo "توازن الأقواس:"
python3 - <<'PYEOF'
import re
src = open("app/src/main/java/com/smartlawyer/office/domain/documents/DocumentConverterAndPrinter.kt", encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo
echo "للتراجع: cp ${DOC}.before-int-float $DOC"
