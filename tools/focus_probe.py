# 用 dumpsys 的 ResumedActivity 作为「当前在哪一页」的唯一判据，避免 uiautomator dump 失真误导结论
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]; S = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c])
def top():
    o = shs("dumpsys activity activities | grep -m2 -E 'ResumedActivity|topResumedActivity'").decode("utf-8", "replace")
    m = re.findall(r"(com\.lighttodo\.app/[\w.]+)", o)
    return m[0] if m else o.strip().replace("\n", " | ")[:120]
def dump():
    out = shs("uiautomator dump /sdcard/f.xml").decode("utf-8", "replace")
    xml = sh(["exec-out", "cat", "/sdcard/f.xml"]).decode("utf-8", "replace")
    return xml, out.strip()[:80]
def center_of_text(xml, text):
    for m in re.finditer(r"<node[^>]*?>", xml):
        n = m.group(0)
        if f'text="{text}"' in n:
            b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
            if b:
                x0, y0, x1, y1 = [int(v) for v in b.groups()]
                return ((x0 + x1) // 2, (y0 + y1) // 2)
    return None
def shot(n):
    shs("screencap -p /sdcard/s.png"); sh(["pull", "/sdcard/s.png", S + n])
shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
print("1 启动后        :", top())
shs("input tap 335 779"); time.sleep(4)
print("2 点卡片#5行后  :", top())
xml, err = dump(); print("   dump:", err)
c = center_of_text(xml, "Call"); print("   Call 行中心:", c)
shs(f"input tap {c[0]} {c[1]}"); time.sleep(4)
print("3 点 Call 行后  :", top())
xml, err = dump(); print("   dump:", err, "| 有 reminder_row =", "reminder_row" in xml)
shot("focus_after_call.png")
shs("input keyevent KEYCODE_BACK"); time.sleep(3)
print("4 BACK 一次后   :", top())
shs("input keyevent KEYCODE_BACK"); time.sleep(3)
print("5 BACK 两次后   :", top())
# 再验证详情页 → 外观
shs("input tap 335 779"); time.sleep(4)
print("6 再进详情页    :", top())
shs("input tap 945 193"); time.sleep(4.5)
print("7 点「外观」后  :", top())
shot("focus_after_appearance.png")
xml, err = dump(); print("   外观页含 size_row/color_row =", ("size_row" in xml), ("color_row" in xml))
