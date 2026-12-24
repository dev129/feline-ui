"""Feline UI v2 art: occasion + extra wallpapers, Explorer folder/drive icons, website images.
All shapes are original and drawn here. Run from repo root:  python3 art/gen_v2.py
Needs: pip install cairosvg pillow
"""
import io, math, random, sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
import cairosvg
from PIL import Image
from svgparts import head, paw, sitting_cat, svg, INK, CREAM, ORANGE, PEACH, PINK, NAVY, PURPLE

ROOT = Path(__file__).resolve().parent.parent
WP = ROOT / "src/static/wallpapers"
WT = ROOT / "windows-theme"
SITE = ROOT / "site/img"

def w(path, text):
    path.parent.mkdir(parents=True, exist_ok=True); path.write_text(text, encoding="utf-8")

def png(svgtext, wdt, h=None):
    data = cairosvg.svg2png(bytestring=svgtext.encode(), output_width=wdt, output_height=h or wdt)
    return Image.open(io.BytesIO(data)).convert("RGBA")

def ico(svgtext, path, sizes=(16, 24, 32, 48, 64, 128, 256)):
    path.parent.mkdir(parents=True, exist_ok=True)
    big = png(svgtext, 256)
    big.save(path, format="ICO", sizes=[(s, s) for s in sizes])

def grad(gid, top, bottom):
    return f'<linearGradient id="{gid}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{top}"/><stop offset="1" stop-color="{bottom}"/></linearGradient>'

def santa_hat(x, y, s, tilt=-18):
    """Hat sitting on a head whose top-centre is (x, y); s = head radius."""
    return (f'<g transform="rotate({tilt} {x} {y})"><path d="M{x-s*.9},{y+s*.1} Q{x-s*.2},{y-s*1.6} {x+s*1.0},{y-s*1.25} Q{x+s*.4},{y-s*.6} {x+s*.9},{y+s*.1} Z" fill="#D7263D"/>'
            f'<rect x="{x-s*1.0}" y="{y-s*.05}" width="{s*2.0}" height="{s*.38}" rx="{s*.19}" fill="#FFF"/>'
            f'<circle cx="{x+s*1.05}" cy="{y-s*1.25}" r="{s*.24}" fill="#FFF"/></g>')

def snowflakes(n, seed, cls="flake"):
    r = random.Random(seed); out = ""
    for i in range(n):
        x, y, rad = r.randint(0, 1920), r.randint(-80, 1000), r.choice((2, 3, 4, 5))
        out += f'<circle class="{cls} f{i%5}" cx="{x}" cy="{y}" r="{rad}" fill="#fff" opacity=".85"/>'
    return out

def tree(x, base, h, lights=True, seed=3):
    r = random.Random(seed)
    o = f'<rect x="{x-h*.05}" y="{base-h*.12}" width="{h*.1}" height="{h*.12}" fill="#6B4226"/>'
    for i, (wid, top) in enumerate(((.62, .55), (.5, .32), (.36, .12))):
        o += f'<polygon points="{x-h*wid/2},{base-h*.1-h*i*.2} {x+h*wid/2},{base-h*.1-h*i*.2} {x},{base-h*(top+.33)}" fill="#1F7A4D"/>'
    if lights:
        for i in range(22):
            t = r.random(); yy = base - h * (.15 + .7 * t); ww = h * .28 * (1 - t)
            col = r.choice(("#FFD36E", "#FF6B6B", "#7ED6C1", "#A78BFA", "#FFFFFF"))
            o += f'<circle class="bulb b{i%3}" cx="{x + r.uniform(-ww, ww):.1f}" cy="{yy:.1f}" r="{h*.012:.1f}" fill="{col}"/>'
    # star shaped like a cat head
    o += head(x, base - h * .93, h * .055, "#FFD36E", face=False)
    return o

def gift(x, y, s, col, rib):
    return (f'<rect x="{x}" y="{y}" width="{s}" height="{s*.8}" rx="{s*.06}" fill="{col}"/>'
            f'<rect x="{x+s*.44}" y="{y}" width="{s*.12}" height="{s*.8}" fill="{rib}"/><rect x="{x}" y="{y+s*.3}" width="{s}" height="{s*.12}" fill="{rib}"/>'
            f'<polygon points="{x+s*.5},{y} {x+s*.28},{y-s*.18} {x+s*.3},{y+s*.02}" fill="{rib}"/><polygon points="{x+s*.5},{y} {x+s*.72},{y-s*.18} {x+s*.7},{y+s*.02}" fill="{rib}"/>')

