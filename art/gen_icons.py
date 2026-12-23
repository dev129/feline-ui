"""Generate Cat OS icons, app/setup icons, wallpapers and Windows images.
Run from repo root:  python3 art/gen_icons.py
Needs: cairosvg, Pillow."""
import io, os, sys, random, pathlib
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import cairosvg
from PIL import Image
from svgparts import *

ROOT = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")
ICONS = ROOT / "src/static/icons"
WT = ROOT / "windows-theme"
def w(path, text):
    path.parent.mkdir(parents=True, exist_ok=True); path.write_text(text, encoding="utf-8")
def png(svgtext, size, h=None):
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svgtext.encode(), output_width=size, output_height=h or size))).convert("RGBA")
def ico(svgtext, path, sizes=(16, 24, 32, 48, 64, 128, 256)):
    path.parent.mkdir(parents=True, exist_ok=True)
    big = png(svgtext, 256)
    big.save(path, format="ICO", sizes=[(s, s) for s in sizes])

# ---------- system icon pack (bundled, used by dock/start) ----------
w(ICONS/"start_menu.svg", svg(512, 512, head(256, 290, 190, ORANGE, ink=INK)))
w(ICONS/"start_menu_dark.svg", svg(512, 512, head(256, 290, 190, PEACH, ink=INK)))
w(ICONS/"start_menu_mask.svg", svg(512, 512, head(256, 290, 190, "#000", face=False)))
folder = ('<path d="M0 220 H460 L460 95 l-95 -95 H95 c-47 0 -95 38 -95 95" fill="#E8956B"/>'
          '<polygon points="560,130 600,30 660,110" fill="#F2A877" stroke="#F2A877" stroke-width="20" stroke-linejoin="round"/>'
          '<polygon points="840,130 800,30 740,110" fill="#F2A877" stroke="#F2A877" stroke-width="20" stroke-linejoin="round"/>'
          '<rect y="95" rx="13%" width="100%" height="705" fill="#FFB38A"/>' + paw(470, 470, 170, "#F28C38"))
w(ICONS/"folder.svg", svg(940, 800, folder))
def monitor(bg, frame, catfill):
    return (f'<rect x="40" y="70" width="432" height="300" rx="34" fill="{frame}"/>'
            f'<rect x="68" y="98" width="376" height="244" rx="16" fill="{bg}"/>'
            f'<rect x="226" y="370" width="60" height="58" fill="{frame}"/><rect x="156" y="420" width="200" height="30" rx="15" fill="{frame}"/>'
            f'<ellipse cx="256" cy="275" rx="105" ry="48" fill="{catfill}"/>' + head(200, 245, 52, catfill, eyes="closed") +
            f'<text x="330" y="190" font-family="DejaVu Sans, Segoe UI, sans-serif" font-weight="bold" font-size="46" fill="{frame}">z z</text>')
w(ICONS/"desktop_light.svg", svg(512, 512, monitor("#FFE8D6", INK, ORANGE)))
w(ICONS/"desktop_dark.svg", svg(512, 512, monitor(PURPLE, CREAM, PEACH)))
def box(dark, full):
    side, top, line = ("#C98B5B", "#A86E43", CREAM) if dark else ("#D9A066", "#B8814C", INK)
    b = ""
    if full:
        b += head(256, 190, 120, ORANGE if not dark else PEACH)
    b += (f'<polygon points="70,180 256,230 442,180 442,440 256,490 70,440" fill="{side}"/>'
          f'<polygon points="70,180 256,230 256,490 70,440" fill="{top}" opacity=".55"/>'
          f'<polygon points="70,180 20,250 206,300 256,230" fill="{side}"/><polygon points="442,180 492,250 306,300 256,230" fill="{side}"/>'
          f'<g opacity=".8">{paw(350, 360, 60, line)}</g>')
    return svg(512, 512, b)
w(ICONS/"trash_bin_empty_light.svg", box(False, False)); w(ICONS/"trash_bin_empty_dark.svg", box(True, False))
w(ICONS/"trash_bin_full_light.svg", box(False, True)); w(ICONS/"trash_bin_full_dark.svg", box(True, True))
w(ICONS/"missing.svg", svg(512, 512, head(256, 300, 180, GREY) +
  '<text x="256" y="150" text-anchor="middle" font-family="DejaVu Sans, Segoe UI, sans-serif" font-weight="bold" font-size="150" fill="#2A1F26">?</text>'))
