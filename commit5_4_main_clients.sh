#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

MAIN="app/src/main/java/com/smartlawyer/office/MainActivity.kt"
cp -f "$MAIN" "${MAIN}.before-commit5-4"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/MainActivity.kt"
src = open(path, encoding="utf-8").read()

# HearingsAndDeadlinesScreen — إضافة clients = liveClients
old = '''                            HearingsAndDeadlinesScreen(
                                cases = liveCases,
                                hearings = filteredHearings,'''

new = '''                            HearingsAndDeadlinesScreen(
                                cases = liveCases,
                                hearings = filteredHearings,
                                clients = liveClients,'''

if old in src:
    src = src.replace(old, new, 1)
    print("  ✓ clients = liveClients")
else:
    print("  ⚠ لم يُعثر على HearingsAndDeadlinesScreen — تحقق يدوياً")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo
echo "=== التحقق ==="
echo -n "clients = liveClients: "; grep -c 'clients = liveClients' "$MAIN"

echo "توازن الأقواس:"
python3 - <<'PYEOF'
import re
src = open("app/src/main/java/com/smartlawyer/office/MainActivity.kt", encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo "للتراجع: cp ${MAIN}.before-commit5-4 $MAIN"
