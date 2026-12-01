import re, sys
x = open(sys.argv[1], encoding='utf-8').read()
for n in re.findall(r'<node[^>]*>', x):
    def g(k):
        m = re.search(k + r'="([^"]*)"', n)
        return m.group(1) if m else '-'
    print(g('resource-id'), '|', g('text'), '|', g('content-desc'), '|', g('class'), '|', g('bounds'))