w(ICONS/"url.svg", svg(512, 512, paw(256, 280, 300, ORANGE)))
mt = ('<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFB38A"/><stop offset="1" stop-color="#F28C38"/></linearGradient></defs>'
      '<rect width="512" height="512" rx="90" fill="url(#g)"/>' + head(256, 300, 150, CREAM) +
      '<path d="M100 300 C100 120 412 120 412 300" fill="none" stroke="#2A1F26" stroke-width="26"/>'
      '<rect x="72" y="270" width="60" height="110" rx="26" fill="#2A1F26"/><rect x="380" y="270" width="60" height="110" rx="26" fill="#2A1F26"/>')
w(ICONS/"music_thumbnail.svg", svg(512, 512, mt))
w(ICONS/"music_thumbnail_mask.svg", svg(512, 512, '<rect width="512" height="512" rx="90" fill="#000"/>'))

# ---------- app + setup icons ----------
app = ('<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFB38A"/><stop offset="1" stop-color="#F28C38"/></linearGradient></defs>'
       '<rect x="16" y="16" width="480" height="480" rx="110" fill="url(#g)"/>' + head(256, 300, 165, CREAM))
app_svg = svg(512, 512, app)
w(ICONS/"app/icon.svg", app_svg)
for name, size in {"16x16": 16, "24x24": 24, "32x32": 32, "48x48": 48, "64x64": 64, "128x128": 128, "128x128@2x": 256, "256x256": 256, "512x512": 512}.items():
    png(app_svg, size).save(ICONS/f"app/{name}.png")
ico(app_svg, ICONS/"app/icon.ico")
inst = svg(512, 512, app + '<circle cx="400" cy="400" r="90" fill="#7ED6C1" stroke="#fff" stroke-width="14"/><path d="M400 350 V440 M365 408 L400 443 L435 408" fill="none" stroke="#2A1F26" stroke-width="22" stroke-linecap="round" stroke-linejoin="round"/>')
unin = svg(512, 512, '<rect x="16" y="16" width="480" height="480" rx="110" fill="#8E8A99"/>' + head(256, 300, 165, CREAM, eyes="sad"))
w(ICONS/"setup/installer.svg", inst); w(ICONS/"setup/uninstaller.svg", unin)
ico(inst, ICONS/"setup/installer.ico"); ico(unin, ICONS/"setup/uninstaller.ico")
banner = svg(164, 314, '<defs><linearGradient id="n" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#1E1B3A"/><stop offset="1" stop-color="#3B2F63"/></linearGradient></defs>'
    '<rect width="164" height="314" fill="url(#n)"/><circle cx="112" cy="70" r="30" fill="#FFF4D6"/>'
    + "".join(f'<circle cx="{x}" cy="{y}" r="1.4" fill="#fff"/>' for x, y in ((20,30),(50,60),(140,130),(30,120),(80,20),(150,20),(60,160)))
    + '<rect x="0" y="250" width="164" height="64" fill="#15122B"/>' + sitting_cat(82, 252, 90, "#15122B", eyes=None)
    + '<text x="82" y="296" text-anchor="middle" font-family="DejaVu Sans, Segoe UI, sans-serif" font-weight="bold" font-size="22" fill="#FFB38A">Cat OS</text>')
png(banner, 164, 314).convert("RGB").save(ICONS/"setup/banner.bmp"); png(banner, 164, 314).save(ICONS/"setup/banner.png")

# ---------- wallpapers ----------
random.seed(7)
def day(animated):
    b = ('<defs><linearGradient id="sky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFE8D6"/><stop offset="1" stop-color="#FFC8A2"/></linearGradient></defs>'
         '<rect width="1920" height="1080" fill="url(#sky)"/><circle cx="1480" cy="260" r="130" fill="#FFD36E"/>')
    for cx, cy, r in ((380, 220, 70), (900, 160, 50)):   # cat-ear clouds
        b += f'<g fill="#fff" opacity=".9"><ellipse cx="{cx}" cy="{cy}" rx="{r*2}" ry="{r}"/><circle cx="{cx-r*.8}" cy="{cy-r*.4}" r="{r*.8}"/><circle cx="{cx+r*.7}" cy="{cy-r*.5}" r="{r*.9}"/>' \
             f'<polygon points="{cx-r*1.3},{cy-r*.9} {cx-r*1.1},{cy-r*1.9} {cx-r*.5},{cy-r*1.2}"/><polygon points="{cx+r*1.3},{cy-r*.9} {cx+r*1.1},{cy-r*1.9} {cx+r*.5},{cy-r*1.2}"/></g>'
    b += ('<path d="M0 760 C400 640 800 700 1100 760 S1700 700 1920 720 V1080 H0 Z" fill="#F7B58A"/>'
          '<path d="M0 860 C500 780 900 840 1300 880 S1800 820 1920 840 V1080 H0 Z" fill="#E8956B"/>')
    b += sitting_cat(1180, 770, 260, "#7A4A3A", tail_anim=3.2 if animated else None)
    for i in range(7):
        b += f'<g opacity=".35" transform="rotate(-20 {300+i*110} {960-i*18})">{paw(300+i*110, 960-i*18, 34, "#7A4A3A")}</g>'
    return svg(1920, 1080, b)
