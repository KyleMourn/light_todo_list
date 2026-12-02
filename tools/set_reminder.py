#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把当前待办的提醒时间设成「今天 now+N 分钟」（利用自绘滚轮：只能按行拖动）。

滚轮是自绘 View（WheelView），点按不改变值，只有 ACTION_MOVE 改 offset；
所以用 input swipe 在滚轮列上竖直拖动，行高 36dp*3.5 = 126px。
注意 24 行的大甩（>约 12 行）会变成 24 行，需要反向取最短路径；这里把 |delta| 限制在 <=12。
"""
import subprocess, time, re, sys, datetime

ADB = "./.android-sdk/platform-tools/adb.exe"; SER = "192.168.137.58:43791"
ROW = 126; HX = 376; MY = 878; BANDY = 1519
DONE = (1066, 1064)


def shell(c, timeout=60):
    return subprocess.run([ADB, "-s", SER, "shell", c], capture_output=True, timeout=timeout)


def dump():
    for _ in range(3):
        shell("uiautomator dump /sdcard/d.xml")
        x = subprocess.run([ADB, "-s", SER, "exec-out", "cat", "/sdcard/d.xml"],
                           capture_output=True).stdout.decode("utf-8", "replace")
        if x.strip().startswith("<") and len(x) > 2000:
            return x
        time.sleep(1.0)
    raise SystemExit("dump failed")


def text_of(xml, key):
    for t in re.findall(r"<node[^>]*>", xml):
        if key in t:
            m = re.search(r'text="([^"]*)"', t)
            if m and m.group(1):
                return m.group(1)
    return None


def drag(x, rows, dur=1200):
    """rows>0 = 把更晚的值拖进高亮条（手指向上）。分步 <=2 行，避免一次大甩变成整轮。"""
    n = abs(rows); sign = 1 if rows > 0 else -1
    while n > 0:
        k = min(2, n); n -= k
        shell("input swipe %d %d %d %d %d" % (x, BANDY, x, BANDY - sign * k * ROW, dur))
        time.sleep(1.1)


def cur_time():
    t = text_of(dump(), "rem_time")
    if not t:
        raise SystemExit("rem_time not found")
    h, m = t.strip().split(":")
    return int(h), int(m)


def main():
    lead = int(sys.argv[1]) if len(sys.argv) > 1 else 3
    target = datetime.datetime.now() + datetime.timedelta(minutes=lead)
    th, tm = target.hour, target.minute
    print("target %02d:%02d (in %d min)" % (th, tm, lead))
    for attempt in range(1, 4):
        ch, cm = cur_time()
        dh, dm = (th - ch) % 24, (tm - cm) % 60
        if dh == 0 and dm == 0:
            print("already %02d:%02d" % (ch, cm)); break
        if dh > 12: dh -= 24
        if dm > 30: dm -= 60
        print("attempt %d: cur %02d:%02d -> drag hour %+d, minute %+d" % (attempt, ch, cm, dh, dm))
        shell("input tap 1051 1013"); time.sleep(1.8)     # rem_time row -> dialog
        if dh: drag(HX, dh)
        if dm: drag(MY, dm)
        shell("input tap %d %d" % DONE); time.sleep(1.8)  # picker_done
        subprocess.run([ADB, "-s", SER, "exec-out", "screencap", "-p"],
                       stdout=open("tools/pick_after_%d.png" % attempt, "wb"))
        nh, nm = cur_time()
        print("  now %02d:%02d" % (nh, nm))
        if (nh, nm) == (th, tm):
            print("OK"); return
    print("FAILED to reach target")


if __name__ == "__main__":
    main()
