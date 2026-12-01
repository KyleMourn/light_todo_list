from PIL import Image
im = Image.open("artifacts/shot/app_preview3.png")
im.crop((0, 960, 1080, 1330)).save("artifacts/shot/preview_overflow.png")
print("ok")
