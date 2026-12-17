#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CFILE="app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
cp -f "$CFILE" "${CFILE}.before-dropdown-fix"
echo "💾 نسخة احتياطية: ${CFILE}.before-dropdown-fix"

python3 - <<'PYEOF'
import re, sys

path = "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
src = open(path, encoding="utf-8").read()

# النمط: OutlinedTextField لـ clientName مع label "اسم الموكل"
old_block = '''OutlinedTextField(
                    value = clientName,
                    onValueChange = { clientName = it },
                    label = { Text("اسم الموكل") },
                    singleLine = true
                )'''

new_block = '''ExposedDropdownMenuBox(
                    expanded = clientDropdownExpanded,
                    onExpandedChange = {
                        if (clients.isNotEmpty()) clientDropdownExpanded = !clientDropdownExpanded
                    }
                ) {
                    OutlinedTextField(
                        value = clientName,
                        onValueChange = { clientName = it },
                        label = { Text("اسم الموكل") },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        trailingIcon = {
                            if (clients.isNotEmpty()) {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientDropdownExpanded)
                            }
                        },
                        singleLine = true
                    )
                    if (clients.isNotEmpty()) {
                        ExposedDropdownMenu(
                            expanded = clientDropdownExpanded,
                            onDismissRequest = { clientDropdownExpanded = false }
                        ) {
                            clients.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.fullName) },
                                    onClick = {
                                        clientName = c.fullName
                                        clientDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }'''

if old_block in src:
    src = src.replace(old_block, new_block, 1)
    print("  ✓ استبدال حقل الموكل بـ ExposedDropdownMenuBox")
else:
    # جرّب regex أوسع (مسافات مختلفة)
    pat = re.compile(
        r'OutlinedTextField\(\s*\n\s*value\s*=\s*clientName\s*,\s*\n\s*onValueChange\s*=\s*\{\s*clientName\s*=\s*it\s*\}\s*,\s*\n\s*label\s*=\s*\{\s*Text\("اسم الموكل"\)\s*\}\s*,\s*\n\s*singleLine\s*=\s*true\s*\n\s*\)',
        re.MULTILINE
    )
    new_src, n = pat.subn(new_block, src, count=1)
    if n > 0:
        src = new_src
        print(f"  ✓ استبدال بـ regex ({n})")
    else:
        print("  ❌ لم يُعثر على حقل الموكل — تحقق يدوياً")
        sys.exit(1)

open(path, "w", encoding="utf-8").write(src)
print("  ✅ تم")
PYEOF

echo
echo "=== التحقق ==="
echo -n "ExposedDropdownMenuBox: "; grep -c 'ExposedDropdownMenuBox' "$CFILE"
echo -n "اسم الموكل: "; grep -c 'اسم الموكل' "$CFILE"
echo -n "DropdownMenuItem: "; grep -c 'DropdownMenuItem' "$CFILE"
echo -n "clientDropdownExpanded: "; grep -c 'clientDropdownExpanded' "$CFILE"

echo
echo "=== توازن الأقواس ==="
python3 - <<'PYEOF'
import re
path = "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
src = open(path, encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
status = "✅ متوازن" if diff == 0 else f"❌ فرق {diff}"
print(f"  CasesAndClientsScreen.kt: {status}")
PYEOF

echo
echo "الكتلة المعدّلة:"
START=$(grep -n 'ExposedDropdownMenuBox(' "$CFILE" | head -1 | cut -d: -f1)
sed -n "$((START-2)),$((START+35))p" "$CFILE"

echo
echo "للتراجع:"
echo "  cp ${CFILE}.before-dropdown-fix $CFILE"
