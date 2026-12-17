#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CFILE="app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
cp -f "$CFILE" "${CFILE}.before-paren-fix"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
src = open(path, encoding="utf-8").read()

# نبحث عن السطر بدون قوس إغلاق
old = 'wa.data = android.net.Uri.parse("https://wa.me/$intl'
# نتحقق: هل ينتهي بـ ) أم لا؟
# الطريقة: نبحث عن السطر في السياق

# الاحتمال (أ): السطر ينتهي بـ "https://wa.me/$intl" (بدون ))
if 'wa.data = android.net.Uri.parse("https://wa.me/$intl\n' in src:
    new = 'wa.data = android.net.Uri.parse("https://wa.me/$intl")\n'
    src = src.replace(old + '\n', new, 1)
    print("  ✓ إضافة ) بعد $intl")
else:
    # الاحتمال (ب): السطر ينتهي بـ $intl)
    # لكن ) مفقود في مكان آخر
    print("  ⚠ لم يُعثر على النمط الحرفي — تحقق يدوياً")

open(path, "w", encoding="utf-8").write(src)
print("  ✅ تم")
PYEOF

echo
echo "=== التحقق ==="
echo "السطر 395:"
sed -n '393,397p' "$CFILE"

echo
echo "توازن الأقواس:"
python3 - <<'PYEOF'
import re
src = open("app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt", encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo
echo "للتراجع: cp ${CFILE}.before-paren-fix $CFILE"
