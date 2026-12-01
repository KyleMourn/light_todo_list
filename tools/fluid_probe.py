# -*- coding: utf-8 -*-
"""流体云 / 状态栏实时活动（胶囊）时间线探测：触发一次真实提醒，按时间点连拍。

用法: python tools/fluid_probe.py [delay秒,默认90] [tag,默认f]

为什么注入 prefs：提醒设置页选「1 分钟后」要走时间选择器，慢且易点错；
nextTriggerAt 就是 ReminderScheduler.sync 真正读的字段，改它得到的是完全真实的到点触发。

【2026-11-30 两个必须记住的坑】
1. 灌 prefs 只能走 stdin（shell 的 "< 主机路径" 会被设备侧解析成不存在的路径 → 写空文件）。
   写完必须回读校验，失败立即中止。
2. 重排闹钟的广播必须用 run-as 以应用自身 uid 发送。
   AndroidManifest 里 BootReceiver / ReminderReceiver 都是 android:exported="false"，
   从 shell（uid 2000）发 am broadcast 会被 ActivityManager 直接跳过，
   而且 am 只打印 Broadcast completed: result=0 不报错，logcat 里也几乎没有痕迹；
   真相只在 dumpsys activity broadcasts 的 reason: skipped by policy at enqueue:
   Permission Denial: ... is not exported from uid 10508。
   症状：prefs 明明改成了 now+90s，dumpsys alarm 里的 origWhen 却纹丝不动。
   run-as 换成应用 uid 后发送即被接受（同一 uid 不受 exported 限制）。
"""
import os
import re
import subprocess
import sys
import time

ADB = ".android-sdk/platform-tools/adb.exe"
SER = "3B166100MZC00000"
PKG = "com.lighttodo.app"
BACKUP = "artifacts/backup/newphone_light_todo.xml"
TMP = "artifacts/tmp/probe_light_todo.xml"
SHOT = "artifacts/shot"
OFFSETS = [0, 15, 30, 60, 120, 180]


def adb(*args, binary=False, timeout=120):
    r = subprocess.run([ADB, "-s", SER] + list(args), capture_output=True, timeout=timeout)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def dev_now():
    out = adb("shell", "date +%s").strip().splitlines()
    return int(out[-1]) if out else int(time.time())


def hhmmss(epoch):
    return time.strftime("%H:%M:%S", time.localtime(epoch))


def alarm_lines():
    """返回我们那条提醒的闹钟行（type=RTC_WAKEUP origWhen=... 那几行）。"""
    out = adb("shell", "dumpsys alarm | grep -a -A4 'com.lighttodo.app.action.REMINDER' | grep -a 'origWhen='")
    return [l.strip() for l in out.splitlines() if "origWhen=" in l]


def push_prefs(delay):
    raw = open(BACKUP, encoding="utf-8").read()
    target = dev_now() + delay
    new, n = re.subn(r'nextTriggerAt&quot;:\d+', 'nextTriggerAt&quot;:%d' % (target * 1000), raw)
    if n == 0:
        print("[!] 备份里没找到 nextTriggerAt，检查 %s" % BACKUP)
        sys.exit(1)
    os.makedirs(os.path.dirname(TMP), exist_ok=True)
    open(TMP, "w", encoding="utf-8").write(new)
    print("[*] %d 处 nextTriggerAt -> %d (%s)" % (n, target * 1000, hhmmss(target)))

    adb("shell", "am force-stop %s" % PKG)
    time.sleep(1)
    with open(TMP, "rb") as f:
        r = subprocess.run([ADB, "-s", SER, "shell",
                            "run-as %s sh -c 'cat > shared_prefs/light_todo.xml'" % PKG],
                           stdin=f, capture_output=True)
    print("[*] 推入 prefs rc=%d %s" % (r.returncode, r.stderr.decode("utf-8", "replace")[:120]))

    back = adb("exec-out", "run-as %s cat shared_prefs/light_todo.xml" % PKG)
    ok = back.count(str(target * 1000))
    print("[*] 回读校验: target 出现 %d 次, 文件 %d 字节, list_29=%s" %
          (ok, len(back), "有" if "list_29" in back else "**丢了**"))
    if ok == 0 or "list_29" not in back:
        print("[!] 推入失败，请从 %s 恢复后再试" % BACKUP)
        sys.exit(1)
    return target


