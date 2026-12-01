import sys
from PIL import Image
img = Image.open(r"artifacts/picker_ios_time.png").convert("RGB")
x1,y1,x2,y2 = 76,969,1004,1593
# 1) 找出「整行接近纯灰」的行：那是系统分隔线
lines=[]
for y in range(y1,y2):
    row=[img.getpixel((x,y)) for x in range(x1+20,x2-20,4)]
    grayish=sum(1 for r,g,b in row if abs(r-g)<6 and abs(g-b)<6 and 195<=r<=240)
    if grayish > len(row)*0.8:
        lines.append(y)
# 2) 选中行的文字颜色最深的像素
band=[img.getpixel((x,y)) for y in range(1209,1353,2) for x in range(x1+20,x2-20,2)]
dark=min(sum(c) for c in band)
white_ratio=sum(1 for c in band if sum(c)>=750)/len(band)
print("divider_rows:", len(lines), lines[:6])
print("darkest_sum:", dark, "white_ratio:", round(white_ratio,3))
print("size:", img.size)
