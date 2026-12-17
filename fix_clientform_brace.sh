#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CLFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
cp -f "$CLFILE" "${CLFILE}.before-clientform-brace"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()

# النمط: "    )\n\n/** يستخرج" — نضيف } بينهما
old = '''    )

/** يستخرج رقم هاتف'''

new = '''    )
}

/** يستخرج رقم هاتف'''

if old in src:
    src = src.replace(old, new, 1)
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ إضافة } لإغلاق ClientFormDialog")
else:
    print("  ⚠ لم يُعثر على النمط — تحقق يدوياً")

PYEOF

echo
echo "=== التحقق ==="
nl -ba "$CLFILE" | sed -n '260,272p'

echo
echo "=== الأقواس {} ==="
python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()
depth = 0
in_str = False
for i, c in enumerate(src):
    if c == '"' and (i == 0 or src[i-1] != '\\'):
        in_str = not in_str
    elif not in_str:
        if c == '{': depth += 1
        elif c == '}': depth -= 1
print(f"  depth = {depth} {'✅' if depth == 0 else '❌'}")
PYEOF

echo
echo "للتراجع: cp ${CLFILE}.before-clientform-brace $CLFILE"
