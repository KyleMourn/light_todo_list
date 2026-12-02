#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""标定：每次「开弹层->拖 1 行->完成->读 rem_time」，看每格拖动的实际步进。"""
import re, subprocess, time
SER="3B166100MZC00000"; ADB="./.android-sdk/platform-tools/adb.exe"
ROW=112
def sh(c,t=90): return subprocess.run([ADB,"-s",SER,"shell",c],capture_output=True,timeout=t)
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
def g(x,k,text=False):
    for i,tx,b in nodes(x):
        if i==k: return tx if text else b
    return None
def tap(b,w=1.8):
    sh("input tap %d %d"%((b[0]+b[2])//2,(b[1]+b[3])//2)); time.sleep(w)
def val():
    x=dump(); v=g(x,"rem_time",True)
    if v is None:
        b=g(x,"picker_band")
        if b: tap(g(x,"picker_cancel")); v=g(dump(),"rem_time",True)
    return v
def step(col,rows,dur=1500):
    """col: 'h'|'m'；rows 正=增量方向。返回拖动前后的值。"""
    before=val()
    x=dump(); b=g(x,"picker_band")
    if not b: tap(g(x,"rem_time")); x=dump(); b=g(x,"picker_band")
    w=b[2]-b[0]; X=b[0]+(w//4 if col=="h" else 3*w//4); cy=(b[1]+b[3])//2
    sh("input swipe %d %d %d %d %d"%(X,cy,X,cy-rows*ROW,dur)); time.sleep(1.4)
    sh("input tap %d %d"%((g(x,"picker_done")[0]+g(x,"picker_done")[2])//2,(g(x,"picker_done")[1]+g(x,"picker_done")[3])//2)); time.sleep(2.0)
    after=val()
    print("  %s %+d row dur=%d : %s -> %s"%(col,rows,dur,before,after))
    return before,after
print("start", val())
for i in range(3): step("h",1)
for i in range(2): step("h",-1)
for i in range(3): step("m",1)
for i in range(2): step("m",-1)
