#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

DFILE="app/src/main/java/com/smartlawyer/office/ui/screens/DashboardScreen.kt"
cp -f "$DFILE" "${DFILE}.before-commit5-2"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/DashboardScreen.kt"
src = open(path, encoding="utf-8").read()

# (أ) إضافة clientPhone parameter + context
old1 = '''fun HearingAlertCard(
    hearing: UpcomingHearingUiModel,
    onUpdateClick: () -> Unit,
    onAttachClick: () -> Unit = {}
) {
    val borderColor = if (hearing.isOverdueMinutes) {'''

new1 = '''fun HearingAlertCard(
    hearing: UpcomingHearingUiModel,
    onUpdateClick: () -> Unit,
    onAttachClick: () -> Unit = {},
    clientPhone: String = ""
) {
    val cardContext = androidx.compose.ui.platform.LocalContext.current
    val borderColor = if (hearing.isOverdueMinutes) {'''

if old1 in src:
    src = src.replace(old1, new1, 1)
    print("  ✓ clientPhone parameter + cardContext")
else:
    print("  ⚠ لم يُعثر على fun HearingAlertCard — قد تكون signature مختلفة")

# (ب) إضافة زر الاتصال — بعد Button "المحضر"
old2 = '''                ) {
                    Text(
                        text = if (hearing.isOverdueMinutes) "تحديث عاجل" else "المحضر",
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }'''

new2 = '''                ) {
                    Text(
                        text = if (hearing.isOverdueMinutes) "تحديث عاجل" else "المحضر",
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
                if (clientPhone.isNotBlank()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Button(
                        onClick = {
                            val intent = android.content.Intent(android.content.Intent.ACTION_DIAL)
                            intent.data = android.net.Uri.parse("tel:${clientPhone.trim()}")
                            cardContext.startActivity(intent)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text("📞", fontSize = 14.sp)
                    }
                }'''

if old2 in src:
    src = src.replace(old2, new2, 1)
    print("  ✓ زر الاتصال في HearingAlertCard")
else:
    print("  ⚠ لم يُعثر على Button المحضر — تحقق يدوياً")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo
echo "=== التحقق ==="
echo -n "clientPhone: "; grep -c 'clientPhone' "$DFILE"
echo -n "ACTION_DIAL: "; grep -c 'ACTION_DIAL' "$DFILE"

echo "للتراجع: cp ${DFILE}.before-commit5-2 $DFILE"
