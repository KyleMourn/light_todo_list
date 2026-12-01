#!/usr/bin/env bash
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
$ADB shell am force-stop com.lighttodo.app; sleep 1
$ADB logcat -c
bash tools/nav_set4.sh 2
$ADB shell input keyevent KEYCODE_HOME
echo "armed, now=$($ADB shell date '+%H:%M:%S' | tr -d '\r')"
LAST=-1
for i in $(seq 1 240); do
  T=$($ADB shell date '+%H:%M:%S' | tr -d '\r')
  N=$($ADB shell "dumpsys notification --noredact > /sdcard/p.txt; sed -n '1,/mArchive=/p' /sdcard/p.txt | grep -a -c 'StatusBarNotification(pkg=com.lighttodo'" | tr -d '\r')
  if [ "$N" != "$LAST" ]; then echo "$T active=$N"; LAST=$N; fi
  sleep 1
done
echo "=== reminder logs"
$ADB logcat -d -s LightTodoReminder:* 2>&1 | tail -25
echo "=== app logs"
$ADB logcat -d 2>&1 | grep -a -i lighttodo | tail -15
echo "=== final state"
$ADB shell "sed -n '1,/mArchive=/p' /sdcard/p.txt" | grep -a -A2 'StatusBarNotification(pkg=com.lighttodo' | head -12
$ADB exec-out screencap -p > tools/shot_final.png
