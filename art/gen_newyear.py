"""Feline UI New Year edition art: New Year morning (light) + New Year night (dark) wallpapers.
All shapes are original and drawn here (no outside images or fonts shipped).
Writes only the New Year files, so the hand-tuned Christmas wallpapers are left as they are.
Run from repo root:  python3 art/gen_newyear.py      Needs: pip install cairosvg pillow
"""
import io, math, random, sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
import cairosvg
from PIL import Image
from svgparts import head, sitting_cat, svg, INK, CREAM, ORANGE, PINK

ROOT = Path(__file__).resolve().parent.parent
WP = ROOT / "src/static/wallpapers"
LITE = ROOT / "src/static/feline-lite"
WT = ROOT / "windows-theme/images"
SITE = ROOT / "site/img"
CONFETTI = ("#FFD36E", "#FF6B9A", "#7ED6C1", "#A78BFA", "#5BC0EB", "#FFFFFF")

def png(svgtext, wdt, h):
    data = cairosvg.svg2png(bytestring=svgtext.encode(), output_width=wdt, output_height=h)
    return Image.open(io.BytesIO(data)).convert("RGB")

def grad(gid, *stops):
    n = len(stops) - 1
    s = "".join(f'<stop offset="{i/n:.2f}" stop-color="{c}"/>' for i, c in enumerate(stops))
    return f'<linearGradient id="{gid}" x1="0" y1="0" x2="0" y2="1">{s}</linearGradient>'

def page(body):
    # "slice" = fill the whole screen on any shape of monitor (no bars)
    return svg(1920, 1080, body).replace('viewBox="0 0 1920 1080"', 'viewBox="0 0 1920 1080" preserveAspectRatio="xMidYMid slice"', 1)

def party_hat(x, y, s, tilt=12, cols=("#5BC0EB", "#FFD36E", "#FF6B9A")):
    """Cone hat whose base centre sits at (x, y); s = head radius."""
    a, b, c = cols
    h, wb = s * 1.25, s * .62
    stripes = "".join(
        f'<polygon points="{x-wb*(1-t):.1f},{y-h*t:.1f} {x+wb*(1-t):.1f},{y-h*t:.1f} {x+wb*(1-t-.14):.1f},{y-h*(t+.14):.1f} {x-wb*(1-t-.14):.1f},{y-h*(t+.14):.1f}" fill="{b}"/>'
        for t in (.12, .48))
    return (f'<g transform="rotate({tilt} {x} {y})"><polygon points="{x-wb},{y} {x+wb},{y} {x},{y-h}" fill="{a}"/>{stripes}'
            f'<circle cx="{x}" cy="{y-h}" r="{s*.18:.1f}" fill="{c}"/>'
            f'<rect x="{x-wb*1.05:.1f}" y="{y-s*.06:.1f}" width="{wb*2.1:.1f}" height="{s*.16:.1f}" rx="{s*.08:.1f}" fill="{c}"/></g>')

def front_cat(x, y, h, fill, belly=CREAM, hat=None, tilt=12):
    """Sitting cat facing us; (x, y) bottom centre. hat = colours for a party hat."""
    s = h / 100
    o = (f'<path d="M{x+26*s},{y-6*s} C{x+60*s},{y} {x+66*s},{y-26*s} {x+52*s},{y-44*s}" fill="none" stroke="{fill}" stroke-width="{9*s}" stroke-linecap="round"/>'
         f'<ellipse cx="{x}" cy="{y-30*s}" rx="{30*s}" ry="{32*s}" fill="{fill}"/>'
         f'<ellipse cx="{x}" cy="{y-24*s}" rx="{15*s}" ry="{20*s}" fill="{belly}" opacity=".9"/>'
         f'<ellipse cx="{x-12*s}" cy="{y-2*s}" rx="{9*s}" ry="{5*s}" fill="{fill}"/><ellipse cx="{x+12*s}" cy="{y-2*s}" rx="{9*s}" ry="{5*s}" fill="{fill}"/>')
    o += head(x, y - 72 * s, 26 * s, fill)
    if hat:
        o += party_hat(x + 4 * s, y - 92 * s, 22 * s, tilt, hat)
    return o

