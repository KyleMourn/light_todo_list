#!/usr/bin/env bash
# 每秒记录我方通知是否在活动列表里，最多 100s；全程留 logcat
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
$ADB shell input keyevent KEYCODE_HOME; sleep 1
$ADB logcat -c
bash tools/nav_set3.sh 3
$ADB shell input keyevent KEYCODE_HOME
for i in $(seq 1 60); do
  N=$($ADB shell "dumpsys notification --noredact | sed -n '/Notification List:/,/Notification records:/p' | grep -a -c lighttodo" | tr -d '\r')
  T=$($ADB shell date '+%H:%M:%S' | tr -d '\r')
  if [ "$N" != "0" ]; then echo "$T active=$N"; fi
  sleep 1
done
echo "=== reminder logs"
$ADB logcat -d -s LightTodoReminder:* 2>&1 | tail -30
