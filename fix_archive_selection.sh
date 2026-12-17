#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

AFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ArchiveAndScannerScreen.kt"
cp -f "$AFILE" "${AFILE}.before-archive-fix"
echo "💾 نسخة احتياطية: ${AFILE}.before-archive-fix"

python3 - <<'PYEOF'
import re, sys

path = "app/src/main/java/com/smartlawyer/office/ui/screens/ArchiveAndScannerScreen.kt"
with open(path, "r", encoding="utf-8") as f:
    src = f.read()
orig = src

# 1. ابحث عن items(items = documents, key = { it.docId }) { d ->
items_pat = re.compile(
    r'items\(\s*\n?\s*items\s*=\s*documents\s*,',
    re.MULTILINE
)
m = items_pat.search(src)
if not m:
    print("❌ لم يُعثر على items(items = documents,")
    sys.exit(1)

card_idx = src.find("Card(", m.end())
if card_idx == -1:
    print("❌ لم يُعثر على Card( بعد items")
    sys.exit(1)

# 2. ابحث عن نهاية Card { ... }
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
    print("❌ لم يُعثر على نهاية Card")
    sys.exit(1)

card_block = src[card_idx:card_end]

# 3a. .clickable { onOpenDocument(d.docId) } → .combinedClickable(...)
clickable_pat = re.compile(
    r'\.clickable\s*\{\s*\n?\s*onOpenDocument\(d\.docId\)\s*\n?\s*\}'
)
replacement_clickable = """.combinedClickable(
            onClick = {
                if (selectionMode) {
                    selectedDocIds = if (d.docId in selectedDocIds)
                        selectedDocIds - d.docId
                    else
                        selectedDocIds + d.docId
                    if (selectedDocIds.isEmpty()) selectionMode = false
                } else {
                    onOpenDocument(d.docId)
                }
            },
            onLongClick = {
                selectionMode = true
                selectedDocIds = selectedDocIds + d.docId
            }
        )"""

new_card_block, n_clicks = clickable_pat.subn(replacement_clickable, card_block)
if n_clicks == 0:
    print("❌ لم يُعثر على .clickable { onOpenDocument(d.docId) }")
    sys.exit(1)
print(f"  ✓ استبدال clickable → combinedClickable ({n_clicks})")

# 3b. containerColor = MaterialTheme.colorScheme.surfaceVariant
color_pat = re.compile(
    r'containerColor\s*=\s*\n?\s*MaterialTheme\.colorScheme\.surfaceVariant'
)
replacement_color = """containerColor = if (d.docId in selectedDocIds)
                MaterialTheme.colorScheme.secondaryContainer
            else
                MaterialTheme.colorScheme.surfaceVariant"""

new_card_block2, n_color = color_pat.subn(replacement_color, new_card_block)
if n_color == 0:
    print("❌ لم يُعثر على containerColor = surfaceVariant")
    sys.exit(1)
print(f"  ✓ استبدال containerColor ({n_color})")

# 4. لفّ Card بـ Box + أضف ✓
line_start = src.rfind("\n", 0, card_idx) + 1
indent = src[line_start:card_idx]
if indent.strip() != "":
    indent = "                "

indented_card = "\n".join(
    ("    " + line if line.strip() else line)
    for line in new_card_block2.split("\n")
)

check_block = (
    f"\n{indent}    if (d.docId in selectedDocIds) {{\n"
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

new_src = src[:line_start] + indent + wrapped + src[card_end:]

with open(path, "w", encoding="utf-8") as f:
    f.write(new_src)
print("  ✓ Box + ✓ مضافان")
print("✅ تم التعديل")
PYEOF

echo
echo "=== التحقق ==="
echo -n "  ✓ count: "; grep -c '✓' "$AFILE" || true
echo -n "  Box( count: "; grep -c 'Box(' "$AFILE" || true
echo -n "  .combinedClickable( count: "; grep -c '\.combinedClickable(' "$AFILE" || true
echo -n "  توازن (): "
echo "'(' = $(grep -o '(' "$AFILE" | wc -l), ')' = $(grep -o ')' "$AFILE" | wc -l)"
echo -n "  توازن {}: "
echo "'{' = $(grep -o '{' "$AFILE" | wc -l), '}' = $(grep -o '}' "$AFILE" | wc -l)"

echo
echo "الكتلة المعدّلة (أول 45 سطر من items):"
START=$(grep -n 'items(' "$AFILE" | head -1 | cut -d: -f1)
sed -n "${START},$((START+45))p" "$AFILE"

echo
echo "للتراجع:"
echo "  cp ${AFILE}.before-archive-fix $AFILE"
