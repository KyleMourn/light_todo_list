#!/usr/bin/env bash
# 端到端验证提醒链路（第 2 版：不做 force-stop，避免系统清掉闹钟）
set -u
A="adb -s 2eeb17a9"
APK="app/build/outputs/apk/debug/app-debug.apk"
LEAD=150
TMP="$(mktemp -d)"
echo "=== 0. 设备时间 ==="
EPOCH=$($A shell date +%s | tr -d '\r')
OFF=$($A shell date +%z | tr -d '\r')
TARGET=$((EPOCH + LEAD))
$A shell date '+%Y-%m-%d %H:%M:%S %z'

echo "=== 1. 先把 App 拉到前台（解除 stopped 状态） ==="
$A shell am start -n com.lighttodo.app/.MainActivity 2>&1 | tail -2
sleep 4

echo "=== 2. 生成 prefs ==="
python - "$OFF" "$TARGET" "$TMP/light_todo.xml" <<'PY'
import sys, json, datetime
off, target, out = sys.argv[1], int(sys.argv[2]), sys.argv[3]
sign = 1 if off[0] == '+' else -1
tz = datetime.timezone(sign * datetime.timedelta(hours=int(off[1:3]), minutes=int(off[3:5])))
dt = datetime.datetime.fromtimestamp(target, tz)
minutes = dt.hour * 60 + dt.minute
items = [
    {"id": 1, "title": "Buy", "done": True, "createdAt": 1796010028673, "updatedAt": 1796029933147,
     "pinned": False, "movedAt": 1796029933147, "order": 0, "column": 0},
    {"id": 2, "title": "Call", "done": False, "createdAt": 1796010032204, "updatedAt": 1796029238148,
     "pinned": False, "movedAt": 1796029238148, "order": 0, "column": 0,
     "reminder": {"timeMinutes": minutes, "repeat": "ONCE", "weekdays": [], "dateEpochDay": 0,
                  "advanceMinutes": 0, "advanceAlsoOnTime": False, "enabled": True,
                  "nextTriggerAt": target * 1000}},
]
body = json.dumps(items, ensure_ascii=False, separators=(',', ':'))
esc = body.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;').replace('"', '&quot;')
xml = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
       "    <boolean name=\"migrated_v2\" value=\"true\" />\n"
       "    <string name=\"list_5\">" + esc + "</string>\n</map>\n")
open(out, 'w', encoding='utf-8').write(xml)
print("reminder minute-of-day =", minutes, " target(ms) =", target * 1000)
PY

echo "=== 3. 覆盖安装（触发 MY_PACKAGE_REPLACED → BootReceiver.rescheduleAll） ==="
$A install -r "$APK" 2>&1 | tail -2
sleep 8

echo "=== 4. 写入 prefs（安装后 App 进程已死，不会被内存态覆盖） ==="
$A shell "run-as com.lighttodo.app sh -c 'cat > shared_prefs/light_todo.xml'" < "$TMP/light_todo.xml"
$A shell run-as com.lighttodo.app cat shared_prefs/light_todo.xml | tail -c 400; echo

echo "=== 5. 再覆盖安装一次，让 rescheduleAll 读到刚写入的提醒 ==="
$A install -r "$APK" 2>&1 | tail -2
sleep 35
echo "--- 已登记的闹钟 ---"
$A shell dumpsys alarm | grep -a -i -B2 -A14 'lighttodo' | head -60
echo "--- 计数 ---"
$A shell dumpsys alarm | grep -a -c -i 'lighttodo'

echo "=== 6. 等闹钟响 ==="
NOW=$($A shell date +%s | tr -d '\r')
WAIT=$((TARGET - NOW + 25))
echo "wait $WAIT s"
if [ "$WAIT" -gt 0 ]; then sleep "$WAIT"; fi
$A shell date

echo "=== 7. 通知 ==="
$A shell dumpsys notification --noredact 2>/dev/null | grep -a -n -E 'com\.lighttodo\.app' | head -20
echo "=== 8. 日志 ==="
$A logcat -d 2>/dev/null | grep -a -E 'LightTodoReminder|LightTodoPerf' | tail -25
echo "=== 9. 落库状态 ==="
$A shell run-as com.lighttodo.app cat shared_prefs/light_todo.xml | tail -c 500; echo
echo "=== 10. 剩余闹钟 ==="
$A shell dumpsys alarm | grep -a -i -B2 -A14 'lighttodo' | head -40
rm -rf "$TMP"
echo "=== done ==="
