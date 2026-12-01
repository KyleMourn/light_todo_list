#!/usr/bin/env bash
# 设一条 now+3 的提醒，然后每 6s 记录「活动通知列表里我方条目数」和 notify 日志，最后截图
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
count_active() {
  $ADB shell "dumpsys notification --noredact > /sdcard/nd.txt; sed -n '/Notification List:/,/Notification records:/p' /sdcard/nd.txt | grep -a -c 'com.lighttodo.app'"
}
$ADB shell input keyevent KEYCODE_HOME; sleep 1
$ADB logcat -c
bash tools/nav_set3.sh 3
$ADB shell input keyevent KEYCODE_HOME; sleep 2
echo "armed at $($ADB shell date '+%H:%M:%S' | tr -d '\r')"
for i in $(seq 1 30); do
  sleep 6
  TS=$($ADB shell date '+%H:%M:%S' | tr -d '\r')
  N=$(count_active | tr -d '\r')
  L=$($ADB logcat -d -s LightTodoReminder:* 2>&1 | tail -2 | tr '\n' '|')
  echo "$TS active=$N log=$L"
done
$ADB exec-out screencap -p > tools/shot_live_a.png
sleep 6
$ADB exec-out screencap -p > tools/shot_live_b.png
echo "=== active records"
$ADB shell "sed -n '/Notification List:/,/Notification records:/p' /sdcard/nd.txt | grep -a -A3 com.lighttodo.app" | head -20
echo "=== stats"
$ADB shell "dumpsys notification --noredact | grep -a -A6 \"key='com.lighttodo.app'\"" | head -10
