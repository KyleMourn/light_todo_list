import re
xml = open(".agent-tmp/a.xml", encoding="utf-8", errors="replace").read()
def center(text):
    m = re.search(r'text="' + re.escape(text) + r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not m: return None
    x1,y1,x2,y2 = map(int, m.groups())
    return ((x1+x2)//2, (y1+y2)//2)
print("CARD", center("卡片 #3"))
