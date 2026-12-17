#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CLFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
cp -f "$CLFILE" "${CLFILE}.before-extra-brace-fix"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()

# نبحث عن النمط: "return null\n}\n\n}\n" في نهاية الدالة
old = "    return null\n}\n\n}"

if old in src:
    src = src.replace(old, "    return null\n}", 1)
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ إزالة } الزائد بعد resolvePhoneFromUri")
else:
    # نبحث عن "}\n\n}\n" في نهاية الملف
    old2 = "    return null\n}\n\n}\n"
    if old2 in src:
        src = src.replace(old2, "    return null\n}\n", 1)
        open(path, "w", encoding="utf-8").write(src)
        print("  ✓ إزالة } الزائد (مع newline)")
    else:
        # نحاول: نبحث عن آخر "}\n}\n" في الملف
        idx = src.rstrip().rfind("}\n\n}")
        if idx != -1:
            src = src[:idx] + "}\n}" + src[idx+5:]
            open(path, "w", encoding="utf-8").write(src)
            print("  ✓ إزالة } الزائد (بعد آخر)")
        else:
            print("  ⚠ لم يُعثر على النمط")
PYEOF

echo
echo "=== توازن الأقواس ==="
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
echo "=== نهاية الملف ==="
tail -10 "$CLFILE"

echo
echo "للتراجع: cp ${CLFILE}.before-extra-brace-fix $CLFILE"
