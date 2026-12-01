# -*- coding: utf-8 -*-
"""盯着状态栏那条实时活动胶囊：到点触发一次提醒，然后每 20 秒采一次样，看胶囊什么时候出现/消失。

用法: python tools/chip_watch.py [分钟,默认8] [tag,默认w]

每帧记录：设备时间、状态栏裁图、我们通知的 id 集合、SystemUI 的 primary/secondary 胶囊可见性、
以及 SystemUI 通知管线里我们的条目落在哪个 section（Promotions / ColorizedSectioner）。
"""
import os
import re
import subprocess
import sys
import time

ADB = ".android-sdk/platform-tools/adb.exe"
SER = "3B166100MZC00000"
PKG = "com.lighttodo.app"
SHOT = "artifacts/shot"


def adb(*args, binary=False, timeout=120):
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


def systemui_state():
    ui = adb("shell", "dumpsys activity service com.android.systemui")
    keep = {}
    for key in ("showPrimaryOngoingActivityChip", "showSecondaryOngoingActivityChip"):
        vals = re.findall(r"%s:(true|false)" % key, ui)
        keep[key] = vals[-1] if vals else "?"
    # 我们的条目出现在哪些 section 里（Promotions / ColorizedSectioner 附近的行）
    idx = ui.find("notifPromoters")
    keep["promoters"] = "yes" if idx >= 0 else "no"
    ours = [l.strip()[:90] for l in ui.splitlines() if PKG in l][:3]
    keep["ours_in_systemui"] = " | ".join(ours) if ours else "-"
    return keep


def notif_ids():
    d = adb("shell", "dumpsys notification --noredact")
    return sorted(set(re.findall(r"pkg=%s[^\n]*?id=(\d+)" % PKG, d)))


def main():
    minutes = float(sys.argv[1]) if len(sys.argv) > 1 else 8
    tag = sys.argv[2] if len(sys.argv) > 2 else "w"
    os.makedirs(SHOT, exist_ok=True)
    lines = []
    t_end = time.time() + minutes * 60
    i = 0
    print("[*] 开始观察 %s 分钟，每 20 秒一帧" % minutes)
    while time.time() < t_end:
        p = "%s/%s_%03d.png" % (SHOT, tag, i)
        open(p, "wb").write(adb("exec-out", "screencap", "-p", binary=True))
        bar = crop(p)
        st = systemui_state()
        ids = notif_ids()
        row = "[%s] t=%s primary=%s secondary=%s ids=%s" % (
            time.strftime("%H:%M:%S"), dev_now(), st["showPrimaryOngoingActivityChip"],
            st["showSecondaryOngoingActivityChip"], ",".join(ids) or "-")
        print(row)
        lines.append(row + "\n  bar=" + bar + "\n  systemui_ours=" + st["ours_in_systemui"])
        i += 1
        time.sleep(20)
    open("%s/%s_log.txt" % (SHOT, tag), "w", encoding="utf-8").write("\n".join(lines))
    print("[*] 完成，共 %d 帧，日志 %s/%s_log.txt" % (i, SHOT, tag))


if __name__ == "__main__":
    main()