def reschedule(target):
    """让 AlarmManager 按新 prefs 重排，并断言闹钟确实挪到了目标时刻。

    2026-11-30 实测结论（对着 dumpsys alarm 的 origWhen 做的对照实验）：
    - 从 shell 发 am broadcast（uid 2000）不会重排 —— BootReceiver 是 exported="false"，
      在 enqueue 阶段就被 ActivityManager 跳过，am 仍打印 result=0，logcat 里几乎没有痕迹。
    - run-as 换成应用 uid 发同样的广播，广播被投递了，但闹钟依然没动
      （可能 BootReceiver 里 rescheduleAll 的前置条件不满足）。所以别再靠广播。
    - 真正有效的是 am start 把应用拉起来：应用一启动就会按 prefs 重新 sync 闹钟，
      origWhen 立刻变成目标时刻（实测 23:10:33 与目标完全一致）。
    因此这里用 am start，然后断言 origWhen；不通过就重试一次，再不行让调用方知道结果不可信。
    """
    want = time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(target))
    hit = False
    for attempt in (1, 2):
        out = adb("shell", "am start -n %s/.MainActivity" % PKG)
        head = out.strip().splitlines()[0][:70] if out.strip() else "(空)"
        print("[*] (第 %d 次) am start -> %s" % (attempt, head))
        time.sleep(5)
        lines = alarm_lines()
        hit = any(want in l for l in lines)
        print("[*] 已登记闹钟:")
        for l in lines:
            print("      " + l)
        if hit:
            print("[*] 闹钟已挪到 %s : 是" % want)
            break
        print("[*] 闹钟还没挪到 %s : 否，重试" % want)
    if not hit:
        print("[!] 重排没生效，本次采样结果不可信。")
    # 画面回到桌面：胶囊在状态栏上，与前台是不是应用无关，桌面更干净
    adb("shell", "input keyevent 3")
    time.sleep(1)
    return hit


def crop_status(path):
    """把状态栏那一条裁出来另存，方便直接看胶囊（整屏缩略图里胶囊只有几像素高）。"""
    try:
        from PIL import Image
        im = Image.open(path)
        c = im.crop((0, 0, im.width, int(im.height * 0.055)))
        c = c.resize((c.width, c.height * 3), Image.NEAREST)
        out = path.replace(".png", "_bar.png")
        c.save(out)
        return out
    except Exception as e:
        return "(裁剪失败 %s)" % e


baseline_ids = set()


def sample(tag, off, target):
    path = "%s/%s_t%03d.png" % (SHOT, tag, off)
    open(path, "wb").write(adb("exec-out", "screencap", "-p", binary=True))
    ui = adb("shell", "dumpsys activity service com.android.systemui")
    flag = "?"
    for l in ui.splitlines():
        m = re.search(r"showPrimaryOngoingActivityChip:(true|false)", l)
        if m:
            flag = m.group(1)
    notif = adb("shell", "dumpsys notification --noredact")
    ours = notif.count("pkg=%s" % PKG)
    # StatusBarNotification 行上没有 when=，用通知 id 集合判断是不是新发的一条
    ids = sorted(set(re.findall(r"pkg=%s[^\n]*?id=(\d+)" % PKG, notif)))
    fresh = "新" if any(i not in baseline_ids for i in ids) else "旧"
    print("[t+%3ds] primaryChip=%s  ours-records=%d  ids=%s(%s)" % (off, flag, ours, ",".join(ids) or "-", fresh))
    baseline_ids.update(ids)
    return path


def main():
    delay = int(sys.argv[1]) if len(sys.argv) > 1 else 90
    tag = sys.argv[2] if len(sys.argv) > 2 else "f"
    os.makedirs(SHOT, exist_ok=True)
    adb("logcat", "-c")
    target = push_prefs(delay)
    baseline_ids.update(re.findall(r"pkg=%s[^\n]*?id=(\d+)" % PKG, adb("shell", "dumpsys notification --noredact")))
    moved = reschedule(target)
    print("[*] 等待到点 %s ..." % hhmmss(target))
    while dev_now() < target - 1:
        time.sleep(1)
    print("[*] 到点，开始采样")
    paths = [sample(tag, off, target) for off in OFFSETS]
    print()
    print("=== 状态栏裁切（看胶囊）===")
    for p in paths:
        print("  " + p + "  ->  " + crop_status(p))
    print("=== logcat LightTodoReminder ===")
    print(adb("shell", "logcat -d -s LightTodoReminder:*")[:1500] or "(空)")
    print("=== 重排是否生效: %s ===" % ("是" if moved else "否（本次结果不可信）"))


if __name__ == "__main__":
    main()
