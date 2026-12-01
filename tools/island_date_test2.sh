#!/usr/bin/env bash
# 完整上岛验证：打开提醒开关 -> 设 now+N 分钟 -> 回桌面 -> 轮询活动通知 + 截图
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
MIN=${1:-3}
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
has() { dump tools/ui_tmp.xml; PYTHONIOENCODING=utf-8 python tools/tap_id.py tools/ui_tmp.xml "$1" "$2" | grep -q . ; }
set_field() {
  wait_tap resource-id "$1" || return 1
  sleep 1
  $ADB shell input keyevent KEYCODE_MOVE_END
  $ADB shell input keyevent KEYCODE_DEL; $ADB shell input keyevent KEYCODE_DEL
  $ADB shell input text "$2"; sleep 1
}
FOCUS=$($ADB shell dumpsys window 2>&1 | grep -a mCurrentFocus | head -1)
echo "当前焦点: $FOCUS"
case "$FOCUS" in
  *ReminderSettingsActivity*) echo "已在提醒设置页" ;;
  *CardDetailActivity*) echo "在详情页，点铃铛"; $ADB shell input tap 1007 793; sleep 3 ;;
  *) echo "回桌面走小组件路线"; $ADB shell input keyevent KEYCODE_HOME; sleep 2;
     $ADB shell input tap 530 648; sleep 3; $ADB shell input tap 1007 793; sleep 3 ;;
esac
$ADB shell dumpsys window 2>&1 | grep -a mCurrentFocus | head -1
if ! has resource-id com.lighttodo.app:id/rem_time; then
  echo "提醒未开启 -> 打开 rem_switch"
  wait_tap resource-id com.lighttodo.app:id/rem_switch 15 || exit 1
  sleep 2
fi
echo "选择「指定日期」"
wait_tap resource-id com.lighttodo.app:id/rem_repeat_date 15 || exit 1
sleep 1
NOW=$($ADB shell date | tr -d "\r" | awk '{print $4}')
NH=$(echo "$NOW" | cut -d: -f1); NM=$(echo "$NOW" | cut -d: -f2)
T=$(( 10#$NH * 60 + 10#$NM + MIN ))
H=$(( T / 60 % 24 )); M=$(( T % 60 ))
printf "device now=%s target=%02d:%02d\n" "$NOW" "$H" "$M"
wait_tap resource-id com.lighttodo.app:id/rem_time 20 || exit 1
wait_tap content-desc "切换到文字输入模式来输入时间。" 10 || exit 1
set_field android:id/input_hour "$H" || exit 1
set_field android:id/input_minute "$M" || exit 1
$ADB shell input keyevent KEYCODE_BACK; sleep 1
wait_tap resource-id android:id/button1 10 || exit 1
sleep 1
dump tools/ui_after_time.xml
PYTHONIOENCODING=utf-8 python tools/parse_ui.py tools/ui_after_time.xml > tools/ui_after_time.txt 2>&1
grep -a -E "rem_preview|rem_time|rem_alarm|rem_switch" tools/ui_after_time.txt | head -5
echo "=== 前置检查(dumpsys alarm) ==="
$ADB shell "dumpsys alarm | grep -a -A3 com.lighttodo.app | head -20"
echo "=== 回桌面开始轮询 ==="
$ADB shell input keyevent KEYCODE_HOME
START=$(date +%s)
echo "armed at $($ADB shell date '+%H:%M:%S' | tr -d "\r")"
LAST=-1
for i in $(seq 1 420)
do
  N=$($ADB shell "dumpsys notification --noredact > /sdcard/p.txt; awk 'NR==1,/^  mArchive=/' /sdcard/p.txt | grep -a -c 'StatusBarNotification(pkg=com.lighttodo'" | tr -d "\r")
  T=$($ADB shell date '+%H:%M:%S' | tr -d "\r")
  EL=$(( $(date +%s) - START ))
  if [ "$N" != "$LAST" ]; then
    echo "$T (+$EL s) active=$N"
    $ADB shell "awk 'NR==1,/^  mArchive=/' /sdcard/p.txt" | grep -a -m1 'StatusBarNotification(pkg=com.lighttodo' | cut -c1-190
    LAST=$N
  fi
  if [ "$EL" -ge $(( MIN * 60 - 40 )) ] && [ "$EL" -le $(( MIN * 60 - 5 )) ]; then
    $ADB exec-out screencap -p > tools/island_pre_$EL.png; echo "  shot pre $EL"
  fi
  if [ "$EL" -ge $(( MIN * 60 + 3 )) ] && [ "$EL" -le $(( MIN * 60 + 60 )) ]; then
    $ADB exec-out screencap -p > tools/island_fire_$EL.png; echo "  shot fire $EL"
    $ADB shell input tap 410 53; sleep 2; $ADB exec-out screencap -p > tools/island_open_$EL.png
    $ADB shell input keyevent KEYCODE_BACK; sleep 1
  fi
  sleep 1
done
echo "=== reminder logs"
$ADB logcat -d -s LightTodoReminder:* 2>&1 | tail -30
echo "=== SystemUI LiveAlert"
$ADB shell dumpsys activity service com.android.systemui/.SystemUIService 2>&1 | grep -a -i "lighttodo" | head -12