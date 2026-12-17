#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CFILE="app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
cp -f "$CFILE" "${CFILE}.before-cases-phase1"

python3 - <<'PYEOF'
import re
path = "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
src = open(path, encoding="utf-8").read()

# نبحث عن زر الطباعة في شريط التحديد — كتلة Button كاملة
pat = re.compile(
    r'\n\s*Button\s*\(\s*onClick\s*=\s*\{[^}]*onPrintSelected\(selectedCaseIds\.toList\(\)\)\s*\}\s*,\s*enabled\s*=\s*selectedCaseIds\.isNotEmpty\(\)\s*\)\s*\{\s*Text\("طباعة"\)\s*\}',
    re.DOTALL
)

m = pat.search(src)
if m:
    new_src = src[:m.start()] + src[m.end():]
    open(path, "w", encoding="utf-8").write(new_src)
    print("  ✓ حذف زر الطباعة المكرر من CasesAndClientsScreen")
else:
    print("  ⚠ لم يُعثر على زر الطباعة")
PYEOF

echo
echo "=== التحقق ==="
echo -n "Text(\"طباعة\") count: "; grep -c 'Text("طباعة")' "$CFILE" || true

echo
echo "=== توازن الأقواس (مع احترام strings) ==="
python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
src = open(path, encoding="utf-8").read()

def strip_comments(src):
    out = []
    i = 0
    in_str = False
    in_line_comment = False
    in_block_comment = False
    while i < len(src):
        c = src[i]
        n = src[i+1] if i+1 < len(src) else ''
        if in_line_comment:
            if c == '\n':
                in_line_comment = False
                out.append(c)
            i += 1
            continue
        if in_block_comment:
            if c == '*' and n == '/':
                in_block_comment = False
                i += 2
                continue
            i += 1
            continue
        if in_str:
            if c == '\\':
                out.append(c)
                if i+1 < len(src):
                    out.append(n)
                    i += 2
                    continue
            elif c == '"':
                in_str = False
                out.append(c)
            else:
                out.append(c)
            i += 1
            continue
        if c == '"':
            in_str = True
            out.append(c)
            i += 1
            continue
        if c == '/' and n == '/':
            in_line_comment = True
            i += 2
            continue
        if c == '/' and n == '*':
            in_block_comment = True
            i += 2
            continue
        out.append(c)
        i += 1
    return ''.join(out)

cleaned = strip_comments(src)
diff = cleaned.count('(') - cleaned.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo
echo "=== للتراجع ==="
echo "  cp ${CFILE}.before-cases-phase1 $CFILE"