def front_cat(x, y, h, fill, eye="#7BC96F", belly=CREAM, hat=False):
    """Sitting cat facing us; (x, y) bottom centre."""
    s = h / 100
    o = (f'<path d="M{x+26*s},{y-6*s} C{x+60*s},{y} {x+66*s},{y-26*s} {x+52*s},{y-44*s}" fill="none" stroke="{fill}" stroke-width="{9*s}" stroke-linecap="round"/>'
         f'<ellipse cx="{x}" cy="{y-30*s}" rx="{30*s}" ry="{32*s}" fill="{fill}"/>'
         f'<ellipse cx="{x}" cy="{y-24*s}" rx="{15*s}" ry="{20*s}" fill="{belly}" opacity=".9"/>'
         f'<ellipse cx="{x-12*s}" cy="{y-2*s}" rx="{9*s}" ry="{5*s}" fill="{fill}"/><ellipse cx="{x+12*s}" cy="{y-2*s}" rx="{9*s}" ry="{5*s}" fill="{fill}"/>')
    o += head(x, y - 72 * s, 26 * s, fill)
    if hat:
        o += santa_hat(x, y - 92 * s, 22 * s)
    return o

def resource(wid, name, desc, body_fn, css):
    d = WP / wid
    w(d / "bg.html", body_fn(True)); w(d / "styles.css", css)
    w(d / "metadata.yml", f'id: "@catos/wallpaper-{wid[4:]}"\ntype: layered\nmetadata:\n  displayName: "{name}"\n  description: {desc}\nhtml: !include bg.html\ncss: !include styles.css\n')
    (WT / "images").mkdir(parents=True, exist_ok=True)
    png(body_fn(False), 1920, 1080).convert("RGB").save(WT / f"images/{wid}.jpg", quality=90)

BASE_CSS = "svg{width:100vw;height:100vh;display:block}\n"
SNOW_CSS = BASE_CSS + ("@keyframes fall{from{transform:translateY(-120px)}to{transform:translateY(1200px)}}\n"
                       ".flake{animation:fall 14s linear infinite}.f1{animation-duration:18s;animation-delay:-4s}.f2{animation-duration:11s;animation-delay:-8s}"
                       ".f3{animation-duration:16s;animation-delay:-2s}.f4{animation-duration:20s;animation-delay:-11s}\n"
                       "@keyframes glow{0%,100%{opacity:1}50%{opacity:.35}}.bulb{animation:glow 2.4s ease-in-out infinite}.b1{animation-delay:.8s}.b2{animation-delay:1.6s}\n")
TWINKLE_CSS = BASE_CSS + ("@keyframes twinkle{0%,100%{opacity:1}50%{opacity:.25}}.star{animation:twinkle 4s ease-in-out infinite}"
                          ".s1{animation-delay:1s}.s2{animation-delay:2s}.s3{animation-delay:3s}\n")

def stars(n, seed, ymax=620):
    r = random.Random(seed)
    return "".join(f'<circle class="star s{i%4}" cx="{r.randint(0,1920)}" cy="{r.randint(0,ymax)}" r="{r.choice((1.5,2,2.5))}" fill="#fff"/>' for i in range(n))

# ---------- Christmas day (light) ----------
def xmas_day(anim):
    b = f'<defs>{grad("sky", "#EAF4FF", "#CFE3F7")}</defs><rect width="1920" height="1080" fill="url(#sky)"/>'
    b += '<path d="M0 780 C500 700 1100 760 1920 720 V1080 H0 Z" fill="#FFFFFF"/><path d="M0 880 C600 830 1200 900 1920 850 V1080 H0 Z" fill="#F2F7FC"/>'
    b += tree(1420, 860, 520)
    b += gift(1250, 800, 90, "#D7263D", "#FFD36E") + gift(1530, 790, 110, "#2E8B57", "#FFFFFF") + gift(1650, 820, 70, "#5B6CFF", "#FFD36E")
    b += front_cat(980, 880, 300, ORANGE, hat=True)
    b += front_cat(640, 900, 220, "#F7F3EE", eye="#6FB7E8")
    for i in range(6):
        b += f'<g opacity=".25" transform="rotate(-15 {220+i*90} {990-i*10})">{paw(220+i*90, 990-i*10, 30, "#9DB4CC")}</g>'
    b += snowflakes(120 if anim else 70, 11)
    return svg(1920, 1080, b)

