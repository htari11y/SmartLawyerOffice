#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

CLFILE="app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
cp -f "$CLFILE" "${CLFILE}.before-lookup-fix"

python3 - <<'PYEOF'
import re
path = "app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt"
src = open(path, encoding="utf-8").read()

# استبدال الدالة resolvePhoneFromUri بأخرى أقوى
# نبحث عن الدالة الحالية
pat = re.compile(
    r'(private fun resolvePhoneFromUri\s*\([^)]*\)\s*:\s*String\?\s*\{).*?(\n\})',
    re.DOTALL
)
m = pat.search(src)
if not m:
    print("  ❌ لم يُعثر على resolvePhoneFromUri")
else:
    new_fn = '''private fun resolvePhoneFromUri(
    context: android.content.Context,
    uri: android.net.Uri
): String? {
    val cr = context.contentResolver
    var contactId: String? = null

    // (1) الأفضل: ContactsContract.Contacts.lookupContact — متوافق مع جميع الأجهزة
    runCatching {
        val lookupUri = android.provider.ContactsContract.Contacts.lookupContact(cr, uri)
        if (lookupUri != null) {
            cr.query(
                lookupUri,
                arrayOf(android.provider.ContactsContract.Contacts._ID),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.ContactsContract.Contacts._ID)
                    if (idx >= 0) contactId = c.getString(idx)
                }
            }
        }
    }

    // (2) الاحتياطي: استعلام مباشر
    if (contactId.isNullOrBlank()) {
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
    }

    // (3) استعلام Phone.CONTENT_URI بـ contactId — النهج الموثوق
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
                    val raw = c.getString(0)
                    if (!raw.isNullOrBlank()) {
                        return raw.replace(Regex("[^0-9+]"), "")
                    }
                }
            }
        }
    }

    // (4) استعلام Data.CONTENT_URI — للتوافق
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
                    if (!raw.isNullOrBlank()) {
                        return raw.replace(Regex("[^0-9+]"), "")
                    }
                }
            }
        }
    }

    return null
}'''
    src = src[:m.start(1)] + new_fn + src[m.end(2):]
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ resolvePhoneFromUri — استبدال بـ lookupContact")

# استيراد ContactsContract
if "import android.provider.ContactsContract" not in src:
    m2 = list(re.finditer(r'^import .+$', src, re.MULTILINE))[-1]
    pos = m2.end()
    src = src[:pos] + "\nimport android.provider.ContactsContract" + src[pos:]
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ استيراد ContactsContract أُضيف")
PYEOF

echo "=== التحقق ==="
grep -c 'lookupContact' "$CLFILE"
grep -c 'resolvePhoneFromUri' "$CLFILE"
