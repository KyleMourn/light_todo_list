# 验证「编辑页按一次 BACK 不返回」是否只是先收起输入法（第二次才返回）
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
        r = re.search(r'resource-id="([^"]*)"', n)
        if r: out[r.group(1).split("/")[-1]] = True
    return sorted(out.keys())
def ime_visible():
    o = shs("dumpsys input_method | grep -E 'mInputShown|mIsInputViewShown'").decode("utf-8", "replace")
    return o.strip().replace("\n", " | ")
def page_name(xml):
    if "card_settings" in xml: return "卡片详情页"
    if "reminder_row" in xml: return "编辑待办页"
    if "rem_switch" in xml: return "提醒设置页"
    if "卡片 #5" in xml: return "首页"
    return "未知"
shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(5.5)
shs("input tap 335 779"); time.sleep(3.5)
print("详情页:", page_name(dump()))
m = re.search(r'text="Call"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', dump())
x0, y0, x1, y1 = [int(v) for v in m.groups()]
shs(f"input tap {(x0+x1)//2} {(y0+y1)//2}"); time.sleep(4)
print("点 Call 后:", page_name(dump()), "| 输入法:", ime_visible())
sh(["shell", "screencap", "-p", "/sdcard/b0.png"]); sh(["pull", "/sdcard/b0.png", S + "back_0_edit.png"])
shs("input keyevent KEYCODE_BACK"); time.sleep(2.5)
print("BACK#1 后:", page_name(dump()), "| 输入法:", ime_visible())
sh(["shell", "screencap", "-p", "/sdcard/b1.png"]); sh(["pull", "/sdcard/b1.png", S + "back_1.png"])
shs("input keyevent KEYCODE_BACK"); time.sleep(2.5)
print("BACK#2 后:", page_name(dump()))
sh(["shell", "screencap", "-p", "/sdcard/b2.png"]); sh(["pull", "/sdcard/b2.png", S + "back_2.png"])