# ---------- Christmas night (dark) ----------
def xmas_night(anim):
    b = f'<defs>{grad("sky", "#0F1630", "#2A2350")}</defs><rect width="1920" height="1080" fill="url(#sky)"/>' + stars(70, 5, 500)
    b += '<circle cx="320" cy="210" r="90" fill="#FFF4D6"/>'
    # cosy window with cats inside
    b += '<rect x="520" y="300" width="880" height="560" rx="24" fill="#3B2A22"/><rect x="560" y="340" width="800" height="480" rx="14" fill="#FFB86B"/>'
    b += '<rect x="560" y="340" width="800" height="480" rx="14" fill="#FFD9A0" opacity=".5"/>'
    b += tree(1180, 820, 380)
    b += front_cat(820, 820, 240, "#35303B", hat=True)
    b += '<rect x="950" y="340" width="12" height="480" fill="#3B2A22"/><rect x="560" y="572" width="800" height="12" fill="#3B2A22"/>'
    b += '<path d="M500 860 H1420 V900 H500 Z" fill="#F5F5F5"/>'
    b += '<path d="M0 920 C500 880 1300 940 1920 900 V1080 H0 Z" fill="#DDE6F2"/>'
    b += snowflakes(120 if anim else 70, 12)
    return svg(1920, 1080, b)

# ---------- New Year fireworks (dark) ----------
def newyear(anim):
    r = random.Random(21)
    b = f'<defs>{grad("sky", "#0B0F2A", "#25204A")}</defs><rect width="1920" height="1080" fill="url(#sky)"/>' + stars(60, 8, 700)
    for i, (cx, cy, col) in enumerate(((420, 300, "#FFD36E"), (980, 220, "#FF6B9A"), (1500, 330, "#7ED6C1"), (1260, 520, "#A78BFA"))):
        rays = "".join(f'<line x1="{cx}" y1="{cy}" x2="{cx+140*math.cos(a):.0f}" y2="{cy+140*math.sin(a):.0f}" stroke="{col}" stroke-width="5" stroke-linecap="round" stroke-dasharray="10 14"/>' for a in [k*math.pi/9 for k in range(18)])
        b += f'<g class="fw w{i%3}" style="transform-origin:{cx}px {cy}px">{rays}{head(cx, cy, 22, col, face=False)}</g>'
    b += '<path d="M0 860 L200 760 L380 860 V1080 H0 Z M330 900 H760 V760 H820 V900 H980 L1140 780 L1300 900 V1080 H330 Z M1250 900 L1480 790 L1720 900 V1080 H1250 Z M1680 880 H1920 V1080 H1680 Z" fill="#100D24"/>'
    b += sitting_cat(1140, 782, 160, "#100D24", eyes="#FFD36E") + sitting_cat(1060, 900, 120, "#100D24", eyes="#FFD36E")
    return svg(1920, 1080, b)
NY_CSS = TWINKLE_CSS + "@keyframes pop{0%{transform:scale(.2);opacity:0}20%{opacity:1}100%{transform:scale(1.1);opacity:0}}.fw{animation:pop 3.6s ease-out infinite}.w1{animation-delay:1.2s}.w2{animation-delay:2.4s}\n"

# ---------- Diwali (dark) ----------
def diya(x, y, s):
    return (f'<path d="M{x-s},{y} Q{x},{y+s*.9} {x+s},{y} Z" fill="#C9651E"/><path d="M{x-s*.8},{y} Q{x},{y+s*.55} {x+s*.8},{y} Z" fill="#E8913A"/>'
            f'<path class="flame" d="M{x},{y-s*1.1} Q{x+s*.35},{y-s*.4} {x},{y-s*.05} Q{x-s*.35},{y-s*.4} {x},{y-s*1.1} Z" fill="#FFD36E" style="transform-origin:{x}px {y}px"/>')
