#!/usr/bin/env bash
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
$ADB shell input keyevent KEYCODE_HOME; sleep 1
$ADB logcat -c
$ADB logcat -v time > tools/lc_all.txt 2>&1 &
LCPID=$!
sleep 3
NOW=$($ADB shell date +%s%3N | tr -d '\r')
$ADB shell am broadcast -a com.lighttodo.app.action.REMINDER -n com.lighttodo.app/.reminder.ReminderReceiver --ei list_id 27 --el todo_id 1 --ei reminder_stage 0 --el reminder_trigger_at $NOW >/dev/null 2>&1
echo "broadcast done at $($ADB shell date '+%H:%M:%S' | tr -d '\r')"
for i in $(seq 1 12); do
  sleep 1
  C=$($ADB shell "dumpsys notification --noredact | sed -n '2,/mArchive=/p' | grep -a -c 'StatusBarNotification(pkg=com.lighttodo'" | tr -d '\r')
  echo "t+$i active=$C"
done
kill $LCPID 2>/dev/null
wait $LCPID 2>/dev/null
echo "=== log size: $(wc -l < tools/lc_all.txt)"
echo "=== lines mentioning our pkg"
grep -a -i "lighttodo" tools/lc_all.txt | head -40
