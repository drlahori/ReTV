from PIL import Image, ImageDraw, ImageFont, ImageFilter
S = 2; W, H = 720 * S, 405 * S
F = "/usr/share/fonts/truetype/google-fonts/Poppins-Bold.ttf"
FI = "/usr/share/fonts/opentype/inter/InterDisplay-SemiBold.otf"
def f(p, s): return ImageFont.truetype(p, s * S)
CY = (34, 211, 238)

img = Image.new("RGB", (W, H), (18, 22, 40))
glow = Image.new("RGB", (W, H)); ImageDraw.Draw(glow).ellipse([-200*S, -250*S, 420*S, 250*S], fill=(60, 30, 110))
img = Image.blend(img, glow.filter(ImageFilter.GaussianBlur(90*S)), 0.5); d = ImageDraw.Draw(img)

d.text((28*S, 22*S), "Re", font=f(F, 18), fill=(245, 245, 245))
d.text((28*S + f(F, 18).getlength("Re"), 22*S), "TV", font=f(F, 18), fill=CY)
d.text((28*S + f(F, 18).getlength("ReTV") + 10*S, 26*S), "Settings", font=f(FI, 14), fill=(200, 205, 220))
d.text((W - 28*S, 24*S), "12:32", font=f(FI, 16), fill=(230, 230, 235), anchor="ra")

cats = [("Network & Internet", (59, 130, 246)), ("Bluetooth", (14, 165, 233)), ("Picture & Display", (239, 68, 68)),
        ("Sound", (245, 158, 11)), ("Apps", (168, 85, 247)), ("Storage", (16, 185, 129)),
        ("Date & Time", (236, 72, 153)), ("Language & Keyboard", (99, 102, 241)), ("Accessibility", (20, 184, 166)),
        ("Developer", (100, 116, 139)), ("About TV", (148, 163, 184))]
y = 62*S
for i, (name, c) in enumerate(cats):
    sel = i == 2
    if sel:
        d.rounded_rectangle([20*S, y - 3*S, 250*S, y + 24*S], 10*S, fill=(255, 255, 255))
    d.rounded_rectangle([28*S, y + 1*S, 46*S, y + 19*S], 5*S, fill=c)
    d.text((56*S, y + 10*S), name, font=f(F, 11), fill=(20, 22, 35) if sel else (215, 220, 230), anchor="lm")
    y += 30*S

# right panel
px = 272*S
d.rounded_rectangle([px, 62*S, W - 24*S, 382*S], 16*S, fill=(28, 33, 58))
d.text((px + 22*S, 80*S), "Picture & Display", font=f(F, 15), fill=(245, 245, 250))
rows = [("Picture mode", "Standard"), ("Screen timeout", "Never"), ("Animation speed", "0.5x  (faster)"),
        ("Font size", "Normal"), ("Boot video", "ReTV intro · 5s"), ("Wallpaper", "ReTV gradient"),
        ("Keep screen awake", "ON")]
y = 118*S
for i, (k, v) in enumerate(rows):
    focus = i == 2
    if focus:
        d.rounded_rectangle([px + 12*S, y - 6*S, W - 36*S, y + 28*S], 10*S, fill=(239, 68, 68))
    d.text((px + 24*S, y + 11*S), k, font=f(F, 12), fill=(255, 255, 255) if focus else (220, 224, 235), anchor="lm")
    if v == "ON":
        tx = W - 80*S
        d.rounded_rectangle([tx, y + 2*S, tx + 34*S, y + 20*S], 9*S, fill=(16, 185, 129))
        d.ellipse([tx + 18*S, y + 4*S, tx + 32*S, y + 18*S], fill=(255, 255, 255))
    else:
        d.text((W - 48*S, y + 11*S), v + "  ›", font=f(FI, 11), fill=(255, 255, 255) if focus else (150, 158, 180), anchor="rm")
    y += 37*S
img.resize((720, 405), Image.LANCZOS).save("prev_settings_B.jpg", quality=82)
