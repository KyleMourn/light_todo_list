# -*- coding: utf-8 -*-
"""装 APK -> 设一次到点提醒 -> 到点后密集采样状态栏胶囊与通知 extras。

用法: python tools/chip_probe.py [--install] [delay秒,默认45] [tag,默认c1]

关键设计（都是踩坑换来的，改之前先看这里）：
- 重排闹钟必须用 `am start -n PKG/.MainActivity`：从 shell 发 am broadcast 会在 enqueue 阶段被
  ActivityManager 以 "not exported from uid" 丢掉（ReminderReceiver 是 exported=false）。
- prefs 必须用 stdin 喂给 `run-as ... cat > `，用 shell 的 < 重定向会把设备上的文件写空。
- 改完必须回读校验，失败就从 BACKUP 恢复。
- 胶囊只看 showPrimaryOngoingActivityChip 不可靠（一直是 false 却真出现过），必须裁状态栏截图。
"""
import os
import re
import shutil
import subprocess
import sys
import time

ADB = ".android-sdk/platform-tools/adb.exe"
SER = "3B166100MZC00000"
PKG = "com.lighttodo.app"
APK = "app/build/outputs/apk/debug/app-debug.apk"
BACKUP = "artifacts/backup/newphone_light_todo.xml"
TMP = "artifacts/tmp/probe_light_todo.xml"
SHOT = "artifacts/shot"
PREFS = "shared_prefs/light_todo.xml"
OFFSETS = [2, 6, 12, 25, 45, 90, 150, 240]


def adb(*args, binary=False, timeout=180):
    r = subprocess.run([ADB, "-s", SER] + list(args), capture_output=True, timeout=timeout)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def dev_now():
    out = adb("shell", "date +%s").strip().splitlines()
    return int(out[-1]) if out else int(time.time())


def install():
    out = adb("install", "-r", APK, timeout=300)
    print("[*] install:", out.strip().splitlines()[-1][:120])


def patch_prefs(target):
    os.makedirs(os.path.dirname(TMP), exist_ok=True)
    raw = open(BACKUP, "r", encoding="utf-8").read()
    fixed, n = re.subn(r"nextTriggerAt&quot;:\d+", "nextTriggerAt&quot;:%d" % (target * 1000), raw)
    print("[*] 备份里改到 nextTriggerAt -> %d 毫秒, 命中 %d 处" % (target * 1000, n))
    open(TMP, "w", encoding="utf-8").write(fixed)
    return n


def push_prefs():
    adb("shell", "am force-stop " + PKG)
    time.sleep(1)
    with open(TMP, "rb") as f:
        r = subprocess.run(
            [ADB, "-s", SER, "shell", "run-as %s sh -c 'cat > %s'" % (PKG, PREFS)],
            stdin=f, capture_output=True, timeout=120)
    back = adb("exec-out", "run-as", PKG, "cat", PREFS)
    return back


def reschedule(target):
    for attempt in (1, 2):
        print("[*] (第 %d 次) am start -> 让应用按 prefs 重排" % attempt)
        adb("shell", "am start -n %s/.MainActivity" % PKG)
        time.sleep(4)
        al = adb("shell", "dumpsys alarm")
        hits = re.findall(r"origWhen=(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2})\S*[^\n]*REMINDER", al)
        if hits:
            want = time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(target))
            print("[*] 已登记 -> %s（目标 %s）" % (hits[0], want))
            if hits[0] == want:
                return True
    return False


def crop(path):
    from PIL import Image
    im = Image.open(path)
    c = im.crop((0, 0, min(im.width, 1000), int(im.height * 0.042)))
    c = c.resize((c.width * 2, c.height * 2), Image.LANCZOS)
    out = path.replace(".png", "_bar.png")
    c.save(out)
    return out


def probe():
    ui = adb("shell", "dumpsys activity service com.android.systemui")
    chip = {}
    for k in ("showPrimaryOngoingActivityChip", "showSecondaryOngoingActivityChip"):
        v = re.findall(r"%s:(true|false)" % k, ui)
        chip[k] = v[-1] if v else "?"
    la = [l.strip() for l in ui.splitlines() if "LiveAlertModel" in l and PKG in l]
    extra = "?"
    for l in la:
        m = re.search(r"capsuleTimeOut: (\d+)", l)
        if m:
            extra = "capsuleTimeOut=" + m.group(1)
            break
    d = adb("shell", "dumpsys notification --noredact")
    ids = sorted(set(re.findall(r"pkg=%s[^\n]*?id=(\d+)" % PKG, d)))
    marks = []
    for key in ("android.colorized", "android.requestPromotedOngoing", "android.shortCriticalText"):
        m = re.search(re.escape(key) + r"=([^\n]{0,40})", d)
        marks.append(key.split(".")[-1] + "=" + (m.group(1).strip() if m else "-"))
    return chip, ids, extra, " ".join(marks)


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    do_install = "--install" in sys.argv
    delay = int(args[0]) if args else 45
    tag = args[1] if len(args) > 1 else "c1"
    os.makedirs(SHOT, exist_ok=True)
    if do_install:
        install()
    target = dev_now() + delay
    if patch_prefs(target) == 0:
        print("[!] 备份里没找到 nextTriggerAt，中止"); sys.exit(1)
    back = push_prefs()
    cnt = len(re.findall(r"nextTriggerAt&quot;:%d" % (target * 1000), back))
    print("[*] 回读校验: target 出现 %d 次, 文件 %d 字节, list_29=%s" % (
        cnt, len(back.encode("utf-8")), "有" if "list_29" in back else "无"))
    if cnt == 0:
        print("[!] 推入失败，请从 %s 恢复" % BACKUP); sys.exit(1)
    if not reschedule(target):
        print("[!] 闹钟没排到目标时刻，采样可能扑空（继续跑）")
    adb("shell", "input keyevent 3")
    print("[*] 等待到点 %s ..." % time.strftime("%H:%M:%S", time.localtime(target)))
    while dev_now() < target:
        time.sleep(2)
    print("[*] 到点，开始密集采样")
    lines = []
    t0 = time.time()
    for off in OFFSETS:
        while time.time() - t0 < off:
            time.sleep(1)
        p = "%s/%s_t%03d.png" % (SHOT, tag, off)
        open(p, "wb").write(adb("exec-out", "screencap", "-p", binary=True))
        bar = crop(p)
        chip, ids, extra, marks = probe()
        row = "[t+%3ds] primary=%s secondary=%s ours=%s %s %s" % (
            off, chip["showPrimaryOngoingActivityChip"],
            chip["showSecondaryOngoingActivityChip"], ",".join(ids), extra, marks)
        print(row)
        lines.append(row + "\n  bar=" + bar)
    open("%s/%s_log.txt" % (SHOT, tag), "w", encoding="utf-8").write("\n".join(lines))
    print("[*] 完成，日志 %s/%s_log.txt" % (SHOT, tag))


if __name__ == "__main__":
    main()
