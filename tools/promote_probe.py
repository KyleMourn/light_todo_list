# -*- coding: utf-8 -*-
"""在新机上真机触发一条提醒，用来验收 Android 16 的实时更新（流体云/灵动胶囊）。

为什么要注入 prefs 而不是走界面：提醒设置页要选一个"1 分钟后"的时间，时间选择器
交互既慢又容易点错；而 nextTriggerAt 就是调度器真正读的字段（ReminderScheduler.sync
里 stored > now 就直接用），把它改到 1 分钟后即可得到一次完全真实的到点触发。

流程：备份就在 artifacts/backup/newphone_light_todo.xml；这里只改 nextTriggerAt 一个数字，
force-stop 后推回去，再给 BootReceiver 发一次 TIME_SET 让 AlarmManager 重排。

用法: python tools/promote_probe.py [提前秒数，默认 110] [tag，默认 p1]
"""
import os
import re
import subprocess
import sys
import time

ADB = ".android-sdk/platform-tools/adb.exe"
SER = "3B166100MZC00000"
PKG = "com.lighttodo.app"
SRC = "artifacts/backup/newphone_light_todo.xml"
OUT = "artifacts/tmp/probe_light_todo.xml"
SHOT = "artifacts/shot/"

LEAD = int(sys.argv[1]) if len(sys.argv) > 1 else 110
TAG = sys.argv[2] if len(sys.argv) > 2 else "p1"

os.makedirs("artifacts/tmp", exist_ok=True)
os.makedirs(SHOT, exist_ok=True)


def adb(*args, **kw):
    return subprocess.run([ADB, "-s", SER] + list(args), capture_output=True, **kw)


def sh(cmd, binary=False):
    r = adb("shell", cmd)
    out = r.stdout if binary else r.stdout.decode("utf-8", "replace")
    return out


def screenshot(name):
    r = adb("exec-out", "screencap", "-p")
    path = SHOT + name
    open(path, "wb").write(r.stdout)
    return path


# --- 1. 目标时间：取设备时钟为准（主机与手机可能差几秒） ---
dev_now = int(sh("date +%s").strip())
target = dev_now + LEAD
print("设备当前 %d，目标 %d（+%ds）" % (dev_now, target, LEAD))

raw = open(SRC, encoding="utf-8").read()
hits = len(re.findall(r"nextTriggerAt&quot;:\d+", raw))
print("备份里 nextTriggerAt 共 %d 处" % hits)

# 每一条待办的 nextTriggerAt 都推到目标时间，避免别的提醒在测试窗口里乱入
patched = re.sub(r"nextTriggerAt&quot;:\d+", "nextTriggerAt&quot;:%d" % (target * 1000), raw)
# 同时确保提醒是开着的（备份里本来就是 true，这里只是兜底）
patched = patched.replace("&quot;enabled&quot;:false", "&quot;enabled&quot;:true")
open(OUT, "w", encoding="utf-8").write(patched)
print("写出 %s" % OUT)

# --- 2. force-stop 后推回去（否则内存里的仓库会把文件覆盖回来） ---
adb("shell", "am", "force-stop", PKG)
time.sleep(1)
with open(OUT, "rb") as f:
    r = subprocess.run(
        [ADB, "-s", SER, "shell",
         "run-as %s sh -c 'cat > shared_prefs/light_todo.xml'" % PKG],
        stdin=f, capture_output=True)
print("写入 prefs rc=%d %s" % (r.returncode, r.stderr.decode("utf-8", "replace")[:120]))

# 回读校验
back = adb("exec-out", "run-as", PKG, "cat", "shared_prefs/light_todo.xml").stdout.decode("utf-8", "replace")
print("回读校验: target 出现 %d 次, 文件 %d 字节" % (back.count(str(target * 1000)), len(back)))

# --- 3. 让调度器重排闹钟 ---
for action in ("android.intent.action.TIME_SET", "android.intent.action.MY_PACKAGE_REPLACED"):
    r = adb("shell", "am", "broadcast", "-a", action,
            "-n", "%s/.reminder.BootReceiver" % PKG)
    print("broadcast %s -> %s" % (action, r.stdout.decode("utf-8", "replace").strip()[:80]))
time.sleep(3)
alarms = sh("dumpsys alarm | grep -a -A3 com.lighttodo.app.action.REMINDER | grep -aE 'origWhen|tag=|RTC' | head -8")
print("--- 已登记的闹钟 ---\n" + alarms)

adb("logcat", "-c")
mark = time.strftime("%H:%M:%S")
print("\n等待到点（目标 %s）..." % time.strftime("%H:%M:%S", time.localtime(time.time() + (target - dev_now))))

fired = False
t0 = time.time()
while time.time() - t0 < LEAD + 60:
    left = target - (dev_now + int(time.time() - t0))
    if not fired and left <= 1:
        time.sleep(1.2)
        log = adb("logcat", "-d", "-s", "LightTodoReminder:*").stdout.decode("utf-8", "replace")
        print("--- logcat(LightTodoReminder) ---\n" + log.strip())
        for i in range(4):
            screenshot("%s_status_%d.png" % (TAG, i))
            time.sleep(0.6)
        fired = True
        print("--- 已连拍 4 张状态栏 ---")
        break
    time.sleep(1)

if not fired:
    print("!! 到点后 5s 内没有等到，补一次 logcat")
    print(adb("logcat", "-d", "-s", "LightTodoReminder:*").stdout.decode("utf-8", "replace"))
    screenshot(TAG + "_late.png")

log = adb("logcat", "-d", "-s", "LightTodoReminder:*").stdout.decode("utf-8", "replace")
print("=== 最终 logcat ===")
print(log.strip() or "(空)")

# --- 4. 通知本体 ---
info = sh("dumpsys notification --noredact | grep -a -A25 'pkg=com.lighttodo.app' | head -40")
print("=== 通知本体 ===")
print(info)
print("=== 应用设置里的 promoted ===")
print(sh("dumpsys notification --noredact | grep -a 'AppSettings: com.lighttodo.app'"))
