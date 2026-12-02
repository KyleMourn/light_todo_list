#!/usr/bin/env bash
# probe_runas_broadcast.sh — task-4 结论复跑脚本
# 问题: run-as com.lighttodo.app 之后 uid 是多少? run-as 发的广播能否送达 ReminderReceiver?
# 结论(2026-12-01 23:39-23:52 实测): uid=10508(u0_a508); 带 --user 0 可达, 不带则 SecurityException。
# 用法: bash tools/probe_runas_broadcast.sh [listId] [todoId]
set -u
ADB="./.android-sdk/platform-tools/adb.exe"
SERIAL="3B166100MZC00000"
PKG="com.lighttodo.app"
RCV="${PKG}/.reminder.ReminderReceiver"
ACTION="${PKG}.action.REMINDER"
LIST_ID="${1:-29}"
TODO_ID="${2:-3}"
SH="$ADB -s $SERIAL shell"

echo "== [1] run-as 进程 uid (期望 u0_aXXX, 不是 shell/2000) =="
$SH "run-as $PKG id; echo RC=$?"

echo "== [2] 清 logcat =="
$ADB -s $SERIAL logcat -c

NOW=$(date +%s%3N)
echo "== [3] 反例: 不带 --user 0 (期望 SecurityException INTERACT_ACROSS_USERS, 广播被丢弃) =="
$SH "run-as $PKG am broadcast -a $ACTION -n $RCV --ei list_id $LIST_ID --el todo_id $TODO_ID --ei reminder_stage 0 --el reminder_trigger_at $NOW; echo RC=$?"

echo "== [4] 正例: run-as + --user 0, trigger_at=$NOW =="
$SH "run-as $PKG am broadcast --user 0 -a $ACTION -n $RCV --ei list_id $LIST_ID --el todo_id $TODO_ID --ei reminder_stage 0 --el reminder_trigger_at $NOW; echo RC=$?"

sleep 2
echo "== [5] 证据 A: 系统振动归属 app uid (通知已发出) =="
$ADB -s $SERIAL logcat -d -v time -t 400 | grep -i "reason=Notification (com.lighttodo.app" | tail -3

echo "== [6] 证据 B(最强): 通知 tag=lt_reminder_${LIST_ID}_${TODO_ID}, when 应等于 $NOW =="
$SH "dumpsys notification --noredact" | grep -E "lt_reminder_${LIST_ID}_${TODO_ID}|when=" | head -6

echo "== [7] 注意: logcat 里不会有 LightTodoReminder 日志 (AppLog 被 BuildConfig.DEBUG 门控, release 包全被 R8 删掉) =="
$ADB -s $SERIAL logcat -d -v time | grep -c "LightTodoReminder" || true

echo "== [8] 同步路径: 显式拉起 DailyRefreshReceiver -> ReminderScheduler.rescheduleAll() =="
echo "   (该 receiver exported=false, 但用同一个 run-as + --user 0 可达; 判定依据是 DailyRefresh 闹钟对象被重建)"
$SH "dumpsys alarm | grep -E 'Alarm\{' | grep -E 'lighttodo' "
$SH "run-as $PKG am broadcast --user 0 -n ${PKG}/.widget.DailyRefreshReceiver; echo RC=$?"
sleep 3
$SH "dumpsys alarm | grep -E 'Alarm\{' | grep -E 'lighttodo' "

echo "== [9] 不可用路径(都会 SecurityException): TIME_SET 受保护广播 / APPWIDGET_UPDATE 非系统调用者 =="
echo "DONE"
