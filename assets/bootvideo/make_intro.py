import sys, subprocess, numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

W, H, FPS, DUR = 1920, 1080, 30, 5.0
N = int(FPS * DUR)
BG = np.array([7, 9, 13], np.float32)
C1, C2 = np.array([34, 211, 238], np.float32), np.array([139, 92, 246], np.float32)

bold = ImageFont.truetype("/usr/share/fonts/truetype/google-fonts/Poppins-Bold.ttf", 270)
tagf = ImageFont.truetype("/usr/share/fonts/opentype/inter/InterDisplay-Medium.otf", 34)

def clamp(x, a=0.0, b=1.0): return max(a, min(b, x))
def ease(x): x = clamp(x); return 1 - (1 - x) ** 3
def ramp(t, a, b): return ease((t - a) / (b - a))

# --- wordmark layer (RGBA float) ---
re_w = bold.getbbox("Re")[2]; tv_w = bold.getbbox("TV")[2]; gap = 10
total = re_w + gap + tv_w
x0 = (W - total) // 2; ymid = H // 2 - 40
mask_re = Image.new("L", (W, H)); mask_tv = Image.new("L", (W, H))
ImageDraw.Draw(mask_re).text((x0, ymid), "Re", font=bold, fill=255, anchor="lm")
ImageDraw.Draw(mask_tv).text((x0 + re_w + gap, ymid), "TV", font=bold, fill=255, anchor="lm")
m_re = np.asarray(mask_re, np.float32) / 255; m_tv = np.asarray(mask_tv, np.float32) / 255
gx = np.clip((np.arange(W) - (x0 + re_w)) / max(tv_w, 1), 0, 1)[None, :, None]
grad = C1 * (1 - gx) + C2 * gx
word_rgb = np.ones((H, W, 3), np.float32) * 245 * m_re[..., None] + grad * m_tv[..., None]
word_a = np.clip(m_re + m_tv, 0, 1)
glow = np.asarray(Image.fromarray((m_tv * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(40)), np.float32) / 255
ys, ye = np.nonzero(word_a.max(1) > 0)[0][[0, -1]]

# tagline
tag = Image.new("L", (W, H)); td = ImageDraw.Draw(tag)
text = "U N L O C K   ·   C L E A N   ·   F A S T E R"
td.text((W // 2, ye + 90), text, font=tagf, fill=255, anchor="mm")
m_tag = np.asarray(tag, np.float32) / 255

# background vignette glow
yy, xx = np.mgrid[0:H, 0:W]
r = np.sqrt(((xx - W / 2) / (W * 0.45)) ** 2 + ((yy - ymid) / (H * 0.45)) ** 2)
bgglow = np.clip(1 - r, 0, 1)[..., None] ** 2

def line_layer(width, thick, y):
    img = Image.new("L", (W, H)); d = ImageDraw.Draw(img)
    d.rectangle([W / 2 - width / 2, y - thick / 2, W / 2 + width / 2, y + thick / 2], fill=255)
    core = np.asarray(img, np.float32) / 255
    halo = np.asarray(img.filter(ImageFilter.GaussianBlur(18)), np.float32) / 255
    return core, halo

def frame(i):
    t = i / FPS
    out = np.tile(BG, (H, W, 1))
    out += (C1 * 0.10 + C2 * 0.06) * bgglow * ramp(t, 0.8, 2.0)
    # CRT line grows, then splits open
    if t < 1.8:
        grow = ramp(t, 0.1, 0.9); open_ = ramp(t, 0.9, 1.5)
        fade = 1 - ramp(t, 1.3, 1.8)
        span = (ye - ys + 60) * open_
        for y in ([ymid] if open_ == 0 else [ymid - span / 2, ymid + span / 2]):
            core, halo = line_layer(1400 * grow, 4, y)
            col = C1 * 0.6 + np.array([255, 255, 255]) * 0.4
            out += (col * core[..., None] + C1 * halo[..., None] * 1.6) * fade
    # wordmark revealed inside opening window
    if t >= 0.9:
        open_ = ramp(t, 0.9, 1.5); span = (ye - ys + 60) * open_
        win = ((yy >= ymid - span / 2) & (yy <= ymid + span / 2)).astype(np.float32)
        a = word_a * win
        # light sweep
        s = ramp(t, 1.7, 3.0) * (W + 800) - 400
        band = np.exp(-(((xx + (yy - ymid) * 0.4) - s) / 70.0) ** 2) * (0 < ramp(t, 1.7, 3.0) < 1)
        rgb = word_rgb + 120 * band[..., None] * word_a[..., None]
        out = out * (1 - a[..., None]) + rgb * a[..., None]
        out += (C1 * 0.5 + C2 * 0.5) * glow[..., None] * 0.35 * ramp(t, 1.3, 2.1)
    # tagline
    ta = ramp(t, 2.0, 2.8)
    if ta > 0:
        out = out * (1 - m_tag[..., None] * ta) + np.array([156, 163, 175]) * m_tag[..., None] * ta
    # fade out
    out *= 1 - ramp(t, 4.4, 5.0) if t > 4.4 else 1
    return np.clip(out, 0, 255).astype(np.uint8)

if __name__ == "__main__":
    if len(sys.argv) > 2 and sys.argv[1] == "still":
        for s in sys.argv[2:]:
            Image.fromarray(frame(int(float(s) * FPS))).resize((640, 360)).save(f"still_{s}.jpg", quality=85)
        sys.exit()
    p = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24",
                          "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-", "-c:v", "libx264", "-preset", "veryfast",
                          "-crf", "20", "-profile:v", "main", "-pix_fmt", "yuv420p", "video_tmp.mp4"], stdin=subprocess.PIPE)
    for i in range(N):
        p.stdin.write(frame(i).tobytes())
    p.stdin.close(); p.wait()
