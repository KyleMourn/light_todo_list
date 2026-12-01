# 用 uiautomator dump 按文本找控件再点：首页卡片 #4 -> 详情 -> 外观；随后截图并量双栏预览卡
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, errors="replace").stdout
def dump():
    sh(["shell", "uiautomator", "dump", "/sdcard/n.xml"]); return sh(["exec-out", "cat", "/sdcard/n.xml"])
def find(xml, text):
    for n in re.findall(r"<node[^>]*>", xml):
        t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if t and b and t.group(1) == text:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]
            return ((x0+x1)//2, (y0+y1)//2, (x0, y0, x1, y1))
    return None
def tap(p): sh(["shell", "input", "tap", str(p[0]), str(p[1])])
sh(["shell", "am", "force-stop", "com.lighttodo.app"]); sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"]); time.sleep(5)
x = dump(); p = find(x, "卡片 #4")
print("首页 卡片#4:", p[2] if p else "未找到")
tap(p); time.sleep(4)
x = dump(); a = find(x, "外观")
print("详情页 外观:", a[2] if a else "未找到")
if not a:
    print([re.search(r'text="([^"]*)"', n).group(1) for n in re.findall(r"<node[^>]*>", x) if re.search(r'text="[^"]', n)][:20])
    sys.exit(1)
tap(a); time.sleep(5)
open("artifacts/shot/dual_prev3.png", "wb").write(subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
print("已截图 dual_prev3.png")