def diwali(anim):
    b = f'<defs>{grad("sky", "#1A1036", "#4A1F4F")}</defs><rect width="1920" height="1080" fill="url(#sky)"/>' + stars(50, 9, 500)
    # rangoli shaped like a paw flower
    cx, cy = 960, 930
    for i, col in enumerate(("#FF6B9A", "#FFD36E", "#7ED6C1", "#A78BFA")):
        rr = 150 - i * 32
        b += "".join(f'<ellipse cx="{cx+rr*math.cos(a):.0f}" cy="{cy+rr*.35*math.sin(a):.0f}" rx="{rr*.32:.0f}" ry="{rr*.14:.0f}" fill="{col}"/>' for a in [k*math.pi/4 for k in range(8)])
    b += f'<g transform="translate({cx} {cy}) scale(1 .4) translate({-cx} {-cy})">{paw(cx, cy, 120, "#FFF4E6")}</g>'
    b += '<rect x="0" y="780" width="1920" height="300" fill="#2A1638" opacity=".6"/>'
    for i in range(9):
        b += diya(200 + i * 190, 800 + (i % 2) * 20, 26)
    b += front_cat(520, 820, 230, "#C8A27A")
    b += front_cat(1420, 820, 230, "#35303B", eye="#F2C14E")
    for i in range(14):
        b += f'<circle class="star s{i%4}" cx="{140+i*130}" cy="{120+(i%3)*30}" r="8" fill="#FFD36E"/>'
    b += '<path d="M120 130 Q960 260 1800 130" fill="none" stroke="#FFD36E" stroke-width="3" opacity=".6"/>'
    return svg(1920, 1080, b)
DIWALI_CSS = TWINKLE_CSS + "@keyframes flick{0%,100%{transform:scale(1,1)}50%{transform:scale(.85,1.12)}}.flame{animation:flick .9s ease-in-out infinite}\n"

# ---------- Holi (light) ----------
def holi(anim):
    r = random.Random(31)
    b = f'<defs>{grad("sky", "#FFF7EC", "#FFE3F1")}</defs><rect width="1920" height="1080" fill="url(#sky)"/>'
    for i in range(26):
        col = r.choice(("#FF6B9A", "#FFD36E", "#7ED6C1", "#A78BFA", "#5BC0EB", "#9BE564"))
        b += f'<circle class="puff p{i%3}" cx="{r.randint(0,1920)}" cy="{r.randint(0,700)}" r="{r.randint(60,190)}" fill="{col}" opacity=".35"/>'
    b += '<path d="M0 820 C600 760 1300 840 1920 790 V1080 H0 Z" fill="#FFE9C7"/>'
    b += front_cat(720, 900, 260, "#F7F3EE", eye="#6FB7E8")
    b += '<circle cx="680" cy="700" r="30" fill="#FF6B9A" opacity=".8"/><circle cx="760" cy="760" r="22" fill="#5BC0EB" opacity=".8"/>'
    b += front_cat(1200, 900, 230, ORANGE)
    b += '<circle cx="1230" cy="730" r="26" fill="#9BE564" opacity=".8"/><circle cx="1150" cy="780" r="20" fill="#A78BFA" opacity=".8"/>'
    return svg(1920, 1080, b)
HOLI_CSS = BASE_CSS + "@keyframes drift{0%,100%{transform:translate(0,0)}50%{transform:translate(30px,-20px)}}.puff{animation:drift 9s ease-in-out infinite}.p1{animation-delay:-3s}.p2{animation-delay:-6s}\n"

# ---------- International Cat Day (light) ----------
def catday(anim):
    b = f'<defs>{grad("sky", "#E8F7F2", "#BFE9DC")}</defs><rect width="1920" height="1080" fill="url(#sky)"/>'
    for i, col in enumerate(("#FF6B9A", "#FFD36E", "#7ED6C1", "#A78BFA", "#5BC0EB")):
        b += f'<path d="M{-50+i*30} {120+i*28} Q960 {330+i*28} {1970-i*30} {120+i*28}" fill="none" stroke="{col}" stroke-width="10" opacity=".55"/>'
    b += '<path d="M0 800 C500 740 1300 820 1920 770 V1080 H0 Z" fill="#9AD8C3"/>'
    cats = [(380, ORANGE), (700, "#35303B"), (1010, "#F7F3EE"), (1320, "#9C96A6"), (1610, "#C8A27A")]
    for x, col in cats:
        b += front_cat(x, 900, 200, col)
    b += f'<g transform="translate(960 300)">{head(0, 0, 60, "#FFD36E", face=False)}</g>'
    b += '<polygon points="900,250 930,200 960,240 990,200 1020,250" fill="#FFB000"/>'
    return svg(1920, 1080, b)

