# 检查卡片 #5 的待办是否还在 DB 里，并看桌面经典卡是否随之恢复
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout
def dump():
    sh(["shell", "uiautomator", "dump", "/sdcard/c.xml"]); return sh(["exec-out", "cat", "/sdcard/c.xml"])
def nodes(xml):
    out = []
    for n in re.findall(r"<node[^>]*?/?>", xml):
        t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        r = re.search(r'resource-id="([^"]*)"', n)
        if b:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]
            out.append({"t": t.group(1) if t else "", "r": (r.group(1) if r else "").split("/")[-1], "c": ((x0+x1)//2, (y0+y1)//2), "b": (x0, y0, x1, y1)})
    return out
sh(["shell", "am", "force-stop", "com.lighttodo.app"]); sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"]); time.sleep(6)
ns = nodes(dump())
row5 = [n for n in ns if n["t"] == "卡片 #5"]
print("首页 卡片#5 行:", row5[0]["b"] if row5 else "未找到")
sh(["shell", "input", "tap", str(row5[0]["c"][0]), str(row5[0]["c"][1])]); time.sleep(4)
ns = nodes(dump())
print("详情页节点（文本/资源）:")
for n in ns:
    if n["t"] or n["r"] in ("input", "add", "list", "card_settings", "col_left", "col_right"):
        print(f"   {n['r'] or '-':14} {n['t'][:28]:30} {n['b']}")
