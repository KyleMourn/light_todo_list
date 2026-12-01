# 用 ResumedActivity 判据走到「外观页」，列出页面节点、二级入口，并截图
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]; S = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c])
def top():
    o = shs("dumpsys activity activities | grep -m1 -E 'ResumedActivity'").decode("utf-8", "replace")
    m = re.search(r"com\.lighttodo\.app/[\w.]+", o); return m.group(0) if m else "?"
def dump():
    shs("uiautomator dump /sdcard/g.xml"); return sh(["exec-out", "cat", "/sdcard/g.xml"]).decode("utf-8", "replace")
def nodes(xml):
    for n in re.findall(r"<node[^>]*?/?>", xml):
        t = re.search(r'text="([^"]*)"', n); r = re.search(r'resource-id="([^"]*)"', n)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n); c = re.search(r'clickable="(true|false)"', n)
        if b: yield (t.group(1) if t else "", r.group(1).split("/")[-1] if r else "", [int(v) for v in b.groups()], c.group(1) if c else "false")
def center(b): return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
def shot(n):
    shs("screencap -p /sdcard/s.png"); sh(["pull", "/sdcard/s.png", S + n])
shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
shs("input tap 335 779"); time.sleep(4)
print("当前页:", top())
shs("input tap 945 193"); time.sleep(5)
print("点外观后:", top())
xml = dump(); shot("appearance_now.png")
print("--- 外观页节点（有 id 或可点或有文字）---")
for t, rid, b, c in nodes(xml):
    if rid or c == "true" or t:
        print(f"  id={rid or '-':<22} clickable={c:<5} text={t[:16]!r:<20} bounds={b}")
