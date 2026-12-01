import sys, re
import numpy as np
from PIL import Image
sys.path.insert(0, "tools")
from ui_tap import dump, sh

xml = dump("launcher_now")
for m in re.finditer(r"<node[^>]*>", xml):
    t = re.search(r'text="([^"]*)"', m.group(0)); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', m.group(0))
    if t and b and t.group(1):
        x0,y0,x1,y1 = (int(v) for v in b.groups())
        print("%-22s (%d,%d,%d,%d) %dx%d" % (t.group(1)[:22], x0,y0,x1,y1, x1-x0, y1-y0))
