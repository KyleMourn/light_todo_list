#!/bin/bash
# T1 观测器（只读采样，不触碰界面）：每 30 秒记录一次提醒通知 / REMINDER 闹钟 / 前台 Activity
A="./.android-sdk/platform-tools/adb.exe"
S="3B166100MZC00000"
LOG=tools/t1_watch.log
END=$(date -d '2026-12-02 00:55:00' +%s)
: > "$LOG"
echo "[boot] now=$(date +%T) end=$(date -d @$END +%T)" >> "$LOG"
while [ $(date +%s) -lt $END ]; do
  T=$($A -s $S shell date +%H:%M:%S 2>/dev/null | tr -d '\r')
  N=$($A -s $S shell "dumpsys notification --noredact 2>/dev/null | grep -a -c 'pkg=com.lighttodo.app'" 2>/dev/null | tr -d '\r')
  NT=$($A -s $S shell "dumpsys notification --noredact 2>/dev/null | grep -a -A3 'pkg=com.lighttodo.app' | grep -a -E 'android.title|android.text|channel=' | head -5" 2>/dev/null | tr -d '\r' | tr '\n' '~' | cut -c1-220)
  AL=$($A -s $S shell "dumpsys alarm 2>/dev/null | grep -a -A4 'tag=\*walarm\*:com.lighttodo.app.action.REMINDER' | grep -a -E 'origWhen=|windowLength|policyWhenElapsed' | head -3" 2>/dev/null | tr -d '\r' | tr '\n' '~' | cut -c1-200)
  F=$($A -s $S shell "dumpsys window 2>/dev/null | grep -a mCurrentFocus | tail -1" 2>/dev/null | tr -d '\r' | sed 's/.*u0 //')
  echo "[$T] notif=$N [$NT] alarm=[$AL] focus=$F" >> "$LOG"
  sleep 30
done
echo "[done] $(date +%T)" >> "$LOG"
