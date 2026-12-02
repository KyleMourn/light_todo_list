#!/bin/bash
# 持续保存提醒相关 logcat（设备环形缓冲只有几分钟，必须在触发前就开始抓）
A="./.android-sdk/platform-tools/adb.exe"
S="192.168.137.58:43791"
$A -s $S logcat -v time -s LightTodoReminder:* > tools/reminder_logcat.log 2>&1
