# -*- coding: utf-8 -*-
"""生成 ColorOS 桌面「插件」选择器用的预览 PNG（与真实卡片同像素）。

背景：ColorOS 桌面的小组件选择器忽略 android:previewLayout，只认 android:previewImage；
没有 previewImage 时会画「白底圆角 + 应用图标」。所以这里用 Pillow 离线渲染两张与真实
卡片几何一致的图，放进 res/drawable-nodpi/ 由 provider XML 的 previewImage 引用。

几何来源：与 CardStyle.kt 同一份度量（task-5 抽出的共享度量）；
本次数值由 lead 实测给出，density = 3.0（1dp = 3px）。

可复跑：python tools/render_widget_preview.py
"""

import os
from PIL import Image, ImageDraw, ImageFont

# ============================================================================
# 度量常量（与 CardStyle.kt 同一份度量；严格照抄任务给出的实测几何）
# ============================================================================
DENSITY = 3.0                     # 1dp = 3px（任务给定的 density）
SUPERSAMPLE = 4                   # 4x 超采样后再 LANCZOS 缩小，圆角/字形更干净

CARD_W_CLASSIC = 390              # 经典卡：390 x 510 px
CARD_W_DUAL = 782                 # 双栏卡：782 x 510 px
CARD_H = 510
CARD_RADIUS = 20 * DENSITY        # 圆角 20dp = 60px

COLOR_CARD = (0x23, 0x23, 0x2A, 0xFF)      # 卡片底色 #23232A
COLOR_TEXT = (0xE6, 0xE6, 0xEC, 0xFF)      # 未完成文字 #E6E6EC
COLOR_DONE = (0x9C, 0x9C, 0xA8, 0xFF)      # 已完成文字 #9C9CA8
COLOR_DIVIDER = (0xE6, 0xE6, 0xEC, 0x33)   # 中缝 #33E6E6EC

FONT_PATH = r"C:\Windows\Fonts\msyh.ttc"       # 微软雅黑
FONT_PATH_BOLD = r"C:\Windows\Fonts\msyhbd.ttc"

FONT_TITLE = 13 * DENSITY         # 标题 13dp = 39px
FONT_CIRCLE = 18 * DENSITY        # 圆圈子号 18dp = 54px（经典与双栏一致）
FONT_LABEL = 13 * DENSITY         # 标签 13dp = 39px
FONT_ALARM = 11 * DENSITY         # 行尾提醒摘要 11dp = 33px

TITLE_ROW_H = 70                  # 标题行高 70px（双栏实测 left_title_row 高 70）

ROW_VPAD = 2 * DENSITY            # row 上下各 rowSpacing/2 = 2dp
LABEL_VPAD = 2 * DENSITY          # label 上下各 2dp
CIRCLE_PAD_END = 3 * DENSITY      # circle 自身 paddingEnd 3dp（另 3dp 来自 row 的 paddingEnd）
ROW_PAD_START = 2 * DENSITY       # row 的 paddingStart（widget_row.xml: space_2 = 2dp）

GLYPH_TODO = "○"
GLYPH_DONE = "●"

# 标题行内边距 (start, top, end)，单位 px
CLASSIC_TITLE_PAD = (14 * DENSITY, 2 * DENSITY, 6 * DENSITY)     # 14dp / 2dp / 6dp
DUAL_LEFT_TITLE_PAD = (10 * DENSITY, 8 * DENSITY, 2 * DENSITY)   # 10dp / 8dp / 2dp
DUAL_RIGHT_TITLE_PAD = (6 * DENSITY, 8 * DENSITY, 8 * DENSITY)   # 6dp / 8dp / 8dp

# 列表区左右内边距（px）
CLASSIC_LIST_PAD = (4 * DENSITY, 2 * DENSITY)      # 4dp / 2dp
DUAL_LEFT_LIST_PAD = (8 * DENSITY, 2 * DENSITY)    # 8dp / 2dp
DUAL_RIGHT_LIST_PAD = (6 * DENSITY, 8 * DENSITY)   # 6dp / 8dp

DIVIDER_W = 1 * DENSITY           # 中缝 1dp = 3px

TITLE_CLASSIC = "待办清单"
TITLE_LEFT = "左栏"
TITLE_RIGHT = "右栏"
PLUS_CLASSIC = "＋"               # 经典卡：全角＋
PLUS_DUAL = "+"                   # 双栏：半角 + 加粗
PLUS_CLASSIC_PAD_START = 6 * DENSITY      # 经典卡 ＋ paddingStart 6dp
PLUS_DUAL_PAD = 6 * DENSITY               # 双栏 + 两侧各 6dp

