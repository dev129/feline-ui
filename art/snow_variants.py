"""Makes the snowfall variants of the Christmas wallpapers (Feline Studio > Animations > Snowfall).
-nosnow: no flakes. -moresnow: twice the flakes, a little bigger. Run after art/gen_v2.py."""
import re, pathlib, random
W = pathlib.Path(__file__).resolve().parent.parent / "src/static/wallpapers"
random.seed(7)
for base in ("cat-christmas-day", "cat-christmas-night"):
    src = W / base
    html = (src / "bg.html").read_text(); css = (src / "styles.css").read_text(); meta = (src / "metadata.yml").read_text()
    flakes = re.findall(r'<circle class="flake[^>]*/>', html)
    for suffix, label in (("nosnow", "no snow"), ("moresnow", "more snow")):
        dst = W / f"{base}-{suffix}"; dst.mkdir(exist_ok=True)
        if suffix == "nosnow":
            h = html
            for f in flakes: h = h.replace(f, "", 1)
        else:
            extra = []
            for f in flakes:
                g = re.sub(r'cx="(\d+(?:\.\d+)?)"', lambda m: f'cx="{(float(m.group(1)) + random.randint(40, 300)) % 1920:.0f}"', f)
                g = re.sub(r'cy="(\d+(?:\.\d+)?)"', lambda m: f'cy="{random.randint(0, 900)}"', g)
                g = re.sub(r'r="([\d.]+)"', lambda m: f'r="{float(m.group(1)) * 1.15:.1f}"', g)
                extra.append(g)
            h = html.replace(flakes[-1], flakes[-1] + "".join(extra), 1)
        (dst / "bg.html").write_text(h)
        (dst / "styles.css").write_text(css)
        m = meta.replace(f'"@catos/wallpaper-{base[4:]}"', f'"@catos/wallpaper-{base[4:]}-{suffix}"')
        m = re.sub(r'displayName: "([^"]*)"', lambda mm: f'displayName: "{mm.group(1)} ({label})"', m)
        (dst / "metadata.yml").write_text(m)
        print(dst.name, len(re.findall(r'class="flake', h)), "flakes")
