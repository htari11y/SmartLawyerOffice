#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

echo "=== المرحلة 1: حذف أزرار الطباعة المكررة ==="

# ============== 1) CasesAndClientsScreen — حذف زر الطباعة من شريط التحديد ==============
echo "[1/3] CasesAndClientsScreen.kt"
CFILE="app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
cp -f "$CFILE" "${CFILE}.before-phase1"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
src = open(path, encoding="utf-8").read()

# احذف زر الطباعة (Button + Text("طباعة")) في شريط التحديد
old = '''                    Button(onClick = {
                        onPrintSelected(selectedCaseIds.toList())
                    }, enabled = selectedCaseIds.isNotEmpty()) {
                        Text("طباعة")
                    }'''

if old in src:
    src = src.replace(old, "", 1)
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ حذف زر الطباعة المكرر")
else:
    print("  ⚠ لم يُعثر على نمط زر الطباعة")
PYEOF

# ============== 2) HearingsAndSettingsScreens — حذف زر الطباعة ==============
echo "[2/3] HearingsAndSettingsScreens.kt"
HFILE="app/src/main/java/com/smartlawyer/office/ui/screens/HearingsAndSettingsScreens.kt"
cp -f "$HFILE" "${HFILE}.before-phase1"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/HearingsAndSettingsScreens.kt"
src = open(path, encoding="utf-8").read()

old = '''                                    Button(
                                        enabled = selectedHearingIds.isNotEmpty(),
                                        onClick = { onPrintSelected(selectedHearingIds.toList()) }
                                    ) { Text("طباعة") }'''

if old in src:
    src = src.replace(old, "", 1)
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ حذف زر الطباعة المكرر")
else:
    print("  ⚠ لم يُعثر على نمط زر الطباعة")
PYEOF

# ============== 3) ArchiveAndScannerScreen — حذف زر الطباعة ==============
echo "[3/3] ArchiveAndScannerScreen.kt"
AFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ArchiveAndScannerScreen.kt"
cp -f "$AFILE" "${AFILE}.before-phase1"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ArchiveAndScannerScreen.kt"
src = open(path, encoding="utf-8").read()

# احذف زر الطباعة من TopAppBar
old = '''                        Button(
                            enabled = selectedDocIds.isNotEmpty(),
                            onClick = { onPrintSelected(selectedDocIds.toList()) }
                        ) { Text("طباعة") }'''

if old in src:
    src = src.replace(old, "", 1)
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ حذف زر الطباعة المكرر")
else:
    print("  ⚠ لم يُعثر على نمط زر الطباعة")
PYEOF

echo
echo "=== التحقق ==="
echo "--- زر الطباعة المكرر ---"
for f in "$CFILE" "$HFILE" "$AFILE"; do
    name=$(basename "$f")
    count=$(grep -c 'Text("طباعة")' "$f" || true)
    echo "  $name: Text(\"طباعة\") = $count"
done

echo
echo "--- PRINT في onToolbarAction ---"
grep -n '"PRINT"' "$CFILE" "$HFILE" | head -5 || true

echo
echo "--- توازن الأقواس ---"
python3 - <<'PYEOF'
import re
for f in [
    "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt",
    "app/src/main/java/com/smartlawyer/office/ui/screens/HearingsAndSettingsScreens.kt",
    "app/src/main/java/com/smartlawyer/office/ui/screens/ArchiveAndScannerScreen.kt",
]:
    src = open(f, encoding="utf-8").read()
    no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
    no_line = re.sub(r'//[^\n]*', '', no_block)
    no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
    diff = no_str.count('(') - no_str.count(')')
    print(f"  {f.split('/')[-1]}: {'✅' if diff == 0 else f'❌ {diff}'}")
PYEOF

echo
echo "=== للتراجع ==="
echo "  cp ${CFILE}.before-phase1 $CFILE"
echo "  cp ${HFILE}.before-phase1 $HFILE"
echo "  cp ${AFILE}.before-phase1 $AFILE"
