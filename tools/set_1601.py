import subprocess, time, re, sys
ADB="./.android-sdk/platform-tools/adb.exe"; S="192.168.137.58:43791"
ROW=126; HX=376; MY=878; BANDY=1519
def shell(c): return subprocess.run([ADB,"-s",S,"shell",c],capture_output=True)
def drag(x, rows, dur=1400):
    y1=BANDY - rows*ROW
    shell("input swipe %d %d %d %d %d"%(x,BANDY,x,y1,dur)); time.sleep(1.0)
def dump():
    shell("uiautomator dump /sdcard/d.xml")
    return subprocess.run([ADB,"-s",S,"exec-out","cat","/sdcard/d.xml"],capture_output=True).stdout.decode("utf-8","replace")
def nodes(x):
    return [ (re.search(r'resource-id="([^"]*)"',t).group(1), (re.search(r'text="([^"]*)"',t) or [None,''])[1] if re.search(r'text="([^"]*)"',t) else '')
             for t in re.findall(r"<node[^>]*>",x) ]
def get(x, key):
    for t in re.findall(r"<node[^>]*>",x):
        if key in t:
            m=re.search(r'text="([^"]*)"',t)
            if m and m.group(1): return m.group(1)
    return None
print("focus:", subprocess.run([ADB,"-s",S,"shell","dumpsys window | grep -a mCurrentFocus | tail -1"],capture_output=True).stdout.decode().strip())
drag(HX, 1)          # 15 -> 16
drag(MY, 1)          # 00 -> 01
subprocess.run([ADB,"-s",S,"exec-out","screencap","-p"],stdout=open("tools/pick_1601.png","wb"))
shell("input tap 1066 1064"); time.sleep(2.0)
x=dump()
print("rem_time =", get(x,"rem_time"), "| rem_preview =", get(x,"rem_preview"))
shell("input tap 133 246"); time.sleep(2.0)   # rem_back
x=dump()
print("detail reminder_text =", get(x,"reminder_text"), "| focus:", subprocess.run([ADB,"-s",S,"shell","dumpsys window | grep -a mCurrentFocus | tail -1"],capture_output=True).stdout.decode().strip())