def back_cat_hat(x, y, h, fill, cols):
    """Cat seen from behind (watching the sky) with a party hat."""
    s = h / 100
    return sitting_cat(x, y, h, fill, eyes=None) + party_hat(x + 2 * s, y - 86 * s, 24 * s, -10, cols)

def confetti(n, seed, ymax=1000):
    r = random.Random(seed); out = ""
    for i in range(n):
        x, y = r.randint(0, 1920), r.randint(-60, ymax)
        col = r.choice(CONFETTI); rot = r.randint(0, 180)
        if r.random() < .7:
            wdt, ht = r.choice((10, 12, 14)), r.choice((5, 6, 7))
            shape = f'<rect x="{x}" y="{y}" width="{wdt}" height="{ht}" rx="1.5" fill="{col}" transform="rotate({rot} {x+wdt/2} {y+ht/2})"/>'
        else:
            shape = f'<circle cx="{x}" cy="{y}" r="{r.choice((3, 4, 5))}" fill="{col}"/>'
        out += f'<g class="cf c{i%5}">{shape}</g>'
    return out

def stars(n, seed, ymax=620):
    r = random.Random(seed)
    return "".join(f'<circle class="star s{i%4}" cx="{r.randint(0,1920)}" cy="{r.randint(0,ymax)}" r="{r.choice((1.5,2,2.5))}" fill="#fff"/>' for i in range(n))

def firework(i, cx, cy, col, size, anim):
    rays = ""
    for k in range(20):
        a = k * math.pi / 10
        x1, y1 = cx + size * .22 * math.cos(a), cy + size * .22 * math.sin(a)
        x2, y2 = cx + size * math.cos(a), cy + size * math.sin(a)
        rays += f'<line x1="{x1:.0f}" y1="{y1:.0f}" x2="{x2:.0f}" y2="{y2:.0f}" stroke="{col}" stroke-width="5" stroke-linecap="round"/>'
        rays += f'<circle cx="{x2 + 14*math.cos(a):.0f}" cy="{y2 + 14*math.sin(a):.0f}" r="4" fill="{col}"/>'
    core = head(cx, cy + size * .05, size * .16, col, face=False)
    trail = f'<line class="trail t{i%3}" x1="{cx}" y1="1000" x2="{cx}" y2="{cy+40}" stroke="{col}" stroke-width="3" stroke-dasharray="6 18" opacity=".5"/>' if anim else ""
    return f'{trail}<g class="fw w{i%4}" style="transform-origin:{cx}px {cy}px">{rays}{core}</g>'

def banner(x, y, text, fill, ink, size=64):
    return (f'<text x="{x}" y="{y}" text-anchor="middle" font-family="Segoe UI, Arial, sans-serif" font-weight="700" font-size="{size}" '
            f'fill="{fill}" stroke="{ink}" stroke-width="2" paint-order="stroke" letter-spacing="2">{text}</text>')

def bunting(y, cols, n=26):
    out = f'<path d="M0 {y} Q960 {y+90} 1920 {y}" fill="none" stroke="#B9869E" stroke-width="3"/>'
    for i in range(n):
        t = (i + .5) / n; x = 1920 * t
        yy = y + 2 * 45 * (1 - (2 * t - 1) ** 2)
        out += f'<polygon points="{x-26:.0f},{yy:.0f} {x+26:.0f},{yy:.0f} {x:.0f},{yy+52:.0f}" fill="{cols[i % len(cols)]}"/>'
    return out

def balloon(i, x, y, col, s=1.0):
    return (f'<g class="bl b{i%3}"><path d="M{x} {y+70*s} q-18 {60*s} 6 {130*s} q16 {50*s} -4 {110*s}" fill="none" stroke="#9C8FA5" stroke-width="2"/>'
            f'<ellipse cx="{x}" cy="{y}" rx="{52*s}" ry="{64*s}" fill="{col}"/>'
            f'<ellipse cx="{x-18*s}" cy="{y-24*s}" rx="{10*s}" ry="{18*s}" fill="#fff" opacity=".45" transform="rotate(-25 {x-18*s} {y-24*s})"/>'
            f'<polygon points="{x-8*s},{y+70*s} {x+8*s},{y+70*s} {x},{y+60*s}" fill="{col}"/></g>')

