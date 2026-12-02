#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""在已打开的提醒页上测试滚轮：动态取 picker_band/picker_row 几何，拖 1 行后读回 rem_time。"""
import re, subprocess, time
SER = "3B166100MZC00000"; ADB = "./.android-sdk/platform-tools/adb.exe"

def sh(c): return subprocess.run([ADB,"-s",SER,"shell",c],capture_output=True,timeout=90)
def focus():
    o=subprocess.run([ADB,"-s",SER,"shell","dumpsys window | grep -a mCurrentFocus | tail -1"],capture_output=True).stdout.decode("utf-8","replace").strip()
    return o.split()[-1] if o else "?"
def dump():
    for _ in range(5):
        sh("uiautomator dump /sdcard/d.xml")
        x=subprocess.run([ADB,"-s",SER,"exec-out","cat","/sdcard/d.xml"],capture_output=True).stdout.decode("utf-8","replace")
        if x.lstrip().startswith("<") and len(x)>3000: return x
        time.sleep(1.2)
    return x
def nodes(x):
    out=[]
    for t in re.findall(r"<node[^>]*>",x):
        i=re.search(r'resource-id="([^"]*)"',t); tx=re.search(r'text="([^"]*)"',t)
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',t)
        if b: out.append((i.group(1).split("/")[-1] if i else "", tx.group(1) if tx else "", tuple(map(int,b.groups()))))
    return out
def get(x,k,text=False):
    for i,t,b in nodes(x):
        if (t if text else i)==k: return t if text else b
    return None
def ctr(b): return ((b[0]+b[2])//2,(b[1]+b[3])//2)
def tap(b,w=1.8): sh("input tap %d %d"%ctr(b)); time.sleep(w)

print("focus", focus())
x=dump()
rt=get(x,"rem_time")
print("rem_time", rt, get(x,"rem_time",True))
print("band", get(x,"picker_band"), "row", get(x,"picker_row"), "done", get(x,"picker_done"))
band=get(x,"picker_band")
if band:
    cx=(band[0]+band[2])//2; cy=(band[1]+band[3])//2
    HX=band[0]+(band[2]-band[0])//4; MY=band[0]+3*(band[2]-band[0])//4
    print("geom cx=%d cy=%d HX=%d MY=%d"%(cx,cy,HX,MY))
    for n in (1,-1,2):
        sh("input swipe %d %d %d %d 900"%(HX,cy,HX,cy-n*112)); time.sleep(1.5)
        x=dump(); print("  drag %+d -> band=%s"%(n,get(x,"picker_band")))
else:
    print("no dialog open; test picker open+close round trip")
