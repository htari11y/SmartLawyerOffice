from pathlib import Path
import shutil
import sys

p = Path("app/src/main/java/com/smartlawyer/office/ui/screens/ClientsManagementScreen.kt")
backup = Path(".backups/ClientsManagementScreen.kt.before-phone-picker")
s = p.read_text()

if "ActivityResultContracts.PickContact()" not in s:
    sys.exit("لم أجد آلية PickContact المتوقعة؛ لم يتغير الملف.")

if not backup.exists():
    shutil.copy2(p, backup)

old = '''    val primaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickContact()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            val number = resolvePhoneFromUri(clientDialogContext, uri)
            if (!number.isNullOrBlank()) phone = number
        }
    }
    val secondaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickContact()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            val number = resolvePhoneFromUri(clientDialogContext, uri)
            if (!number.isNullOrBlank()) secondaryPhone = number
        }
    }'''

new = '''    val primaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                val number = resolvePhoneFromUri(clientDialogContext, uri)
                if (!number.isNullOrBlank()) phone = number
            }
        }
    }
    val secondaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                val number = resolvePhoneFromUri(clientDialogContext, uri)
                if (!number.isNullOrBlank()) secondaryPhone = number
            }
        }
    }'''

if s.count(old) != 1:
    sys.exit("تعذر مطابقة مشغلي الهاتف الأساسي والإضافي؛ لم يتغير الملف.")

s = s.replace(old, new, 1)

s = s.replace(
    'primaryContactPicker.launch(null)',
    '''primaryContactPicker.launch(
                            android.content.Intent(
                                android.content.Intent.ACTION_PICK,
                                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                            )
                        )''',
    1
)

s = s.replace(
    'secondaryContactPicker.launch(null)',
    '''secondaryContactPicker.launch(
                            android.content.Intent(
                                android.content.Intent.ACTION_PICK,
                                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                            )
                        )''',
    1
)

if "primaryContactPicker.launch(null)" in s or "secondaryContactPicker.launch(null)" in s:
    sys.exit("لم يتم تحديث استدعاء أحد الحقلين؛ لم يُكتب الملف.")

# استبدال دالة القراءة القديمة بدالة تقرأ صف رقم الهاتف المختار فقط.
marker = "private fun resolvePhoneFromUri("
start = s.find(marker)
if start < 0:
    sys.exit("لم أجد دالة قراءة رقم الهاتف؛ لم يُكتب الملف.")

brace = s.find("{", start)
depth = 0
end = None
for i in range(brace, len(s)):
    if s[i] == "{":
        depth += 1
    elif s[i] == "}":
        depth -= 1
        if depth == 0:
            end = i + 1
            break

if end is None:
    sys.exit("تعذر تحديد نهاية دالة قراءة الرقم؛ لم يُكتب الملف.")

helper = '''private fun resolvePhoneFromUri(
    context: android.content.Context,
    uri: android.net.Uri
): String? {
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                if (index >= 0) cursor.getString(index)?.trim()?.takeIf { it.isNotBlank() }
                else null
            } else null
        }
    }.getOrNull()
}'''

s = s[:start] + helper + s[end:]
p.write_text(s)

print("تم تعديل اختيار الرقم الأساسي والإضافي.")
print("أصبح الاختيار من قائمة أرقام الهاتف مباشرة.")
print("القراءة تقتصر على الرقم المحدد دون استيراد الاسم أو بيانات أخرى.")
print(f"النسخة الاحتياطية: {backup}")
