#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

HFILE="app/src/main/java/com/smartlawyer/office/ui/screens/HearingsAndSettingsScreens.kt"
cp -f "$HFILE" "${HFILE}.before-commit5-3"

python3 - <<'PYEOF'
path = "app/src/main/java/com/smartlawyer/office/ui/screens/HearingsAndSettingsScreens.kt"
src = open(path, encoding="utf-8").read()

# (أ) إضافة clients parameter في HearingsAndDeadlinesScreen
old1 = '''fun HearingsAndDeadlinesScreen(
    cases: List<CaseUiItem>,
    hearings: List<UpcomingHearingUiModel>,
    onScheduleHearing:'''

new1 = '''fun HearingsAndDeadlinesScreen(
    cases: List<CaseUiItem>,
    hearings: List<UpcomingHearingUiModel>,
    clients: List<com.smartlawyer.office.data.local.ClientEntity> = emptyList(),
    onScheduleHearing:'''

if old1 in src:
    src = src.replace(old1, new1, 1)
    print("  ✓ clients parameter")
else:
    print("  ⚠ لم يُعثر على fun HearingsAndDeadlinesScreen signature")

# (ب) تمرير clientPhone إلى HearingAlertCard
old2 = '''                    HearingAlertCard(
                        hearing = item,
                        onUpdateClick = { selectedHearingForUpdate = item },
                        onAttachClick = {
                            attachmentTarget = item
                            attachmentPicker.launch(arrayOf("*/*"))
                        }
                    )'''

new2 = '''                    val clientPhone = clients.firstOrNull { it.fullName == item.clientName }?.phone ?: ""
                    HearingAlertCard(
                        hearing = item,
                        onUpdateClick = { selectedHearingForUpdate = item },
                        onAttachClick = {
                            attachmentTarget = item
                            attachmentPicker.launch(arrayOf("*/*"))
                        },
                        clientPhone = clientPhone
                    )'''

if old2 in src:
    src = src.replace(old2, new2, 1)
    print("  ✓ clientPhone في HearingAlertCard")
else:
    print("  ⚠ لم يُعثر على HearingAlertCard call — تحقق يدوياً")

open(path, "w", encoding="utf-8").write(src)
PYEOF

echo
echo "=== التحقق ==="
echo -n "clients parameter: "; grep -c 'clients: List' "$HFILE"
echo -n "clientPhone: "; grep -c 'clientPhone' "$HFILE"

echo "للتراجع: cp ${HFILE}.before-commit5-3 $HFILE"
