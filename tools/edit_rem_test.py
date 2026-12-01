# 走一遍编辑页 / 提醒页 / 改名弹层，抓三张图并打印关键节点
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout
def dump():
    sh(["shell", "uiautomator", "dump", "/sdcard/e.xml"]); return sh(["exec-out", "cat", "/sdcard/e.xml"])
def nodes(xml):
    out = []
    for n in re.findall(r"<node[^>]*?/?>", xml):
        t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        r = re.search(r'resource-id="([^"]*)"', n)
        if b:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]
            out.append({"t": t.group(1) if t else "", "r": (r.group(1) if r else "").split("/")[-1], "c": ((x0+x1)//2, (y0+y1)//2), "b": (x0, y0, x1, y1)})
    return out
def shot(p): open(p, "wb").write(subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
def show(tag):
    print(f"--- {tag} ---")
    for n in nodes(dump()):
        if n["t"] or n["r"]: print(f"   {n['r'] or '-':16} {n['t'][:26]:28} {n['b']}")
# 已在卡片详情页：点第一行文本进编辑页
show("详情页")
ns = nodes(dump())
call = [n for n in ns if n["t"] == "Call"]
if call:
    sh(["shell", "input", "tap", str(call[0]["c"][0]), str(call[0]["c"][1])]); time.sleep(3)
    shot("artifacts/shot/edit_page.png"); show("编辑页")
    ns = nodes(dump())
    rem = [n for n in ns if "提醒" in n["t"] or n["r"] == "reminder_text"]
    if rem:
        sh(["shell", "input", "tap", str(rem[0]["c"][0]), str(rem[0]["c"][1])]); time.sleep(3)
        shot("artifacts/shot/rem_page.png"); show("提醒页")
        sh(["shell", "input", "keyevent", "KEYCODE_BACK"]); time.sleep(2)
    # 改名弹层：长按标题
    ns = nodes(dump())
    ttl = [n for n in ns if n["r"] == "title"]
    if ttl:
        sh(["shell", "input", "swipe", str(ttl[0]["c"][0]), str(ttl[0]["c"][1]), str(ttl[0]["c"][0]), str(ttl[0]["c"][1]), "900"]); time.sleep(2)
        shot("artifacts/shot/rename_dialog.png"); show("改名弹层")
        sh(["shell", "input", "keyevent", "KEYCODE_BACK"]); time.sleep(1)
    # 删除确认弹层
    ns = nodes(dump())
    dele = [n for n in ns if n["t"] == "删除" or n["r"] == "delete"]
    if dele:
        sh(["shell", "input", "tap", str(dele[0]["c"][0]), str(dele[0]["c"][1])]); time.sleep(2)
        shot("artifacts/shot/delete_dialog.png"); show("删除确认")
        sh(["shell", "input", "keyevent", "KEYCODE_BACK"]); time.sleep(1)
