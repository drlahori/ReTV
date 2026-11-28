import math
from PIL import Image, ImageDraw, ImageFont, ImageFilter

K = 1.5                      # 960x540 dp design canvas -> 1440x810 px, saved at 720x405
W, H = int(960 * K), int(540 * K)
PB = "/usr/share/fonts/truetype/google-fonts/Poppins-Bold.ttf"
PS = "/usr/share/fonts/truetype/google-fonts/Poppins-Medium.ttf"
IS = "/usr/share/fonts/opentype/inter/InterDisplay-SemiBold.otf"
IM = "/usr/share/fonts/opentype/inter/InterDisplay-Medium.otf"
def F(p, dp): return ImageFont.truetype(p, int(dp * K))
def d_(v): return int(v * K)
CY, VI = (34, 211, 238), (139, 92, 246)
SURF, SURF2 = (22, 25, 33), (32, 36, 47)
ML, MT = 58, 28   # safe margins (dp) per Android TV layout guide

def grad(w, h, c1, c2, angle=0):
    g = Image.new("RGB", (w, h))
    px = g.load()
    for x in range(w):
        for y in range(0, h, 1):
            t = (x / w * math.cos(angle) + y / h * math.sin(angle))
            t = max(0, min(1, t))
            px[x, y] = tuple(int(c1[i] * (1 - t) + c2[i] * t) for i in range(3))
    return g

def rr(img, box, r, fill):
    ImageDraw.Draw(img).rounded_rectangle(box, r, fill=fill)

def paste_round(img, tile, xy, r):
    m = Image.new("L", tile.size, 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, *tile.size], r, fill=255)
    img.paste(tile, xy, m)

def focus_ring(img, box, r):
    g = Image.new("RGBA", img.size); gd = ImageDraw.Draw(g)
    gd.rounded_rectangle(box, r, outline=(255, 255, 255, 140), width=d_(6))
    img.paste(g.filter(ImageFilter.GaussianBlur(d_(10))), (0, 0), g.filter(ImageFilter.GaussianBlur(d_(10))))
    ImageDraw.Draw(img).rounded_rectangle(box, r, outline=(255, 255, 255), width=d_(3))

def icon(d, kind, cx, cy, r, col=(255, 255, 255)):
    w = max(2, int(r * .14))
    if kind == "play": d.polygon([(cx - r*.4, cy - r*.55), (cx - r*.4, cy + r*.55), (cx + r*.6, cy)], fill=col)
    elif kind == "globe":
        d.ellipse([cx-r*.7, cy-r*.7, cx+r*.7, cy+r*.7], outline=col, width=w)
        d.ellipse([cx-r*.3, cy-r*.7, cx+r*.3, cy+r*.7], outline=col, width=w)
        d.line([cx-r*.7, cy, cx+r*.7, cy], fill=col, width=w)
    elif kind == "folder":
        d.rounded_rectangle([cx-r*.7, cy-r*.4, cx+r*.7, cy+r*.55], int(r*.1), fill=col)
        d.rounded_rectangle([cx-r*.7, cy-r*.6, cx-r*.1, cy-r*.3], int(r*.08), fill=col)
    elif kind == "store":
        d.rounded_rectangle([cx-r*.6, cy-r*.3, cx+r*.6, cy+r*.65], int(r*.1), fill=col)
        d.arc([cx-r*.3, cy-r*.75, cx+r*.3, cy-r*.05], 180, 360, fill=col, width=w*2)
    elif kind == "gear":
        for a in range(0, 360, 45):
            x, y = cx + math.cos(math.radians(a))*r*.6, cy + math.sin(math.radians(a))*r*.6
            d.ellipse([x-r*.16, y-r*.16, x+r*.16, y+r*.16], fill=col)
        d.ellipse([cx-r*.5, cy-r*.5, cx+r*.5, cy+r*.5], fill=col)
    elif kind == "grid":
        for i in range(2):
            for j in range(2):
                x, y = cx - r*.55 + i*r*.6, cy - r*.55 + j*r*.6
                d.rounded_rectangle([x, y, x+r*.5, y+r*.5], int(r*.08), fill=col)
    elif kind == "hdmi":
        d.polygon([(cx-r*.7, cy-r*.3), (cx+r*.7, cy-r*.3), (cx+r*.5, cy+r*.3), (cx-r*.5, cy+r*.3)], outline=col, width=w)
    elif kind == "tv":
        d.rounded_rectangle([cx-r*.7, cy-r*.45, cx+r*.7, cy+r*.4], int(r*.1), outline=col, width=w)
        d.line([cx-r*.3, cy+r*.65, cx+r*.3, cy+r*.65], fill=col, width=w)
    elif kind == "home":
        d.polygon([(cx, cy-r*.6), (cx+r*.65, cy), (cx+r*.45, cy), (cx+r*.45, cy+r*.6), (cx-r*.45, cy+r*.6), (cx-r*.45, cy), (cx-r*.65, cy)], fill=col)
    elif kind == "search":
        d.ellipse([cx-r*.55, cy-r*.55, cx+r*.25, cy+r*.25], outline=col, width=w)
        d.line([cx+r*.15, cy+r*.15, cx+r*.6, cy+r*.6], fill=col, width=w)
    elif kind == "broom":
        d.line([cx+r*.5, cy-r*.6, cx-r*.1, cy+r*.1], fill=col, width=w)
        d.polygon([(cx-r*.3, cy-r*.05), (cx+r*.1, cy+r*.3), (cx-r*.3, cy+r*.65), (cx-r*.65, cy+r*.3)], fill=col)

