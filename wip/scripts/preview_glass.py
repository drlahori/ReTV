import math, sys
sys.path.insert(0, "/home/claude/intro")
from PIL import Image, ImageDraw, ImageFilter
from preview_tv import F, d_, W, H, PB, PS, IS, IM, CY, grad, paste_round, focus_ring, icon

def art(w, h, c1, c2, kind, label=None):
    """Abstract artwork for an input card (no photos)."""
    t = grad(w, h, c1, c2, 0.9)
    d = ImageDraw.Draw(t)
    for i in range(5):
        r = h * (0.5 + i * 0.25)
        d.ellipse([w * .7 - r, h * .35 - r, w * .7 + r, h * .35 + r], outline=tuple(min(255, c + 30) for c in c1), width=max(1, d_(2)))
    t = t.filter(ImageFilter.GaussianBlur(d_(2)))
    d = ImageDraw.Draw(t)
    icon(d, kind, w * .5, h * .45, h * .22)
    return t

def preview():
    # backdrop = blurred version of the focused card's art
    bg = art(W, H, (24, 60, 120), (60, 20, 80), "tv").filter(ImageFilter.GaussianBlur(d_(40)))
    dark = Image.new("RGB", (W, H), (0, 0, 0))
    img = Image.blend(bg, dark, 0.45)
    d = ImageDraw.Draw(img)
    x0 = d_(48)
    d.text((x0, d_(24)), "Home", font=F(PB, 34), fill=(255, 255, 255))
    tabs = ["Watch", "Apps", "Settings"]
    tx = x0
    for i, t in enumerate(tabs):
        d.text((tx, d_(80)), t, font=F(PB if i == 0 else PS, 14), fill=(255, 255, 255) if i == 0 else (185, 190, 205))
        tx += F(PS, 14).getlength(t) + d_(28)
    # top-right round buttons
    for i, ic in enumerate(["search", "broom", "gear"]):
        cx = W - d_(48) - d_(16) - i * d_(42)
        d.ellipse([cx - d_(16), d_(36) - d_(16), cx + d_(16), d_(36) + d_(16)], fill=(30, 33, 42))
        icon(d, ic, cx, d_(36), d_(9))
    d.text((W - d_(48) - d_(150), d_(28)), "1:31", font=F(PB, 16), fill=(240, 240, 245), anchor="ra")
    # cards row
    y = d_(112)
    big_w, big_h = d_(470), d_(196)
    cards = [("Live TV", "tv", (24, 60, 120), (60, 20, 80), big_w),
             ("HDMI 1", "hdmi", (20, 90, 90), (10, 30, 50), d_(140)),
             ("HDMI 2", "hdmi", (110, 60, 10), (50, 20, 10), d_(140)),
             ("AV", "hdmi", (90, 20, 40), (30, 10, 30), d_(140))]
    x = x0
    for i, (n, ic, c1, c2, w) in enumerate(cards):
        a = art(w, big_h, c1, c2, ic)
        paste_round(img, a, (x, y), d_(12))
        if i == 0:
            focus_ring(img, [x - d_(3), y - d_(3), x + w + d_(3), y + big_h + d_(3)], d_(14))
        d = ImageDraw.Draw(img)
        d.text((x, y + big_h + d_(10)), n, font=F(PB, 15), fill=(255, 255, 255))
        if i == 0:
            d.text((x, y + big_h + d_(32)), "Continue on HDMI 1  ·  press SOURCE to switch", font=F(IM, 11), fill=(200, 205, 218))
        x += w + d_(16)
    # glass dock
    dy, dh = d_(410), d_(92)
    dock_box = [d_(20), dy, W - d_(20), dy + dh]
    region = img.crop(dock_box).filter(ImageFilter.GaussianBlur(d_(18)))
    tint = Image.new("RGB", region.size, (255, 255, 255))
    region = Image.blend(region, tint, 0.08)
    paste_round(img, region, (dock_box[0], dock_box[1]), d_(26))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle(dock_box, d_(26), outline=(255, 255, 255, 60), width=1)
    apps = [("YouTube", (230, 30, 30), (255, 255, 255), "play"), ("Browser", (37, 99, 235), (255, 255, 255), "globe"),
            ("Files", (217, 160, 6), (255, 255, 255), "folder"), ("Aurora", (16, 150, 110), (255, 255, 255), "store"),
            ("F-Droid", (40, 120, 200), (255, 255, 255), "grid"), ("All apps", (90, 50, 170), (255, 255, 255), "grid"),
            ("Settings", (60, 66, 80), (255, 255, 255), "gear")]
    bw, bh, gap = d_(110), d_(62), d_(14)
    total = len(apps) * bw + (len(apps) - 1) * gap
    bx = (W - total) // 2
    for i, (n, c, fc, ic) in enumerate(apps):
        tile = Image.new("RGB", (bw, bh), (24, 26, 33))
        td = ImageDraw.Draw(tile)
        icon(td, ic, d_(26), bh / 2, d_(14), c)
        td.text((d_(44), bh / 2), n, font=F(PB, 12), fill=fc, anchor="lm")
        paste_round(img, tile, (bx, dy + (dh - bh) // 2), d_(12))
        bx += bw + gap
    ImageDraw.Draw(img).text((W - d_(12), H - d_(6)), "ReTV v1.2 preview · glass dock (inspired by CleanYourTV UI)", font=F(IS, 9), fill=(150, 155, 170), anchor="rd")
    img.resize((720, 405), Image.LANCZOS).save("/home/claude/intro/retv_glass.jpg", quality=80)

preview()
