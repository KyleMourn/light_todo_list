#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import re, subprocess, time
SER="3B166100MZC00000"; ADB="./.android-sdk/platform-tools/adb.exe"
def sh(c): return subprocess.run([ADB,"-s",SER,"shell",c],capture_output=True,timeout=90)
def dump():
    for _ in range(5):
        sh("uiautomator dump /sdcard/d.xml")
        x=subprocess.run([ADB,"-s",SER,"exec-out","cat","/sdcard/d.xml"],capture_output=True).stdout.decode("utf-8","replace")
        if x.lstrip().startswith("<") and len(x)>3000: return x
        time.sleep(1.2)
    return x
def show(tag):
    x=dump(); print("=== "+tag+" len=%d"%len(x))
    for t in re.findall(r"<node[^>]*>",x):
        i=re.search(r'resource-id="([^"]*)"',t); tx=re.search(r'text="([^"]*)"',t)
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',t)
        k=(i.group(1).split("/")[-1] if i else ""); v=(tx.group(1) if tx else "")
        if v or k: print("   %-16s %r %s"%(k,v[:44],b.groups() if b else ""))
show("page")
# 找 rem_time 并点它
x=dump()
for t in re.findall(r"<node[^>]*>",x):
    if 'resource-id="com.lighttodo.app:id/rem_time"' in t:
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',t).groups()
        b=tuple(map(int,b)); sh("input tap %d %d"%((b[0]+b[2])//2,(b[1]+b[3])//2)); break
time.sleep(2)
show("picker")
