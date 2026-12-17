#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CLFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
cp -f "$CLFILE" "${CLFILE}.before-phone-icon-fix"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()

# نستبدل Icons.Default.Phone بـ Icons.Default.Call
old = "Icons.Default.Phone"
new = "Icons.Default.Call"

count = src.count(old)
if count > 0:
    src = src.replace(old, new)
    open(path, "w", encoding="utf-8").write(src)
    print(f"  ✓ استبدال {count} استخدام: Phone → Call")
else:
    print("  ⚠ لم يُعثر على Icons.Default.Phone")

# نضيف import لـ Icons إذا لزم
if "import androidx.compose.material.icons.Icons" not in src:
    import re
    m = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
    pos = m.end()
    src = src[:pos] + "\nimport androidx.compose.material.icons.Icons" + src[pos:]
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ استيراد Icons أُضيف")

# نضيف import لـ Call إذا لزم
if "import androidx.compose.material.icons.filled.Call" not in src:
    import re
    m = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
    pos = m.end()
    src = src[:pos] + "\nimport androidx.compose.material.icons.filled.Call" + src[pos:]
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ استيراد Call أُضيف")
PYEOF

echo
echo "=== التحقق ==="
echo -n "Icons.Default.Phone (يجب 0): "; grep -c 'Icons.Default.Phone' "$CLFILE"
echo -n "Icons.Default.Call (يجب 2): "; grep -c 'Icons.Default.Call' "$CLFILE"
echo -n "import Icons: "; grep -c 'import androidx.compose.material.icons.Icons' "$CLFILE"
echo -n "import Call: "; grep -c 'import androidx.compose.material.icons.filled.Call' "$CLFILE"

echo
echo "للتراجع: cp ${CLFILE}.before-phone-icon-fix $CLFILE"
