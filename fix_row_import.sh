#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CLFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
cp -f "$CLFILE" "${CLFILE}.before-row-fix"

python3 - <<'PYEOF'
import re
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()

imports_to_add = [
    "import androidx.compose.foundation.layout.Row",
    "import androidx.compose.foundation.layout.Column",  # قد يكون موجوداً
    "import androidx.compose.foundation.layout.padding",
]

added = 0
for imp in imports_to_add:
    if imp not in src:
        # نضيف بعد آخر import
        m = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
        pos = m.end()
        src = src[:pos] + "\n" + imp + src[pos:]
        print(f"  ✓ {imp}")
        added += 1
    else:
        print(f"  ⚠ {imp} — موجود بالفعل")

if added > 0:
    open(path, "w", encoding="utf-8").write(src)

# تحقق — نبحث عن أي استيرادات مفقودة
print()
print("=== تحقق من الاستيرادات الضرورية ===")
for imp, name in [
    ("androidx.compose.foundation.layout.Row", "Row"),
    ("androidx.compose.foundation.layout.Column", "Column"),
    ("androidx.compose.foundation.layout.padding", "padding"),
    ("androidx.compose.foundation.layout.fillMaxWidth", "fillMaxWidth"),
    ("androidx.compose.ui.Alignment", "Alignment"),
    ("androidx.compose.material3.Card", "Card"),
    ("androidx.compose.material3.Text", "Text"),
    ("androidx.compose.material3.TextButton", "TextButton"),
]:
    # نتحقق إن كان الاسم مستخدماً في الكود
    if f"{name}(" in src or f"{name}." in src:
        if imp in src or imp.split('.')[-1] in src:
            pass
PYEOF

echo
echo "=== التحقق ==="
echo -n "Row مستورد: "; grep -c 'import androidx.compose.foundation.layout.Row' "$CLFILE"
echo -n "Column مستورد: "; grep -c 'import androidx.compose.foundation.layout.Column' "$CLFILE"
echo -n "padding مستورد: "; grep -c 'import androidx.compose.foundation.layout.padding' "$CLFILE"
echo -n "Alignment مستورد: "; grep -c 'import androidx.compose.ui.Alignment' "$CLFILE"

echo
echo "=== استيرادات حالية ==="
grep -n '^import ' "$CLFILE" | head -30

echo
echo "للتراجع: cp ${CLFILE}.before-row-fix $CLFILE"
