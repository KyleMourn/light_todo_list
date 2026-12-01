# 走查 v2：每一步都打印点击坐标并用「页面标志 id」断言真的到了目标页，避免截图全是同一页还误判
import re, subprocess, sys, time
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
S = "artifacts/shot/"
def sh(args): return subprocess.run(A + args, capture_output=True).stdout
def shs(cmd): return sh(["shell", cmd])
def dump():
    shs("uiautomator dump /sdcard/w.xml"); return sh(["exec-out", "cat", "/sdcard/w.xml"]).decode("utf-8", "replace")
def nodes(xml):
    out = []
    for n in re.findall(r"<node[^>]*?/?>", xml):
        t = re.search(r'text="([^"]*)"', n); r = re.search(r'resource-id="([^"]*)"', n)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        cl = re.search(r'clickable="(true|false)"', n)
        if b: out.append((t.group(1) if t else "", r.group(1).split("/")[-1] if r else "",
                          [int(v) for v in b.groups()], cl.group(1) == "true" if cl else False))
    return out
def by_text(xml, text):
    for t, rid, b, c in nodes(xml):
        if t == text: return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2), b
    return None, None
def by_id(xml, suffix):
    for t, rid, b, c in nodes(xml):
        if rid.endswith(suffix): return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2), b
    return None, None
def shot(name):
    shs("screencap -p /sdcard/s.png"); sh(["pull", "/sdcard/s.png", S + name])
def tap_at(pos, label, wait=3.5):
    if not pos: print(f"  !! 未找到 {label}"); return False
    shs(f"input tap {pos[0]} {pos[1]}"); print(f"  tap {label} @{pos}"); time.sleep(wait); return True
shs("logcat -c"); shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
xml = dump()
print("首页：卡片#5 文本节点 =", by_text(xml, "卡片 #5")[1])
p, b = by_text(xml, "卡片 #5"); tap_at(p, "卡片#5 行", 4)
xml = dump(); shot("w2_card_detail.png")
print("  详情页标志 card_settings =", by_id(xml, "card_settings")[1], " add =", by_id(xml, "add")[1])
r, rb = by_text(xml, "Call"); tap_at(r, "行 Call", 4)
xml = dump(); shot("w2_edit.png")
print("  编辑页标志 reminder_row =", by_id(xml, "reminder_row")[1], " text='修改待办' =", by_text(xml, "修改待办")[1])
tap_at(by_id(xml, "reminder_row")[0], "reminder_row", 4)
xml = dump(); shot("w2_reminder.png")
print("  提醒页标志 rem_switch =", by_id(xml, "rem_switch")[1], " rem_preview =", by_id(xml, "rem_preview")[1])
shs("input keyevent KEYCODE_BACK"); time.sleep(3)
xml = dump()
print("  返回后 编辑页 reminder_row =", by_id(xml, "reminder_row")[1])
ap, _ = by_id(xml, "card_settings")
if ap is None:
    shs("input keyevent KEYCODE_BACK"); time.sleep(3)
    xml = dump(); ap, _ = by_id(xml, "card_settings")
    print("  再返回一层后 card_settings =", by_id(xml, "card_settings")[1])
tap_at(ap, "外观", 5)
xml = dump(); shot("w2_widget_settings.png")
print("  外观页节点（前 14 个带 id 的）:")
for t, rid, b, c in nodes(xml):
    if rid: print(f"    id={rid} text={t[:14]!r} bounds={b}")
print("=== logcat：本 App 的 FATAL/异常 ===")
log = shs("logcat -d").decode("utf-8", "replace").splitlines()
bad = [l for l in log if ("FATAL" in l or "ANR in com.lighttodo" in l or ("lighttodo" in l and re.search(r" E ", l) and "Oplus" not in l and "UAH" not in l))]
print("\n".join(bad[-25:]) if bad else "无")
