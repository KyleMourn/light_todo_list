#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 listId=29 某个待办的提醒设到 N 分钟后（滚轮逐行拖动 + 每轮读回校验）。

用法：python tools/flow2.py <待办标题> <N 分钟>

关键教训（都踩过）：
- WheelView 行高 = 32dp * density(3.5) = 112px；一次 swipe 1500ms 拖 112px 恰好一格，拖多格会被 fling 甩飞。
- 点滚轮本身不改值；弹层按钮坐标会随页面滚动变化（picker_done 一度在 y=987、一度在 y=1085），**必须每轮重新 dump 取坐标**。
- 若弹层已经开着又去点 rem_time（其实落在弹层标题上），页面会失去 rem_time 节点，看起来像"页面丢了"。
"""
import datetime, os, re, subprocess, sys, time

SER = os.environ.get("LT_SERIAL", "3B166100MZC00000")
ADB = "./.android-sdk/platform-tools/adb.exe"
ROW = 112
SHOTS = "tools/screen/flow2"


def sh(c, t=90):
    return subprocess.run([ADB, "-s", SER, "shell", c], capture_output=True, timeout=t)


def focus():
    o = subprocess.run([ADB, "-s", SER, "shell", "dumpsys window | grep -a mCurrentFocus | tail -1"],
                       capture_output=True).stdout.decode("utf-8", "replace").strip()
    return o.split()[-1] if o else "?"


def dump():
    last = ""
    for _ in range(5):
        sh("uiautomator dump /sdcard/d.xml")
        last = subprocess.run([ADB, "-s", SER, "exec-out", "cat", "/sdcard/d.xml"],
                              capture_output=True).stdout.decode("utf-8", "replace")
        if last.lstrip().startswith("<") and len(last) > 2500:
            return last
        time.sleep(1.2)
    return last


def nodes(x):
    out = []
    for t in re.findall(r"<node[^>]*>", x):
        i = re.search(r'resource-id="([^"]*)"', t)
        tx = re.search(r'text="([^"]*)"', t)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
        if b:
            out.append((i.group(1).split("/")[-1] if i else "", tx.group(1) if tx else "",
                        tuple(map(int, b.groups()))))
    return out


def g(x, k, text=False):
    for i, tx, b in nodes(x):
        if i == k:
            return tx if text else b
    return None


def bytext(x, s):
    for i, tx, b in nodes(x):
        if tx == s:
            return b
    return None


def tap(b, w=1.9):
    sh("input tap %d %d" % ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
    time.sleep(w)


def shot(n):
    os.makedirs(SHOTS, exist_ok=True)
    subprocess.run([ADB, "-s", SER, "exec-out", "screencap", "-p"],
                   stdout=open(SHOTS + "/" + n, "wb"))


def rem_val():
    x = dump()
    return g(x, "rem_time", True), g(x, "rem_time"), x


def close_picker():
    x = dump()
    if g(x, "picker_band"):
        tap(g(x, "picker_cancel") or g(x, "picker_done"))


def drag(col, rows):
    """在弹层里逐行拖；col='h' 小时列 / 'm' 分钟列；正数=值增大。"""
    step = 1 if rows > 0 else -1
    for _ in range(abs(rows)):
        x = dump()
        band = g(x, "picker_band")
        if not band:
            return False
        w = band[2] - band[0]
        X = band[0] + (w // 4 if col == "h" else 3 * w // 4)
        cy = (band[1] + band[3]) // 2
        sh("input swipe %d %d %d %d 1500" % (X, cy, X, cy - step * ROW))
        time.sleep(1.5)
    return True


def commit():
    x = dump()
    d = g(x, "picker_done")
    if not d:
        return False
    tap(d, 2.2)
    return True


def set_wheel(th, tm):
    target = "%02d:%02d" % (th, tm)
    for attempt in range(1, 9):
        cur, b, x = rem_val()
        if cur is None:
            close_picker()
            cur, b, x = rem_val()
        if cur is None:
            print("  attempt %d: rem_time 不见了 (focus=%s)" % (attempt, focus()))
            shot("lost%d.png" % attempt)
            return False
        if cur == target:
            return True
        ch, cm = (int(v) for v in cur.split(":"))
        dh, dm = (th - ch) % 24, (tm - cm) % 60
        if dh > 12: dh -= 24
        if dm > 30: dm -= 60
        print("  attempt %d: %s -> hour %+d minute %+d" % (attempt, cur, dh, dm))
        tap(b, 2.2)
        if not drag("h", dh):
            continue
        if not drag("m", dm):
            continue
        if not commit():
            continue
    cur, _, _ = rem_val()
    return cur == target


def main():
    title = sys.argv[1]
    mins = int(sys.argv[2])
    tgt = datetime.datetime.now() + datetime.timedelta(minutes=mins)
    th, tm = tgt.hour, tgt.minute
    print("title=%s target=%s (now+%d)" % (title, "%02d:%02d" % (th, tm), mins))

    if os.environ.get("LT_SKIP_NAV") == "1":
        # 已经停在提醒页：直接调滚轮
        cur, _, x = rem_val()
        if cur is None:
            sys.exit("LT_SKIP_NAV: 不在提醒页 focus=" + focus())
        print("  (skip nav) start value = %s" % cur)
        ok = set_wheel(th, tm)
        cur, _, x = rem_val()
        print("FINAL rem_time=%s preview=%s" % (cur, g(x, "rem_preview", True)))
        if not ok:
            close_picker()
        return ok
    for _ in range(9):
        if focus().endswith("MainActivity"):
            break
        sh("input keyevent 4"); time.sleep(1.6)
    x = dump()
    card = bytext(x, "卡片 #29")
    if not card:
        sh("am start -n com.lighttodo.app/.MainActivity"); time.sleep(2.0)
        x = dump(); card = bytext(x, "卡片 #29")
    if not card:
        sys.exit("card #29 not found; focus=" + focus())
    tap(card)
    x = dump()
    row = None
    for tab in ("col_left", "col_right"):
        tb = g(x, tab)
        if tb:
            tap(tb); x = dump()
        if bytext(x, title):
            row = bytext(x, title); break
        for _ in range(3):
            sh("input swipe 636 1900 636 1200 400"); time.sleep(1.3)
            x = dump()
            if bytext(x, title):
                row = bytext(x, title); break
        if row: break
    if not row:
        sys.exit("row not found: " + title)
    tap(row)
    x = dump()
    rb = g(x, "reminder_row")
    if not rb:
        shot("noremrow.png")
        sys.exit("reminder_row not found; focus=" + focus())
    tap(rb)
    x = dump()
    if not g(x, "rem_time"):
        sw = g(x, "rem_switch")
        print("  reminder off (switch=%s) -> turning on" % (sw,))
        if sw:
            tap(sw); time.sleep(1.5)
    cur, b, x = rem_val()
    if cur is None:
        shot("noremt.png")
        sys.exit("rem_time not found; focus=" + focus())
    print("  start value = %s" % cur)
    ok = set_wheel(th, tm)
    cur, _, x = rem_val()
    print("FINAL rem_time=%s preview=%s focus=%s" % (cur, g(x, "rem_preview", True), focus()))
    shot("final.png")
    if not ok:
        close_picker()
    return ok


if __name__ == "__main__":
    ok = main()
    print("match =", ok)
    sys.exit(0 if ok else 1)