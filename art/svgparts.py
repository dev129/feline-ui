"""Original Cat OS vector parts (all shapes drawn for this project)."""
INK = "#2A1F26"; CREAM = "#FFF4E6"; ORANGE = "#F28C38"; PEACH = "#FFB38A"
PINK = "#FF8FAB"; NAVY = "#1E1B3A"; PURPLE = "#3B2F63"; GREY = "#8E8A99"

def head(cx, cy, r, fill=ORANGE, face=True, inner=PINK, ink=INK, stroke=None, eyes="open"):
    sw = r * 0.14
    s = f' stroke="{stroke}" stroke-width="{r*0.08:.1f}"' if stroke else ""
    L = [(cx - .92*r, cy - .25*r), (cx - .78*r, cy - 1.18*r), (cx - .18*r, cy - .78*r)]
    R = [(2*cx - x, y) for x, y in L]
    pts = lambda P: " ".join(f"{x:.1f},{y:.1f}" for x, y in P)
    out = [f'<g stroke-linejoin="round">',
           f'<polygon points="{pts(L)}" fill="{fill}" stroke="{stroke or fill}" stroke-width="{sw:.1f}"/>',
           f'<polygon points="{pts(R)}" fill="{fill}" stroke="{stroke or fill}" stroke-width="{sw:.1f}"/>']
    if face and inner:
        li = [(cx - .78*r, cy - .45*r), (cx - .70*r, cy - .98*r), (cx - .36*r, cy - .74*r)]
        ri = [(2*cx - x, y) for x, y in li]
        out += [f'<polygon points="{pts(li)}" fill="{inner}"/>', f'<polygon points="{pts(ri)}" fill="{inner}"/>']
    out.append(f'<ellipse cx="{cx}" cy="{cy}" rx="{r:.1f}" ry="{.86*r:.1f}" fill="{fill}"{s}/>')
    if face:
        ex, ey = .38*r, -.05*r
        for sx in (-1, 1):
            x = cx + sx*ex
            if eyes == "open":
                out.append(f'<ellipse cx="{x:.1f}" cy="{cy+ey:.1f}" rx="{.11*r:.1f}" ry="{.17*r:.1f}" fill="{ink}"/>')
                out.append(f'<circle cx="{x+.04*r:.1f}" cy="{cy+ey-.06*r:.1f}" r="{.04*r:.1f}" fill="#fff"/>')
            elif eyes == "closed":
                out.append(f'<path d="M{x-.13*r:.1f},{cy+ey:.1f} q{.13*r:.1f},{.12*r:.1f} {.26*r:.1f},0" fill="none" stroke="{ink}" stroke-width="{.05*r:.1f}" stroke-linecap="round"/>')
            elif eyes == "sad":
                out.append(f'<path d="M{x-.13*r:.1f},{cy+ey+.05*r:.1f} q{.13*r:.1f},{-.12*r:.1f} {.26*r:.1f},0" fill="none" stroke="{ink}" stroke-width="{.05*r:.1f}" stroke-linecap="round"/>')
        ny = cy + .22*r
        out.append(f'<polygon points="{cx-.08*r:.1f},{ny:.1f} {cx+.08*r:.1f},{ny:.1f} {cx:.1f},{ny+.08*r:.1f}" fill="{PINK}" stroke="{PINK}" stroke-width="{.03*r:.1f}" stroke-linejoin="round"/>')
        out.append(f'<path d="M{cx:.1f},{ny+.08*r:.1f} q-{.08*r:.1f},{.12*r:.1f} -{.16*r:.1f},{.02*r:.1f} M{cx:.1f},{ny+.08*r:.1f} q{.08*r:.1f},{.12*r:.1f} {.16*r:.1f},{.02*r:.1f}" fill="none" stroke="{ink}" stroke-width="{.035*r:.1f}" stroke-linecap="round"/>')
        for sx in (-1, 1):
            for dy in (-.03, .07):
                x0 = cx + sx*.3*r; x1 = cx + sx*.95*r
                out.append(f'<line x1="{x0:.1f}" y1="{ny+dy*r:.1f}" x2="{x1:.1f}" y2="{ny+(dy*2.2)*r:.1f}" stroke="{ink}" stroke-width="{.025*r:.1f}" stroke-linecap="round" opacity=".7"/>')
    out.append("</g>")
    return "".join(out)

def paw(cx, cy, s, fill=INK):
    o = [f'<ellipse cx="{cx}" cy="{cy+.15*s:.1f}" rx="{.42*s:.1f}" ry="{.34*s:.1f}" fill="{fill}"/>']
    for dx, dy in ((-.5, -.25), (-.2, -.55), (.2, -.55), (.5, -.25)):
        o.append(f'<ellipse cx="{cx+dx*s:.1f}" cy="{cy+dy*s:.1f}" rx="{.15*s:.1f}" ry="{.19*s:.1f}" fill="{fill}"/>')
    return "".join(o)

def sitting_cat(x, y, h, fill=INK, tail_anim=None, eyes=None):
    """Cat seen from behind, sitting. (x,y) = bottom centre, h = height."""
    s = h / 100.0
    t = lambda px, py: f"{x+px*s:.1f},{y+py*s:.1f}"
    body = f'<path d="M{t(-30,0)} C{t(-38,-30)} {t(-30,-62)} {t(-8,-68)} L{t(8,-68)} C{t(30,-62)} {t(38,-30)} {t(30,0)} Z" fill="{fill}"/>'
    hd = f'<ellipse cx="{x:.1f}" cy="{y-74*s:.1f}" rx="{19*s:.1f}" ry="{17*s:.1f}" fill="{fill}"/>'
    ears = f'<polygon points="{t(-17,-82)} {t(-15,-100)} {t(-4,-89)}" fill="{fill}" stroke="{fill}" stroke-width="{3*s:.1f}" stroke-linejoin="round"/>' \
           f'<polygon points="{t(17,-82)} {t(15,-100)} {t(4,-89)}" fill="{fill}" stroke="{fill}" stroke-width="{3*s:.1f}" stroke-linejoin="round"/>'
    tail = f'<path d="M{t(22,-4)} C{t(52,0)} {t(60,-20)} {t(50,-40)}" fill="none" stroke="{fill}" stroke-width="{9*s:.1f}" stroke-linecap="round"'
    if tail_anim:
        tail += f'><animateTransform attributeName="transform" type="rotate" values="0 {x+22*s:.1f} {y-4*s:.1f};-14 {x+22*s:.1f} {y-4*s:.1f};0 {x+22*s:.1f} {y-4*s:.1f}" dur="{tail_anim}s" repeatCount="indefinite"/></path>'
    else:
        tail += "/>"
    e = ""
    if eyes:
        e = (f'<g class="cat-eyes"><ellipse cx="{x-7*s:.1f}" cy="{y-75*s:.1f}" rx="{3*s:.1f}" ry="{3.6*s:.1f}" fill="{eyes}"/>'
             f'<ellipse cx="{x+7*s:.1f}" cy="{y-75*s:.1f}" rx="{3*s:.1f}" ry="{3.6*s:.1f}" fill="{eyes}"/></g>')
    return f'<g>{tail}{body}{hd}{ears}{e}</g>'

def svg(w, h, body, vb=None):
    vb = vb or f"0 0 {w} {h}"
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="{vb}">{body}</svg>\n'
