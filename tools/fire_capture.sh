#!/bin/bash
# 在提醒到点后连续采样：通知 / 灵动岛(LiveAlertModel) / 闹钟 / 截图
A="./.android-sdk/platform-tools/adb.exe"
S="192.168.137.58:43791"
OUT=tools/fire1.txt
: > $OUT
snap() {
  echo "===== $1  device=$($A -s $S shell date +%H:%M:%S | tr -d '\r')" >> $OUT
  echo "-- notif:" >> $OUT
  $A -s $S shell "dumpsys notification --noredact" 2>/dev/null | grep -a -A3 "pkg=com.lighttodo.app" | grep -aE "NotificationRecord|id=|tag=|flags=|actions=|android.text=" | head -12 | tr -d '\r' >> $OUT
  echo "-- island:" >> $OUT
  $A -s $S logcat -d -v time 2>/dev/null | grep -a "LiveAlertModel" | tail -4 | tr -d '\r' >> $OUT
  echo "-- alarms:" >> $OUT
  $A -s $S shell dumpsys alarm 2>/dev/null | grep -a -B4 "walarm\*:com.lighttodo.app.action.REMINDER" | grep -a -oE "Alarm\{[0-9a-f]+ type [01] origWhen [0-9]+|RTC_WAKEUP #[0-9]+ origWhen [0-9]+" | tr -d '\r' >> $OUT
  $A -s $S exec-out screencap -p > tools/fire1_$1.png
}
hos=$($A -s $S shell date +%H:%M:%S | tr -d '\r')
echo "start at $hos" >> $OUT
# 睡到 16:05:35
while :; do
  now=$($A -s $S shell date +%H:%M:%S | tr -d '\r')
  [ "$now" \> "16:05:35" ] && break
  sleep 5
done
snap t0
sleep 60; snap t60
sleep 60; snap t120
echo "done" >> $OUT
