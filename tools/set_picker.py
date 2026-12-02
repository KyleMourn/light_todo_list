import subprocess, time, datetime, re, sys
ADB="./.android-sdk/platform-tools/adb.exe"; S="192.168.137.58:43791"
ROW=126
def shell(c): return subprocess.run([ADB,"-s",S,"shell",c],capture_output=True)
def devtime():
    o=subprocess.run([ADB,"-s",S,"shell","date +%H:%M:%S"],capture_output=True).stdout.decode()
    h,m,s=[int(x) for x in re.findall(r"[0-9]+",o)[:3]]; return h,m,s
def swipe(x,y0,y1,dur=1400):
    shell("input swipe %d %d %d %d %d"%(x,y0,x,y1,dur)); time.sleep(0.9)
HX, MY = 376, 878   # hour / minute column centres
BANDY=1519
cur_h,cur_m,cur_s=devtime()
tgt=(datetime.datetime.now()+datetime.timedelta(minutes=3))
th,tm=tgt.hour,tgt.minute
print("device %02d:%02d:%02d -> target %02d:%02d"%(cur_h,cur_m,cur_s,th,tm))
# picker currently shows 14:12 (from rem_time=14:12)
base_h, base_m = 14, 12
dh=(th-base_h)%24; dm=(tm-base_m)%60
def drag(x, rows):
    # dragging finger UP moves later values into the band -> +rows
    step=2
    n=abs(rows); sign=1 if rows>0 else -1
    while n>0:
        k=min(step,n); n-=k
        swipe(x, BANDY, BANDY-sign*k*ROW)
drag(HX, dh if dh<=12 else dh-24)
drag(MY, dm if dm<=30 else dm-60)
subprocess.run([ADB,"-s",S,"exec-out","screencap","-p"],stdout=open("tools/pick_moved.png","wb"))
shell("input tap 1066 1064"); time.sleep(2.0)
o=subprocess.run([ADB,"-s",S,"shell","uiautomator","dump","/sdcard/d.xml"],capture_output=True)
x=subprocess.run([ADB,"-s",S,"exec-out","cat","/sdcard/d.xml"],capture_output=True).stdout.decode("utf-8","replace")
for tag in re.findall(r"<node[^>]*>",x):
    if "rem_time" in tag or "rem_preview" in tag:
        t=re.search(r'text="([^"]*)"',tag); print("NODE",t.group(1) if t else "")
print("device now", devtime())
