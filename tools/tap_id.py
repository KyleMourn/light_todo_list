import re, sys
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
kind, want = sys.argv[2], sys.argv[3]
for n in re.findall(r'<node[^>]*>', xml):
    m = re.search(kind + r'="([^"]*)"', n)
    if m and m.group(1) == want:
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            break
