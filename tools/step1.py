#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""一次干净的滚轮实验：定位当前页 -> 确保在提醒页 -> 开弹层 -> 截图 -> 拖 1 行 -> 截图 -> 完成 -> 读值 -> 截图。"""
import re, subprocess, time
SER="3B166100MZC00000"; ADB="./.android-sdk/platform-tools/adb.exe"
ROW=112
def sh(c,t=90): return subprocess.run([ADB,"-s",SER,"shell",c],capture_output=True,timeout=t)
def focus():
    o=subprocess.run([ADB,"-s",SER,"shell","dumpsys window | grep -a mCurrentFocus | tail -1"],capture_output=True).stdout.decode("utf-8","replace").strip()
    return (o.split()[-1] if o else "?")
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
    """text=False 返回 bounds；text=True 返回该 id 节点的 text。"""
    for i,tx,b in nodes(x):
        if i==k: return tx if text else b
    return None
def shot(n): subprocess.run([ADB,"-s",SER,"exec-out","screencap","-p"],stdout=open("tools/screen/%s.png"%n,"wb"))
def tap(b,w=1.9):
    sh("input tap %d %d"%((b[0]+b[2])//2,(b[1]+b[3])//2)); time.sleep(w)

print("focus now:", focus())
x=dump()
if g(x,"picker_band") and not g(x,"rem_time"):
    print("closing leftover picker")
    b=g(x,"picker_cancel") or g(x,"picker_done"); tap(b); x=dump()
print("page keys:", [i for i,_,_ in nodes(x) if i][:20])
print("rem_time:", g(x,"rem_time",True), "subtitle:", g(x,"rem_subtitle",True))
if not g(x,"rem_time"):
    print("not on reminder page -> stop"); raise SystemExit(0)
print("  rem_time value:", g(x,"rem_time",True))
band=g(x,"picker_band")
if not band:
    b=g(x,"rem_time"); tap(b); x=dump(); band=g(x,"picker_band")
print("band:", band, "row:", g(x,"picker_row"), "done:", g(x,"picker_done"))
shot("s0_open")
w=band[2]-band[0]; HX=band[0]+w//4; MY=band[0]+3*w//4; cy=(band[1]+band[3])//2
print("geom HX=%d MY=%d cy=%d"%(HX,MY,cy))
# 先拖分钟列 +1 行（更慢、分段），再拖小时列
for name,X,rows in (("minute",MY,1),("hour",HX,1)):
    y2=cy-rows*ROW
    sh("input swipe %d %d %d %d 1200"%(X,cy,X,y2)); time.sleep(1.8)
    shot("s1_%s_%+d"%(name,rows))
    x=dump(); print("  after %s drag: band=%s"%(name,g(x,"picker_band")))
sh("input tap 1066 1162"); time.sleep(2.2)
x=dump(); print("after done: rem_time=%s preview=%s focus=%s"%(g(x,"rem_time",True),g(x,"rem_preview",True),focus()))
shot("s2_after_done")
if g(x,"rem_time"):
    b=g(x,"rem_time"); tap(b); x=dump()
    print("reopened band:", g(x,"picker_band")); shot("s3_reopen")
    sh("input tap 1066 1162"); time.sleep(2)