# 样例内容：必须与 App 内预览（widget_preview*.xml / strings.xml）完全一致
CLASSIC_ITEMS = [
    {"text": "买牛奶", "done": False},
    {"text": "给妈妈打电话", "done": False},
    {"text": "交房租", "done": True},
]
DUAL_LEFT_ITEMS = [
    {"text": "买牛奶", "done": False},
    {"text": "给妈妈打电话", "done": False},
    {"text": "交房租", "done": True},
]
DUAL_RIGHT_ITEMS = [
    {"text": "写周报", "done": False, "alarm": "明天 09:00"},
    {"text": "预约体检", "done": False},
    {"text": "取快递", "done": True},
]

OUT_DIR = os.path.join("app", "src", "main", "res", "drawable-nodpi")
OUT_CLASSIC = os.path.join(OUT_DIR, "widget_preview_classic.png")
OUT_DUAL = os.path.join(OUT_DIR, "widget_preview_dual.png")


# ============================================================================
# 渲染
# ============================================================================
def _load_fonts(s):
    return {
        "title": ImageFont.truetype(FONT_PATH, int(round(FONT_TITLE * s))),
        "circle": ImageFont.truetype(FONT_PATH, int(round(FONT_CIRCLE * s))),
        "label": ImageFont.truetype(FONT_PATH, int(round(FONT_LABEL * s))),
        "alarm": ImageFont.truetype(FONT_PATH, int(round(FONT_ALARM * s))),
        "plus": ImageFont.truetype(FONT_PATH, int(round(FONT_TITLE * s))),
        "plus_bold": ImageFont.truetype(FONT_PATH_BOLD, int(round(FONT_TITLE * s))),
    }


def _text_h(font, s):
    """TextView includeFontPadding=false 时的盒子高度（ascent + descent）。"""
    a, d = font.getmetrics()
    return (a + d) / s


def _adv(font, text, s):
    return font.getlength(text) / s


def _draw_rows(d, items, x_circle, x_right, y_top, f, s):
    """逐行画：圆点 + 标签（+ 可选行尾提醒）。返回下一行的 y。"""
    y = y_top
    text_top = y + ROW_VPAD + LABEL_VPAD
    row_h = (ROW_VPAD + LABEL_VPAD) * 2 + _text_h(f["label"], s)
    for it in items:
        color = COLOR_DONE if it["done"] else COLOR_TEXT
        glyph = GLYPH_DONE if it["done"] else GLYPH_TODO
        ty = y + ROW_VPAD + LABEL_VPAD
        d.text((x_circle * s, ty * s), glyph, font=f["circle"], fill=color, anchor="la")
        lx = x_circle + _adv(f["circle"], glyph, s) + CIRCLE_PAD_END
        d.text((lx * s, ty * s), it["text"], font=f["label"], fill=color, anchor="la")
        alarm = it.get("alarm")
        if alarm:
            ax = x_right - _adv(f["alarm"], alarm, s)
            d.text((ax * s, ty * s), alarm, font=f["alarm"], fill=COLOR_DONE, anchor="la")
        y += row_h
    return y


def _new_card(w, h, s, radius=CARD_RADIUS):
    img = Image.new("RGBA", (int(round(w * s)), int(round(h * s))), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, int(round(w * s)) - 1, int(round(h * s)) - 1],
                        radius=radius * s, fill=COLOR_CARD)
    return img, d


def render_classic(s=SUPERSAMPLE):
    w, h = CARD_W_CLASSIC, CARD_H
    img, d = _new_card(w, h, s)
    f = _load_fonts(s)

    pad_l, pad_t, pad_r = CLASSIC_TITLE_PAD
    d.text((pad_l * s, pad_t * s), TITLE_CLASSIC, font=f["title"], fill=COLOR_TEXT, anchor="la")
    plus_right = w - pad_r                       # ＋ 右缘贴标题行内容右边界
    plus_x = plus_right - _adv(f["plus"], PLUS_CLASSIC, s)
    d.text((plus_x * s, pad_t * s), PLUS_CLASSIC, font=f["plus"], fill=COLOR_TEXT, anchor="la")

    list_l, list_r = CLASSIC_LIST_PAD
    x_circle = list_l + ROW_PAD_START
    x_right = w - list_r - CIRCLE_PAD_END        # 行内容右边界（row paddingEnd 3dp 已含在 CIRCLE_PAD_END 里）
    _draw_rows(d, CLASSIC_ITEMS, x_circle, x_right, TITLE_ROW_H, f, s)
    return img


