import zipfile
words = [b"IosRadioButton", b"applyVerticalWithIme", b"previewColumn", b"IosSlider", b"IosSwitch"]
for label, path in [("device", "artifacts/device_base.apk"), ("new", "app/build/outputs/apk/debug/app-debug.apk")]:
    z = zipfile.ZipFile(path)
    names = [n for n in z.namelist() if n.endswith(".dex")]
    blob = b"".join(z.read(n) for n in names)
    print(label, "dex", len(names), "bytes", len(blob))
    for w in words:
        print("   ", w.decode(), blob.count(w))
