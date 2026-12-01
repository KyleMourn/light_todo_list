#!/usr/bin/env bash
# App 内导航：启应用 -> 点「微积分」-> 铃铛/提醒行 -> 时间设为 now+N
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
dump() { $ADB shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; $ADB exec-out cat /sdcard/d.xml > "$1"; }
find_by() { PYTHONIOENCODING=utf-8 python tools/tap_id.py tools/ui_tmp.xml "$1" "$2"; }
wait_tap_any() {
  local t=$1; shift; local i=0 xy
  while [ $i -lt "$t" ]; do
    dump tools/ui_tmp.xml
    for spec in "$@"; do
      xy=$(find_by "${spec%%=*}" "${spec#*=}")
      [ -n "$xy" ] && { echo "tap $spec -> $xy"; $ADB shell input tap $xy; return 0; }
    done
    sleep 2; i=$((i+1))
  done
  echo "NOTFOUND $*"; return 1
}
$ADB shell am start -W -n com.lighttodo.app/.MainActivity 2>&1 | grep -a "Status:" | head -1
wait_tap_any 15 "text=微积分" || exit 1
sleep 2
wait_tap_any 10 "resource-id=com.lighttodo.app:id/reminder_row" "content-desc=设置提醒" "text=设置提醒" || exit 1
sleep 2
exec bash tools/set_time6.sh ${1:-3}
