#!/usr/bin/env bash
# 逐页抓图 + dump 视图树：bash tools/page_sweep.sh <后缀>
set -u
A='adb -s 2eeb17a9'
SUF="${1:-light}"
OUT=artifacts/shot
mkdir -p $OUT
export PYTHONIOENCODING=utf-8
dump(){ $A shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; $A pull /sdcard/ui.xml $OUT/$1.xml >/dev/null 2>&1; }
shot(){ $A exec-out screencap -p > $OUT/$1.png; dump $1; }
$A shell am force-stop com.lighttodo.app; sleep 1
$A shell am start -n com.lighttodo.app/.MainActivity >/dev/null; sleep 3
shot "${SUF}_main"
$A shell input tap 335 779; sleep 2
shot "${SUF}_detail"
$A shell input tap 945 193; sleep 3
shot "${SUF}_appearance"
$A shell input keyevent KEYCODE_BACK; sleep 2
$A shell input tap 576 583; sleep 2
shot "${SUF}_edit"
$A shell input tap 540 391; sleep 3
shot "${SUF}_reminder"
echo '--- focus ---'; $A shell dumpsys window 2>/dev/null | grep -a mCurrentFocus | tail -1
echo '--- files ---'; ls -l $OUT/${SUF}_*.png