def night(animated):
    b = ('<defs><linearGradient id="sky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#1E1B3A"/><stop offset="1" stop-color="#3B2F63"/></linearGradient></defs>'
         '<rect width="1920" height="1080" fill="url(#sky)"/><circle cx="1500" cy="250" r="120" fill="#FFF4D6"/><circle cx="1460" cy="225" r="18" fill="#EFE1BE"/><circle cx="1530" cy="290" r="12" fill="#EFE1BE"/>')
    for i in range(90):
        x, y, r = random.randint(0, 1920), random.randint(0, 620), random.choice((1.5, 2, 2.5, 3))
        b += f'<circle class="star s{i%4}" cx="{x}" cy="{y}" r="{r}" fill="#fff"/>'
    roofs = '<path d="M0 820 L180 700 L360 820 V1080 H0 Z M300 860 H700 V700 H760 V860 H900 L1060 740 L1220 860 V1080 H300 Z M1150 880 L1400 760 L1650 880 V1080 H1150 Z M1600 840 H1920 V1080 H1600 Z" fill="#15122B"/>'
    b += roofs + sitting_cat(1060, 742, 170, "#15122B", tail_anim=4 if animated else None, eyes="#FFD36E")
    for x, y in ((420, 900), (1300, 930), (1720, 900)):
        b += f'<rect class="win" x="{x}" y="{y}" width="46" height="60" rx="6" fill="#FFD36E" opacity=".75"/>'
    return svg(1920, 1080, b)
css_day = "svg{width:100vw;height:100vh;display:block}\n"
css_night = ("svg{width:100vw;height:100vh;display:block}\n"
             "@keyframes twinkle{0%,100%{opacity:1}50%{opacity:.25}}\n.star{animation:twinkle 4s ease-in-out infinite}\n"
             ".s1{animation-delay:1s}.s2{animation-delay:2s}.s3{animation-delay:3s}\n"
             "@keyframes blink{0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}}\n"
             ".cat-eyes{transform-box:fill-box;transform-origin:center;animation:blink 6s infinite}\n")
for wid, fn, css, name in (("cat-day", day, css_day, "Cat OS: Sunny hill"), ("cat-night", night, css_night, "Cat OS: Rooftop moon")):
    d = ROOT/f"src/static/wallpapers/{wid}"
    w(d/"bg.html", fn(True)); w(d/"styles.css", css)
    w(d/"metadata.yml", f'id: "@catos/wallpaper-{wid[4:]}"\ntype: layered\nmetadata:\n  displayName: \"{name}\"\n  description: Original Cat OS wallpaper\nhtml: !include bg.html\ncss: !include styles.css\n')
    png(fn(False), 1920, 1080).convert("RGB").save(WT/f"images/{wid}.jpg", quality=92) if (WT/"images").mkdir(parents=True, exist_ok=True) is None else None

# ---------- Windows desktop icons + account pictures ----------
deskicons = {
  "this-pc": monitor("#FFE8D6", INK, ORANGE),
  "recycle-empty": box(False, False)[box(False, False).index(">")+1:-7],
  "recycle-full": box(False, True)[box(False, True).index(">")+1:-7],
  "user-folder": head(256, 290, 190, ORANGE),
  "network": paw(256, 280, 300, "#7ED6C1"),
}
for k, body in deskicons.items():
    ico(svg(512, 512, body), WT/f"icons/{k}.ico", sizes=(16, 32, 48, 64, 256))
for k, fill in {"orange": ORANGE, "black": "#3A3036", "white": "#F4EFEA", "grey-tabby": "#9C96A6"}.items():
    s = svg(512, 512, f'<rect width="512" height="512" fill="{PEACH if k!="orange" else "#FFE8D6"}"/>' + head(256, 300, 180, fill, ink=INK if k != "black" else "#FFD36E"))
    png(s, 448).convert("RGB").save(WT/f"images/account-{k}.png")
print("icons, wallpapers, windows images: done")
