#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 listId=29 / todo「测试wcx」的提醒时刻精确设成给定 HH:MM（滚轮逐格拖动）。

用法：python tools/t1_lab.py HH:MM
退出码：0 成功并且页面停在提醒设置页；非 0 失败（打印原因 + 截图）。
"""
import re, subprocess, sys, time, os

SER = "3B166100MZC00000"
ADB = "./.android-sdk/platform-tools/adb.exe"
ROW = 112          # WheelView.ROW_HEIGHT_DP(32) * density(3.5)
SHOTS = "tools/screen"


def adb(*a, t=90):
    return subprocess.run([ADB, "-s", SER] + list(a), capture_output=True, timeout=t)


def text(*a, t=90):
    return adb(*a, t=t).stdout.decode("utf-8", "replace")


def sh(c, t=90):
    return subprocess.run([ADB, "-s", SER, "shell", c], capture_output=True, timeout=t)


def focus():
    o = text("shell", "dumpsys window | grep -a mCurrentFocus | tail -1").strip()
    return o.split()[-1].rstrip("}") if o else "?"


def dump(need=None, tries=4, gap=1.0):
    """取一次有效 dump。need 给定时要求 XML 里必须出现该 id，否则重试。
    返回 XML 字符串；彻底失败返回 ''（调用方据此区分「dump 失败」与「节点真的不在」）。"""
    last = ""
    for _ in range(tries):
        sh("rm -f /sdcard/d.xml; uiautomator dump /sdcard/d.xml >/dev/null 2>&1")
        last = text("exec-out", "cat", "/sdcard/d.xml")
        if last.lstrip().startswith("<") and len(last) > 2500:
            if need is None or ('resource-id="' in last and need in last):
                return last
        time.sleep(gap)
    return ""


def nodes(x):
    out = []
    for t in re.findall(r"<node[^>]*>", x):
        i = re.search(r'resource-id="([^"]*)"', t)
        tx = re.search(r'text="([^"]*)"', t)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
        if b:
            out.append((i.group(1).split("/")[-1] if i else "",
                        tx.group(1) if tx else "", tuple(map(int, b.groups()))))
    return out


def g(x, k, textmode=False):
    for i, tx, b in nodes(x):
        if i == k:
            return tx if textmode else b
    return None


def bytext(x, s):
    for i, tx, b in nodes(x):
        if tx == s:
            return b
    return None


def tap(b, w=1.8):
    sh("input tap %d %d" % ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
    time.sleep(w)


def shot(n):
    os.makedirs(SHOTS, exist_ok=True)
    open(SHOTS + "/" + n, "wb").write(adb("exec-out", "screencap", "-p").stdout)


def rem_time():
    x = dump(need="rem_time", tries=3, gap=0.8)
    if not x:
        return None, None, ""
    return g(x, "rem_time", True), g(x, "rem_time"), x


def band_now():
    """返回弹层 band；XML 有效但没有 band 才返回 None。"""
    x = dump(need="picker_row", tries=3, gap=0.8)
    if not x:
        return "DUMP_FAIL"
    return g(x, "picker_band")


def wait_band(sec=8.0):
    end = time.time() + sec
    while time.time() < end:
        b = band_now()
        if isinstance(b, tuple):
            return b
        time.sleep(0.5)
    return None


def wait_band_gone(sec=8.0):
    end = time.time() + sec
    while time.time() < end:
        b = band_now()
        if b is None:
            return True
        time.sleep(0.5)
    return False


def cancel_stray_picker():
    """进来时若弹层还开着，先关掉，避免点击落到弹层上把页面搞乱。"""
    b = band_now()
    if isinstance(b, tuple):
        x = dump(need="picker_cancel")
        cb = g(x, "picker_cancel") if x else None
        if cb:
            print("  [guard] 关掉遗留弹层", flush=True)
            tap(cb, 1.5)
            wait_band_gone()


def drag(col, rows):
    """逐格拖动：每格都重新 dump 弹层坐标（坐标随页面滚动变化，绝不能缓存）。"""
    step = 1 if rows > 0 else -1
    for k in range(abs(rows)):
        b = band_now()
        if b == "DUMP_FAIL":
            print("    !! dump 失败（连续 3 次），重试一次", flush=True)
            time.sleep(1.0)
            b = band_now()
        if not isinstance(b, tuple):
            print("    !! 拖动第 %d 格时弹层不见了" % (k + 1), flush=True)
            return False
        w = b[2] - b[0]
        X = b[0] + (w // 4 if col == "h" else 3 * w // 4)
        cy = (b[1] + b[3]) // 2
        sh("input swipe %d %d %d %d 1500" % (X, cy, X, cy - step * ROW))
        time.sleep(1.3)
    return True


def front_main(tries=4):
    """把 App 主界面拉到前台并确认：先 HOME 清台，再 am start，再验焦点。
    设备上可能有别人/别的进程在操作，所以每步都必须验焦点而不是假设成功。"""
    for t in range(tries):
        sh("input keyevent 3")
        time.sleep(1.5)
        sh("am start -n com.lighttodo.app/.MainActivity")
        f = ""
        for _ in range(6):
            time.sleep(1.0)
            f = focus()
            if f.endswith("MainActivity"):
                print("  [front] 第 %d 次: focus=%s" % (t + 1, f), flush=True)
                return True
        print("  [front] 第 %d 次失败: focus=%s" % (t + 1, f), flush=True)
        for _ in range(3):
            sh("input keyevent 4")
            time.sleep(1.0)
    return False


def goto_reminder_page():
    if not front_main():
        print("无法把 MainActivity 拉到前台（focus=%s）" % focus(), flush=True)
        shot("lab_nofront.png")
        return False
    x = dump(need='"hint"', tries=3) or dump()
    card = bytext(x, "卡片 #29")
    if not card:
        print("找不到 卡片 #29 (focus=%s)" % focus(), flush=True)
        return False
    tap(card)
    x = dump(need='"add_icon"', tries=3) or dump()
    tb = g(x, "col_right")
    if tb:
        tap(tb)
        x = dump(need='"add_icon"', tries=3) or dump()
    row = bytext(x, "测试wcx")
    if not row:
        print("找不到 测试wcx 行 focus=%s" % focus(), flush=True)
        shot("lab_norow.png")
        return False
    tap(row)
    x = dump(need='"reminder_row"', tries=3) or dump()
    rb = g(x, "reminder_row")
    if not rb:
        print("EditTodo 没有 reminder_row focus=%s" % focus(), flush=True)
        shot("lab_noedit.png")
        return False
    tap(rb)
    x = dump(need='"rem_time"', tries=4) or dump()
    if not g(x, "rem_time"):
        print("提醒设置页异常 focus=%s" % focus(), flush=True)
        shot("lab_norem.png")
        return False
    return True


def main():
    if len(sys.argv) < 2 or not re.match(r"^\d{1,2}:\d{2}$", sys.argv[1]):
        print("用法: python tools/t1_lab.py HH:MM")
        return 2
    th, tm = (int(v) for v in sys.argv[1].split(":"))
    tgt = "%02d:%02d" % (th, tm)
    print("[lab] 目标 %s  now=%s" % (tgt, time.strftime("%H:%M:%S")), flush=True)

    if not goto_reminder_page():
        return 1
    cancel_stray_picker()
    cur, b, x = rem_time()
    print("  当前 rem_time=%s focus=%s" % (cur, focus()), flush=True)

    for attempt in range(1, 9):
        if cur is None:
            print("  attempt %d: rem_time 读取失败 focus=%s" % (attempt, focus()), flush=True)
            shot("lab_lost.png")
            return 1
        ch, cm = (int(v) for v in cur.split(":"))
        dh = (th - ch) % 24
        dm = (tm - cm) % 60
        if dh > 12:
            dh -= 24
        if dm > 30:
            dm -= 60
        if dh == 0 and dm == 0:
            print("  已到位 %s（attempt %d）" % (cur, attempt), flush=True)
            return 0
        print("  attempt %d: %s -> %+dh/%+dm (%d 格)" % (attempt, cur, dh, dm, abs(dh) + abs(dm)), flush=True)
        tap(b, 2.0)
        if not wait_band():
            print("    弹层没出现 focus=%s" % focus(), flush=True)
            shot("lab_noband.png")
            return 1
        if not drag("h", dh) or not drag("m", dm):
            shot("lab_dragfail.png")
            return 1
        x = dump(need="picker_done", tries=3)
        dd = g(x, "picker_done") if x else None
        if not dd:
            print("    picker_done 缺失 focus=%s" % focus(), flush=True)
            shot("lab_nodone.png")
            return 1
        tap(dd, 1.5)
        if not wait_band_gone():
            print("    弹层没关掉 focus=%s" % focus(), flush=True)
            shot("lab_stuck.png")
            return 1
        cur, b, x = rem_time()
        print("     -> rem_time=%s preview=%s" % (cur, g(x, "rem_preview", True) if x else None), flush=True)
    print("!! 8 轮仍未到位", flush=True)
    shot("lab_miss.png")
    return 1


if __name__ == "__main__":
    sys.exit(main())
