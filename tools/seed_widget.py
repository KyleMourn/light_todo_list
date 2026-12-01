# -*- coding: utf-8 -*-
"""把备份里的 list_N/cfg_N 重定向成新的 appWidgetId 并写成可回灌的种子文件。

每轮重装都会清数据、重新钉卡片拿到新 id，手工改名既慢又容易漏。
用法: python tools/seed_widget.py <备份目录> <新id>
"""
import os
import re
import sys

SRC = sys.argv[1]
NEW = sys.argv[2]
data = open(os.path.join(SRC, "light_todo.xml"), encoding="utf-8").read()
cfg = open(os.path.join(SRC, "light_todo_widget_cfg.xml"), encoding="utf-8").read()

m = re.search(r'<string name="(list_(\d+))">', data)
c = re.search(r'<string name="(cfg_(\d+))">', cfg)
print("源: %s(id=%s) %s(id=%s)" % (m.group(1), m.group(2), c.group(1), c.group(2)))

out_data = data.replace('name="%s"' % m.group(1), 'name="list_%s"' % NEW)
out_cfg = cfg.replace('name="%s"' % c.group(1), 'name="cfg_%s"' % NEW)

open(os.path.join(SRC, "seed_light_todo.xml"), "w", encoding="utf-8").write(out_data)
open(os.path.join(SRC, "seed_cfg.xml"), "w", encoding="utf-8").write(out_cfg)
print("写出 seed_light_todo.xml(list_%s) / seed_cfg.xml(cfg_%s)" % (NEW, NEW))
