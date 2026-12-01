#!/usr/bin/env bash
# 桌面小组件 -> 闹钟芯片 -> 详情页铃铛 -> 提醒设置页 -> 时间 now+N
set -u
ADB=./.android-sdk/platform-tools/adb.exe
export MSYS_NO_PATHCONV=1
$ADB shell input keyevent KEYCODE_HOME; sleep 2
$ADB shell input tap 530 648; sleep 3
$ADB shell dumpsys window 2>&1 | grep -a mCurrentFocus | head -1
$ADB shell input tap 1007 793; sleep 3
$ADB shell dumpsys window 2>&1 | grep -a mCurrentFocus | head -1
exec bash tools/set_time6.sh ${1:-3}
