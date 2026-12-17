#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CASES="app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
MAIN="app/src/main/java/com/smartlawyer/office/MainActivity.kt"
VM="app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"

for f in "$CASES" "$MAIN" "$VM"; do
  cp -f "$f" "${f}.before-clients-contact"
done
echo "💾 نسخ احتياطية: .before-clients-contact"

# ============================================================
# 1) ViewModel — liveClientsList
# ============================================================
echo "[1/3] ViewModel: liveClientsList"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
src = open(path, encoding="utf-8").read()

if "val liveClientsList" in src:
    print("    ⚠ موجود بالفعل — تخطي")
else:
    marker = "val liveCasesList: StateFlow<List<CaseUiItem>> = repository.observeAllCases()"
    if marker not in src:
        print("    ❌ لم يُعثر على liveCasesList")
        raise SystemExit(1)
    addition = marker + "\n    val liveClientsList: StateFlow<List<ClientEntity>> = db.clientDao().observeClients(includeArchived = false)"
    src = src.replace(marker, addition, 1)
    # تأكد من وجود استيراد ClientEntity
    if "import com.smartlawyer.office.data.local.ClientEntity" not in src:
        # أضف بعد آخر import
        import re
        m = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
        pos = m.end()
        src = src[:pos] + "\nimport com.smartlawyer.office.data.local.ClientEntity" + src[pos:]
        print("    ✓ استيراد ClientEntity أُضيف")
    open(path, "w", encoding="utf-8").write(src)
    print("    ✓ liveClientsList أُضيف")
PYEOF

# ============================================================
# 2) CasesAndClientsScreen — parameter clients + dropdown
# ============================================================
echo "[2/3] CasesAndClientsScreen: clients parameter + dropdown"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
src = open(path, encoding="utf-8").read()

# (a) أضف parameter clients
old_sig = "    cases: List<CaseUiItem>,\n    onAddNewCase:"
new_sig = "    cases: List<CaseUiItem>,\n    clients: List<com.smartlawyer.office.data.local.ClientEntity> = emptyList(),\n    onAddNewCase:"
if "clients: List<com.smartlawyer.office.data.local.ClientEntity>" not in src:
    if old_sig in src:
        src = src.replace(old_sig, new_sig, 1)
        print("    ✓ parameter clients أُضيف")
    else:
        print("    ⚠ لم يُعثر على توقيع cases — تحقق يدوياً")
else:
    print("    ⚠ parameter clients موجود بالفعل")

# (b) مرّر clients إلى AddCaseDialog
src = src.replace(
    "AddCaseDialog(\n            onDismiss = { showAddDialog = false },",
    "AddCaseDialog(\n            clients = clients,\n            onDismiss = { showAddDialog = false },",
    1
)
print("    ✓ تمرير clients إلى AddCaseDialog")

# (c) عدّل AddCaseDialog ليستقبل clients + dropdown
old_dlg_sig = "fun AddCaseDialog(\n    onDismiss: () -> Unit,"
if "fun AddCaseDialog(\n    clients: List<com.smartlawyer.office.data.local.ClientEntity>," in src:
    print("    ⚠ AddCaseDialog يقبل clients بالفعل")
else:
    if old_dlg_sig in src:
        new_dlg_sig = "fun AddCaseDialog(\n    clients: List<com.smartlawyer.office.data.local.ClientEntity> = emptyList(),\n    onDismiss: () -> Unit,"
        src = src.replace(old_dlg_sig, new_dlg_sig, 1)
        print("    ✓ AddCaseDialog يقبل clients")
    else:
        print("    ⚠ لم يُعثر على AddCaseDialog — تحقق يدوياً")

# (d) ابحث عن OutlinedTextField الخاص بالموكل في AddCaseDialog، واستبدله بـ ExposedDropdownMenuBox
#     نبحث عن "label = { Text(\"الموكل" داخل AddCaseDialog
import re

# نستخدم regex للعثور على OutlinedTextField الذي label = الموكل
client_field_pat = re.compile(
    r'(OutlinedTextField\(\s*\n(?:[^\n]*\n)*?[^\n]*label\s*=\s*\{\s*Text\("الموكل"\)\s*\}(?:[^\n]*\n)*?[^\n]*\))',
    re.MULTILINE
)

def replace_client_field(match):
    block = match.group(1)
    # استخرج value/onValueChange من الكتلة
    v = re.search(r'value\s*=\s*([^,\n]+)', block)
    ov = re.search(r'onValueChange\s*=\s*(\{[^}]+\}|[^,\n]+)', block)
    if not v or not ov:
        return block  # لا نستطيع — نعيد كما هو
    value_expr = v.group(1).strip()
    onchange_expr = ov.group(1).strip()
    new_block = f'''ExposedDropdownMenuBox(
        expanded = clientDropdownExpanded,
        onExpandedChange = {{ if (clients.isNotEmpty()) clientDropdownExpanded = !clientDropdownExpanded }}
    ) {{
        OutlinedTextField(
            value = {value_expr},
            onValueChange = {onchange_expr},
            label = {{ Text("الموكل") }},
            modifier = Modifier.menuAnchor().fillMaxWidth(),
            trailingIcon = {{
                if (clients.isNotEmpty()) {{
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientDropdownExpanded)
                }}
            }},
            singleLine = true
        )
        if (clients.isNotEmpty()) {{
            ExposedDropdownMenu(
                expanded = clientDropdownExpanded,
                onDismissRequest = {{ clientDropdownExpanded = false }}
            ) {{
                clients.forEach {{ c ->
                    DropdownMenuItem(
                        text = {{ Text(c.fullName) }},
                        onClick = {{
                            {onchange_expr}
                            clientDropdownExpanded = false
                        }}
                    )
                }}
            }}
        }}
    }}'''
    return new_block

