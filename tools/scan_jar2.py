import zipfile, re
z = zipfile.ZipFile('.android-sdk/platforms/android-36/android.jar')
targets = ['android/app/Notification.class','android/app/Notification\$Builder.class','android/app/NotificationManager.class','android/app/NotificationChannel.class']
pat = re.compile(rb'[ -~]{5,}')
want = re.compile(rb'(?i)promot|ongoing')
for t in targets:
    try:
        b = z.read(t)
    except KeyError:
        print('MISSING', t); continue
    syms = sorted({m.group().decode() for m in pat.finditer(b) if want.search(m.group())})
    print('==', t)
    for s in syms[:80]:
        print('   ', s)
