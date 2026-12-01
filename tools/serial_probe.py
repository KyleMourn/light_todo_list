# 严格串行走查：每步都用 ResumedActivity 断言「点击前在哪、点击后到哪」，避免上一次脚本遗留的页面状态污染结论
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]; S = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c])
def top():
    o = shs("dumpsys activity activities | grep -m1 ResumedActivity").decode("utf-8", "replace")
    m = re.search(r"com\.lighttodo\.app/([\w.]+)", o); return m.group(1) if m else "?"
def dump():
    shs("uiautomator dump /sdcard/h.xml"); return sh(["exec-out", "cat", "/sdcard/h.xml"]).decode("utf-8", "replace")
def find(xml, text=None, rid=None):
    for n in re.findall(r"<node[^>]*?/?>", xml):
        t = re.search(r'text="([^"]*)"', n); r = re.search(r'resource-id="([^"]*)"', n)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if not b: continue
        if (text is not None and t and t.group(1) == text) or (rid is not None and r and r.group(1).endswith(rid)):
            x0, y0, x1, y1 = [int(v) for v in b.groups()]
            if x1 > x0 and y1 > y0: return ((x0 + x1) // 2, (y0 + y1) // 2)
    return None
def step(label, expect, pos):
    before = top()
    if pos is None: print(f"[{label}] 找不到目标（当前 {before}）"); return False
    shs(f"input tap {pos[0]} {pos[1]}"); time.sleep(4)
    after = top()
    ok = after == expect
    print(f"[{'OK ' if ok else 'BAD'}] {label}: 点击前={before} 点={pos} 点击后={after}（期望 {expect}）")
    return ok
def shot(n):
    shs("screencap -p /sdcard/s.png"); sh(["pull", "/sdcard/s.png", S + n])
# 干净的起点：force-stop 完成后再启动，中间留足时间
shs("am force-stop com.lighttodo.app"); time.sleep(2.5)
shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
print("起点:", top())
xml = dump()
step("首页:点卡片#5行", "CardDetailActivity", find(xml, text="卡片 #5"))
xml = dump()
step("详情页:点「外观」", "WidgetSettingsActivity", find(xml, rid="card_settings"))
shot("serial_appearance.png")
xml = dump()
print("  外观页含 size_row =", "size_row" in xml, "| color_row =", "color_row" in xml, "| 节点 id:",
      sorted({re.search(r'resource-id="([^"]*)"', n).group(1).split("/")[-1]
              for n in re.findall(r"<node[^>]*?/?>", xml) if re.search(r'resource-id="([^"]*)"', n)})[:24])
shs("input keyevent KEYCODE_BACK"); time.sleep(3.5)
print("外观页 BACK 后:", top())
step("详情页:点 Call 行", "EditTodoActivity", find(dump(), text="Call"))
xml = dump()
step("编辑页:点 reminder_row", "ReminderSettingsActivity", find(xml, rid="reminder_row"))
shot("serial_reminder.png")
shs("input keyevent KEYCODE_BACK"); time.sleep(3)
print("提醒页 BACK 后:", top())
shs("input keyevent KEYCODE_BACK"); time.sleep(3)
print("编辑页 BACK 后:", top())
shs("input keyevent KEYCODE_BACK"); time.sleep(3)
print("详情页 BACK 后:", top())
print("FATAL:", [l for l in shs("logcat -d").decode("utf-8","replace").splitlines() if "FATAL" in l][-3:] or "无")