if "ExposedDropdownMenuBox" not in src:
    new_src, n = client_field_pat.subn(replace_client_field, src, count=1)
    if n > 0:
        src = new_src
        print(f"    ✓ حقل الموكل → ExposedDropdownMenuBox ({n})")
    else:
        print("    ⚠ لم يُعثر على OutlinedTextField للموكل — تحقق يدوياً")
else:
    print("    ⚠ ExposedDropdownMenuBox موجود بالفعل")

# (e) أضف حالة clientDropdownExpanded داخل AddCaseDialog — بعد أول "remember" في الدالة
#     سنجد "var clientName by remember" ونضيف بعده
if "var clientDropdownExpanded" not in src:
    pat_remember = re.compile(r'(var clientName by remember\s*\{[^}]+\})', re.MULTILINE)
    m = pat_remember.search(src)
    if m:
        src = src[:m.end()] + "\n    var clientDropdownExpanded by remember { mutableStateOf(false) }" + src[m.end():]
        print("    ✓ حالة clientDropdownExpanded أُضيفت")
    else:
        print("    ⚠ لم يُعثر على var clientName — أضف يدوياً")

# (f) استيرادات ضرورية
for imp in [
    "import androidx.compose.material3.ExposedDropdownMenuBox",
    "import androidx.compose.material3.ExposedDropdownMenuDefaults",
    "import androidx.compose.material3.DropdownMenuItem",
    "import androidx.compose.material3.ExperimentalMaterial3Api",
]:
    if imp not in src:
        import re
        m = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
        pos = m.end()
        src = src[:pos] + "\n" + imp + src[pos:]
        print(f"    ✓ استيراد {imp.split('.')[-1]} أُضيف")

# (g) أضف @OptIn(ExperimentalMaterial3Api::class) إلى AddCaseDialog
if "fun AddCaseDialog(" in src and "@OptIn(ExperimentalMaterial3Api::class)" not in src[:src.find("fun AddCaseDialog(")+200]:
    # نبحث عن @Composable قبل fun AddCaseDialog
    pat = re.compile(r'(@Composable\s*\nfun\s+AddCaseDialog\s*\()')
    new_src, n = pat.subn(r'@OptIn(ExperimentalMaterial3Api::class)\n\1', src, count=1)
    if n > 0:
        src = new_src
        print("    ✓ @OptIn(ExperimentalMaterial3Api) لـ AddCaseDialog")

open(path, "w", encoding="utf-8").write(src)
PYEOF

# ============================================================
# 3) MainActivity — تمرير clients لـ CasesAndClientsScreen
# ============================================================
echo "[3/3] MainActivity: تمرير liveClients إلى CasesAndClientsScreen"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/MainActivity.kt"
src = open(path, encoding="utf-8").read()

old = """                        "CASES" -> CasesAndClientsScreen(
                            cases = liveCases,"""
new = """                        "CASES" -> CasesAndClientsScreen(
                            cases = liveCases,
                            clients = liveClients,"""

if "clients = liveClients" in src:
    print("    ⚠ clients = liveClients موجود بالفعل")
elif old in src:
    src = src.replace(old, new, 1)
    # أضف تعريف liveClients قبل الاستخدام
    marker = "val liveCases by viewModel.liveCasesList.collectAsState()"
    if "val liveClients" not in src:
        src = src.replace(marker, marker + "\n                val liveClients by viewModel.liveClientsList.collectAsState()", 1)
        print("    ✓ liveClients أُضيف")
    open(path, "w", encoding="utf-8").write(src)
    print("    ✓ clients = liveClients مضاف")
else:
    print("    ⚠ لم يُعثر على الكتلة الحرفية — تحقق يدوياً")
PYEOF

echo
echo "=== التحقق ==="
echo -n "liveClientsList في VM: "; grep -c 'liveClientsList' "$VM"
echo -n "clients parameter في Cases: "; grep -c 'clients: List' "$CASES"
echo -n "ExposedDropdownMenuBox: "; grep -c 'ExposedDropdownMenuBox' "$CASES"
echo -n "clients = liveClients: "; grep -c 'clients = liveClients' "$MAIN"

echo
echo "للتراجع:"
for f in "$CASES" "$MAIN" "$VM"; do
  echo "  cp ${f}.before-clients-contact $f"
done
