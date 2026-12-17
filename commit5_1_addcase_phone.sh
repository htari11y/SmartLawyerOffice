#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CFILE="app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
cp -f "$CFILE" "${CFILE}.before-commit5-1"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
src = open(path, encoding="utf-8").read()

# (أ) إضافة selectedClientPhone + context
old1 = '''    var clientName by remember { mutableStateOf("") }
    var clientDropdownExpanded by remember { mutableStateOf(false) }'''

new1 = '''    var clientName by remember { mutableStateOf("") }
    var selectedClientPhone by remember { mutableStateOf("") }
    var clientDropdownExpanded by remember { mutableStateOf(false) }
    val dialogContext = androidx.compose.ui.platform.LocalContext.current'''

if old1 in src:
    src = src.replace(old1, new1, 1)
    print("  ✓ selectedClientPhone + dialogContext")

# (ب) تعديل onClick في DropdownMenuItem
old2 = '''                                    onClick = {
                                        clientName = c.fullName
                                        clientDropdownExpanded = false
                                    }'''

new2 = '''                                    onClick = {
                                        clientName = c.fullName
                                        selectedClientPhone = c.phone
                                        clientDropdownExpanded = false
                                    }'''

if old2 in src:
    src = src.replace(old2, new2, 1)
    print("  ✓ onClick — selectedClientPhone = c.phone")

# (ج) إضافة زر الاتصال + واتساب — بعد ExposedDropdownMenuBox
# نبحث عن نهاية ExposedDropdownMenuBox — بعد clients.forEach + "}"
# نمط: "                }\n                OutlinedTextField(\n                    value = courtName,"
old3 = '''                        }
                    }
                }
                OutlinedTextField(
                    value = courtName,'''

new3 = '''                        }
                    }
                }
                if (selectedClientPhone.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val intent = android.content.Intent(android.content.Intent.ACTION_DIAL)
                            intent.data = android.net.Uri.parse("tel:${selectedClientPhone.trim()}")
                            dialogContext.startActivity(intent)
                        }, modifier = Modifier.weight(1f)) {
                            Text("📞 اتصال")
                        }
                        OutlinedButton(onClick = {
                            val digits = selectedClientPhone.filter { it.isDigit() }
                            val intl = when {
                                digits.startsWith("967") -> digits
                                digits.startsWith("0") -> "967" + digits.drop(1)
                                else -> "967" + digits
                            }
                            val wa = android.content.Intent(android.content.Intent.ACTION_VIEW)
                            wa.data = android.net.Uri.parse("https://wa.me/$intl")
                            dialogContext.startActivity(wa)
                        }, modifier = Modifier.weight(1f)) {
                            Text("💬 واتساب")
                        }
                    }
                }
                OutlinedTextField(
                    value = courtName,'''

if old3 in src:
    src = src.replace(old3, new3, 1)
    print("  ✓ زر الاتصال + واتساب أُضيف")
else:
    print("  ⚠ لم يُعثر على موضع الحقل courtName — تحقق يدوياً")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo
echo "=== التحقق ==="
echo -n "selectedClientPhone: "; grep -c 'selectedClientPhone' "$CFILE"
echo -n "ACTION_DIAL: "; grep -c 'ACTION_DIAL' "$CFILE"
echo -n "wa.me: "; grep -c 'wa.me' "$CFILE"

echo
echo "توازن الأقواس:"
python3 - <<'PYEOF'
import re
src = open("app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt", encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo "للتراجع: cp ${CFILE}.before-commit5-1 $CFILE"
