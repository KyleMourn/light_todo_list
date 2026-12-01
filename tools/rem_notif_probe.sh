#!/usr/bin/env bash
# 抓取提醒通知本身：种一条 70 秒后的提醒，然后轮询通知栏并截图。
set -u
A="adb -s 2eeb17a9"
APK="app/build/outputs/apk/debug/app-debug.apk"
LEAD=70
TMP="$(mktemp -d)"
EPOCH=$($A shell date +%s | tr -d '\r'); OFF=$($A shell date +%z | tr -d '\r')
TARGET=$((EPOCH + LEAD))
echo "target=$(date -d @$TARGET '+%H:%M:%S') epoch=$EPOCH"
$A shell am start -n com.lighttodo.app/.MainActivity >/dev/null 2>&1; sleep 3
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
    {"id": 2, "title": "给妈妈打电话", "done": False, "createdAt": 1796010032204, "updatedAt": 1796029238148,
     "pinned": False, "movedAt": 1796029238148, "order": 0, "column": 0,
     "reminder": {"timeMinutes": minutes, "repeat": "ONCE", "weekdays": [], "dateEpochDay": 0,
                  "advanceMinutes": 0, "advanceAlsoOnTime": False, "enabled": True,
                  "nextTriggerAt": target * 1000}},
]
body = json.dumps(items, ensure_ascii=False, separators=(',', ':'))
esc = body.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;').replace('"', '&quot;')
open(out, 'w', encoding='utf-8').write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    <boolean name=\"migrated_v2\" value=\"true\" />\n    <string name=\"list_5\">" + esc + "</string>\n</map>\n")
print("minute-of-day", minutes)
PY
$A install -r "$APK" >/dev/null 2>&1
sleep 8
$A shell "run-as com.lighttodo.app sh -c 'cat > shared_prefs/light_todo.xml'" < "$TMP/light_todo.xml"
$A install -r "$APK" >/dev/null 2>&1
sleep 20
echo "--- alarm armed? ---"
$A shell dumpsys alarm | grep -a -A2 'com.lighttodo.app.action.REMINDER' | grep -a -E 'origWhen|tag=' | head -6
for i in $(seq 1 16); do
  sleep 10
  HIT=$($A shell dumpsys notification --noredact 2>/dev/null | grep -a -c -i 'lighttodo')
  echo "t+$((i*10))s hits=$HIT now=$($A shell date +%H:%M:%S)"
  if [ "$HIT" -gt 0 ]; then
    echo "=== 通知记录 ==="
    $A shell dumpsys notification --noredact 2>/dev/null | grep -a -i -B6 -A70 'lighttodo' | head -140
    echo "=== 展开通知栏并截图 ==="
    $A shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 2
    $A exec-out screencap -p > "$TMP/shade.png"; echo "shade png bytes: $(wc -c < "$TMP/shade.png")"
    cp "$TMP/shade.png" "docs/e2e_notification.png" 2>/dev/null || true
    break
  fi
done
echo "=== 落库 ==="
$A shell run-as com.lighttodo.app cat shared_prefs/light_todo.xml | grep -o 'enabled[^,}]*\|nextTriggerAt[^,}]*'
echo "=== 日志 ==="
$A logcat -d 2>/dev/null | grep -a -E 'LightTodoReminder|ReminderReceiver' | tail -15
rm -rf "$TMP"
echo "=== done ==="
