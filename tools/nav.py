# UI 导航助手：按 dump 出来的控件坐标点击/翻页找卡片，避免固定坐标误触其它 App。
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
ADB = ["adb", "-s", "2eeb17a9"]
def sh(args):
    return subprocess.run(ADB + args, capture_output=True, text=True, errors="replace").stdout
def dump():
    sh(["shell", "uiautomator", "dump", "/sdcard/d.xml"])
    return sh(["exec-out", "cat", "/sdcard/d.xml"])
def nodes(xml):
    for n in re.findall(r"<node[^>]*>", xml):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        t = re.search(r'text="([^"]*)"', n); r = re.search(r'resource-id="([^"]*)"', n)
        if b: yield (t.group(1) if t else ""), (r.group(1) if r else ""), [int(x) for x in b.groups()]
def tap(pattern, dump_file=None):
    xml = open(dump_file, encoding="utf-8", errors="replace").read() if dump_file else dump()
    for t, r, b in nodes(xml):
        if re.search(pattern, t) or re.search(pattern, r):
            cx, cy = (b[0]+b[2])//2, (b[1]+b[3])//2
            sh(["shell", "input", "tap", str(cx), str(cy)])
            print(f"tap {pattern!r} -> text={t!r} rid={r} at {cx},{cy}")
            return True
    print(f"NOT FOUND {pattern!r}"); return False
def home_widget():
    sh(["shell", "input", "keyevent", "KEYCODE_HOME"]); time.sleep(3)
    for i in range(6):
        xml = dump()
        if "card_root" in xml:
            for t, r, b in nodes(xml):
                if r.endswith("card_root"):
                    print(f"widget on page {i} bounds {b}"); return True
        sh(["shell", "input", "swipe", "950", "1200", "200", "1200", "250"]); time.sleep(2)
    print("widget not found"); return False
def list_nodes(pattern, dump_file=None):
    xml = open(dump_file, encoding="utf-8", errors="replace").read() if dump_file else dump()
    for t, r, b in nodes(xml):
        if re.search(pattern, t) or re.search(pattern, r):
            print(f"text={t!r} rid={r.split('/')[-1]} bounds={b}")
def start_app():
    sh(["shell", "am", "force-stop", "com.lighttodo.app"])
    sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"]); time.sleep(4)
if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "home_widget": home_widget()
    elif cmd == "tap": tap(sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else None)
    elif cmd == "list": list_nodes(sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else None)
    elif cmd == "start": start_app()
