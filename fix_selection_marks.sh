#!/usr/bin/env bash
# fix_selection_marks.sh — يضيف Box + علامة ✓ لبطاقات القضايا والأرشيف
set -euo pipefail
cd ~/SmartLawyerOffice

CASES="app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
ARCHIVE="app/src/main/java/com/smartlawyer/office/ui/screens/ArchiveAndScannerScreen.kt"

# نسخ احتياطية
cp -f "$CASES"   "${CASES}.before-fix-marks"
cp -f "$ARCHIVE" "${ARCHIVE}.before-fix-marks"
echo "💾 نسخ احتياطية: .before-fix-marks"

python3 - <<'PYEOF'
import re, sys

def wrap_card_with_box(path, items_pattern, id_var, select_var):
    """يغلّف Card(...) { ... } داخل items(...) بـ Box + ✓"""
    with open(path, "r", encoding="utf-8") as f:
        src = f.read()
    orig = src

    # 1. ابحث عن بداية الكتلة items(...)
    m = re.search(items_pattern, src)
    if not m:
        print(f"    ❌ لم يُعثر على items في {path}")
        return False
    items_start = m.end()  # ما بعد items(...) {

    # 2. ابحث عن Card( بعد items_start
    card_idx = src.find("Card(", items_start)
    if card_idx == -1:
        print(f"    ❌ لم يُعثر على Card( بعد items في {path}")
        return False

    # 3. ابحث عن نهاية Card { ... } بمطابقة الأقواس
    i = card_idx
    paren_depth = 0
    in_card = False
    card_end = None
    while i < len(src):
        c = src[i]
        if c == '(':
            paren_depth += 1
        elif c == ')':
            paren_depth -= 1
            if paren_depth == 0 and not in_card:
                # تخطَّ المسافات والبحث عن {
                j = i + 1
                while j < len(src) and src[j] in " \t\n\r":
                    j += 1
                if j < len(src) and src[j] == '{':
                    in_card = True
                    brace_depth = 0
                    k = j
                    while k < len(src):
                        if src[k] == '{': brace_depth += 1
                        elif src[k] == '}':
                            brace_depth -= 1
                            if brace_depth == 0:
                                card_end = k + 1
                                break
                        k += 1
                    break
        i += 1

    if card_end is None:
        print(f"    ❌ لم يُعثر على نهاية Card في {path}")
        return False

    card_block = src[card_idx:card_end]

    # 4. ابحث عن indent السطر الذي يبدأ فيه Card
    line_start = src.rfind("\n", 0, card_idx) + 1
    indent = src[line_start:card_idx]
    # indent يجب أن يكون مسافات فقط
    if not indent.strip() == "":
        indent = "        "  # افتراضي 8 مسافات

    # 5. ابنِ الكتلة الجديدة
    # نُزيح card_block بمسافة 4 إضافية (داخلها في Box)
    indented_card = "\n".join(
        ("    " + line if line.strip() else line)
        for line in card_block.split("\n")
    )

    check_block = (
        f"\n{indent}    if ({id_var} in {select_var}) {{\n"
        f"{indent}        Text(\n"
        f'{indent}            text = "✓",\n'
        f"{indent}            modifier = Modifier\n"
        f"{indent}                .align(Alignment.TopEnd)\n"
        f"{indent}                .padding(10.dp),\n"
        f"{indent}            color = MaterialTheme.colorScheme.primary,\n"
        f"{indent}            fontWeight = FontWeight.Bold,\n"
        f"{indent}            fontSize = 18.sp\n"
        f"{indent}        )\n"
        f"{indent}    }}\n"
    )

    wrapped = (
        f"Box(modifier = Modifier.fillMaxWidth()) {{\n"
        f"{indent}    " + indented_card.lstrip() + "\n"
        f"{check_block}"
        f"{indent}}}"
    )

    # استبدل من line_start حتى card_end
    new_src = src[:line_start] + indent + wrapped + src[card_end:]

    if new_src == orig:
        print(f"    ⚠ لا تغيير (ربما البنية مختلفة)")
        return False

    with open(path, "w", encoding="utf-8") as f:
        f.write(new_src)
    print(f"    ✅ تم")
    return True

print("=== القضايا ===")
pat_cases = re.compile(r'items\s*\(\s*filteredCases\s*,\s*key\s*=\s*\{\s*it\.caseId\s*\}\s*\)\s*\{')
ok1 = wrap_card_with_box(
    "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt",
    pat_cases,
    "item.caseId",
    "selectedCaseIds",
)

print("=== الأرشيف ===")
pat_archive = re.compile(r'items\s*\(\s*documents\s*,\s*key\s*=\s*\{\s*it\.docId\s*\}\s*\)\s*\{')
ok2 = wrap_card_with_box(
    "app/src/main/java/com/smartlawyer/office/ui/screens/ArchiveAndScannerScreen.kt",
    pat_archive,
    "d.docId",
    "selectedDocIds",
)

sys.exit(0 if (ok1 and ok2) else 1)
PYEOF

RC=$?

echo
echo "=========================================="
echo "  التحقق بعد التعديل"
echo "=========================================="

for f in "$CASES" "$ARCHIVE"; do
    echo "--- $(basename $f) ---"
    echo -n "  ✓ count: "; grep -c '✓' "$f" || true
    echo -n "  Box count: "; grep -c 'Box(' "$f" || true
    echo -n "  توازن () : "
    echo -n "'('=$(grep -o '(' "$f" | wc -l) "
    echo "' )'=$(grep -o ')' "$f" | wc -l)"
    echo -n "  توازن {}: "
    echo -n "'{'=$(grep -o '{' "$f" | wc -l) "
    echo "'}'=$(grep -o '}' "$f" | wc -l)"
done

echo
echo "RC=$RC (0=نجاح)"
echo
echo "للتراجع:"
echo "  cp ${CASES}.before-fix-marks $CASES"
echo "  cp ${ARCHIVE}.before-fix-marks $ARCHIVE"
exit $RC
