#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CLFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
cp -f "$CLFILE" "${CLFILE}.before-commit5-5"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()

# (أ) إضافة cardContext — نبحث عن بداية Card items
old1 = '''            items(clients, key = { it.clientId }) { c ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelectClient(c) }) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("#${c.serialNumber} • ${c.fullName}", fontWeight = FontWeight.Bold)
                        Text("${c.clientType}${if (c.isArchived) " • مؤرشف" else ""}${if (c.phone.isNotBlank()) " • ${c.phone}" else ""}", fontSize = 12.sp)
                    }
                }
            }'''

new1 = '''            items(clients, key = { it.clientId }) { c ->
                val cardContext = androidx.compose.ui.platform.LocalContext.current
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelectClient(c) }) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("#${c.serialNumber} • ${c.fullName}", fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${c.clientType}${if (c.isArchived) " • مؤرشف" else ""}${if (c.phone.isNotBlank()) " • ${c.phone}" else ""}", fontSize = 12.sp, modifier = Modifier.weight(1f))
                            if (c.phone.isNotBlank()) {
                                androidx.compose.material3.TextButton(onClick = {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_DIAL)
                                    intent.data = android.net.Uri.parse("tel:${c.phone.trim()}")
                                    cardContext.startActivity(intent)
                                }) { Text("📞", fontSize = 14.sp) }
                                androidx.compose.material3.TextButton(onClick = {
                                    val digits = c.phone.filter { it.isDigit() }
                                    val intl = when {
                                        digits.startsWith("967") -> digits
                                        digits.startsWith("0") -> "967" + digits.drop(1)
                                        else -> "967" + digits
                                    }
                                    val wa = android.content.Intent(android.content.Intent.ACTION_VIEW)
                                    wa.data = android.net.Uri.parse("https://wa.me/$intl")
                                    cardContext.startActivity(wa)
                                }) { Text("💬", fontSize = 14.sp) }
                            }
                        }
                    }
                }
            }'''

if old1 in src:
    src = src.replace(old1, new1, 1)
    print("  ✓ زر الاتصال + واتساب في ClientsManagementScreen")
else:
    print("  ⚠ لم يُعثر على items(clients) — تحقق يدوياً")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo
echo "=== التحقق ==="
echo -n "ACTION_DIAL: "; grep -c 'ACTION_DIAL' "$CLFILE"
echo -n "wa.me: "; grep -c 'wa.me' "$CLFILE"

echo "توازن الأقواس:"
python3 - <<'PYEOF'
import re
src = open("app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt", encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo "للتراجع: cp ${CLFILE}.before-commit5-5 $CLFILE"
