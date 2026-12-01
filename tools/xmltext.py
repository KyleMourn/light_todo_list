import re, sys
for p in sys.argv[1:]:
    s = open(p, encoding='utf-8', errors='replace').read()
    print('==', p)
    for m in re.finditer(r'<node[^>]*>', s):
        n = m.group(0)
        t = re.search(r'text="([^"]*)"', n)
        d = re.search(r'content-desc="([^"]*)"', n)
        b = re.search(r'bounds="([^"]*)"', n)
        c = re.search(r'clickable="(true|false)"', n)
        txt = (t.group(1) if t else '') or (d.group(1) if d else '')
        if txt or (c and c.group(1) == 'true'):
            print('  %-30s %-26s click=%s' % (txt[:30], b.group(1) if b else '', c.group(1) if c else ''))