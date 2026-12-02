#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""滚轮标定：弹层开着 -> 拖 N 行 -> 截图 -> 完成 -> 读 rem_time。"""
import re, subprocess, time
SER="3B166100MZC00000"; ADB="./.android-sdk/platform-tools/adb.exe"
ROW=112; HX=376; MY=894; CY=1519; DONE=(1066,1162)
def sh(c): return subprocess.run([ADB,"-s",SER,"shell",c],capture_output=True,timeout=90)
def dump():
    for _ in range(5):
        sh("uiautomator dump /sdcard/d.xml")
        x=subprocess.run([ADB,"-s",SER,"exec-out","cat","/sdcard/d.xml"],capture_output=True).stdout.decode("utf-8","replace")
        if x.lstrip().startswith("<") and len(x)>3000: return x
        time.sleep(1.2)
    return x
def txt(x,k):
    for t in re.findall(r"<node[^>]*>",x):
        if k in t:
            m=re.search(r'text="([^"]*)"',t)
            if m: return m.group(1)
    return None
def bounds(x,k):
    for t in re.findall(r"<node[^>]*>",x):
        if 'resource-id="com.lighttodo.app:id/'+k+'"' in t:
            b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',t)
            if b: return tuple(map(int,b.groups()))
    return None
def shot(n): subprocess.run([ADB,"-s",SER,"exec-out","screencap","-p"],stdout=open("tools/screen/calib_%s.png"%n,"wb"))

x=dump(); print("start rem_time=",txt(x,"rem_time"))
# 点 rem_time 开弹层
b=bounds(x,"rem_time"); sh("input tap %d %d"%((b[0]+b[2])//2,(b[1]+b[3])//2)); time.sleep(2)
x=dump(); print("band=",bounds(x,"picker_band"))
shot("p0")
for i,rows in enumerate((1,1,1),1):
    yc=bounds(dump(),"picker_band")
    cy=(yc[1]+yc[3])//2
    sh("input swipe %d %d %d %d 900"%(HX,cy,HX,cy-rows*ROW)); time.sleep(1.6)
    shot("h%d"%i)
    sh("input tap %d %d"%DONE); time.sleep(2.0)
    x=dump(); print("after hour drag +%d -> rem_time=%s preview=%s"%(rows,txt(x,"rem_time"),txt(x,"rem_preview")))
    b=bounds(x,"rem_time")
    if not b: print("  rem_time gone!"); break
    sh("input tap %d %d"%((b[0]+b[2])//2,(b[1]+b[3])//2)); time.sleep(2.0)
print("focus:", subprocess.run([ADB,"-s",SER,"shell","dumpsys window | grep -a mCurrentFocus | tail -1"],capture_output=True).stdout.decode().strip())
