#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CFILE="app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
cp -f "$CFILE" "${CFILE}.before-optin-fix2"

python3 - <<'PYEOF'
import re
path = "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
src = open(path, encoding="utf-8").read()

# نبحث عن private fun AddCaseDialog — ونتأكد من وجود @OptIn فوقه
# نطبع الحالة أولاً
pos = src.find("private fun AddCaseDialog")
if pos == -1:
    pos = src.find("fun AddCaseDialog(")
if pos == -1:
    print("  ❌ لم يُعثر على AddCaseDialog")
else:
    # نرى ما قبل 60 حرفاً
    before = src[max(0, pos-60):pos]
    print(f"  قبل AddCaseDialog: ...{before[-50:]!r}")

    # نضيف @OptIn إذا لم يكن موجوداً
    marker = "@OptIn(ExperimentalMaterial3Api::class)"
    if marker not in before:
        # نضيف @OptIn قبل @Composable السابقة
        # نبحث عن @Composable آخر واحد قبل pos
        comp_pos = src.rfind("@Composable", 0, pos)
        if comp_pos != -1 and pos - comp_pos < 100:
            # نُدخل @OptIn قبل @Composable
            src = src[:comp_pos] + marker + "\n" + src[comp_pos:]
            print("  ✓ @OptIn أُضيف قبل @Composable")
        else:
            # نُدخل @OptIn مباشرة قبل fun AddCaseDialog
            src = src[:pos] + marker + "\n" + src[pos:]
            print("  ✓ @OptIn أُضيف قبل fun AddCaseDialog")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo "=== التحقق ==="
grep -n -B2 'AddCaseDialog' "$CFILE" | head -10
echo -n "ExperimentalMaterial3Api: "; grep -c 'ExperimentalMaterial3Api' "$CFILE"
