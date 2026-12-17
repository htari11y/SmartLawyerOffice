#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CLFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
cp -f "$CLFILE" "${CLFILE}.before-contact-query-fix"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()

# ---------- 1) إصلاح primaryContactPicker ----------
old_primary = '''    val primaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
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
    }'''

new_primary = '''    val primaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickContact()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            val number = resolvePhoneFromUri(clientDialogContext, uri)
            if (!number.isNullOrBlank()) phone = number
        }
    }'''

if old_primary in src:
    src = src.replace(old_primary, new_primary, 1)
    print("  ✓ primaryContactPicker — استبدال")
else:
    print("  ⚠ primaryContactPicker — لم يُطابق")

# ---------- 2) إصلاح secondaryContactPicker ----------
old_secondary = '''    val secondaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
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

new_secondary = '''    val secondaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickContact()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            val number = resolvePhoneFromUri(clientDialogContext, uri)
            if (!number.isNullOrBlank()) secondaryPhone = number
        }
    }'''

if old_secondary in src:
    src = src.replace(old_secondary, new_secondary, 1)
    print("  ✓ secondaryContactPicker — استبدال")
else:
    print("  ⚠ secondaryContactPicker — لم يُطابق")

# ---------- 3) إضافة الدالة المساعدة resolvePhoneFromUri ----------
if "resolvePhoneFromUri" not in src:
    # نضيفها في نهاية الملف — قبل آخر }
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
    # نضيفها قبل آخر } (نهاية الملف)
    idx = src.rstrip().rfind('\n}')
    if idx != -1:
        src = src[:idx] + helper + src[idx:]
        print("  ✓ resolvePhoneFromUri أُضيفت")
    else:
        print("  ⚠ لم يُعثر على نهاية الملف")

open(path, "w", encoding="utf-8").write(src)
print("  ✅ تم")
PYEOF

echo
echo "=== التحقق ==="
echo -n "resolvePhoneFromUri: "; grep -c 'resolvePhoneFromUri' "$CLFILE"
echo -n "Phone.CONTENT_URI: "; grep -c 'ContactsContract.CommonDataKinds.Phone.CONTENT_URI' "$CLFILE"
echo -n "Data.CONTENT_URI: "; grep -c 'ContactsContract.Data.CONTENT_URI' "$CLFILE"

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
echo "للتراجع: cp ${CLFILE}.before-contact-query-fix $CLFILE"
