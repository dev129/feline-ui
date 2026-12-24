"""Generate Cat OS cursors (.cur/.ani) and synthesized meow sounds (.wav).
Run from repo root: python3 art/gen_cursors_sounds.py .   (Pillow + numpy)"""
import math, struct, sys, wave, pathlib
import numpy as np
from PIL import Image, ImageDraw

ROOT = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")
CUR = ROOT/"windows-theme/cursors"; SND = ROOT/"windows-theme/sounds"
CUR.mkdir(parents=True, exist_ok=True); SND.mkdir(parents=True, exist_ok=True)
INK = (42, 31, 38, 255); ORANGE = (242, 140, 56, 255); CREAM = (255, 244, 230, 255)
PINK = (255, 143, 171, 255); RED = (226, 64, 64, 255); MINT = (126, 214, 193, 255)
B = 256  # draw canvas, 1 unit = B/32

def canvas(): return Image.new("RGBA", (B, B), (0, 0, 0, 0))
def P(pts): return [(x*B/32, y*B/32) for x, y in pts]
def outline_poly(d, pts, fill, width=1.6):
    d.polygon(P(pts), fill=fill, outline=INK, width=int(width*B/32))
def paw(d, cx, cy, s, fill, outline=True):
    u = B/32
    def el(x, y, rx, ry):
        box = [(cx+x-rx)*u, (cy+y-ry)*u, (cx+x+rx)*u, (cy+y+ry)*u]
        if outline: d.ellipse([box[0]-u*.7, box[1]-u*.7, box[2]+u*.7, box[3]+u*.7], fill=INK)
        return box
    parts = [(0, .15*s, .42*s, .34*s)] + [(dx*s, dy*s, .15*s, .19*s) for dx, dy in ((-.5, -.25), (-.2, -.55), (.2, -.55), (.5, -.25))]
    boxes = [el(*p) for p in parts]
    for b in boxes: d.ellipse(b, fill=fill)
def yarn(d, cx, cy, r, angle):
    u = B/32
    d.ellipse([(cx-r-.8)*u, (cy-r-.8)*u, (cx+r+.8)*u, (cy+r+.8)*u], fill=INK)
    d.ellipse([(cx-r)*u, (cy-r)*u, (cx+r)*u, (cy+r)*u], fill=PINK)
    for k in range(3):
        a = angle + k*math.pi/3
        x0, y0 = cx + r*.9*math.cos(a), cy + r*.9*math.sin(a)
        x1, y1 = cx - r*.9*math.cos(a), cy - r*.9*math.sin(a)
        d.line([(x0*u, y0*u), (x1*u, y1*u)], fill=(200, 90, 120, 255), width=int(u*.9))
    tx, ty = cx + r*math.cos(angle+2.4), cy + r*math.sin(angle+2.4)
    d.line([(tx*u, ty*u), ((tx+3*math.cos(angle+3))*u, (ty+3*math.sin(angle+3))*u)], fill=INK, width=int(u))
ARROW = [(1, 1), (1, 23), (6.5, 18), (10.5, 27), (14, 25.5), (10, 17), (17, 17)]
def arrow(d, fill=ORANGE): outline_poly(d, ARROW, fill)
def dbl_arrow(d, angle):
    u = B/32; c = 16
    pts = [(-13, 0), (-7, -6), (-7, -2.5), (7, -2.5), (7, -6), (13, 0), (7, 6), (7, 2.5), (-7, 2.5), (-7, 6)]
    ca, sa = math.cos(angle), math.sin(angle)
    rp = [(c + x*ca - y*sa, c + x*sa + y*ca) for x, y in pts]
    outline_poly(d, rp, CREAM, 1.4); paw(d, 16, 16.6, 4, ORANGE)

def to_sizes(img, sizes=(32, 48, 64)):
    return [img.resize((s, s), Image.LANCZOS) for s in sizes]
