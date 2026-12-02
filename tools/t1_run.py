#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""T1 全流程（一个进程跑完，避免被人工操作插进来）：
   导航 → 滚轮设到 now+N 分钟 → 校验 DB 已落盘 → 用 adb 广播同步闹钟 → 校验闹钟 extra → 回 HOME 并杀进程
   → 等到点后采样（通知 / logcat / 闹钟 / DB）→ 还原。

用法：python tools/t1_run.py [N分钟，默认5]
"""
import datetime, re, sqlite3, subprocess, sys, time

sys.path.insert(0, "tools")
import t1_lab as lab

ADB = lab.ADB
SER = lab.SER
DBDIR = "tools/db"


def sh(c, t=90):
    return subprocess.run([ADB, "-s", SER, "shell", c], capture_output=True, timeout=t)


def text(*a, t=90):
    return subprocess.run([ADB, "-s", SER] + list(a), capture_output=True, timeout=t).stdout.decode("utf-8", "replace")


def pull_db(tag=""):
    for f in ("light_todo.db", "light_todo.db-wal", "light_todo.db-shm"):
        b = subprocess.run([ADB, "-s", SER, "exec-out", "run-as", "com.lighttodo.app", "cat", "databases/" + f],
                           capture_output=True, timeout=90).stdout
        open(DBDIR + "/" + f, "wb").write(b)
    c = sqlite3.connect(DBDIR + "/light_todo.db")
    row = next(iter(c.execute(
        "select reminderEnabled, reminderRepeat, reminderTimeMinutes, reminderNextTriggerAt, reminderDateEpochDay "
        "from todos where listId=29 and id=3")), None)
    c.close()
    if not row:
        return None
    return {"enabled": row[0], "repeat": row[1], "min": row[2], "next": row[3],
            "nextStr": datetime.datetime.fromtimestamp(row[3] / 1000).strftime("%m-%d %H:%M:%S") if row[3] else None,
            "date": row[4]}


def alarms():
    out = text("shell", "dumpsys alarm | grep -a -A5 'lighttodo.app.action.REMINDER'")
    hits = []
    for blk in out.split("Alarm{"):
        if "lighttodo" not in blk:
            continue
        m = re.search(r"origWhen (\d+)", blk)
        w = re.search(r"windowLength (\d+)", blk)
        st = re.search(r"lighttodo://reminder/(\d+)/(\d+)/(\d+)", blk)
        if m:
            hits.append((int(m.group(1)), int(w.group(1)) if w else -1, st.group(3) if st else "?"))
    return hits


def notifs():
    s = text("shell", "dumpsys notification --noredact")
    n = len(re.findall(r"pkg=com.lighttodo.app", s))
    tiles = re.findall(r"android\.title=([^\n]*)|android\.text=([^\n]*)", s)
    return n


def main():
    mins = int(sys.argv[1]) if len(sys.argv) > 1 else 5
    tgt_dt = datetime.datetime.now() + datetime.timedelta(minutes=mins)
    tgt = tgt_dt.strftime("%H:%M")
    print("[T1] 开始 %s  目标 %s (now+%d)" % (datetime.datetime.now().strftime("%H:%M:%S"), tgt, mins), flush=True)

    rc = lab.main_impl = None
    sys.argv = ["t1_lab.py", tgt]
    rc = lab.main()
    print("[T1] 滚轮阶段 rc=%d  focus=%s" % (rc, lab.focus()), flush=True)
    if rc != 0:
        return 1

    print("[T1] 页面 rem_time=%s preview=%s" % (lab.g(lab.dump(), "rem_time", True), lab.g(lab.dump(), "rem_preview", True)), flush=True)
    time.sleep(1.5)
    st = pull_db()
    print("[T1] DB 落盘: %s" % st, flush=True)
    if not st or not st["enabled"]:
        print("[T1] !! DB 里提醒没开，放弃", flush=True)
        return 1
    exp = int(time.mktime(tgt_dt.replace(second=0, microsecond=0).timetuple()) * 1000)
    if abs(st["next"] - exp) > 90000:
        print("[T1] !! nextTriggerAt=%s 与目标 %s 差太多，放弃" % (st["nextStr"], tgt), flush=True)
        return 1
    al = alarms()
    print("[T1] 触发前闹钟: %s" % [(datetime.datetime.fromtimestamp(a / 1000).strftime("%m-%d %H:%M:%S"), "win=%d" % w, "stage=%s" % s) for a, w, s in al], flush=True)

    # 重新同步一次闹钟（让 EXTRA_TRIGGER_AT 带上真实时刻）
    now_ms = int(time.time() * 1000)
    print("[T1] 广播同步（run-as）…", flush=True)
    o = text("shell", "run-as com.lighttodo.app am broadcast --user 0 -a com.lighttodo.app.action.REMINDER "
                      "-n com.lighttodo.app/.reminder.ReminderReceiver --ei list_id 29 --el todo_id 3 "
                      "--ei reminder_stage 0 --el reminder_trigger_at %d" % now_ms)
    print("   " + o.strip().replace("\n", " | ")[:300], flush=True)
    time.sleep(3)
    st2 = pull_db()
    print("[T1] 广播后 DB: %s" % st2, flush=True)
    al = alarms()
    print("[T1] 广播后闹钟: %s" % [(datetime.datetime.fromtimestamp(a / 1000).strftime("%H:%M:%S"), "win=%d" % w, "stage=%s" % s) for a, w, s in al], flush=True)

    sh("input keyevent 3")
    time.sleep(1.5)
    print("[T1] HOME 后 focus=%s" % lab.focus(), flush=True)
    sh("logcat -c")
    sh("am kill com.lighttodo.app")
    time.sleep(2)
    print("[T1] 杀进程后 ps 行数=%d" % len([l for l in text("shell", "ps -A").splitlines() if "lighttodo" in l]), flush=True)

    print("[T1] 等待到点 %s +25s …" % tgt, flush=True)
    while True:
        n = text("shell", "date +%H:%M").strip()
        if n >= tgt:
            break
        time.sleep(5)
    time.sleep(25)
    print("=== 采样 %s ===" % text("shell", "date +%H:%M:%S").strip(), flush=True)
    procs = [l for l in text("shell", "ps -A").splitlines() if "lighttodo" in l]
    print("[T1] 采样时进程: %s" % (procs[:2] if procs else "无（进程没起来）"), flush=True)
    print("[T1] 通知条数=%d" % notifs(), flush=True)
    print("[T1] 通知详情: %s" % text("shell", "dumpsys notification --noredact | grep -a -A6 'pkg=com.lighttodo.app' | grep -aE 'android.title|android.text|channel='" ).strip().replace("\n", " | ")[:400], flush=True)
    print("[T1] logcat LightTodoReminder: %s" % text("logcat", "-d", "-s", "LightTodoReminder:*").strip().replace("\n", " | ")[:600], flush=True)
    hits = [l for l in text("logcat", "-d").splitlines() if "lighttodo" in l.lower()]
    print("[T1] logcat 含 lighttodo 的行数=%d 尾部: %s" % (len(hits), " | ".join(h.strip()[-110:] for h in hits[-6:])), flush=True)
    al = alarms()
    print("[T1] 采样后闹钟: %s" % [(datetime.datetime.fromtimestamp(a / 1000).strftime("%m-%d %H:%M:%S"), "win=%d" % w, "stage=%s" % s) for a, w, s in al], flush=True)
    st3 = pull_db()
    print("[T1] 采样后 DB: %s" % st3, flush=True)
    lab.shot("t1_after.png")
    print("[T1] 结束", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
