#!/usr/bin/env bash
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
$ADB shell am force-stop com.lighttodo.app; sleep 1
$ADB logcat -c
bash tools/nav_set5.sh 3
$ADB shell input keyevent KEYCODE_HOME
START=$(date +%s)
echo "armed at $($ADB shell date '+%H:%M:%S' | tr -d '\r')"
LAST=-1
for i in $(seq 1 150); do
  N=$($ADB shell "dumpsys notification --noredact > /sdcard/p.txt; sed -n '1,/mArchive=/p' /sdcard/p.txt | grep -a -c 'StatusBarNotification(pkg=com.lighttodo'" | tr -d '\r')
  T=$($ADB shell date '+%H:%M:%S' | tr -d '\r')
  EL=$(( $(date +%s) - START ))
  if [ "$N" != "$LAST" ]; then
    echo "$T (+$EL s) active=$N"
    $ADB shell "sed -n '1,/mArchive=/p' /sdcard/p.txt" | grep -a -m1 'StatusBarNotification(pkg=com.lighttodo' | cut -c1-220
    LAST=$N
  fi
  if [ $EL -gt 240 ] && [ $EL -lt 260 ]; then
    $ADB exec-out screencap -p > tools/live_$EL.png
  fi
  sleep 1
done
echo "=== reminder logs"
$ADB logcat -d -s LightTodoReminder:* 2>&1 | tail -25
echo "=== screencaps"
ls tools/live_*.png 2>/dev/null | tail -6
