#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""T1 真机复验：把 listId=29 / todo「测试wcx」的 ONCE 提醒设到 now+N 分钟，然后按 HOME 让 App 回后台，
到点后采样通知 / 闹钟 / DB，判断是否真的响了。

用法：python tools/t1_once.py [N分钟，默认6]
"""
import datetime, os, re, subprocess, sys, time

SER = "3B166100MZC00000"
ADB = "./.android-sdk/platform-tools/adb.exe"
ROW = 112
SHOTS = "tools/screen"


def sh(c, t=120):
    return subprocess.run([ADB, "-s", SER, "shell", c], capture_output=True, timeout=t)


def adb(*a, t=120):
    return subprocess.run([ADB, "-s", SER] + list(a), capture_output=True, timeout=t)


def text(*a, t=120):
    return adb(*a, t=t).stdout.decode("utf-8", "replace")


def focus():
    o = text("shell", "dumpsys window | grep -a mCurrentFocus | tail -1").strip()
    return o.split()[-1] if o else "?"


def dump():
    last = ""
    for _ in range(5):
        sh("uiautomator dump /sdcard/d.xml")
        last = text("exec-out", "cat", "/sdcard/d.xml")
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


def rem_val():
    x = dump()
    return g(x, "rem_time", True), g(x, "rem_time"), x


def drag(col, rows):
    for _ in range(abs(rows)):
        band = g(dump(), "picker_band")
        if not band:
            return False
        w = band[2] - band[0]
        X = band[0] + (w // 4 if col == "h" else 3 * w // 4)
        cy = (band[1] + band[3]) // 2
        step = 1 if rows > 0 else -1
        sh("input swipe %d %d %d %d 1500" % (X, cy, X, cy - step * ROW))
        time.sleep(1.5)
    return True


def db_rows():
    for f in ("light_todo.db", "light_todo.db-wal", "light_todo.db-shm"):
        data = adb("exec-out", "run-as", "com.lighttodo.app", "cat", "databases/" + f).stdout
        open("tools/db/" + f, "wb").write(data)
    import sqlite3
    c = sqlite3.connect("tools/db/light_todo.db")
    out = {}
    for r in c.execute("select id,title,done,reminderTimeMinutes,reminderRepeat,reminderEnabled,reminderNextTriggerAt from todos where listId=29"):
        if r[5] or r[1] in ("测试wcx", "微积分"):
            out[r[0]] = r
    return out


def pending_reminder_alarms():
    sh("dumpsys alarm > /sdcard/al.txt")
    L = text("exec-out", "cat", "/sdcard/al.txt").splitlines()
    hits = []
    for i, l in enumerate(L):
        if "Alarm{" in l and "lighttodo" in l and "REMINDER" in " ".join(L[i:i + 2]):
            m = re.search(r"origWhen (\d+)", l)
            if m:
                hits.append(int(m.group(1)))
    return hits


def notifications():
    sh("dumpsys notification --noredact > /sdcard/n.txt")
    s = text("exec-out", "cat", "/sdcard/n.txt")
    out = []
    for blk in re.split(r"(?=NotificationRecord\()", s):
        if "com.lighttodo.app" not in blk:
            continue
        t = re.search(r"android\.title=(.*)", blk)
        tx = re.search(r"android\.text=(.*)", blk)
        if t:
            out.append((t.group(1).strip()[:40], (tx.group(1).strip()[:40] if tx else "")))
    return out


def main():
    mins = int(sys.argv[1]) if len(sys.argv) > 1 else 6
    tgt = datetime.datetime.now() + datetime.timedelta(minutes=mins)
    th, tm = tgt.hour, tgt.minute
    print("[T1] 目标 %02d:%02d (now+%d)  开始 %s" % (th, tm, mins, datetime.datetime.now().strftime("%H:%M:%S")), flush=True)

    # 1) 回到主界面
    for _ in range(9):
        if focus().endswith("MainActivity"):
            break
        sh("input keyevent 4"); time.sleep(1.4)
    if not focus().endswith("MainActivity"):
        sh("am start -n com.lighttodo.app/.MainActivity"); time.sleep(2.0)
    x = dump()
    card = bytext(x, "卡片 #29")
    print("  卡#29 %s focus=%s" % (bool(card), focus()), flush=True)
    if not card:
        return 1
    tap(card)
    x = dump()
    tb = g(x, "col_right")
    if tb:
        tap(tb); x = dump()
    row = bytext(x, "测试wcx")
    if not row:
        print("  找不到 测试wcx 行；focus=%s" % focus(), flush=True); shot("t1_norow.png"); return 1
    tap(row); x = dump()
    rb = g(x, "reminder_row")
    print("  EditTodo focus=%s reminder_row=%s" % (focus(), bool(rb)), flush=True)
    if not rb:
        shot("t1_noedit.png"); return 1
    tap(rb); x = dump()
    print("  提醒页 focus=%s rem_time=%s" % (focus(), g(x, "rem_time", True)), flush=True)
    # 2) 设滚轮
    for attempt in range(1, 7):
        cur, b, x = rem_val()
        if cur is None:
            print("  attempt %d: rem_time 缺失 focus=%s" % (attempt, focus()), flush=True)
            shot("t1_lost.png"); return 1
        if cur == "%02d:%02d" % (th, tm):
            print("  attempt %d: 已到位 %s" % (attempt, cur), flush=True)
            break
        ch, cm = (int(v) for v in cur.split(":"))
        dh, dm = (th - ch) % 24, (tm - cm) % 60
        if dh > 12: dh -= 24
        if dm > 30: dm -= 60
        print("  attempt %d: %s -> %+d/%+d" % (attempt, cur, dh, dm), flush=True)
        tap(b, 2.0)
        drag("h", dh); drag("m", dm)
        dd = g(dump(), "picker_done")
        if not dd:
            print("    picker_done 缺失！focus=%s" % focus(), flush=True)
            shot("t1_nodone.png"); return 1
        tap(dd, 2.0)
    cur, _, x = rem_val()
    print("  最终 rem_time=%s preview=%s" % (cur, g(x, "rem_preview", True)), flush=True)
    if cur != "%02d:%02d" % (th, tm):
        print("  !! 滚轮没到位，放弃", flush=True); shot("t1_miss.png"); return 1
    shot("t1_set.png")

    # 3) 核对 DB + 闹钟
    time.sleep(1.5)
    rows = db_rows()
    r3 = rows.get(3)
    print("  DB todo3: repeat=%s min=%s enabled=%s next=%s" % (
        r3[4], r3[3], r3[5],
        datetime.datetime.fromtimestamp(r3[6] / 1000).strftime("%m-%d %H:%M:%S") if r3[6] else None), flush=True)
    al = pending_reminder_alarms()
    print("  待发 REMINDER 闹钟: %s" % [datetime.datetime.fromtimestamp(v / 1000).strftime("%H:%M:%S") for v in al], flush=True)

    # 4) 回后台，等触发
    sh("input keyevent 3")  # HOME
    print("  已按 HOME，当前 focus=%s；等待到 %02d:%02d:25" % (focus(), th, tm), flush=True)
    while True:
        now = datetime.datetime.now()
        if (now.hour, now.minute) == (th, tm) and now.second >= 25:
            break
        time.sleep(5)
    print("=== 触发后采样 %s" % datetime.datetime.now().strftime("%H:%M:%S"), flush=True)
    print("  focus=%s" % focus(), flush=True)
    nf = notifications()
    print("  应用通知 %d 条: %s" % (len(nf), nf), flush=True)
    al = pending_reminder_alarms()
    print("  剩余 REMINDER 闹钟: %s" % [datetime.datetime.fromtimestamp(v / 1000).strftime("%H:%M:%S") for v in al], flush=True)
    rows = db_rows()
    r3 = rows.get(3)
    print("  DB todo3: enabled=%s next=%s" % (r3[5], datetime.datetime.fromtimestamp(r3[6] / 1000).strftime("%m-%d %H:%M:%S") if r3[6] else None), flush=True)
    shot("t1_after.png")
    return 0


if __name__ == "__main__":
    sys.exit(main())
