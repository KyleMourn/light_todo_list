#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""诊断卡片详情页：栏切换 + 待办行 + 列表滚动是否有效。"""
import re, subprocess, time
SER="3B166100MZC00000"; ADB="./.android-sdk/platform-tools/adb.exe"
def sh(c,t=90): return subprocess.run([ADB,"-s",SER,"shell",c],capture_output=True,timeout=t)
def focus():
    o=subprocess.run([ADB,"-s",SER,"shell","dumpsys window | grep -a mCurrentFocus | tail -1"],capture_output=True).stdout.decode("utf-8","replace").strip()
    return o.split()[-1] if o else "?"
def dump():
    for _ in range(5):
        sh("uiautomator dump /sdcard/d.xml")
        x=subprocess.run([ADB,"-s",SER,"exec-out","cat","/sdcard/d.xml"],capture_output=True).stdout.decode("utf-8","replace")
        if x.lstrip().startswith("<") and len(x)>2500: return x
        time.sleep(1.2)
    return x
def nodes(x):
    out=[]
    for t in re.findall(r"<node[^>]*>",x):
        i=re.search(r'resource-id="([^"]*)"',t); tx=re.search(r'text="([^"]*)"',t)
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',t)
        if b: out.append((i.group(1).split("/")[-1] if i else "", tx.group(1) if tx else "", tuple(map(int,b.groups()))))
    return out
def report(tag):
    x=dump(); print("=== %s focus=%s len=%d"%(tag,focus(),len(x)))
    for i,tx,b in nodes(x):
        if i or tx: print("   %-12s %r %s"%(i,tx[:38],b))
    return x
# 退到卡片详情页
for _ in range(4):
    if focus().endswith("CardDetailActivity"): break
    sh("input keyevent 4"); time.sleep(1.5)
x=report("carddetail")
# 切到第 2 栏
for i,tx,b in nodes(x):
    if i=="col_right":
        sh("input tap %d %d"%((b[0]+b[2])//2,(b[1]+b[3])//2)); time.sleep(2.0); break
x=report("after col_right tap")
# 在列表区向上滑，看内容是否变化
ys=[ (b[1],b[3],i,tx) for i,tx,b in nodes(x) if tx and ("测试" in tx or "还有" in tx) ]
print("rows before:", ys)
sh("input swipe 636 1900 636 1200 400"); time.sleep(1.5)
report("after swipe up")
