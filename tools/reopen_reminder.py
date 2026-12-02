#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""重新打开提醒页：从 MainActivity 走 card -> 栏 -> 行 -> 编辑 -> 提醒，带列方向参数。
用法：python tools/reopen_reminder.py <待办标题> [left|right]
"""
import subprocess, sys, time
sys.argv = [sys.argv[0]] + sys.argv[1:]
exec(open("tools/step4.py", encoding="utf-8").read().replace(
    'tb = g(x, "col_right")',
    'tb = g(x, "%s")' % (sys.argv[2] if len(sys.argv) > 2 else "col_right")))