# ---------- New Year morning (light) ----------
def ny_day(anim):
    b = f'<defs>{grad("sky", "#FFF3E4", "#FFE1EC", "#E7E0FF")}</defs><rect width="1920" height="1080" fill="url(#sky)"/>'
    b += '<circle cx="1640" cy="230" r="120" fill="#FFE7A8" opacity=".9"/><circle cx="1640" cy="230" r="170" fill="#FFE7A8" opacity=".25"/>'
    b += bunting(70, ("#FF6B9A", "#FFD36E", "#7ED6C1", "#A78BFA", "#5BC0EB"))
    for i, (x, y, col, s) in enumerate(((1300, 470, "#FF6B9A", 1.0), (1440, 410, "#5BC0EB", .9), (1570, 490, "#FFD36E", 1.05), (300, 470, "#A78BFA", .8))):
        b += balloon(i, x, y, col, s)
    b += banner(900, 330, "Happy New Year", "#FF6B9A", "#FFFFFF", 92)
    b += '<path d="M0 820 C520 760 1240 840 1920 790 V1080 H0 Z" fill="#FFD9C2"/><path d="M0 900 C640 860 1260 930 1920 880 V1080 H0 Z" fill="#FFC9B0"/>'
    # a little party table with a cake
    b += '<rect x="1300" y="800" width="360" height="22" rx="10" fill="#B9869E"/><rect x="1330" y="822" width="16" height="90" fill="#B9869E"/><rect x="1614" y="822" width="16" height="90" fill="#B9869E"/>'
    b += '<rect x="1420" y="730" width="130" height="70" rx="14" fill="#FFF4E6"/><rect x="1420" y="752" width="130" height="14" fill="#FF8FAB"/>'
    b += '<rect x="1480" y="700" width="8" height="30" fill="#7ED6C1"/><path class="flame" d="M1484 682 q8 10 0 18 q-8 -8 0 -18 Z" fill="#FFB000" style="transform-origin:1484px 700px"/>'
    b += front_cat(980, 900, 300, ORANGE, hat=("#5BC0EB", "#FFD36E", "#FF6B9A"))
    b += front_cat(660, 910, 220, "#F7F3EE", hat=("#FF6B9A", "#FFFFFF", "#FFD36E"), tilt=-14)
    b += confetti(110 if anim else 70, 31)
    return page(b)

# ---------- New Year night (dark) ----------
def ny_night(anim):
    b = f'<defs>{grad("sky", "#0A0D28", "#1C1A45", "#3A2459")}</defs><rect width="1920" height="1080" fill="url(#sky)"/>' + stars(70, 8, 640)
    for i, (cx, cy, col, size) in enumerate(((1200, 330, "#FFD36E", 150), (1600, 380, "#FF6B9A", 125), (760, 360, "#7ED6C1", 115), (1420, 560, "#A78BFA", 100), (420, 280, "#5BC0EB", 95))):
        b += firework(i, cx, cy, col, size, anim)
    b += banner(960, 140, "Happy New Year", "#FFD36E", "#0A0D28", 80)
    # rooftops and windows
    b += ('<path d="M0 860 L200 760 L380 860 V1080 H0 Z M330 900 H760 V760 H820 V900 H980 L1140 780 L1300 900 V1080 H330 Z '
          'M1250 900 L1480 790 L1720 900 V1080 H1250 Z M1680 880 H1920 V1080 H1680 Z" fill="#110E2A"/>')
    r = random.Random(4)
    for x in range(40, 1900, 70):
        for y in (930, 1000):
            if r.random() < .45:
                b += f'<rect x="{x}" y="{y}" width="26" height="34" rx="3" fill="#FFC86B" opacity="{r.choice((.55, .75, .9))}"/>'
    b += back_cat_hat(1140, 782, 160, "#110E2A", ("#FF6B9A", "#FFD36E", "#FFFFFF"))
    b += back_cat_hat(1040, 900, 120, "#110E2A", ("#5BC0EB", "#FFFFFF", "#FFD36E"))
    b += confetti(90 if anim else 50, 41, 760)
    return page(b)

