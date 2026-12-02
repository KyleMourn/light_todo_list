#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把指定待办的提醒设为「今天 now+N 分钟」（ONCE）。

关键事实（踩过的坑）：
- 提醒开关 com.lighttodo.app:id/rem_switch 的 checked 属性**不可信**（开着也报 false），
  必须用「面板里有没有 rem_time 行」来判断开关状态，否则会把已经开着的提醒关掉。
- 时间是自绘 WheelView：点按不改值，只有 input swipe 竖直拖动才改；行高 36dp*3.5=126px。
- 待办已完成(done=1)时 ReminderScheduler.sync() 会取消闹钟，所以必须选未完成的待办。
"""
import os, re, subprocess, sys, time, datetime

SER = os.environ.get("LT_SERIAL", "3B166100MZC00000")
ADB = "./.android-sdk/platform-tools/adb.exe"
ROW = 112  # WheelView.ROW_HEIGHT_DP = 32f * density 3.5 = 112px（不是 36dp，早前按 126 算才一直拖不准）
HX = 376; MY = 878; BANDY = 1519; DONE = (1066, 1064)


def shell(c, timeout=60):
    return subprocess.run([ADB, "-s", SER, "shell", c], capture_output=True, timeout=timeout)


def dump(tries=4):
    for _ in range(tries):
        shell("uiautomator dump /sdcard/d.xml")
        x = subprocess.run([ADB, "-s", SER, "exec-out", "cat", "/sdcard/d.xml"],
                           capture_output=True).stdout.decode("utf-8", "replace")
        if x.strip().startswith("<") and len(x) > 1500:
            return x
        time.sleep(1.2)
    raise SystemExit("dump failed")


def nodes(xml):
    out = []
    for t in re.findall(r"<node[^>]*>", xml):
        def g(k):
            m = re.search(k + r'="([^"]*)"', t)
            return m.group(1) if m else ""
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
        if not b:
            continue
        x1, y1, x2, y2 = map(int, b.groups())
        out.append({"id": g("resource-id"), "text": g("text"), "desc": g("content-desc"),
                    "cls": g("class"), "checked": g("checked"),
                    "cx": (x1 + x2) // 2, "cy": (y1 + y2) // 2, "b": (x1, y1, x2, y2)})
    return out


def find(xml, key, val, exact=False):
    for n in nodes(xml):
        if (n[key] == val) if exact else (val in n[key]):
            return n
    return None


def tap(n):
    shell("input tap %d %d" % (n["cx"], n["cy"])); time.sleep(1.6)


def drag(x, rows, dur=1200):
    n = abs(rows); sign = 1 if rows > 0 else -1
    while n > 0:
        k = 1; n -= k
        shell("input swipe %d %d %d %d %d" % (x, BANDY, x, BANDY - sign * k * ROW, dur))
        time.sleep(1.1)


def set_wheel(th, tm):
    """把滚轮调到 th:tm：每次「打开弹层→只拖需要变的列→完成→读回 rem_time」校验，最多 8 轮。"""
    for attempt in range(1, 9):
        n = find(dump(), "id", "rem_time")
        if not n:
            return False
        ch, cm = (int(v) for v in n["text"].strip().split(":"))
        if (ch, cm) == (th, tm):
            return True
        dh, dm = (th - ch) % 24, (tm - cm) % 60
        if dh > 12: dh -= 24
        if dm > 30: dm -= 60
        print("  attempt %d: %02d:%02d -> hour %+d minute %+d" % (attempt, ch, cm, dh, dm))
        tap(n)
        if dh: drag(HX, dh)
        if dm: drag(MY, dm)
        shell("input tap %d %d" % DONE); time.sleep(1.6)
    n = find(dump(), "id", "rem_time")
    return bool(n and n["text"].strip() == "%02d:%02d" % (th, tm))


def focus():
    return subprocess.run([ADB, "-s", SER, "shell", "dumpsys window | grep -a mCurrentFocus | tail -1"],
                          capture_output=True).stdout.decode("utf-8", "replace").strip()


def go_main():
    """回到 MainActivity：先连按返回键，直到焦点落在 MainActivity（没有卡片时再启动）。"""
    for _ in range(6):
        f = focus()
        if "MainActivity" in f:
            return
        shell("input keyevent 4"); time.sleep(1.4)
    shell("am start -n com.lighttodo.app/.MainActivity"); time.sleep(2.5)


def open_reminder_page(title):
    go_main()
    for _ in range(3):
        x = dump()
        card = find(x, "text", "卡片 #29")
        if card:
            tap(card); break
        shell("input swipe 636 1600 636 900 400"); time.sleep(1.2)
    else:
        raise SystemExit("card #29 not found")
    for tab in ("col_left", "col_right"):
        tabn = find(dump(), "id", tab)
        if tabn:
            tap(tabn)
        for _ in range(3):
            x = dump()
            row = find(x, "text", title, exact=True)
            if row:
                tap(row)
                tap(find(dump(), "id", "reminder_row"))
                return
            shell("input swipe 636 1900 636 1200 400"); time.sleep(1.2)
    raise SystemExit("todo row not found: " + title)


def reminder_on():
    """保证提醒开关处于开启状态：以面板里有没有 rem_time 为准。"""
    x = dump()
    if find(x, "id", "rem_time"):
        print("reminder already ON")
        return
    sw = find(x, "id", "rem_switch") or find(x, "desc", "提醒")
    tap(sw)
    x = dump()
    if not find(x, "id", "rem_time"):
        raise SystemExit("reminder switch did not turn on")


def main():
    title = sys.argv[1]
    lead = int(sys.argv[2]) if len(sys.argv) > 2 else 4
    target = datetime.datetime.now() + datetime.timedelta(minutes=lead)
    print("todo=%s target=%02d:%02d (now+%d)" % (title, target.hour, target.minute, lead))
    open_reminder_page(title)
    reminder_on()
    ok = set_wheel(target.hour, target.minute)
    print("wheel set ok =", ok)
    x = dump()
    for k in ("rem_preview", "rem_time"):
        n = find(x, "id", k)
        print("  %s = %s" % (k, n and n["text"]))
    back = find(x, "id", "rem_back")
    if back:
        tap(back)
    print("done")


if __name__ == "__main__":
    main()