APPS = [("YouTube", "play", (204, 32, 32), (90, 10, 20)), ("Browser", "globe", (37, 99, 235), (20, 40, 110)),
        ("Files", "folder", (217, 160, 6), (110, 70, 0)), ("Aurora Store", "store", (16, 185, 129), (5, 80, 60)),
        ("All apps", "grid", (147, 51, 234), (60, 20, 110)), ("Settings", "gear", (71, 85, 105), (30, 38, 52))]

def app_card(img, x, y, w, h, app, focused=False):
    name, ic, c1, c2 = app
    t = grad(w, h, c1, c2, 0.8)
    td = ImageDraw.Draw(t); icon(td, ic, w * .5, h * .44, h * .26)
    paste_round(img, t, (x, y), d_(10))
    if focused: focus_ring(img, [x - d_(3), y - d_(3), x + w + d_(3), y + h + d_(3)], d_(12))
    d = ImageDraw.Draw(img)
    d.text((x + w / 2, y + h - d_(13)), name, font=F(PS, 11), fill=(255, 255, 255), anchor="mm")

def top_bar(img, tabs=None, active=0):
    d = ImageDraw.Draw(img)
    x = d_(ML)
    d.text((x, d_(MT)), "Re", font=F(PB, 20), fill=(245, 245, 245))
    d.text((x + F(PB, 20).getlength("Re"), d_(MT)), "TV", font=F(PB, 20), fill=CY)
    if tabs:
        tx = d_(ML + 90)
        for i, t in enumerate(tabs):
            f = F(PS, 13); tw = f.getlength(t)
            if i == active:
                rr(img, [tx - d_(12), d_(MT) - d_(2), tx + tw + d_(12), d_(MT) + d_(26)], d_(14), (235, 238, 245))
                d.text((tx, d_(MT) + d_(12)), t, font=f, fill=(18, 20, 28), anchor="lm")
            else:
                d.text((tx, d_(MT) + d_(12)), t, font=f, fill=(190, 195, 210), anchor="lm")
            tx += tw + d_(34)
    d.text((W - d_(ML), d_(MT) + d_(2)), "1:07", font=F(PB, 18), fill=(240, 240, 245), anchor="ra")
    d.text((W - d_(ML) - d_(56), d_(MT) + d_(8)), "Wi-Fi", font=F(IS, 10), fill=(150, 158, 175), anchor="ra")

