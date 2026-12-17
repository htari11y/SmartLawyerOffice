#!/usr/bin/env bash
set -euo pipefail
cd ~/SmartLawyerOffice

VM="app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
cp -f "$VM" "${VM}.before-fix-liveclients"

python3 - <<'PYEOF'
import re
path = "app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt"
src = open(path, encoding="utf-8").read()

# نبحث عن الكتلة الخاطئة بالكامل:
# val liveClientsList: StateFlow<List<ClientEntity>> = db.clientDao().observeClients(includeArchived = false)
#     .map { list -> ... }
#     .stateIn(...)
# ونستبدلها بـ:
# val liveClientsList: StateFlow<List<ClientEntity>> = db.clientDao().observeClients(includeArchived = false)
#     .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

old_block = '''    val liveCasesList: StateFlow<List<CaseUiItem>> = repository.observeAllCases()
    val liveClientsList: StateFlow<List<ClientEntity>> = db.clientDao().observeClients(includeArchived = false)
        .map { list ->
            list.map { item ->
                CaseUiItem(
                    caseId = item.caseEntity.caseId,
                    caseNumber = item.caseEntity.caseNumber,
                    year = item.caseEntity.registrationYear,
                    clientName = item.clientName,
                    courtName = item.caseEntity.courtOrProsecution,
                    judgeName = item.caseEntity.judgeName ?: "غير محدد",
                    stage = item.caseEntity.litigationStage,
                    status = item.caseEntity.status,
                    opponentsInfo = item.caseEntity.opponentsInfo
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())'''

new_block = '''    val liveCasesList: StateFlow<List<CaseUiItem>> = repository.observeAllCases()
        .map { list ->
            list.map { item ->
                CaseUiItem(
                    caseId = item.caseEntity.caseId,
                    caseNumber = item.caseEntity.caseNumber,
                    year = item.caseEntity.registrationYear,
                    clientName = item.clientName,
                    courtName = item.caseEntity.courtOrProsecution,
                    judgeName = item.caseEntity.judgeName ?: "غير محدد",
                    stage = item.caseEntity.litigationStage,
                    status = item.caseEntity.status,
                    opponentsInfo = item.caseEntity.opponentsInfo
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val liveClientsList: StateFlow<List<ClientEntity>> = db.clientDao().observeClients(includeArchived = false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())'''

if old_block in src:
    src = src.replace(old_block, new_block, 1)
    open(path, "w", encoding="utf-8").write(src)
    print("  ✓ إصلاح liveCasesList + liveClientsList")
else:
    print("  ⚠ لم يُعثر على الكتلة الحرفية")
    # جرّب regex أوسع
    pat = re.compile(
        r'    val liveCasesList: StateFlow<List<CaseUiItem>> = repository\.observeAllCases\(\)\s*\n'
        r'    val liveClientsList: StateFlow<List<ClientEntity>> = db\.clientDao\(\)\.observeClients\(includeArchived = false\)\s*\n'
        r'        \.map \{ list ->.*?\n        \.stateIn\(viewModelScope, SharingStarted\.WhileSubscribed\(5000\), emptyList\(\)\)',
        re.DOTALL
    )
    new_src, n = pat.subn(new_block, src, count=1)
    if n > 0:
        src = new_src
        open(path, "w", encoding="utf-8").write(src)
        print(f"  ✓ إصلاح بـ regex ({n})")
    else:
        print("  ❌ فشل — تحقق يدوياً")
PYEOF

echo
echo "=== التحقق ==="
echo "liveCasesList:"
grep -n -A15 'val liveCasesList' "$VM" | head -20
echo
echo "liveClientsList:"
grep -n -A3 'val liveClientsList' "$VM" | head -6

echo
echo "توازن الأقواس:"
python3 - <<'PYEOF'
import re
src = open("app/src/main/java/com/smartlawyer/office/ui/viewmodel/SmartLawyerViewModel.kt", encoding="utf-8").read()
no_block = re.sub(r'/\*.*?\*/', '', src, flags=re.DOTALL)
no_line = re.sub(r'//[^\n]*', '', no_block)
no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', no_line)
diff = no_str.count('(') - no_str.count(')')
print(f"  diff: {diff} {'✅' if diff == 0 else '❌'}")
PYEOF

echo
echo "للتراجع: cp ${VM}.before-fix-liveclients $VM"
