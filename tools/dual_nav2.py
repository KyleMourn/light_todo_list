# 固定坐标导航（历史可靠）：首页卡片#4 tap 540,396 -> 详情 -> 外观 tap 930,196；用 mCurrentFocus 校验
import subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, errors="replace").stdout
def focus(): 
    o = sh(["shell", "dumpsys", "window", "windows"])
    for ln in o.splitlines():
        if "mCurrentFocus" in ln: return ln.strip()
    return "?"
print("focus0:", focus())
sh(["shell", "am", "force-stop", "com.lighttodo.app"]); sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"]); time.sleep(6)
print("focus1:", focus())
sh(["shell", "input", "tap", "540", "396"]); time.sleep(4)
print("focus2:", focus())
sh(["shell", "input", "tap", "930", "196"]); time.sleep(5)
print("focus3:", focus())
open("artifacts/shot/dual_prev3.png", "wb").write(subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
print("captured")