def dib(im):
    w, h = im.size
    hdr = struct.pack("<IiiHHIIiiII", 40, w, h*2, 1, 32, 0, 0, 0, 0, 0, 0)
    px = np.array(im, dtype=np.uint8)[::-1]                       # bottom-up
    bgra = px[..., [2, 1, 0, 3]].tobytes()
    row = ((w + 31)//32)*4
    # AND mask: bit 1 = transparent (legacy apps ignore alpha), bottom-up like the colour data
    bits = (px[..., 3] < 128).astype(np.uint8)
    packed = np.packbits(bits, axis=1)
    padded = np.zeros((h, row), dtype=np.uint8); padded[:, :packed.shape[1]] = packed
    mask = padded.tobytes()
    return hdr + bgra + mask
def cur_bytes(img, hot):
    ims = to_sizes(img); n = len(ims)
    out = struct.pack("<HHH", 0, 2, n); off = 6 + 16*n; blobs = []
    for im in ims:
        s = im.size[0]; data = dib(im)
        hx, hy = round(hot[0]*s/32), round(hot[1]*s/32)
        out += struct.pack("<BBBBHHII", s % 256, s % 256, 0, 0, hx, hy, len(data), off)
        off += len(data); blobs.append(data)
    return out + b"".join(blobs)
def save_cur(name, img, hot): (CUR/f"{name}.cur").write_bytes(cur_bytes(img, hot))
def save_ani(name, frames, hot, jiffies=6):
    icons = [cur_bytes(f, hot) for f in frames]
    anih = struct.pack("<9I", 36, len(icons), len(icons), 0, 0, 0, 0, jiffies, 1)
    chunk = lambda cid, data: cid + struct.pack("<I", len(data)) + data + (b"\x00" if len(data) % 2 else b"")
    fram = b"fram" + b"".join(chunk(b"icon", ic) for ic in icons)
    body = b"ACON" + chunk(b"anih", anih) + chunk(b"LIST", fram)
    (CUR/f"{name}.ani").write_bytes(b"RIFF" + struct.pack("<I", len(body)) + body)

# --- static cursors ---
im = canvas(); d = ImageDraw.Draw(im); arrow(d); paw(d, 24, 26, 5, CREAM); save_cur("arrow", im, (1, 1))
im = canvas(); d = ImageDraw.Draw(im); outline_poly(d, [(16, 2), (24, 12), (19, 12), (19, 29), (13, 29), (13, 12), (8, 12)], ORANGE); save_cur("up", im, (16, 2))
im = canvas(); d = ImageDraw.Draw(im); u = B/32
for xy in ([(11, 3), (21, 3)], [(16, 3), (16, 29)], [(11, 29), (21, 29)]): d.line(P(xy), fill=INK, width=int(3.2*u))
for xy in ([(11, 3), (21, 3)], [(16, 3), (16, 29)], [(11, 29), (21, 29)]): d.line(P(xy), fill=CREAM, width=int(1.4*u))
d.polygon(P([(12, 3), (13, 0), (15, 3)]), fill=ORANGE); d.polygon(P([(17, 3), (19, 0), (20, 3)]), fill=ORANGE)
save_cur("text", im, (16, 16))
im = canvas(); d = ImageDraw.Draw(im); paw(d, 16, 18, 22, ORANGE); save_cur("link", im, (13, 4))
im = canvas(); d = ImageDraw.Draw(im); paw(d, 15, 17, 16, ORANGE)
d.ellipse(P([(3, 3), (29, 29)]), outline=RED, width=int(3*u)); d.line(P([(7.5, 24.5), (24.5, 7.5)]), fill=RED, width=int(3*u)); save_cur("unavailable", im, (16, 16))
im = canvas(); d = ImageDraw.Draw(im)
for xy in ([(16, 1), (16, 12)], [(16, 20), (16, 31)], [(1, 16), (12, 16)], [(20, 16), (31, 16)]):
    d.line(P(xy), fill=INK, width=int(2.6*u)); d.line(P(xy), fill=CREAM, width=int(1*u))
for y in (12, 20):
    d.line(P([(20, y), (30, y-3 if y == 12 else y+3)]), fill=INK, width=int(.8*u)); d.line(P([(12, y), (2, y-3 if y == 12 else y+3)]), fill=INK, width=int(.8*u))
d.ellipse(P([(14.5, 14.5), (17.5, 17.5)]), fill=PINK); save_cur("precision", im, (16, 16))
im = canvas(); d = ImageDraw.Draw(im); dbl_arrow(d, 0); dbl_arrow(d, math.pi/2); save_cur("move", im, (16, 16))
for name, ang in (("size-ew", 0), ("size-ns", math.pi/2), ("size-nwse", math.pi/4), ("size-nesw", -math.pi/4)):
    im = canvas(); d = ImageDraw.Draw(im); dbl_arrow(d, ang); save_cur(name, im, (16, 16))
im = canvas(); d = ImageDraw.Draw(im); arrow(d)
d.ellipse(P([(18, 15), (31, 28)]), fill=MINT, outline=INK, width=int(1.2*u)); d.text(((21.7)*u, 15.5*u), "?", fill=INK, font_size=int(10*u)); save_cur("help", im, (1, 1))
im = canvas(); d = ImageDraw.Draw(im)   # fish pen, nose at bottom-left
fish = [(2, 30), (6, 22), (14, 14), (20, 10), (24, 12), (22, 18), (14, 26), (6, 30)]
outline_poly(d, fish, (120, 180, 220, 255), 1.4); outline_poly(d, [(22, 11), (30, 2), (29, 9), (31, 11), (24, 14)], (120, 180, 220, 255), 1.2)
d.ellipse(P([(7.5, 24), (9.5, 26)]), fill=INK); save_cur("pen", im, (2, 30))
im = canvas(); d = ImageDraw.Draw(im); outline_poly(d, [(16, 2), (26, 14), (21, 14), (21, 22), (11, 22), (11, 14), (6, 14)], ORANGE); paw(d, 16, 27, 4, ORANGE); save_cur("person", im, (16, 2))
im = canvas(); d = ImageDraw.Draw(im); arrow(d); d.ellipse(P([(18, 16), (30, 28)]), fill=(255, 211, 110, 255), outline=INK, width=int(1.2*u)); save_cur("pin", im, (1, 1))
# --- animated ---
busy, work = [], []
for k in range(8):
    a = k*math.pi/4
    im = canvas(); d = ImageDraw.Draw(im); yarn(d, 16, 16, 9, a); busy.append(im)
    im = canvas(); d = ImageDraw.Draw(im); arrow(d); yarn(d, 24, 24, 5.5, a); work.append(im)
save_ani("busy", busy, (16, 16)); save_ani("working", work, (1, 1))
prev = Image.new("RGBA", (64*16, 64), (210, 210, 220, 255))
for i, f in enumerate(sorted(CUR.glob("*.cur"))):
    pass

# --- sounds: original synthesized cat voices ---
SR = 44100
def biquad_bp(x, f, q):
    w0 = 2*math.pi*f/SR; al = math.sin(w0)/(2*q)
    b0, b1, b2, a0, a1, a2 = al, 0, -al, 1+al, -2*math.cos(w0), 1-al
    y = np.zeros_like(x); x1 = x2 = y1 = y2 = 0.0
    for i, xi in enumerate(x):
        yi = (b0*xi + b1*x1 + b2*x2 - a1*y1 - a2*y2)/a0
        y[i] = yi; x2, x1, y2, y1 = x1, xi, y1, yi
    return y
def voice(dur, f0, form, amp, trill=0.0, noise=0.02):
    n = int(SR*dur); t = np.arange(n)/SR; u = t/dur
    f = np.interp(u, np.linspace(0, 1, len(f0)), f0)
    ph = 2*np.pi*np.cumsum(f)/SR
    src = sum(np.sin(k*ph)/k**1.1 for k in range(1, 14)) + noise*np.random.randn(n)
    out = np.zeros(n)
    blocks = 12
    for fi in range(3):
        seg = []
        for bi in range(blocks):
            s0, s1 = bi*n//blocks, (bi+1)*n//blocks
            fc = np.interp((s0+s1)/2/n, np.linspace(0, 1, len(form)), [fm[fi] for fm in form])
            seg.append(biquad_bp(src[s0:s1], fc, 6 + 2*fi))
        out += np.concatenate(seg) * (1.0, .6, .35)[fi]
    env = np.interp(u, np.linspace(0, 1, len(amp)), amp)
    if trill: env *= 0.6 + 0.4*np.sin(2*np.pi*trill*t)
    out *= env
    fade = int(.01*SR); out[:fade] *= np.linspace(0, 1, fade); out[-fade:] *= np.linspace(1, 0, fade)
    return out / (np.max(np.abs(out)) + 1e-9) * 0.8
def purr(dur):
    n = int(SR*dur); t = np.arange(n)/SR
    pulses = (0.5 + 0.5*np.sin(2*np.pi*26*t))**3 * (0.6 + 0.4*np.sin(2*np.pi*0.7*t))
    x = biquad_bp(np.random.randn(n), 180, 2.5) * pulses
    x[:2000] *= np.linspace(0, 1, 2000); x[-4000:] *= np.linspace(1, 0, 4000)
    return x/np.max(np.abs(x))*0.7
def save_wav(name, x):
    with wave.open(str(SND/f"{name}.wav"), "wb") as wv:
        wv.setnchannels(1); wv.setsampwidth(2); wv.setframerate(SR)
        wv.writeframes((np.clip(x, -1, 1)*32767).astype("<i2").tobytes())
np.random.seed(3)
I, E, A, O = (350, 2600, 3300), (550, 2000, 2900), (900, 1400, 2700), (500, 900, 2500)
# Feline UI v2: real recording now (SOUNDS-CREDITS.md): save_wav("meow", voice(.62, [520, 760, 820, 600, 430], [I, E, A, A, O], [0, .9, 1, .8, .5, 0]))
# Feline UI v2: real recording now (SOUNDS-CREDITS.md): save_wav("mew", voice(.28, [800, 1050, 900], [E, A, A], [0, 1, .7, 0]))
# Feline UI v2: real recording now (SOUNDS-CREDITS.md): save_wav("mrrp", voice(.42, [480, 620, 700], [O, E, A], [0, 1, 1, .6, 0], trill=28))
# Feline UI v2: real recording now (SOUNDS-CREDITS.md): save_wav("meow-alert", voice(.5, [700, 1100, 1150, 950], [I, E, A, A], [0, 1, 1, .9, 0]))
save_wav("meow-sad", voice(.7, [700, 640, 520, 380], [E, A, O, O], [0, 1, .9, .6, 0]))
save_wav("chirp", voice(.18, [900, 1300], [E, A], [0, 1, 0]))
# Feline UI v2: real recording now (SOUNDS-CREDITS.md): save_wav("purr", purr(1.6))
print("cursors:", len(list(CUR.iterdir())), "sounds:", len(list(SND.iterdir())))
