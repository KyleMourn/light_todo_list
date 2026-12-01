# 全页面走查：逐页截图并收集 logcat 里的异常（自查用，只导航不改数据）
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
S = "artifacts/shot/"
def sh(args): return subprocess.run(A + args, capture_output=True).stdout
def shs(cmd): return sh(["shell", cmd])
def dump():
    shs("uiautomator dump /sdcard/w.xml"); return sh(["exec-out", "cat", "/sdcard/w.xml"]).decode("utf-8", "replace")
def find(xml, text=None, id_suffix=None):
    for n in re.findall(r"<node[^>]*?/?>", xml):
        t = re.search(r'text="([^"]*)"', n); r = re.search(r'resource-id="([^"]*)"', n)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if not b: continue
        ok = (text is not None and t and t.group(1) == text) or \
             (id_suffix is not None and r and r.group(1).endswith(id_suffix))
        if ok:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]
            if x1 > x0 and y1 > y0: return ((x0 + x1) // 2, (y0 + y1) // 2)
    return None
def tap(pos, label, wait=3.0):
    if not pos:
        print(f"  [跳过] 找不到 {label}"); return None
    shs(f"input tap {pos[0]} {pos[1]}"); time.sleep(wait); return pos
def shot(name):
    shs("screencap -p /sdcard/s.png"); sh(["pull", "/sdcard/s.png", S + name]); print(f"  截图 {name}")
def page(tag):
    xml = dump()
    title = re.search(r'text="([^"]{1,20})"[^>]*?bounds="\[\d+,(\d+)\]', xml)
    print(f"--- {tag} ---")
    shot(tag + ".png")
    return xml
shs("logcat -c")
shs("am force-stop com.lighttodo.app")
shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
xml = page("s1_home")
tap(find(xml, text="卡片 #5"), "卡片#5 行", 4)
xml = page("s2_card_detail")
# 详情页：点一行进编辑页
row = find(xml, text="Call") or find(xml, text="Buy")
tap(row, "行 Call/Buy", 4)
xml = page("s3_edit")
tap(find(xml, id_suffix="reminder_row"), "reminder_row", 4)
xml = page("s4_reminder")
shs("input keyevent KEYCODE_BACK"); time.sleep(3)
shs("input keyevent KEYCODE_BACK"); time.sleep(3)
xml = dump()
# 详情页 → 外观：在详情页找设置入口；找不到就回首页找
ap = find(xml, id_suffix="card_settings")
if ap:
    tap(ap, "外观", 5); xml = page("s5_widget_settings")
    for label, sfx in (("选择卡片", "card_picker"), ("字号", "size_row"), ("颜色", "color_row"), ("图标", "icon_row")):
        p = find(xml, id_suffix=sfx)
        if p:
            tap(p, label, 4); xml = page("s6_" + sfx); shs("input keyevent KEYCODE_BACK"); time.sleep(3); xml = dump()
print("=== logcat 异常扫描 ===")
log = shs("logcat -d -v brief").decode("utf-8", "replace")
pat = re.compile(r"(FATAL EXCEPTION|AndroidRuntime|StrictMode|ANR in com.lighttodo|Don't call setOnClickListener|InflateException|WindowManager.*BadToken)")
hits = [l for l in log.splitlines() if pat.search(l) or ("com.lighttodo.app" in l and re.search(r"\bE/", l))]
print("\n".join(hits[-40:]) if hits else "无 FATAL / AndroidRuntime / ANR / StrictMode 记录")
