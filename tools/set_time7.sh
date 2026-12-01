#!/usr/bin/env bash
# 提醒设置页：必要时先打开 rem_switch，再把时间设成 now+N 分钟
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
dump() { $ADB shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; $ADB exec-out cat /sdcard/d.xml > "$1"; }
locate() { dump tools/ui_tmp.xml; PYTHONIOENCODING=utf-8 python tools/tap_id.py tools/ui_tmp.xml "$1" "$2"; }
wait_tap() {
  local attr=$1 val=$2 t=${3:-15} i=0 xy=""
  while [ $i -lt $t ]; do
    xy=$(locate "$attr" "$val")
    [ -n "$xy" ] && { echo "tap $attr=$val -> $xy"; $ADB shell input tap $xy; sleep 1; return 0; }
    sleep 1; i=$((i+1))
  done
  echo "NOTFOUND $attr=$val"; return 1
}
set_field() {
  wait_tap resource-id "$1" || return 1
  sleep 1
  $ADB shell input keyevent KEYCODE_MOVE_END
  $ADB shell input keyevent KEYCODE_DEL; $ADB shell input keyevent KEYCODE_DEL
  $ADB shell input text "$2"; sleep 1
}
# 未开启提醒时页面没有 rem_time，先打开开关
if [ -z "$(locate resource-id com.lighttodo.app:id/rem_time)" ]; then
  echo "rem_time 不在，先打开 rem_switch"
  wait_tap resource-id com.lighttodo.app:id/rem_switch 10 || exit 1
  sleep 2
fi
NOW=$($ADB shell date | tr -d '\r' | awk '{print $4}')
NH=$(echo "$NOW" | cut -d: -f1); NM=$(echo "$NOW" | cut -d: -f2)
T=$(( 10#$NH * 60 + 10#$NM + ${1:-3} ))
H=$(( T / 60 % 24 )); M=$(( T % 60 ))
printf 'device now=%s target=%02d:%02d\n' "$NOW" "$H" "$M"
wait_tap resource-id com.lighttodo.app:id/rem_time 20 || exit 1
wait_tap content-desc "切换到文字输入模式来输入时间。" 10 || exit 1
set_field android:id/input_hour "$H" || exit 1
set_field android:id/input_minute "$M" || exit 1
$ADB shell input keyevent KEYCODE_BACK; sleep 1
wait_tap resource-id android:id/button1 10 || exit 1
sleep 1
dump tools/ui_after_time.xml
PYTHONIOENCODING=utf-8 python tools/parse_ui.py tools/ui_after_time.xml > tools/ui_after_time.txt 2>&1
grep -a -E "rem_preview|rem_time|rem_alarm" tools/ui_after_time.txt | head -4
$ADB shell "dumpsys alarm | grep -a -A2 lighttodo | head -6"