# ---------------- Option 1: Google TV style (top tabs + hero + card rows)
def option1():
    img = Image.new("RGB", (W, H), (12, 13, 18))
    # hero card: Live TV
    hx, hy, hw, hh = d_(ML), d_(MT + 44), W - 2 * d_(ML), d_(200)
    hero = grad(hw, hh, (16, 40, 66), (52, 22, 92), 0.3)
    hd = ImageDraw.Draw(hero)
    hd.ellipse([hw * .6, -hh * .6, hw * 1.2, hh * 1.4], fill=(28, 70, 110))
    hero = hero.filter(ImageFilter.GaussianBlur(d_(30)))
    hd = ImageDraw.Draw(hero)
    icon(hd, "tv", hw * .8, hh * .5, hh * .28, (255, 255, 255))
    hd.text((d_(28), d_(40)), "LIVE TV", font=F(IS, 11), fill=CY)
    hd.text((d_(28), d_(58)), "Continue on HDMI 1", font=F(PB, 28), fill=(255, 255, 255))
    hd.text((d_(28), d_(100)), "Last used input  ·  press SOURCE to switch", font=F(IM, 13), fill=(205, 210, 225))
    rr(hero, [d_(28), d_(132), d_(28) + d_(104), d_(132) + d_(34)], d_(17), (255, 255, 255))
    hd.polygon([(d_(44), d_(141)), (d_(44), d_(157)), (d_(56), d_(149))], fill=(18, 20, 28))
    hd.text((d_(64), d_(149)), "Watch", font=F(PB, 13), fill=(18, 20, 28), anchor="lm")
    hd.rounded_rectangle([d_(142), d_(132), d_(252), d_(166)], d_(17), outline=(255, 255, 255), width=d_(1))
    hd.text((d_(197), d_(149)), "Inputs", font=F(PS, 13), fill=(255, 255, 255), anchor="mm")
    for i in range(4):
        hd.ellipse([d_(28) + i * d_(14), hh - d_(18), d_(28) + i * d_(14) + d_(6), hh - d_(12)], fill=(255, 255, 255) if i == 0 else (120, 125, 140))
    paste_round(img, hero, (hx, hy), d_(16))
    focus_ring(img, [hx - d_(3), hy - d_(3), hx + hw + d_(3), hy + hh + d_(3)], d_(18))
    top_bar(img, ["For you", "Apps", "Live TV", "Settings"], 0)
    d = ImageDraw.Draw(img)
    d.text((d_(ML), d_(MT + 262)), "Your apps", font=F(PB, 14), fill=(235, 238, 245))
    cw, ch, gap = d_(124), d_(70), d_(20)
    for i, a in enumerate(APPS):
        app_card(img, d_(ML) + i * (cw + gap), d_(MT + 286), cw, ch, a)
    d.text((d_(ML), d_(MT + 380)), "Quick settings", font=F(PB, 14), fill=(235, 238, 245))
    chips = ["Picture", "Sound", "Wi-Fi", "Bluetooth", "Clean RAM", "Sleep"]
    x = d_(ML)
    for c in chips:
        tw = F(PS, 12).getlength(c) + d_(30)
        rr(img, [x, d_(MT + 402), x + tw, d_(MT + 430)], d_(14), SURF2)
        d.text((x + tw / 2, d_(MT + 416)), c, font=F(PS, 12), fill=(225, 228, 238), anchor="mm")
        x += tw + d_(12)
    tag(img, "Option 1 · Google TV style: tabs + hero + rows")
    return img

# ---------------- Option 2: Immersive list (focused item fills the background)
def option2():
    img = Image.new("RGB", (W, H), (10, 10, 14))
    bg = grad(W, H, (110, 14, 22), (12, 12, 16), 0.15)
    bd = ImageDraw.Draw(bg)
    bd.ellipse([W * .5, -H * .3, W * 1.3, H * .9], fill=(170, 30, 40))
    bg = bg.filter(ImageFilter.GaussianBlur(d_(60)))
    shade = Image.new("L", (W, H)); sd = ImageDraw.Draw(shade)
    for y in range(H):
        sd.line([0, y, W, y], fill=int(255 * max(0, (y / H - .35) / .65)))
    img.paste(bg, (0, 0)); img.paste(Image.new("RGB", (W, H), (10, 10, 14)), (0, 0), shade)
    d = ImageDraw.Draw(img)
    icon(d, "play", W * .78, H * .34, d_(70), (255, 255, 255))
    top_bar(img)
    d.text((d_(ML), d_(MT + 70)), "APP", font=F(IS, 11), fill=(255, 170, 170))
    d.text((d_(ML), d_(MT + 86)), "YouTube", font=F(PB, 40), fill=(255, 255, 255))
    d.text((d_(ML), d_(MT + 144)), "Videos, music and live streams.\nPress OK to open.", font=F(IM, 14), fill=(215, 218, 230), spacing=d_(6))
    d.text((d_(ML), d_(MT + 262)), "Apps", font=F(PB, 14), fill=(235, 238, 245))
    cw, ch, gap = d_(124), d_(70), d_(20)
    for i, a in enumerate(APPS):
        app_card(img, d_(ML) + i * (cw + gap), d_(MT + 286), cw, ch, a, focused=(i == 0))
    d.text((d_(ML), d_(MT + 380)), "Watch", font=F(PB, 14), fill=(235, 238, 245))
    ins = [("TV", "tv"), ("HDMI 1", "hdmi"), ("HDMI 2", "hdmi"), ("AV", "hdmi")]
    for i, (n, ic) in enumerate(ins):
        x = d_(ML) + i * (d_(196) + d_(20))
        rr(img, [x, d_(MT + 404), x + d_(196), d_(MT + 450)], d_(10), SURF2)
        icon(d, ic, x + d_(26), d_(MT + 427), d_(14), (200, 205, 220))
        d.text((x + d_(48), d_(MT + 427)), n, font=F(PS, 13), fill=(230, 233, 240), anchor="lm")
    tag(img, "Option 2 · Immersive list: background follows focus")
    return img

