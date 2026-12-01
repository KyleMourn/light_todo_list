#!/usr/bin/env bash
# 首页小组件「闹钟芯片」-> CardDetailActivity -> 铃铛「设置提醒」-> 时间设为 now+N
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
$ADB shell input keyevent KEYCODE_HOME; sleep 2
$ADB shell input tap 530 648; sleep 3
$ADB shell dumpsys window 2>&1 | grep -a mCurrentFocus | head -1
# 铃铛在详情页右上角，坐标取自 dump [972,758][1042,828]
$ADB shell input tap 1007 793; sleep 3
$ADB shell dumpsys window 2>&1 | grep -a mCurrentFocus | head -1
exec bash tools/set_time5.sh ${1:-2}
