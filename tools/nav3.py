# dump 驱动的导航（带调试输出）：首页找「卡片 #4」行 -> 详情页找「外观」
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout
def dump(sh_=sh):
    sh_(["shell", "uiautomator", "dump", "/sdcard/n.xml"]); return sh_(["exec-out", "cat", "/sdcard/n.xml"])
def nodes(xml):
    out = []
    for n in re.findall(r"<node[^>]*?/?>", xml):
        t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        r = re.search(r'resource-id="([^"]*)"', n)
        if b:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]
            out.append({"t": t.group(1) if t else "", "r": (r.group(1) if r else "").split("/")[-1], "c": ((x0+x1)//2, (y0+y1)//2), "b": (x0, y0, x1, y1)})
    return out
def show(ns, tag):
    print(f"-- {tag}")
    for n in ns:
        if n["t"] or n["r"]: print(f"   {n['r'] or '-':14} {n['t'][:24]:26} {n['b']}")
def tap(p): sh(["shell", "input", "tap", str(p[0]), str(p[1])])
sh(["shell", "am", "force-stop", "com.lighttodo.app"]); sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"]); time.sleep(6)
ns = nodes(dump()); show(ns, "首页")
row = [n for n in ns if n["t"].startswith("卡片 #4")] or [n for n in ns if "卡片 #4" in n["t"]]
if not row: print("!! 首页没有卡片 #4"); sys.exit(1)
tap(row[0]["c"]); time.sleep(4)
ns = nodes(dump()); show(ns, "详情页")
ap = [n for n in ns if n["t"] == "外观"]
if not ap: print("!! 详情页没有外观按钮"); sys.exit(1)
tap(ap[0]["c"]); time.sleep(5)
open("artifacts/shot/dual_prev4.png", "wb").write(subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
ns = nodes(dump()); show(ns, "外观页")
print("captured dual_prev4.png")