# ---------------- Option 3: Navigation drawer (left rail) + content grid
def option3():
    img = Image.new("RGB", (W, H), (13, 14, 19))
    glow = Image.new("RGB", (W, H)); ImageDraw.Draw(glow).ellipse([W * .3, -H * .5, W * 1.1, H * .5], fill=(20, 50, 70))
    img = Image.blend(img, glow.filter(ImageFilter.GaussianBlur(d_(80))), .6)
    d = ImageDraw.Draw(img)
    # rail
    rail_w = d_(190)
    rr(img, [d_(16), d_(16), rail_w, H - d_(16)], d_(20), (24, 27, 36))
    d.text((d_(40), d_(MT + 6)), "Re", font=F(PB, 20), fill=(245, 245, 245))
    d.text((d_(40) + F(PB, 20).getlength("Re"), d_(MT + 6)), "TV", font=F(PB, 20), fill=CY)
    items = [("Search", "search"), ("Home", "home"), ("Live TV", "tv"), ("Apps", "grid"), ("Clean RAM", "broom"), ("Settings", "gear")]
    y = d_(MT + 60)
    for i, (n, ic) in enumerate(items):
        if i == 1:
            rr(img, [d_(28), y - d_(16), rail_w - d_(12), y + d_(16)], d_(16), (235, 238, 245))
            icon(d, ic, d_(50), y, d_(11), (18, 20, 28))
            d.text((d_(70), y), n, font=F(PB, 13), fill=(18, 20, 28), anchor="lm")
        else:
            icon(d, ic, d_(50), y, d_(11), (190, 195, 210))
            d.text((d_(70), y), n, font=F(PS, 13), fill=(200, 205, 218), anchor="lm")
        y += d_(42)
    d.text((W - d_(ML), d_(MT)), "1:07", font=F(PB, 18), fill=(240, 240, 245), anchor="ra")
    cx = rail_w + d_(36)
    d.text((cx, d_(MT + 4)), "Good evening, Gillani", font=F(PB, 22), fill=(245, 246, 250))
    d.text((cx, d_(MT + 36)), "Watch", font=F(PB, 14), fill=(200, 205, 218))
    ins = [("TV", "tv", (190, 40, 50), (80, 12, 20)), ("HDMI 1", "hdmi", (37, 99, 235), (20, 40, 110)),
           ("HDMI 2", "hdmi", (13, 148, 136), (5, 70, 60)), ("AV", "hdmi", (202, 138, 4), (100, 60, 0))]
    cw, ch, gap = d_(160), d_(94), d_(16)
    for i, (n, ic, c1, c2) in enumerate(ins):
        x = cx + i * (cw + gap)
        app_card(img, x, d_(MT + 58), cw, ch, (n, ic, c1, c2), focused=(i == 1))
    d.text((cx, d_(MT + 176)), "Apps", font=F(PB, 14), fill=(200, 205, 218))
    cw2 = d_(118)
    for i, a in enumerate(APPS[:4] + APPS[4:5]):
        app_card(img, cx + i * (cw2 + gap), d_(MT + 198), cw2, d_(68), a)
    d.text((cx, d_(MT + 290)), "TV status", font=F(PB, 14), fill=(200, 205, 218))
    stats = [("RAM free", "212 MB"), ("Storage", "3.1 GB free"), ("Network", "Wi-Fi · strong")]
    for i, (k, v) in enumerate(stats):
        x = cx + i * (d_(216) + gap)
        rr(img, [x, d_(MT + 312), x + d_(216), d_(MT + 372)], d_(12), SURF2)
        d.text((x + d_(16), d_(MT + 328)), k, font=F(IS, 11), fill=(150, 158, 175))
        d.text((x + d_(16), d_(MT + 346)), v, font=F(PB, 16), fill=(240, 242, 248))
    tag(img, "Option 3 · Side navigation + dashboard")
    return img

def tag(img, s):
    ImageDraw.Draw(img).text((W - d_(12), H - d_(8)), s, font=F(IS, 10), fill=(120, 125, 140), anchor="rd")

for n, f in ((1, option1), (2, option2), (3, option3)):
    f().resize((720, 405), Image.LANCZOS).save(f"gtv_option{n}.jpg", quality=80)
