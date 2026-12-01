#!/usr/bin/env bash
# 监控 21:14:00 的闹钟：活动区通知数变化 + 截图 + 日志
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
count() {
  $ADB shell "dumpsys notification --noredact > /sdcard/p.txt; sed -n '2,/mArchive=/p' /sdcard/p.txt | grep -a -c 'StatusBarNotification(pkg=com.lighttodo'" 2>/dev/null | tr -d '\r'
}
flags() {
  $ADB shell "sed -n '2,/mArchive=/p' /sdcard/p.txt | grep -a -o 'flags=[A-Z_|]*' | sort | uniq -c | tr '\n' ';'" 2>/dev/null | tr -d '\r'
}
$ADB logcat -c
$ADB shell input keyevent KEYCODE_HOME; sleep 1
echo "start $($ADB shell date '+%H:%M:%S' | tr -d '\r')"
# 阶段1：稀疏轮询
while :; do
  T=$($ADB shell date '+%H:%M:%S' | tr -d '\r')
  case "$T" in 21:13:5*|21:14:*|21:15:*) break;; esac
  echo "$T pre active=$(count)"
  sleep 5
done
# 阶段2：每秒轮询
LAST=""
for i in $(seq 1 120); do
  T=$($ADB shell date '+%H:%M:%S' | tr -d '\r')
  N=$(count)
  [ "$N" != "$LAST" ] && { echo "$T active=$N [$(flags)]"; LAST=$N; }
  case "$T" in
    21:14:03|21:14:06|21:14:12) $ADB exec-out screencap -p > tools/alarm_${T//:/}.png;;
  esac
  case "$T" in 21:15:00) break;; esac
  sleep 1
done
echo "=== 活动区我方条目"
$ADB shell "sed -n '2,/mArchive=/p' /sdcard/p.txt | grep -a -A4 'StatusBarNotification(pkg=com.lighttodo' | head -20"
echo "=== logcat LightTodoReminder"
$ADB logcat -d -s LightTodoReminder:* 2>&1 | tail -30
echo "=== logcat lighttodo(过滤)"
$ADB logcat -d 2>&1 | grep -a -i lighttodo | grep -a -viE "ActivityTaskManager|WindowManager|Transition|Relayout|AppsFilter|osense|OomAdjuster|UserAware" | tail -20
echo "=== systemui chip / seedling"
$ADB shell "dumpsys activity service com.android.systemui/.SystemUIService" 2>/dev/null > /sdcard/s.txt
$ADB shell "grep -a -i -c lighttodo /sdcard/s.txt"
$ADB shell "grep -a -oE 'mHasPrimaryOngoingActivity=[a-z]+|mHasSecondaryOngoingActivity=[a-z]+' /sdcard/s.txt | head -4"
$ADB shell "grep -a -i -E 'seedling.*lighttodo|lighttodo.*seedling' /sdcard/s.txt | head -5"
$ADB shell input keyevent KEYCODE_HOME; sleep 2
$ADB shell cmd statusbar expand-notifications; sleep 3
$ADB exec-out screencap -p > tools/alarm_shade.png
$ADB shell cmd statusbar collapse
echo "done"
