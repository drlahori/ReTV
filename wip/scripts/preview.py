from PIL import Image, ImageDraw, ImageFont, ImageFilter
S = 2  # draw at 2x, downscale to 720 wide
W, H = 720 * S, 405 * S
F = "/usr/share/fonts/truetype/google-fonts/Poppins-Bold.ttf"
FI = "/usr/share/fonts/opentype/inter/InterDisplay-SemiBold.otf"
def f(p, s): return ImageFont.truetype(p, s * S)
CY, VI = (34, 211, 238), (139, 92, 246)

def icon(d, kind, cx, cy, r, col):
    if kind == "play": d.polygon([(cx - r*.5, cy - r*.6), (cx - r*.5, cy + r*.6), (cx + r*.6, cy)], fill=col)
    elif kind == "globe":
        d.ellipse([cx-r*.7, cy-r*.7, cx+r*.7, cy+r*.7], outline=col, width=3*S//2)
        d.ellipse([cx-r*.3, cy-r*.7, cx+r*.3, cy+r*.7], outline=col, width=3*S//2)
        d.line([cx-r*.7, cy, cx+r*.7, cy], fill=col, width=3*S//2)
    elif kind == "folder":
        d.rounded_rectangle([cx-r*.7, cy-r*.4, cx+r*.7, cy+r*.55], 4*S, fill=col)
        d.rounded_rectangle([cx-r*.7, cy-r*.6, cx-r*.1, cy-r*.3], 3*S, fill=col)
    elif kind == "store":
        d.rounded_rectangle([cx-r*.6, cy-r*.3, cx+r*.6, cy+r*.65], 4*S, fill=col)
        d.arc([cx-r*.3, cy-r*.75, cx+r*.3, cy-r*.05], 180, 360, fill=col, width=3*S)
    elif kind == "gear":
        for a in range(0, 360, 45):
            import math
            x, y = cx + math.cos(math.radians(a))*r*.6, cy + math.sin(math.radians(a))*r*.6
            d.ellipse([x-r*.15, y-r*.15, x+r*.15, y+r*.15], fill=col)
        d.ellipse([cx-r*.5, cy-r*.5, cx+r*.5, cy+r*.5], fill=col)
    elif kind == "grid":
        for i in range(2):
            for j in range(2):
                x, y = cx - r*.55 + i*r*.6, cy - r*.55 + j*r*.6
                d.rounded_rectangle([x, y, x+r*.5, y+r*.5], 3*S, fill=col)
    elif kind == "hdmi":
        d.polygon([(cx-r*.7, cy-r*.3), (cx+r*.7, cy-r*.3), (cx+r*.5, cy+r*.3), (cx-r*.5, cy+r*.3)], outline=col, width=3*S)
    elif kind == "tv":
        d.rounded_rectangle([cx-r*.7, cy-r*.45, cx+r*.7, cy+r*.4], 4*S, outline=col, width=3*S)
        d.line([cx-r*.3, cy+r*.65, cx+r*.3, cy+r*.65], fill=col, width=3*S)

def draw(style, out):
    dark = style == "A"
    img = Image.new("RGB", (W, H), (7, 9, 13) if dark else (18, 22, 40))
    d = ImageDraw.Draw(img)
    # background accent
    glow = Image.new("RGB", (W, H)); gd = ImageDraw.Draw(glow)
    gd.ellipse([-200*S, -250*S, 420*S, 250*S], fill=(10, 50, 70) if dark else (60, 30, 110))
    img = Image.blend(img, glow.filter(ImageFilter.GaussianBlur(90*S)), 0.5); d = ImageDraw.Draw(img)
    # top bar
    d.text((28*S, 22*S), "Re", font=f(F, 18), fill=(245, 245, 245))
    d.text((28*S + f(F, 18).getlength("Re"), 22*S), "TV", font=f(F, 18), fill=CY)
    d.text((W - 28*S, 24*S), "12:32", font=f(FI, 16), fill=(230, 230, 235), anchor="ra")
    d.text((W - 90*S, 27*S), "Wi-Fi ●", font=f(FI, 10), fill=(150, 160, 175), anchor="ra")
    d.text((W - 28*S, 44*S), "Sun 29 Nov", font=f(FI, 9), fill=(130, 135, 150), anchor="ra")

    # row 1: inputs
    d.text((28*S, 72*S), "Watch", font=f(FI, 11), fill=(150, 160, 175))
    inputs = [("TV", "tv"), ("HDMI 1", "hdmi"), ("HDMI 2", "hdmi"), ("AV", "hdmi")]
    colsB = [(239, 68, 68), (59, 130, 246), (16, 185, 129), (245, 158, 11)]
    x = 28*S
    for i, (name, ic) in enumerate(inputs):
        w, h = 150*S, 84*S
        focus = i == 1
        box = [x, 92*S, x + w, 92*S + h]
        if focus:
            box = [x - 6*S, 86*S, x + w + 6*S, 98*S + h]
            g = Image.new("RGBA", (W, H)); ImageDraw.Draw(g).rounded_rectangle(box, 16*S, fill=CY + (150,))
            img.paste(g.filter(ImageFilter.GaussianBlur(10*S)), (0, 0), g.filter(ImageFilter.GaussianBlur(10*S)))
            d = ImageDraw.Draw(img)
        fill = (24, 28, 36) if dark else colsB[i]
        d.rounded_rectangle(box, 14*S, fill=fill, outline=(255, 255, 255) if focus else None, width=3*S if focus else 0)
        cx, cy = (box[0] + box[2]) / 2, (box[1] + box[3]) / 2 - 8*S
        icon(d, ic, cx, cy, 22*S, CY if dark and focus else (235, 240, 245))
        d.text((cx, box[3] - 18*S), name, font=f(FI, 11), fill=(240, 240, 245), anchor="mm")
        x += w + 16*S

    # row 2: apps
    d.text((28*S, 196*S), "Apps", font=f(FI, 11), fill=(150, 160, 175))
    apps = [("YouTube", "play", (220, 38, 38)), ("Browser", "globe", (37, 99, 235)), ("Files", "folder", (234, 179, 8)),
            ("Aurora Store", "store", (16, 185, 129)), ("All apps", "grid", (168, 85, 247)), ("Settings", "gear", (100, 116, 139))]
    x = 28*S
    for name, ic, c in apps:
        w, h = 98*S, 70*S
        fill = (24, 28, 36) if dark else c
        d.rounded_rectangle([x, 216*S, x + w, 216*S + h], 12*S, fill=fill)
        icon(d, ic, x + w/2, 216*S + h/2, 20*S, c if dark else (255, 255, 255))
        d.text((x + w/2, 216*S + h + 12*S), name, font=f(FI, 10), fill=(200, 205, 215), anchor="mm")
        x += w + 12*S

    # row 3: quick settings chips
    d.text((28*S, 316*S), "Quick settings", font=f(FI, 11), fill=(150, 160, 175))
    chips = ["Wi-Fi", "Bluetooth", "Picture", "Sound", "Sleep timer", "Clean RAM"]
    x = 28*S
    for c in chips:
        tw = f(FI, 10).getlength(c) + 28*S
        d.rounded_rectangle([x, 336*S, x + tw, 362*S], 13*S, fill=(24, 28, 36) if dark else (40, 46, 72), outline=(55, 62, 75) if dark else None)
        d.text((x + tw/2, 349*S), c, font=f(FI, 10), fill=(215, 220, 228), anchor="mm")
        x += tw + 10*S
    d.text((W - 28*S, 385*S), f"Style {style}: " + ("Dark minimal" if dark else "Colourful tiles"),
           font=f(FI, 9), fill=(110, 115, 130), anchor="ra")
    img.resize((720, 405), Image.LANCZOS).save(out, quality=82)

draw("A", "prev_A.jpg"); draw("B", "prev_B.jpg")
