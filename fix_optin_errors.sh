#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

echo "=========================================="
echo "  إصلاح @OptIn (3 ملفات)"
echo "=========================================="

# ---------- 1. Archive: @OptIn(ExperimentalMaterial3Api::class) ----------
AFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ArchiveAndScannerScreen.kt"
cp -f "$AFILE" "${AFILE}.before-optin"

echo "[1/3] Archive: @OptIn(ExperimentalMaterial3Api::class)"
python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ArchiveAndScannerScreen.kt"
src = open(path, encoding="utf-8").read()

# عدّل @OptIn الحالي ليضم Material3
old_optin = "@OptIn(ExperimentalFoundationApi::class)"
new_optin = "@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)"

if "ExperimentalMaterial3Api" in src:
    print("    ⚠ موجود بالفعل")
else:
    if old_optin in src:
        src = src.replace(old_optin, new_optin, 1)
        print("    ✓ @OptIn مُوسَّع")
    else:
        print("    ❌ @OptIn(ExperimentalFoundationApi::class) غير موجود")
        raise SystemExit(1)

    # أضف الاستيراد إن لم يكن
    if "import androidx.compose.material3.ExperimentalMaterial3Api" not in src:
        # أضف بعد آخر import
        import re
        m = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
        pos = m.end()
        src = src[:pos] + "\nimport androidx.compose.material3.ExperimentalMaterial3Api" + src[pos:]
        print("    ✓ استيراد ExperimentalMaterial3Api أُضيف")

open(path, "w", encoding="utf-8").write(src)
PYEOF

# ---------- 2. Cases: @OptIn(ExperimentalFoundationApi::class) ----------
CFILE="app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
cp -f "$CFILE" "${CFILE}.before-optin"

echo "[2/3] Cases: @OptIn(ExperimentalFoundationApi::class)"
python3 - <<'PYEOF'
import re
path = "app/src/main/java/com/smartlawyer/office/ui/screens/CasesAndClientsScreen.kt"
src = open(path, encoding="utf-8").read()

if "@OptIn(ExperimentalFoundationApi::class)" in src:
    print("    ⚠ موجود بالفعل")
else:
    # أضف فوق @Composable fun CasesAndClientsScreen
    pat = re.compile(r'(@Composable\s*\nfun\s+CasesAndClientsScreen\s*\()')
    new_src, n = pat.subn(r'@OptIn(ExperimentalFoundationApi::class)\n\1', src, count=1)
    if n == 0:
        print("    ❌ لم يُعثر على @Composable fun CasesAndClientsScreen(")
        raise SystemExit(1)
    src = new_src
    print("    ✓ @OptIn أُضيف")

    # أضف الاستيراد إن لم يكن
    if "import androidx.compose.foundation.ExperimentalFoundationApi" not in src:
        # ضعه بعد combinedClickable
        if "import androidx.compose.foundation.combinedClickable" in src:
            src = src.replace(
                "import androidx.compose.foundation.combinedClickable",
                "import androidx.compose.foundation.combinedClickable\nimport androidx.compose.foundation.ExperimentalFoundationApi",
                1
            )
        else:
            m = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
            pos = m.end()
            src = src[:pos] + "\nimport androidx.compose.foundation.ExperimentalFoundationApi" + src[pos:]
        print("    ✓ استيراد ExperimentalFoundationApi أُضيف")

open(path, "w", encoding="utf-8").write(src)
PYEOF

# ---------- 3. Hearings: @file:OptIn (حل عام) ----------
HFILE="app/src/main/java/com/smartlawyer/office/ui/screens/HearingsAndSettingsScreens.kt"
cp -f "$HFILE" "${HFILE}.before-optin"

echo "[3/3] Hearings: @file:OptIn(ExperimentalFoundationApi::class)"
python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/HearingsAndSettingsScreens.kt"
src = open(path, encoding="utf-8").read()

if "@file:OptIn" in src and "ExperimentalFoundationApi" in src:
    print("    ⚠ @file:OptIn موجود بالفعل")
else:
    # أضف @file:OptIn في بداية الملف (قبل package)
    # لكن Kotlin يطلب @file:OptIn قبل package
    if not src.startswith("@file:OptIn"):
        src = "@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)\n\n" + src
        print("    ✓ @file:OptIn أُضيف في بداية الملف")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo
echo "=========================================="
echo "  التحقق"
echo "=========================================="
echo -n "Archive: ExperimentalMaterial3Api = "; grep -c 'ExperimentalMaterial3Api' "$AFILE"
echo -n "Cases:   ExperimentalFoundationApi = "; grep -c 'ExperimentalFoundationApi' "$CFILE"
echo -n "Hearings: ExperimentalFoundationApi = "; grep -c 'ExperimentalFoundationApi' "$HFILE"

echo
echo "=== تحقق من ظهور @OptIn/imports ==="
echo "Archive @OptIn:"
grep -n '@OptIn' "$AFILE"
echo "Cases @OptIn:"
grep -n '@OptIn' "$CFILE"
echo "Hearings @file:OptIn:"
grep -n '@file:OptIn' "$HFILE" | head -2

echo
echo "للتراجع:"
echo "  cp ${AFILE}.before-optin $AFILE"
echo "  cp ${CFILE}.before-optin $CFILE"
echo "  cp ${HFILE}.before-optin $HFILE"
