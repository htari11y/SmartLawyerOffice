#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CLFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
cp -f "$CLFILE" "${CLFILE}.before-resolver-fn"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()

if "private fun resolvePhoneFromUri" in src:
    print("  ⚠ الدالة موجودة بالفعل — تخطي")
else:
    helper = '''

/** يستخرج رقم هاتف من URI جهة اتصال — بعدة استراتيجيات. */
private fun resolvePhoneFromUri(
    context: android.content.Context,
    uri: android.net.Uri
): String? {
    val cr = context.contentResolver

    // (1) استخراج contactId
    var contactId: String? = null
    runCatching {
        cr.query(
            uri,
            arrayOf(android.provider.ContactsContract.Contacts._ID),
            null, null, null
        )?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(android.provider.ContactsContract.Contacts._ID)
                if (idx >= 0) contactId = c.getString(idx)
            }
        }
    }

    // (2) استعلام Phone.CONTENT_URI بـ contactId
    if (!contactId.isNullOrBlank()) {
        runCatching {
            cr.query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${android.provider.ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                    if (idx >= 0) {
                        val raw = c.getString(idx)
                        if (!raw.isNullOrBlank()) return raw.replace(Regex("[^0-9+]"), "")
                    }
                }
            }
        }
    }

    // (3) استعلام Data.CONTENT_URI كبديل
    if (!contactId.isNullOrBlank()) {
        runCatching {
            cr.query(
                android.provider.ContactsContract.Data.CONTENT_URI,
                arrayOf(android.provider.ContactsContract.Data.DATA1),
                "${android.provider.ContactsContract.Data.CONTACT_ID} = ? AND ${android.provider.ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(contactId, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE),
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val raw = c.getString(0)
                    if (!raw.isNullOrBlank()) return raw.replace(Regex("[^0-9+]"), "")
                }
            }
        }
    }

    return null
}
'''
    idx = src.rstrip().rfind('\n}')
    if idx != -1:
        src = src[:idx] + helper + src[idx:]
        open(path, "w", encoding="utf-8").write(src)
        print("  ✓ resolvePhoneFromUri أُضيفت")
    else:
        print("  ❌ لم يُعثر على نهاية الملف")

PYEOF

echo
echo "=== التحقق ==="
echo -n "resolvePhoneFromUri (يجب 3): "; grep -c 'resolvePhoneFromUri' "$CLFILE" || true
echo -n "Phone.CONTENT_URI (يجب 2): "; grep -c 'CommonDataKinds.Phone.CONTENT_URI' "$CLFILE" || true
echo -n "Data.CONTENT_URI (يجب 1): "; grep -c 'ContactsContract.Data.CONTENT_URI' "$CLFILE" || true

echo
echo "=== توازن الأقواس ==="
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
echo "للتراجع: cp ${CLFILE}.before-resolver-fn $CLFILE"
