import zipfile, re
z = zipfile.ZipFile('app/build/outputs/apk/debug/app-debug.apk')
names = [n for n in z.namelist() if n.endswith('.dex')]
print('dex:', names)
blob = b''.join(z.read(n) for n in names)
for needle in [b'previewAlarmFits', b'previewRowWidthPx', b'alarmFits', b'previewCardSizePx']:
    print(needle.decode(), '->', blob.count(needle))
