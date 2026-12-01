#!/usr/bin/env bash
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
$ADB shell input keyevent KEYCODE_HOME; sleep 1
$ADB logcat -c
# 让 app 进程处于活跃状态，避免后台广播被 log 采样丢掉
$ADB shell input tap 632 650; sleep 3
$ADB shell input keyevent KEYCODE_HOME; sleep 2
NOW=$($ADB shell date +%s%3N | tr -d '\r')
echo "broadcast at $($ADB shell date '+%H:%M:%S' | tr -d '\r') trigger=$NOW"
$ADB shell am broadcast -a com.lighttodo.app.action.REMINDER -n com.lighttodo.app/.reminder.ReminderReceiver --ei list_id 27 --el todo_id 1 --ei reminder_stage 0 --el reminder_trigger_at $NOW >/dev/null 2>&1
for i in $(seq 1 40); do
  T=$($ADB shell date '+%H:%M:%S' | tr -d '\r')
  L=$($ADB shell "dumpsys notification --noredact > /sdcard/n5.txt; grep -n -E 'Notification List:|mArchive=' /sdcard/n5.txt | head -2 | tr '\n' ' '")
  R=$($ADB shell "sed -n '1,400p' /sdcard/n5.txt | grep -a -m1 -A1 'StatusBarNotification(pkg=com.lighttodo' | tr '\n' '|' | cut -c1-150")
  echo "$T | $L | $R"
  sleep 1
done
echo "=== LightTodoReminder logs"
$ADB logcat -d -s LightTodoReminder:* 2>&1 | tail -20
echo "=== runtime"
$ADB logcat -d 2>&1 | grep -a -E "lighttodo" | tail -12
