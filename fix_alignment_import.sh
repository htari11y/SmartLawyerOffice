#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CLFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
cp -f "$CLFILE" "${CLFILE}.before-alignment-fix"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()

# نتحقق: هل Alignment مستورد؟
if "import androidx.compose.ui.Alignment" in src:
    print("  ⚠ Alignment مستورد بالفعل — لا حاجة")
else:
    # نضيف بعد آخر import
    import re
    m = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
    pos = m.end()
    src = src[:pos] + "\nimport androidx.compose.ui.Alignment" + src[pos:]
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ import androidx.compose.ui.Alignment أُضيف")

# تحقق إضافي — Row مستورد؟
if "import androidx.compose.foundation.layout.Row" not in src:
    print("  ⚠ Row قد لا يكون مستورداً — تحقق")
else:
    print("  ✓ Row مستورد")
PYEOF

echo
echo "=== التحقق ==="
grep -n 'import androidx.compose.ui.Alignment' "$CLFILE"
echo -n "Row مستورد: "; grep -c 'import androidx.compose.foundation.layout.Row' "$CLFILE"
echo -n "Alignment في الكود: "; grep -c 'Alignment.CenterVertically' "$CLFILE"

echo
echo "توازن الأقواس:"
python3 - <<'PYEOF'
import re
src = open("app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt", encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo
echo "للتراجع: cp ${CLFILE}.before-alignment-fix $CLFILE"
