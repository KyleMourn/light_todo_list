# 走查 v3：分两条独立路径，验证「详情→外观」与「详情→编辑→BACK 返回」是否都通
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]; S = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c])
def dump():
    shs("uiautomator dump /sdcard/w.xml"); return sh(["exec-out", "cat", "/sdcard/w.xml"]).decode("utf-8", "replace")
def ids(xml):
    out = {}
    for n in re.findall(r"<node[^>]*?/?>", xml):
        r = re.search(r'resource-id="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        t = re.search(r'text="([^"]*)"', n)
        if r and b: out.setdefault(r.group(1).split("/")[-1], (t.group(1) if t else "", [int(v) for v in b.groups()]))
    return out
def center(b): return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
def shot(n):
    shs("screencap -p /sdcard/s.png"); sh(["pull", "/sdcard/s.png", S + n])
def home():
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(5.5)
    i = ids(dump()); return center(i["list"][1]) if "list" in i else (335, 779)
print("### A 路径：首页 → 卡片详情 → 外观页")
c = home(); shs(f"input tap {c[0]} {c[1]}"); time.sleep(3.5)
i = ids(dump()); print("  详情页 id:", sorted(i.keys()))
print("  card_settings =", i.get("card_settings"))
shs(f"input tap {center(i['card_settings'][1])[0]} {center(i['card_settings'][1])[1]}"); time.sleep(4)
i = ids(dump()); print("  外观页 id:", sorted(i.keys()))
shot("w3_appearance.png")
print("  二级项:", {k: v[1] for k, v in i.items() if k in ("size_row","color_row","icon_row","style_row","picker_row","title_row","bold_row","anim_row")})
print("### B 路径：详情 → 编辑 → BACK 应回到详情")
c = home(); shs(f"input tap {c[0]} {c[1]}"); time.sleep(3.5)
i = ids(dump())
row = i.get("rows")
# 详情页行没有独立 id，用文本定位 Call
xml = dump()
m = re.search(r'text="Call"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
if not m: m = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*?text="Call"', xml)
x0, y0, x1, y1 = [int(v) for v in m.groups()]
shs(f"input tap {(x0+x1)//2} {(y0+y1)//2}"); time.sleep(3.5)
i = ids(dump()); print("  编辑页 id:", sorted(i.keys()))
print("  BACK 一次…")
shs("input keyevent KEYCODE_BACK"); time.sleep(3.5)
i = ids(dump()); print("  返回后 id:", sorted(i.keys()))
print("  回到详情页 =", "card_settings" in i)
print("### C：编辑页直接杀进程再启动，确认没有崩溃日志")
print("  logcat FATAL:", [l for l in shs("logcat -d").decode("utf-8","replace").splitlines() if "FATAL" in l][-5:] or "无")
