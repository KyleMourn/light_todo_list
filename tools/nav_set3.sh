#!/usr/bin/env bash
# 首页 -> 微积分 -> 提醒设置页 -> 时间设为 now+N 分钟（更长等待，冷启动友好）
set -u
ADB=./.android-sdk/platform-tools/adb.exe
dump() { $ADB shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; $ADB exec-out cat /sdcard/d.xml > "$1"; }
find_by() { PYTHONIOENCODING=utf-8 python tools/tap_id.py tools/ui_tmp.xml "$1" "$2"; }
wait_for_any() {
  local t=$1; shift
  local i=0
  while [ $i -lt "$t" ]; do
    dump tools/ui_tmp.xml
    for spec in "$@"; do
      local xy; xy=$(find_by "${spec%%=*}" "${spec#*=}")
      if [ -n "$xy" ]; then echo "${spec%%=*}=${spec#*=} $xy"; return 0; fi
    done
    sleep 2; i=$((i+1))
  done
  return 1
}
tap_hit() { local hit="$1"; local xy="${hit#* }"; echo "tap [$hit]"; $ADB shell input tap $xy; sleep 2; }

$ADB shell am start -W -n com.lighttodo.app/.MainActivity 2>&1 | grep -a -E "Status:" | head -1
HIT=$(wait_for_any 20 "text=微积分") || { echo "NOTFOUND 微积分"; exit 1; }
tap_hit "$HIT"
HIT=$(wait_for_any 12 "resource-id=com.lighttodo.app:id/reminder_row" "content-desc=设置提醒") || { echo "NOTFOUND 提醒入口"; exit 1; }
tap_hit "$HIT"
exec bash tools/set_time5.sh ${1:-2}