# ---------- Rainy window (dark-ish, everyday) ----------
def rainy(anim):
    r = random.Random(41)
    b = f'<defs>{grad("sky", "#3A4A63", "#25324A")}</defs><rect width="1920" height="1080" fill="url(#sky)"/>'
    for i in range(140):
        x, y = r.randint(0, 1920), r.randint(-200, 1000)
        b += f'<line class="drop d{i%3}" x1="{x}" y1="{y}" x2="{x-6}" y2="{y+34}" stroke="#AFC4E0" stroke-width="2" opacity=".55"/>'
    b += '<rect x="0" y="0" width="1920" height="1080" fill="none" stroke="#1B2333" stroke-width="80"/><rect x="940" y="0" width="40" height="1080" fill="#1B2333"/>'
    b += '<rect x="0" y="860" width="1920" height="220" fill="#5A4636"/><rect x="0" y="850" width="1920" height="22" fill="#6E5642"/>'
    b += front_cat(1400, 862, 260, "#9C96A6", eye="#8BC34A")
    b += '<ellipse cx="560" cy="840" rx="110" ry="36" fill="#E8913A"/><ellipse cx="560" cy="826" rx="96" ry="28" fill="#F28C38"/>'  # cushion
    b += '<path d="M500 760 q20 -30 40 0 q20 -30 40 0" fill="none" stroke="#C9C9C9" stroke-width="6" opacity=".6"/>'  # tea steam
    b += '<rect x="510" y="770" width="80" height="60" rx="10" fill="#FFF4E6"/>'
    return svg(1920, 1080, b)
RAIN_CSS = BASE_CSS + "@keyframes rain{from{transform:translateY(-200px)}to{transform:translateY(1200px)}}.drop{animation:rain 1.6s linear infinite}.d1{animation-delay:-.5s;animation-duration:1.9s}.d2{animation-delay:-1s;animation-duration:1.3s}\n"

# ---------- Rooftop sunset (light-ish, everyday) ----------
def sunset(anim):
    b = f'<defs>{grad("sky", "#FFB38A", "#FF7A85")}</defs><rect width="1920" height="1080" fill="url(#sky)"/>'
    b += '<circle cx="960" cy="720" r="210" fill="#FFE29A"/>'
    b += '<path d="M0 760 H260 V600 H420 V760 H520 V540 H700 V760 H1200 V620 H1380 V760 H1500 V560 H1660 V760 H1920 V1080 H0 Z" fill="#7A3E5C"/>'
    b += '<rect x="0" y="880" width="1920" height="200" fill="#4E2440"/>'
    b += sitting_cat(820, 882, 200, "#2E1630", tail_anim=3.5 if anim else None) + sitting_cat(1000, 882, 170, "#2E1630", tail_anim=4.2 if anim else None)
    b += head(910, 820, 16, "#FF6B9A", face=False)  # heart-ish between them
    return svg(1920, 1080, b)

WALLS = [
    ("cat-christmas-day", "Feline UI: Christmas morning", xmas_day, SNOW_CSS),
    ("cat-christmas-night", "Feline UI: Christmas night", xmas_night, SNOW_CSS + TWINKLE_CSS[len(BASE_CSS):]),
    # ("cat-newyear", "Feline UI: New Year fireworks", newyear, NY_CSS),  # off: Christmas only for now
    # ("cat-diwali", "Feline UI: Diwali lights", diwali, DIWALI_CSS),  # off: Christmas only for now
    # ("cat-holi", "Feline UI: Holi colours", holi, HOLI_CSS),  # off: Christmas only for now
    # ("cat-catday", "Feline UI: Cat Day parade", catday, BASE_CSS),  # off: Christmas only for now
    ("cat-rainy", "Feline UI: Rainy window", rainy, RAIN_CSS),
    ("cat-sunset", "Feline UI: Rooftop sunset", sunset, BASE_CSS),
]
for wid, name, fn, css in WALLS:
    resource(wid, name, "Original Feline UI wallpaper", fn, css)

