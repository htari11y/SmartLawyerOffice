#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

DOC="app/src/main/java/com/smartlawyer/office/domain/documents/DocumentConverterAndPrinter.kt"
cp -f "$DOC" "${DOC}.before-fix"

python3 - <<'PYEOF'
import re
path = "app/src/main/java/com/smartlawyer/office/domain/documents/DocumentConverterAndPrinter.kt"
src = open(path, encoding="utf-8").read()

# (أ) colWidth — تحويل colCount إلى Float
old1 = "val colWidth = contentWidth.toFloat() / colCount"
new1 = "val colWidth = contentWidth.toFloat() / colCount.toFloat()"
if old1 in src:
    src = src.replace(old1, new1, 1)
    print("  ✓ إصلاح colWidth (Float / Float)")
else:
    print("  ⚠ colWidth غير موجودة بهذا الشكل")

# (ب) نقل drawRow قبل startNewPage
# نبحث عن تعريف drawRow كاملاً وننقله
drawrow_start = src.find("            fun drawRow(")
if drawrow_start == -1:
    print("  ⚠ لم يُعثر على fun drawRow")
else:
    # نهاية drawRow — نبحث عن "            }" التالية لمستوى 12 مسافة بعد drawRow
    # الأفضل: نطبع المكان ونتعامل يدوياً
    print(f"  📍 drawRow موجودة في الموضع {drawrow_start}")

# ننقل startNewPage بعد drawRow — الأسهل: نجد بداية startNewPage
startnew_start = src.find("            fun startNewPage()")
if startnew_start == -1:
    print("  ⚠ لم يُعثر على fun startNewPage")
else:
    print(f"  📍 startNewPage في الموضع {startnew_start}")

# حاليًا: startNewPage (قبل) ثم drawRow (بعد) — نُبدّل
# نبحث عن كتلة startNewPage كاملة: من "fun startNewPage()" إلى "            }"
# نبحث عن نهاية startNewPage — أول "            }\n" بعد startnew_start
end_startnew = src.find("\n            }\n", startnew_start)
if end_startnew == -1:
    print("  ⚠ لم يُعثر على نهاية startNewPage")
else:
    startnew_block = src[startnew_start:end_startnew + len("\n            }\n")]

    # نبحث عن نهاية drawRow: من drawrow_start إلى أول "            }\n" بعدها
    # لكن drawRow تحتوي على "}" داخلية (for, if) — نحتاج عدّ الأقواس
    # الأفضل: نبحث عن الكتلة بين "fun drawRow(" ونهايتها — نستخدم المسافات
    # drawRow يبدأ بـ 12 مسافة، وينتهي بـ "            }" (12 مسافة)
    # نبحث عن "            }\n" التالية
    end_drawrow = src.find("\n            }\n", drawrow_start)
    if end_drawrow == -1:
        print("  ⚠ لم يُعثر على نهاية drawRow")
    else:
        drawrow_block = src[drawrow_start:end_drawrow + len("\n            }\n")]

        # نُبدّل: نضع drawRow قبل startNewPage
        # 1) نحذف كتلتَي startNewPage و drawRow من مكانهما
        src_removed = src[:startnew_start] + src[end_drawrow + len("\n            }\n"):]
        # 2) نُدخل drawRow ثم startNewPage في موضع startnew_start
        src_new = src[:startnew_start] + drawrow_block + "\n" + startnew_block + src[end_drawrow + len("\n            }\n"):]

        # تحقق: هل الملف سليم؟
        src = src_new
        print("  ✓ نقل drawRow قبل startNewPage")

open(path, "w", encoding="utf-8").write(src)
print("  ✅ تم")
PYEOF

echo
echo "=== التحقق ==="
echo -n "colCount.toFloat: "; grep -c 'colCount.toFloat()' "$DOC"
echo -n "fun drawRow قبل startNewPage: "
DRAW_POS=$(grep -n 'fun drawRow' "$DOC" | head -1 | cut -d: -f1)
START_POS=$(grep -n 'fun startNewPage' "$DOC" | head -1 | cut -d: -f1)
echo "drawRow=$DRAW_POS, startNewPage=$START_POS ($([ $DRAW_POS -lt $START_POS ] && echo '✓' || echo '❌'))"

echo
echo "توازن الأقواس:"
python3 - <<'PYEOF'
import re
src = open("app/src/main/java/com/smartlawyer/office/domain/documents/DocumentConverterAndPrinter.kt", encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo
echo "للتراجع: cp ${DOC}.before-fix $DOC"