def render_dual(s=SUPERSAMPLE):
    w, h = CARD_W_DUAL, CARD_H
    img, d = _new_card(w, h, s)
    f = _load_fonts(s)

    div_x0 = (w - DIVIDER_W) / 2.0
    d.rectangle([div_x0 * s, 0, (div_x0 + DIVIDER_W) * s, h * s], fill=COLOR_DIVIDER)

    left_w = div_x0
    right_x0 = div_x0 + DIVIDER_W

    # 左栏标题
    lpl, lpt, lpr = DUAL_LEFT_TITLE_PAD
    d.text((lpl * s, lpt * s), TITLE_LEFT, font=f["title"], fill=COLOR_TEXT, anchor="la")
    l_plus_right = left_w - lpr - PLUS_DUAL_PAD          # + 盒子右缘 = 内容右边界 - paddingEnd 6dp
    l_plus_x = l_plus_right - _adv(f["plus_bold"], PLUS_DUAL, s)
    d.text((l_plus_x * s, lpt * s), PLUS_DUAL, font=f["plus_bold"], fill=COLOR_TEXT, anchor="la")

    # 右栏标题
    rpl, rpt, rpr = DUAL_RIGHT_TITLE_PAD
    d.text(((right_x0 + rpl) * s, rpt * s), TITLE_RIGHT, font=f["title"], fill=COLOR_TEXT, anchor="la")
    r_plus_right = w - rpr - PLUS_DUAL_PAD
    r_plus_x = r_plus_right - _adv(f["plus_bold"], PLUS_DUAL, s)
    d.text((r_plus_x * s, rpt * s), PLUS_DUAL, font=f["plus_bold"], fill=COLOR_TEXT, anchor="la")

    # 左栏列表
    ll, lr = DUAL_LEFT_LIST_PAD
    x_circle_l = ll + ROW_PAD_START
    x_right_l = left_w - lr - CIRCLE_PAD_END
    _draw_rows(d, DUAL_LEFT_ITEMS, x_circle_l, x_right_l, TITLE_ROW_H, f, s)

    # 右栏列表
    rl, rr = DUAL_RIGHT_LIST_PAD
    x_circle_r = right_x0 + rl + ROW_PAD_START
    x_right_r = w - rr - CIRCLE_PAD_END
    _draw_rows(d, DUAL_RIGHT_ITEMS, x_circle_r, x_right_r, TITLE_ROW_H, f, s)
    return img


def _save(img, out, target_w, target_h):
    final = img.resize((target_w, target_h), Image.LANCZOS)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    final.save(out)
    return final


def main():
    s = SUPERSAMPLE
    f = _load_fonts(s)
    print("font msyh.ttc  13dp=%.0fpx box_h=%.1f  '买牛奶' adv=%.1f"
          % (FONT_TITLE, _text_h(f["label"], s), _adv(f["label"], "买牛奶", s)))
    print("font circle    18dp=%.0fpx box_h=%.1f  '○' adv=%.1f  '●' adv=%.1f"
          % (FONT_CIRCLE, _text_h(f["circle"], s),
             _adv(f["circle"], GLYPH_TODO, s), _adv(f["circle"], GLYPH_DONE, s)))
    print("font '＋'      13dp=%.0fpx adv=%.1f   '+' bold adv=%.1f"
          % (FONT_TITLE, _adv(f["plus"], PLUS_CLASSIC, s), _adv(f["plus_bold"], PLUS_DUAL, s)))
    print("font alarm     11dp=%.0fpx '明天 09:00' adv=%.1f"
          % (FONT_ALARM, _adv(f["alarm"], "明天 09:00", s)))

    c = _save(render_classic(s), OUT_CLASSIC, CARD_W_CLASSIC, CARD_H)
    u = _save(render_dual(s), OUT_DUAL, CARD_W_DUAL, CARD_H)
    for p, im in ((OUT_CLASSIC, c), (OUT_DUAL, u)):
        size = os.path.getsize(p)
        print("%s  %dx%d  %d bytes" % (os.path.abspath(p), im.width, im.height, size))


if __name__ == "__main__":
    main()
