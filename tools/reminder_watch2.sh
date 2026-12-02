#!/bin/bash
# 提醒链路观测器：每 15 秒记录一次「活动通知 / 灵动岛 / REMINDER 闹钟」，并持续保存 logcat 的 LightTodoReminder 日志。
A="./.android-sdk/platform-tools/adb.exe"
S="192.168.137.58:43791"
LOG=tools/reminder_watch2.log
: > $LOG
while true; do
  T=$($A -s $S shell date +%H:%M:%S 2>/dev/null | tr -d '\r')
  N=$($A -s $S shell "dumpsys notification --noredact 2>/dev/null | grep -a -A6 'NotificationRecord' | grep -aE 'pkg=com.lighttodo.app|id=|tag=|flags=|actions='" 2>/dev/null | tr -d '\r' | tr '\n' ';' | cut -c1-400)
  I=$($A -s $S shell "dumpsys activity service SystemUIService 2>/dev/null | grep -a -c 'com.lighttodo.app'" 2>/dev/null | tr -d '\r')
  AL=$($A -s $S shell "dumpsys alarm 2>/dev/null | grep -a -B4 'walarm\*:com.lighttodo.app.action.REMINDER'" 2>/dev/null | grep -a -oE 'Alarm\{[0-9a-f]+ type [01] origWhen [0-9]+' | tr '\n' ' ' | tr -d '\r')
  echo "[$T] notif={$N} island=$I alarms={$AL}" >> $LOG
  sleep 15
done