# ---------- Explorer icons ----------
EX = WT / "icons/explorer"
def folder(open_=False, badge=None, col="#F2B544", dark="#D99A2B"):
    b = (f'<path d="M40 120 Q40 96 64 96 H200 L236 132 H448 Q472 132 472 156 V400 Q472 424 448 424 H64 Q40 424 40 400 Z" fill="{dark}"/>'
         # cat ears on the folder tab
         f'<polygon points="70,100 86,52 122,96" fill="{dark}"/><polygon points="174,96 206,52 214,104" fill="{dark}"/>'
         f'<polygon points="84,96 92,70 110,94" fill="{PINK}"/><polygon points="184,94 202,70 204,98" fill="{PINK}"/>')
    if open_:
        b += f'<path d="M78 196 Q84 172 108 172 H478 Q500 172 494 196 L456 404 Q452 424 430 424 H60 Q40 424 44 404 Z" fill="{col}"/>'
    else:
        b += f'<path d="M40 176 Q40 152 64 152 H448 Q472 152 472 176 V400 Q472 424 448 424 H64 Q40 424 40 400 Z" fill="{col}"/>'
    # little face on the folder
    b += f'<ellipse cx="216" cy="300" rx="14" ry="18" fill="{INK}"/><ellipse cx="296" cy="300" rx="14" ry="18" fill="{INK}"/>'
    b += f'<polygon points="246,330 266,330 256,342" fill="{PINK}"/><path d="M256 342 q-12 14 -24 2 M256 342 q12 14 24 2" fill="none" stroke="{INK}" stroke-width="5" stroke-linecap="round"/>'
    if badge:
        b += f'<circle cx="400" cy="380" r="74" fill="#FFF4E6" stroke="{INK}" stroke-width="8"/>' + badge
    return svg(512, 512, b)
badges = {
    "desktop": f'<rect x="352" y="350" width="96" height="62" rx="8" fill="{INK}"/><rect x="362" y="358" width="76" height="44" rx="4" fill="#7ED6C1"/><rect x="390" y="412" width="20" height="14" fill="{INK}"/>',
    "documents": f'<rect x="364" y="334" width="72" height="92" rx="8" fill="#fff" stroke="{INK}" stroke-width="6"/><line x1="378" y1="360" x2="422" y2="360" stroke="{INK}" stroke-width="6"/><line x1="378" y1="380" x2="422" y2="380" stroke="{INK}" stroke-width="6"/><line x1="378" y1="400" x2="410" y2="400" stroke="{INK}" stroke-width="6"/>',
    "downloads": f'<path d="M400 330 V404 M370 378 L400 408 L430 378" fill="none" stroke="{INK}" stroke-width="12" stroke-linecap="round" stroke-linejoin="round"/>' + paw(400, 424, 18, INK),
    "pictures": f'<rect x="350" y="346" width="100" height="72" rx="8" fill="#5BC0EB"/><path d="M350 418 L384 380 L410 404 L426 390 L450 418 Z" fill="#2E8B57"/><circle cx="430" cy="364" r="9" fill="#FFD36E"/>',
    "music": f'<path d="M386 410 V346 L434 336 V398" fill="none" stroke="{INK}" stroke-width="10"/><ellipse cx="376" cy="412" rx="14" ry="11" fill="{INK}"/><ellipse cx="424" cy="400" rx="14" ry="11" fill="{INK}"/>',
    "videos": f'<rect x="350" y="350" width="100" height="66" rx="10" fill="{INK}"/><polygon points="388,364 388,402 420,383" fill="#FFD36E"/>',
}
ico(folder(), EX / "folder.ico")
ico(folder(True), EX / "folder-open.ico")
for k, bd in badges.items():
    ico(folder(badge=bd), EX / f"folder-{k}.ico")
drive = (f'<rect x="56" y="200" width="400" height="180" rx="34" fill="#9C96A6"/><rect x="56" y="200" width="400" height="120" rx="34" fill="#C8C3D1"/>'
         f'<circle cx="400" cy="336" r="14" fill="#7BC96F"/>' + head(180, 300, 62, ORANGE) + f'<rect x="268" y="326" width="96" height="16" rx="8" fill="#6C6676"/>')
ico(svg(512, 512, drive), EX / "drive.ico")

# ---------- website images ----------
SITE.mkdir(parents=True, exist_ok=True)
for wid, name, fn, css in WALLS:
    png(fn(False), 640, 360).convert("RGB").save(SITE / f"{wid}.jpg", quality=82)
for wid in ("cat-day", "cat-night"):
    src = WT / f"images/{wid}.jpg"
    if src.exists():
        Image.open(src).resize((640, 360)).save(SITE / f"{wid}.jpg", quality=82)
png(svg(512, 512, head(256, 290, 190, ORANGE)), 256).save(SITE / "logo.png")
png(svg(512, 512, head(256, 290, 190, ORANGE)), 64).save(SITE / "favicon.png")
for k in ("folder", "folder-documents", "folder-downloads", "folder-pictures", "drive"):
    Image.open(EX / f"{k}.ico").convert("RGBA").resize((128, 128)).save(SITE / f"{k}.png")
print("v2 wallpapers, explorer icons, site images: done")
