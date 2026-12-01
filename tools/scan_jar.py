import zipfile
z = zipfile.ZipFile('.android-sdk/platforms/android-36/android.jar')
ns = [n for n in z.namelist() if n.endswith('.class') and 'Notification' in n]
print('notification classes:', len(ns))
keys = [b'setRequestPromotedOngoing', b'canPostPromotedNotifications', b'PromotedOngoing',
        b'hasPromotableCharacteristics', b'POST_PROMOTED_NOTIFICATIONS',
        b'REQUEST_PROMOTED_ONGOING', b'FLAG_PROMOTED_ONGOING', b'PromotedNotification']
for k in keys:
    hits = [n for n in ns if k in z.read(n)]
    print(k.decode(), len(hits), hits[:3])
allns = z.namelist()
print('total entries', len(allns))
print('has api-versions.xml:', 'api-versions.xml' in allns)
