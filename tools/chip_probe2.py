# -*- coding: utf-8 -*-
"""上岛对照实验：触发提醒后连续采样，并在中途切换充电状态，判断「充电胶囊是否把我们的胶囊挤掉」。

用法: python tools/chip_probe2.py [--install] [delay秒,默认45] [tag,默认d1] [采样分钟,默认7]

每帧记录：设备时间、充电状态（dumpsys battery 的 status/plugged/level）、屏幕是否亮、
SystemUI 的 primary/secondary 胶囊可见性、我们包是否在 LiveAlertModel 里、胶囊容器 viewList 是否为空、
我们通知的 id 集合与关键 extras。同时裁状态栏存图。
"""
import os
import re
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


def adb(*args, binary=False, timeout=180):
    r = subprocess.run([ADB, "-s", SER] + list(args), capture_output=True, timeout=timeout)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def dev_now():
    out = adb("shell", "date +%s").strip().splitlines()
    return int(out[-1]) if out else int(time.time())


def crop(path):
    from PIL import Image
    im = Image.open(path)
    c = im.crop((0, 0, min(im.width, 1000), int(im.height * 0.042)))
    c = c.resize((c.width * 2, c.height * 2), Image.LANCZOS)
    out = path.replace(".png", "_bar.png")
    c.save(out)
    return out


def battery():
    b = adb("shell", "dumpsys battery")
    def g(k):
        m = re.search(r"^\s*%s: (.+)$" % k, b, re.M)
        return m.group(1).strip() if m else "?"
    return "status=%s plugged=%s level=%s" % (g("status"), g("plugged"), g("level"))


def frame(i, tag):
    p = "%s/%s_%03d.png" % (SHOT, tag, i)
    open(p, "wb").write(adb("exec-out", "screencap", "-p", binary=True))
    bar = crop(p)
    ui = adb("shell", "dumpsys activity service com.android.systemui")
    chip = []
    for k in ("showPrimaryOngoingActivityChip", "showSecondaryOngoingActivityChip"):
        v = re.findall(r"%s:(true|false)" % k, ui)
        chip.append(v[-1] if v else "?")
    live = "yes" if re.search(r"LiveAlertModel.*%s" % PKG, ui) else "no"
    m = re.search(r"CapsuleContainerUiState\(viewList=\[([^\]]*)\]", ui)
    vlist = m.group(1) if m else "?"
    d = adb("shell", "dumpsys notification --noredact")
    ids = sorted(set(re.findall(r"pkg=%s[^\n]*?id=(\d+)" % PKG, d)))
    rec = re.search(r"pkg=%s user=UserHandle\{0\} id=\d+[^\n]*?flags=([A-Z_|]+)" % PKG, d)
    col = "colorized" if "android.colorized=Boolean (true)" in d else "-"
    row = "[%s] t=%d chip=%s/%s live=%s capsuleViews=%s ids=%s flags=%s %s" % (
        time.strftime("%H:%M:%S"), dev_now(), chip[0], chip[1], live,
        (vlist or "-")[:24], ",".join(ids) or "-", (rec.group(1) if rec else "?"), col)
    print(row + "  | " + battery())
    return row + "\n  bar=" + bar + "\n  " + battery()


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    delay = int(args[0]) if args else 45
    tag = args[1] if len(args) > 1 else "d1"
    minutes = float(args[2]) if len(args) > 2 else 7.0
    os.makedirs(SHOT, exist_ok=True)
    if "--install" in sys.argv:
        print("[*] install:", adb("install", "-r", APK, timeout=300).strip().splitlines()[-1][:120])
    target = dev_now() + delay
    os.makedirs(os.path.dirname(TMP), exist_ok=True)
    raw = open(BACKUP, "r", encoding="utf-8").read()
    fixed, n = re.subn(r"nextTriggerAt&quot;:\d+", "nextTriggerAt&quot;:%d" % (target * 1000), raw)
    print("[*] 改 prefs 命中 %d 处 -> %d" % (n, target * 1000))
    open(TMP, "w", encoding="utf-8").write(fixed)
    adb("shell", "am force-stop " + PKG)
    time.sleep(1)
    with open(TMP, "rb") as f:
        subprocess.run([ADB, "-s", SER, "shell",
                        "run-as %s sh -c 'cat > %s'" % (PKG, PREFS)],
                       stdin=f, capture_output=True, timeout=120)
    back = adb("exec-out", "run-as", PKG, "cat", PREFS)
    cnt = len(re.findall(r"nextTriggerAt&quot;:%d" % (target * 1000), back))
    print("[*] 回读: target %d 次, %d 字节, list_29=%s" % (
        cnt, len(back.encode("utf-8")), "有" if "list_29" in back else "无"))
    if cnt == 0:
        print("[!] 推入失败"); sys.exit(1)
    want = time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(target))
    for attempt in (1, 2):
        adb("shell", "am start -n %s/.MainActivity" % PKG)
        time.sleep(4)
        al = adb("shell", "dumpsys alarm")
        hits = re.findall(r"origWhen=(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2})\S*[^\n]*REMINDER", al)
        print("[*] (第 %d 次) 登记 = %s（目标 %s）" % (attempt, hits[0] if hits else "?", want))
        if hits and hits[0] == want:
            break
    adb("shell", "input keyevent 3")
    print("[*] 等待到点 %s" % time.strftime("%H:%M:%S", time.localtime(target)))
    while dev_now() < target:
        time.sleep(2)
    print("[*] 到点采样 %s 分钟（中途会切换充电状态）" % minutes)
    lines = []
    t0 = time.time()
    i = 0
    marks = {60: "unplug", 180: "reset", 300: "unplug2", 420: "reset2"}
    while time.time() - t0 < minutes * 60:
        el = int(time.time() - t0)
        for at, act in sorted(marks.items()):
            if el >= at and not getattr(main, act, False):
                setattr(main, act, True)
                if act.startswith("unplug"):
                    adb("shell", "dumpsys battery unplug")
                    print(">>> %ds 拔掉充电（dumpsys battery unplug）" % el)
                else:
                    adb("shell", "dumpsys battery reset")
                    print(">>> %ds 恢复充电状态（dumpsys battery reset）" % el)
        lines.append(frame(i, tag))
        i += 1
        time.sleep(20)
    open("%s/%s_log.txt" % (SHOT, tag), "w", encoding="utf-8").write("\n".join(lines))
    print("[*] 完成 %d 帧，日志 %s/%s_log.txt" % (i, SHOT, tag))


if __name__ == "__main__":
    main()