CSS = """svg{width:100vw;height:100vh;display:block}
/* confetti: each piece falls, sways and spins; transform-only so it stays cheap (GPU) */
@keyframes fall{from{transform:translateY(-140px)}to{transform:translateY(1240px)}}
@keyframes sway{from{translate:-18px 0}to{translate:18px 0}}
@keyframes spin{from{rotate:0deg}to{rotate:360deg}}
.cf{animation-name:fall,sway;animation-timing-function:linear,ease-in-out;animation-iteration-count:infinite;animation-direction:normal,alternate;will-change:transform}
.cf>*{transform-box:fill-box;transform-origin:center;animation:spin 3s linear infinite}
.c0{animation-duration:15s,3.1s}.c1{animation-duration:19s,4s;animation-delay:-5s,-1s}.c2{animation-duration:12s,2.6s;animation-delay:-9s,-2s}.c3{animation-duration:17s,3.7s;animation-delay:-3s,-.4s}.c4{animation-duration:21s,4.4s;animation-delay:-12s,-3s}
.c1>*{animation-duration:4.2s}.c3>*{animation-duration:2.4s;animation-direction:reverse}
"""
CSS_DAY = CSS + """@keyframes bob{0%,100%{transform:translateY(0)}50%{transform:translateY(-22px)}}.bl{animation:bob 6s ease-in-out infinite}.b1{animation-delay:-2s}.b2{animation-delay:-4s}
@keyframes flick{0%,100%{transform:scale(1,1)}50%{transform:scale(.8,1.15)}}.flame{animation:flick .9s ease-in-out infinite}
@media (prefers-reduced-motion:reduce){.cf,.cf>*,.bl,.flame{animation:none}}
"""
CSS_NIGHT = CSS + """@keyframes pop{0%{transform:scale(.15);opacity:0}15%{opacity:1}70%{opacity:.9}100%{transform:scale(1.12);opacity:0}}
.fw{animation:pop 3.8s ease-out infinite}.w1{animation-delay:-1s}.w2{animation-delay:-2s}.w3{animation-delay:-2.9s}
@keyframes rise{0%{stroke-dashoffset:0;opacity:.6}100%{stroke-dashoffset:-240;opacity:0}}.trail{animation:rise 3.8s linear infinite}.t1{animation-delay:-1s}.t2{animation-delay:-2s}
@keyframes twinkle{0%,100%{opacity:1}50%{opacity:.25}}.star{animation:twinkle 4s ease-in-out infinite}.s1{animation-delay:1s}.s2{animation-delay:2s}.s3{animation-delay:3s}
@media (prefers-reduced-motion:reduce){.cf,.cf>*,.fw,.trail,.star{animation:none}}
"""

WALLS = [
    ("cat-newyear-day", "Feline UI: New Year morning", ny_day, CSS_DAY, "newyear-day.jpg"),
    ("cat-newyear-night", "Feline UI: New Year night", ny_night, CSS_NIGHT, "newyear-night.jpg"),
]
for wid, name, fn, css, lite in WALLS:
    d = WP / wid; d.mkdir(parents=True, exist_ok=True)
    (d / "bg.html").write_text(fn(True), encoding="utf-8")
    (d / "styles.css").write_text(css, encoding="utf-8")
    (d / "metadata.yml").write_text(
        f'id: "@catos/wallpaper-{wid[4:]}"\ntype: layered\nmetadata:\n  displayName: "{name}"\n  description: Original Feline UI wallpaper\nhtml: !include bg.html\ncss: !include styles.css\n', encoding="utf-8")
    still = fn(False)
    png(still, 384, 216).save(d / "thumb.jpg", quality=85)
    LITE.mkdir(parents=True, exist_ok=True); png(still, 2560, 1440).save(LITE / lite, quality=88)
    WT.mkdir(parents=True, exist_ok=True); png(still, 1920, 1080).save(WT / f"{wid}.jpg", quality=90)
    SITE.mkdir(parents=True, exist_ok=True); png(still, 640, 360).save(SITE / f"{wid}.jpg", quality=82)
    print(wid, "done")
