# 用 uiautomator 直接读桌面卡片和预览页里「加号」节点的文本与 bounds
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout
def dump():
    sh(["shell", "uiautomator", "dump", "/sdcard/n.xml"]); return sh(["exec-out", "cat", "/sdcard/n.xml"])
def plus_nodes(tag):
    print(f"--- {tag} ---")
    for n in re.findall(r"<node[^>]*?/?>", dump()):
        t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        pk = re.search(r'package="([^"]*)"', n)
        if t and b and t.group(1).strip() in ("＋", "+", "\uff0b"):
            x0, y0, x1, y1 = [int(v) for v in b.groups()]
            print(f"   text={t.group(1)!r} pkg={pk.group(1) if pk else '-'} bounds=({x0},{y0},{x1},{y1}) size={x1-x0}x{y1-y0}")
sh(["shell", "input", "keyevent", "KEYCODE_HOME"]); time.sleep(3)
plus_nodes("桌面")
sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"]); time.sleep(5)
ns = re.findall(r"<node[^>]*?/?>", dump())
row5 = None
for n in ns:
    t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if t and b and t.group(1) == "卡片 #5":
        x0, y0, x1, y1 = [int(v) for v in b.groups()]; row5 = ((x0+x1)//2, (y0+y1)//2)
print("卡片#5 行中心:", row5)
sh(["shell", "input", "tap", str(row5[0]), str(row5[1])]); time.sleep(4)
ns = re.findall(r"<node[^>]*?/?>", dump())
ap = None
for n in ns:
    r = re.search(r'resource-id="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if r and b and r.group(1).endswith("card_settings"):
        x0, y0, x1, y1 = [int(v) for v in b.groups()]; ap = ((x0+x1)//2, (y0+y1)//2)
sh(["shell", "input", "tap", str(ap[0]), str(ap[1])]); time.sleep(5)
plus_nodes("App 外观页预览")
