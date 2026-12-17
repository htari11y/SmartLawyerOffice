#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CLFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
cp -f "$CLFILE" "${CLFILE}.before-commit7"

python3 - <<'PYEOF'
import re
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()

# ============================================================
# (أ) إضافة launchers — بعد var secondaryPhone
# ============================================================
old_remember = '    var secondaryPhone by remember { mutableStateOf(initial?.secondaryPhone ?: "") }'

new_remember = '''    var secondaryPhone by remember { mutableStateOf(initial?.secondaryPhone ?: "") }
    val clientDialogContext = androidx.compose.ui.platform.LocalContext.current
    val primaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickContact()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            runCatching {
                clientDialogContext.contentResolver.query(
                    uri,
                    arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val number = cursor.getString(0).replace(Regex("[^0-9+]"), "")
                        if (number.isNotBlank()) phone = number
                    }
                }
            }
        }
    }
    val secondaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickContact()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            runCatching {
                clientDialogContext.contentResolver.query(
                    uri,
                    arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val number = cursor.getString(0).replace(Regex("[^0-9+]"), "")
                        if (number.isNotBlank()) secondaryPhone = number
                    }
                }
            }
        }
    }'''

if old_remember in src:
    src = src.replace(old_remember, new_remember, 1)
    print("  ✓ launchers — primaryContactPicker + secondaryContactPicker")
else:
    print("  ⚠ لم يُعثر على var secondaryPhone")

# ============================================================
# (ب) تعديل حقل الهاتف الأساسي — إضافة trailingIcon
# ============================================================
old_phone = 'OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف الأساسي (اختياري)") }, singleLine = true)'

new_phone = '''OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("الهاتف الأساسي (اختياري)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { primaryContactPicker.launch(null) }) {
                            Icon(androidx.compose.material.icons.Icons.Default.Phone, contentDescription = "جلب من جهات الاتصال")
                        }
                    }
                )'''

if old_phone in src:
    src = src.replace(old_phone, new_phone, 1)
    print("  ✓ trailingIcon — الهاتف الأساسي")
else:
    print("  ⚠ لم يُعثر على حقل الهاتف الأساسي")

# ============================================================
# (ج) تعديل حقل الهاتف الإضافي — إضافة trailingIcon
# ============================================================
old_phone2 = 'OutlinedTextField(value = secondaryPhone, onValueChange = { secondaryPhone = it }, label = { Text("هاتف إضافي (اختياري)") }, singleLine = true)'

new_phone2 = '''OutlinedTextField(
                    value = secondaryPhone,
                    onValueChange = { secondaryPhone = it },
                    label = { Text("هاتف إضافي (اختياري)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { secondaryContactPicker.launch(null) }) {
                            Icon(androidx.compose.material.icons.Icons.Default.Phone, contentDescription = "جلب من جهات الاتصال")
                        }
                    }
                )'''

if old_phone2 in src:
    src = src.replace(old_phone2, new_phone2, 1)
    print("  ✓ trailingIcon — الهاتف الإضافي")
else:
    print("  ⚠ لم يُعثر على حقل الهاتف الإضافي")

# ============================================================
# (د) استيرادات إضافية
# ============================================================
imports_to_add = [
    "import androidx.compose.material3.IconButton",
    "import androidx.compose.material3.Icon",
]
for imp in imports_to_add:
    if imp not in src:
        m = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
        pos = m.end()
        src = src[:pos] + "\n" + imp + src[pos:]
        print(f"  ✓ استيراد: {imp.split('.')[-1]}")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo
echo "=== التحقق ==="
echo -n "primaryContactPicker: "; grep -c 'primaryContactPicker' "$CLFILE"
echo -n "secondaryContactPicker: "; grep -c 'secondaryContactPicker' "$CLFILE"
echo -n "Contacts icon: "; grep -c 'Icons.Default.Phone' "$CLFILE"
echo -n "IconButton: "; grep -c 'IconButton' "$CLFILE"

echo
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

echo
echo "للتراجع: cp ${CLFILE}.before-commit7 $CLFILE"
