//! The pixel cats, Pip and the little props, drawn exactly like CatPet (C#) did: an indexed
//! 40x32 grid per frame, recoloured per breed. Pure code, no Windows calls, so it is unit-tested
//! on any OS. Output is premultiplied BGRA (what UpdateLayeredWindow wants).

pub const W: i32 = 40;
pub const H: i32 = 32;
pub const HEAD_ROOM: i32 = 14;

const T: u8 = 0;
const INK: u8 = 1;
const FUR: u8 = 2;
const LIGHT: u8 = 3;
const MARK: u8 = 4;
const EYE: u8 = 5;
const PINK: u8 = 6;
const SHINE: u8 = 7;
const KEY: u8 = 8;
const KEYCAP: u8 = 9;
const POINT: u8 = 10;
const PATCH: u8 = 11;
pub const INK_RGB: u32 = 0x2A1F26;
const PINK_RGB: u32 = 0xFF8FAB;
const SHINE_RGB: u32 = 0xFFFFFF;
const KEY_RGB: u32 = 0x464652;
const KEYCAP_RGB: u32 = 0xC8C8D4;

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Fr {
    Sit, Blink, Meow, Walk0, Walk1, Walk2, Walk3, Run0, Run1, Run2, Run3, Sleep0, Sleep1, Held, Fall, Type0, Type1, Cover, Alert0, Alert1,
}
pub const FRAMES: [Fr; 20] = [
    Fr::Sit, Fr::Blink, Fr::Meow, Fr::Walk0, Fr::Walk1, Fr::Walk2, Fr::Walk3, Fr::Run0, Fr::Run1, Fr::Run2, Fr::Run3,
    Fr::Sleep0, Fr::Sleep1, Fr::Held, Fr::Fall, Fr::Type0, Fr::Type1, Fr::Cover, Fr::Alert0, Fr::Alert1,
];
impl Fr {
    pub fn walk(k: usize) -> Fr { [Fr::Walk0, Fr::Walk1, Fr::Walk2, Fr::Walk3][k % 4] }
    pub fn run(k: usize) -> Fr { [Fr::Run0, Fr::Run1, Fr::Run2, Fr::Run3][k % 4] }
    fn idx(self) -> i32 { FRAMES.iter().position(|f| *f == self).unwrap() as i32 }
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Pattern { Plain, Tabby, Calico, Siamese }
impl Pattern {
    pub fn parse(s: &str) -> Pattern {
        match s { "Plain" => Pattern::Plain, "Calico" => Pattern::Calico, "Siamese" => Pattern::Siamese, _ => Pattern::Tabby }
    }
}

#[derive(Clone, Debug, PartialEq)]
pub struct Breed { pub name: String, pub pattern: Pattern, pub rgb: [u32; 6] }

pub const MY_CAT: &str = "My Cat";

pub fn breeds() -> Vec<Breed> {
    let b = |n: &str, p, r: [u32; 6]| Breed { name: n.into(), pattern: p, rgb: r };
    vec![
        b("Orange Tabby", Pattern::Tabby, [0xF28C38, 0xFFE3C4, 0xC9651E, 0x7BC96F, 0xF28C38, 0xC9651E]),
        b("Black", Pattern::Plain, [0x35303B, 0x413B47, 0x2A2630, 0xF2C14E, 0x35303B, 0x35303B]),
        b("White", Pattern::Plain, [0xF7F3EE, 0xFFFFFF, 0xE6E0D8, 0x6FB7E8, 0xF7F3EE, 0xF7F3EE]),
        b("Grey Tabby", Pattern::Tabby, [0x9C96A6, 0xD9D4DE, 0x6C6676, 0x8BC34A, 0x9C96A6, 0x6C6676]),
        b("Calico", Pattern::Calico, [0xFBF6EF, 0xFFFFFF, 0xE8913A, 0x5B8C5A, 0xFBF6EF, 0x3A3036]),
        b("Siamese", Pattern::Siamese, [0xF3E6D3, 0xF7EEE2, 0xD9C3A5, 0x5DA9E9, 0x5A4036, 0x5A4036]),
        b("Tuxedo", Pattern::Plain, [0x35303B, 0xFFFFFF, 0x2A2630, 0x9ED36A, 0x35303B, 0x35303B]),
        b("Indian Street Cat", Pattern::Tabby, [0xC8A27A, 0xF1E3CF, 0x9A7652, 0xC9A227, 0xC8A27A, 0x8A6A4C]),
    ]
}

/// Same matching as CatPet: exact (any case), then "contains", else the first breed.
pub fn normalize(name: &str, has_custom: bool) -> String {
    if name.eq_ignore_ascii_case(MY_CAT) && has_custom { return MY_CAT.into(); }
    let all = breeds();
    if let Some(b) = all.iter().find(|b| b.name.eq_ignore_ascii_case(name)) { return b.name.clone(); }
    let low = name.to_lowercase();
    if !low.is_empty() { if let Some(b) = all.iter().find(|b| b.name.to_lowercase().contains(&low)) { return b.name.clone(); } }
    all[0].name.clone()
}

type Grid = [[u8; W as usize]; H as usize];

fn px(g: &mut Grid, x: i32, y: i32, v: u8) { if (0..W).contains(&x) && (0..H).contains(&y) { g[y as usize][x as usize] = v; } }
fn ell(g: &mut Grid, cx: f64, cy: f64, rx: f64, ry: f64, v: u8) {
    let (y0, y1) = ((cy - ry).floor() as i32, (cy + ry).ceil() as i32);
    let (x0, x1) = ((cx - rx).floor() as i32, (cx + rx).ceil() as i32);
    for y in y0..=y1 { for x in x0..=x1 {
        let dx = (x as f64 - cx) / (rx + 0.3); let dy = (y as f64 - cy) / (ry + 0.3);
        if dx * dx + dy * dy <= 1.0 { px(g, x, y, v); }
    } }
}
fn rect(g: &mut Grid, x0: i32, y0: i32, x1: i32, y1: i32, v: u8) { for y in y0..=y1 { for x in x0..=x1 { px(g, x, y, v); } } }
fn line(g: &mut Grid, x0: f64, y0: f64, x1: f64, y1: f64, r: f64, v: u8) {
    let steps = ((x1 - x0).abs().max((y1 - y0).abs()) * 2.0) as i32 + 1;
    for i in 0..=steps { let t = i as f64 / steps as f64; ell(g, x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, r, r, v); }
}
#[allow(clippy::too_many_arguments)]
fn curve(g: &mut Grid, x0: f64, y0: f64, cx: f64, cy: f64, x1: f64, y1: f64, r: f64, v: u8, tip: u8) {
    for i in 0..=30 {
        let t = i as f64 / 30.0; let (a, b, c) = ((1.0 - t) * (1.0 - t), 2.0 * (1.0 - t) * t, t * t);
        ell(g, a * x0 + b * cx + c * x1, a * y0 + b * cy + c * y1, r, r, if t > 0.8 { tip } else { v });
    }
}
#[allow(clippy::too_many_arguments)]
fn tri(g: &mut Grid, ax: f64, ay: f64, bx: f64, by: f64, cx: f64, cy: f64, v: u8) {
    for y in 0..H { for x in 0..W {
        let (xf, yf) = (x as f64, y as f64);
        let d1 = (xf - bx) * (ay - by) - (ax - bx) * (yf - by);
        let d2 = (xf - cx) * (by - cy) - (bx - cx) * (yf - cy);
        let d3 = (xf - ax) * (cy - ay) - (cx - ax) * (yf - ay);
        let neg = d1 < 0.0 || d2 < 0.0 || d3 < 0.0; let pos = d1 > 0.0 || d2 > 0.0 || d3 > 0.0;
        if !(neg && pos) { g[y as usize][x as usize] = v; }
    } }
}
fn head(g: &mut Grid, cx: i32, cy: i32, r: i32, eyes: &str) {
    let (cxf, cyf, rf) = (cx as f64, cy as f64, r as f64);
    tri(g, cxf - rf, cyf - 1.0, cxf - rf + 1.0, cyf - rf - 3.0, cxf - 1.0, cyf - rf + 1.0, FUR);
    tri(g, cxf + rf, cyf - 1.0, cxf + rf - 1.0, cyf - rf - 3.0, cxf + 1.0, cyf - rf + 1.0, FUR);
    px(g, cx - r + 1, cy - r - 1, POINT); px(g, cx + r - 1, cy - r - 1, POINT);
    px(g, cx - r + 1, cy - r, PINK); px(g, cx + r - 1, cy - r, PINK);
    ell(g, cxf, cyf, rf, rf - 1.0, FUR);
    ell(g, cxf, cyf + 2.0, 2.2, 1.3, LIGHT);
    px(g, cx, cy + 1, PINK);
    for (x, y) in [(cx - 2, cy - 1), (cx + 2, cy - 1)] {
        match eyes {
            "closed" => { px(g, x - 1, y + 1, INK); px(g, x, y + 1, INK); }
            "wide" => { rect(g, x - 1, y - 1, x, y + 1, EYE); px(g, x, y, INK); px(g, x - 1, y - 1, SHINE); }
            _ => { rect(g, x - 1, y, x, y + 1, EYE); px(g, x, y + 1, INK); px(g, x - 1, y, SHINE); }
        }
    }
}
fn side_head(g: &mut Grid, cx: i32, cy: i32, r: i32) {
    let (cxf, cyf, rf) = (cx as f64, cy as f64, r as f64);
    tri(g, cxf - 3.0, cyf - rf + 1.0, cxf - 2.0, cyf - rf - 3.0, cxf + 1.0, cyf - rf + 1.0, FUR);
    tri(g, cxf, cyf - rf + 1.0, cxf + 2.0, cyf - rf - 3.0, cxf + 3.0, cyf - rf + 2.0, FUR);
    px(g, cx - 2, cy - r - 1, POINT); px(g, cx + 2, cy - r - 1, POINT);
    ell(g, cxf, cyf, rf, rf - 1.0, FUR);
    ell(g, cxf + rf - 1.0, cyf + 1.0, 2.0, 1.5, LIGHT);
    px(g, cx + r + 1, cy, PINK);
    rect(g, cx + 1, cy - 2, cx + 2, cy - 1, EYE); px(g, cx + 2, cy - 1, INK); px(g, cx + 1, cy - 2, SHINE);
}
fn paw(g: &mut Grid, x: i32, y: i32) { rect(g, x, y, x + 1, y, LIGHT); }
fn leg(g: &mut Grid, x: i32, y: i32, lifted: bool) { rect(g, x, y, x + 1, if lifted { 28 } else { 30 }, FUR); paw(g, x, if lifted { 28 } else { 30 }); }
fn sit_body(g: &mut Grid, front: bool) {
    curve(g, 12.0, 29.0, 4.0, 30.0, 5.0, 21.0, 1.2, FUR, POINT);
    ell(g, 15.0, 26.0, 6.0, 4.0, FUR);
    ell(g, 19.0, 22.0, 7.0, 7.0, FUR);
    ell(g, 22.0, 22.0, 3.5, 5.0, LIGHT);
    if front { rect(g, 19, 24, 20, 30, FUR); rect(g, 22, 24, 23, 30, FUR); paw(g, 19, 30); paw(g, 22, 30); }
    rect(g, 11, 29, 16, 30, FUR); paw(g, 11, 30);
}

fn draw(g: &mut Grid, f: Fr) {
    match f {
        Fr::Sit => { sit_body(g, true); head(g, 22, 10, 6, "open"); }
        Fr::Blink => { sit_body(g, true); head(g, 22, 10, 6, "closed"); }
        Fr::Meow => { sit_body(g, true); head(g, 22, 9, 6, "closed"); rect(g, 21, 12, 23, 13, PINK); px(g, 22, 13, INK); }
        Fr::Walk0 | Fr::Walk1 | Fr::Walk2 | Fr::Walk3 => {
            let k = (f.idx() - Fr::Walk0.idx()) as usize;
            let a = [1, 0, -1, 0]; let b = [-1, 0, 1, 0]; let sway = [0, 1, 0, -1][k];
            curve(g, 9.0, 20.0, 3.0, 18.0, 4.0 + sway as f64, 11.0, 1.2, FUR, POINT);
            leg(g, 11 + a[k], 25, k == 1); leg(g, 14 + b[k], 25, k == 3);
            ell(g, 18.0, 22.0, 10.0, 5.0, FUR); ell(g, 19.0, 25.0, 7.0, 1.8, LIGHT);
            leg(g, 22 + b[k], 25, k == 3); leg(g, 25 + a[k], 25, k == 1);
            side_head(g, 29, 15, 5);
        }
        Fr::Run0 | Fr::Run1 | Fr::Run2 | Fr::Run3 => {
            let k = f.idx() - Fr::Run0.idx(); let open = k % 2 == 0; let up = if open { 0.0 } else { -1.0 };
            line(g, 8.0, 19.0 + up, 1.0, 15.0 + up, 1.2, FUR); px(g, 1, (15.0 + up) as i32, POINT);
            if open {
                line(g, 11.0, 22.0, if k == 0 { 4.0 } else { 5.0 }, 28.0, 1.0, FUR); line(g, 13.0, 22.0, if k == 0 { 6.0 } else { 8.0 }, 29.0, 1.0, FUR);
                line(g, 24.0, 22.0, if k == 0 { 32.0 } else { 31.0 }, 27.0, 1.0, FUR); line(g, 26.0, 22.0, if k == 0 { 34.0 } else { 33.0 }, 29.0, 1.0, FUR);
            } else {
                line(g, 13.0, 22.0, 17.0, 29.0, 1.0, FUR); line(g, 15.0, 22.0, 19.0, 29.0, 1.0, FUR);
                line(g, 22.0, 22.0, 20.0, 29.0, 1.0, FUR); line(g, 24.0, 22.0, 22.0, 29.0, 1.0, FUR);
            }
            ell(g, 18.0, 20.0 + up, 11.0, 4.0, FUR); ell(g, 19.0, 23.0 + up, 7.0, 1.3, LIGHT);
            side_head(g, 30, (16.0 + up) as i32, 5);
        }
        Fr::Sleep0 | Fr::Sleep1 => {
            let inh = f == Fr::Sleep1;
            ell(g, 19.0, 26.0, 12.0, 5.0, FUR);
            ell(g, 23.0, 25.0, 4.0, if inh { 3.0 } else { 2.0 }, FUR);
            curve(g, 8.0, 29.0, 14.0, 32.0, 27.0, 30.0, 1.2, FUR, POINT);
            head(g, 29, 24, 5, "closed");
        }
        Fr::Held | Fr::Fall => {
            let fall = f == Fr::Fall;
            line(g, 21.0, 27.0, 25.0, 31.0, 1.2, FUR); px(g, 25, 31, POINT);
            if fall {
                line(g, 17.0, 18.0, 11.0, 15.0, 1.0, FUR); line(g, 23.0, 18.0, 29.0, 15.0, 1.0, FUR); paw(g, 10, 15); paw(g, 28, 15);
                line(g, 17.0, 25.0, 12.0, 29.0, 1.0, FUR); line(g, 23.0, 25.0, 28.0, 29.0, 1.0, FUR); paw(g, 11, 29); paw(g, 28, 29);
            } else {
                rect(g, 17, 22, 18, 27, FUR); rect(g, 21, 22, 22, 27, FUR); paw(g, 17, 27); paw(g, 21, 27);
                rect(g, 15, 25, 16, 30, FUR); rect(g, 23, 25, 24, 30, FUR); paw(g, 15, 30); paw(g, 23, 30);
            }
            ell(g, 20.0, 20.0, 5.0, 8.0, FUR); ell(g, 20.0, 21.0, 3.0, 5.0, LIGHT);
            head(g, 20, 9, 6, if fall { "wide" } else { "open" });
        }
        Fr::Type0 | Fr::Type1 => {
            let left = f == Fr::Type0;
            sit_body(g, false);
            rect(g, 25, 28, 37, 30, KEY); let mut x = 26; while x <= 36 { px(g, x, 29, KEYCAP); x += 2; }
            line(g, 20.0, 22.0, 27.0, if left { 25.0 } else { 27.0 }, 1.0, FUR); paw(g, 27, if left { 25 } else { 27 });
            line(g, 22.0, 22.0, 31.0, if left { 27.0 } else { 25.0 }, 1.0, FUR); paw(g, 31, if left { 27 } else { 25 });
            head(g, 22, 11, 6, "open");
        }
        Fr::Cover => {
            sit_body(g, false); head(g, 22, 10, 6, "open");
            line(g, 19.0, 21.0, 20.0, 12.0, 1.0, FUR); line(g, 25.0, 21.0, 24.0, 12.0, 1.0, FUR);
            ell(g, 20.0, 10.0, 2.0, 1.6, LIGHT); ell(g, 24.0, 10.0, 2.0, 1.6, LIGHT);
        }
        Fr::Alert0 | Fr::Alert1 => {
            let up = f == Fr::Alert0;
            sit_body(g, false); rect(g, 19, 24, 20, 30, FUR); paw(g, 19, 30);
            line(g, 23.0, 21.0, if up { 29.0 } else { 30.0 }, if up { 12.0 } else { 15.0 }, 1.0, FUR);
            paw(g, if up { 29 } else { 30 }, if up { 11 } else { 14 });
            head(g, 22, 9, 6, "wide");
        }
    }
}

fn apply_pattern(g: &mut Grid, f: Fr, p: Pattern) {
    match p {
        Pattern::Tabby => { for y in 0..(H - 3) { for x in 0..W { if g[y as usize][x as usize] == FUR && (x + y / 2) % 4 == 0 { g[y as usize][x as usize] = MARK; } } } }
        Pattern::Calico => {
            let walking = f.idx() >= Fr::Walk0.idx() && f.idx() <= Fr::Run3.idx();
            let spots: [(i32, i32, i32, u8); 3] = if walking { [(14, 20, 4, MARK), (22, 21, 3, PATCH), (29, 12, 3, MARK)] } else { [(17, 19, 4, MARK), (14, 26, 3, PATCH), (19, 6, 3, PATCH)] };
            for (cx, cy, r, v) in spots { for y in (cy - r)..=(cy + r) { for x in (cx - r)..=(cx + r) {
                if x >= 0 && y >= 0 && x < W && y < H && g[y as usize][x as usize] == FUR && (x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r { g[y as usize][x as usize] = v; }
            } } }
        }
        Pattern::Siamese => { for y in 0..H { for x in 0..W { if g[y as usize][x as usize] == LIGHT && y >= H - 4 { g[y as usize][x as usize] = POINT; } } } }
        Pattern::Plain => {}
    }
}

fn outline(g: &mut Grid) {
    let mut add = vec![];
    for y in 0..H as usize { for x in 0..W as usize {
        if g[y][x] != T { continue; }
        let edge = (x > 0 && g[y][x - 1] > INK) || (x < W as usize - 1 && g[y][x + 1] > INK) || (y > 0 && g[y - 1][x] > INK) || (y < H as usize - 1 && g[y + 1][x] > INK);
        if edge { add.push((x, y)); }
    } }
    for (x, y) in add { g[y][x] = INK; }
}

fn frame_grid(f: Fr, p: Pattern) -> Grid {
    let mut g = [[T; W as usize]; H as usize];
    draw(&mut g, f); apply_pattern(&mut g, f, p); outline(&mut g); g
}

fn palette(b: &Breed) -> [u32; 12] {
    [0, INK_RGB, b.rgb[0], b.rgb[1], b.rgb[2], b.rgb[3], PINK_RGB, SHINE_RGB, KEY_RGB, KEYCAP_RGB, b.rgb[4], b.rgb[5]]
}

/// Premultiplied BGRA image, row-major, top-down.
#[derive(Clone)]
pub struct Img { pub w: i32, pub h: i32, pub px: Vec<u32> }
impl Img {
    pub fn new(w: i32, h: i32) -> Img { Img { w, h, px: vec![0; (w.max(0) * h.max(0)) as usize] } }
    #[inline] pub fn set(&mut self, x: i32, y: i32, argb: u32) { if x >= 0 && y >= 0 && x < self.w && y < self.h { self.px[(y * self.w + x) as usize] = argb; } }
    /// opaque rectangle in RGB (0xRRGGBB)
    pub fn fill(&mut self, x: i32, y: i32, w: i32, h: i32, rgb: u32) {
        let c = 0xFF00_0000 | rgb;
        for yy in y.max(0)..(y + h).min(self.h) { for xx in x.max(0)..(x + w).min(self.w) { self.px[(yy * self.w + xx) as usize] = c; } }
    }
    pub fn blit(&mut self, src: &Img, ox: i32, oy: i32) {
        for y in 0..src.h { for x in 0..src.w {
            let s = src.px[(y * src.w + x) as usize]; if s >> 24 == 0 { continue; }
            let (dx, dy) = (ox + x, oy + y); if dx < 0 || dy < 0 || dx >= self.w || dy >= self.h { continue; }
            let i = (dy * self.w + dx) as usize;
            self.px[i] = if s >> 24 == 255 { s } else { blend(self.px[i], s) };
        } }
    }
    pub fn clear(&mut self) { self.px.iter_mut().for_each(|p| *p = 0); }
    pub fn opaque_count(&self) -> usize { self.px.iter().filter(|p| *p >> 24 != 0).count() }
}
/// premultiplied "over"
fn blend(d: u32, s: u32) -> u32 {
    let sa = s >> 24; let inv = 255 - sa;
    let ch = |sh: u32| -> u32 { let sc = (s >> sh) & 255; let dc = (d >> sh) & 255; (sc + (dc * inv + 127) / 255).min(255) << sh };
    ch(24) | ch(16) | ch(8) | ch(0)
}

/// One cat frame at pixel scale `s`, optionally mirrored (facing left).
pub fn cat_sprite(b: &Breed, f: Fr, s: i32, mirror: bool) -> Img {
    let g = frame_grid(f, b.pattern); let pal = palette(b);
    let mut img = Img::new(W * s, H * s);
    for y in 0..H { for x in 0..W {
        let v = g[y as usize][(if mirror { W - 1 - x } else { x }) as usize];
        if v == T { continue; }
        img.fill(x * s, y * s, s, s, pal[v as usize]);
    } }
    img
}

/// All frames for a breed: [facing][frame]
pub fn sprite_set(b: &Breed, s: i32) -> [Vec<Img>; 2] {
    [FRAMES.iter().map(|f| cat_sprite(b, *f, s, false)).collect(), FRAMES.iter().map(|f| cat_sprite(b, *f, s, true)).collect()]
}
pub fn frame_index(f: Fr) -> usize { f.idx() as usize }

pub fn head_x(f: Fr) -> i32 {
    match f {
        Fr::Sit | Fr::Blink | Fr::Meow | Fr::Type0 | Fr::Type1 | Fr::Cover | Fr::Alert0 | Fr::Alert1 => 22,
        Fr::Sleep0 | Fr::Sleep1 => 29,
        Fr::Held | Fr::Fall => 20,
        Fr::Run0 | Fr::Run1 | Fr::Run2 | Fr::Run3 => 30,
        _ => 29,
    }
}
pub fn head_top(f: Fr) -> i32 {
    match f {
        Fr::Sit | Fr::Blink | Fr::Meow | Fr::Type0 | Fr::Type1 | Fr::Cover | Fr::Alert0 | Fr::Alert1 => 3,
        Fr::Sleep0 | Fr::Sleep1 => 18,
        Fr::Held | Fr::Fall => 0,
        _ => 6,
    }
}

// ---------------- props ----------------
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Accessory { None, SantaHat, PartyHat, Diya, ColourSplash, Heart, Crown, Pumpkin }

#[allow(clippy::too_many_arguments)]
fn p(img: &mut Img, rgb: u32, ox: i32, oy: i32, s: i32, x: i32, y: i32, w: i32, h: i32) { img.fill(ox + x * s, oy + y * s, w * s, h * s, rgb); }

/// (hx, top) = head centre x and head top in px of the cat image; facing 1 = left.
pub fn accessory(img: &mut Img, a: Accessory, hx: i32, top: i32, s: i32, facing: i32) {
    match a {
        Accessory::SantaHat => {
            let (red, white) = (0xD7263D, 0xFFFFFF); let (ox, oy) = (hx - 6 * s, top - 6 * s); let d = if facing == 1 { -1 } else { 1 };
            p(img, white, ox, oy, s, 0, 5, 12, 2);
            p(img, red, ox, oy, s, 1, 3, 10, 2); p(img, red, ox, oy, s, 3, 1, 7, 2);
            p(img, red, ox + d * 2 * s, oy, s, 6, 0, 4, 1);
            p(img, white, ox + d * 2 * s, oy, s, 9, -1, 2, 2);
        }
        Accessory::PartyHat => {
            let (b1, b2, b3) = (0x5BC0EB, 0xFFD36E, 0xFF6B9A); let (ox, oy) = (hx - 4 * s, top - 8 * s);
            p(img, b1, ox, oy, s, 0, 7, 8, 1); p(img, b2, ox, oy, s, 1, 5, 6, 2); p(img, b1, ox, oy, s, 2, 3, 4, 2); p(img, b2, ox, oy, s, 3, 1, 2, 2);
            p(img, b3, ox, oy, s, 3, -1, 2, 2);
        }
        Accessory::Crown => {
            let (gold, gem) = (0xFFBE28, 0xFF6B9A); let (ox, oy) = (hx - 5 * s, top - 4 * s);
            p(img, gold, ox, oy, s, 0, 2, 10, 2); p(img, gold, ox, oy, s, 0, 0, 1, 2); p(img, gold, ox, oy, s, 4, -1, 2, 3); p(img, gold, ox, oy, s, 9, 0, 1, 2);
            p(img, gem, ox, oy, s, 4, 2, 2, 1);
        }
        Accessory::Heart => {
            let pink = 0xFF5A82; let (ox, oy) = (hx + (if facing == 1 { -14 } else { 6 }) * s, top - 7 * s);
            p(img, pink, ox, oy, s, 0, 0, 2, 1); p(img, pink, ox, oy, s, 3, 0, 2, 1); p(img, pink, ox, oy, s, 0, 1, 5, 1); p(img, pink, ox, oy, s, 1, 2, 3, 1); p(img, pink, ox, oy, s, 2, 3, 1, 1);
        }
        Accessory::ColourSplash => {
            for (i, c) in [0xFF6B9A, 0x5BC0EB, 0x9BE564, 0xA78BFA].iter().enumerate() {
                let i = i as i32; disc(img, hx + (i * 7 - 12) * s + 3 * s / 2, top + (6 + (i % 2) * 8) * s + 3 * s / 2, 3 * s / 2, *c);
            }
        }
        _ => {}
    }
}
pub fn ground_prop(img: &mut Img, a: Accessory, gx: i32, gy: i32, s: i32) {
    match a {
        Accessory::Diya => { let (clay, flame) = (0xC9651E, 0xFFD36E); p(img, clay, gx, gy, s, 0, -2, 6, 1); p(img, clay, gx, gy, s, 1, -1, 4, 1); p(img, flame, gx, gy, s, 2, -5, 2, 3); }
        Accessory::Pumpkin => { p(img, 0xF28C38, gx, gy, s, 0, -5, 7, 5); p(img, 0x2E8B57, gx, gy, s, 3, -6, 1, 1); }
        _ => {}
    }
}
pub fn bowl(img: &mut Img, gx: i32, gy: i32, s: i32, full: bool) {
    if full { p(img, 0x965C32, gx, gy, s, 1, -4, 7, 1); }
    p(img, 0xA0ACFF, gx, gy, s, 0, -3, 9, 1); p(img, 0x5B6CFF, gx, gy, s, 0, -2, 9, 1); p(img, 0x5B6CFF, gx, gy, s, 1, -1, 7, 1);
}
fn disc(img: &mut Img, cx: i32, cy: i32, r: i32, rgb: u32) {
    for y in -r..=r { for x in -r..=r { if x * x + y * y <= r * r { img.set(cx + x, cy + y, 0xFF00_0000 | rgb); } } }
}
/// yarn ball; spin turns the strands
pub fn yarn(img: &mut Img, cx: i32, cy: i32, r: i32, spin: f64) {
    disc(img, cx, cy, r, 0xFF6B9A);
    let line = 0xFFC8466E; let rr = r as f64 * 0.8;
    for i in 0..3 {
        let a0 = spin + i as f64 * std::f64::consts::PI / 3.0;
        let mut t = 0.0; while t < 2.44 { let a = a0 + t; img.set(cx + (rr * a.cos()) as i32, cy + (rr * a.sin()) as i32, line); t += 0.12; }
    }
    for k in 0..=r { let f = k as f64 / r.max(1) as f64; img.set(cx + (r as f64 * (0.7 + 0.9 * f)) as i32, cy + (r as f64 * (0.7 + 0.6 * f)) as i32, line); }
}
/// Pip, the grey mouse (12x8 logical px). frame 0/1 = legs.
pub fn pip(s: i32, left: bool, frame: i32) -> Img {
    let mut img = Img::new(12 * s, 8 * s);
    let (fur, pink, ink) = (0x9C96A6, 0xFF8FAB, INK_RGB);
    let xf = |x: i32, w: i32| if left { 12 - x - w } else { x };
    p(&mut img, fur, 0, 0, s, xf(2, 7), 3, 7, 3); p(&mut img, fur, 0, 0, s, xf(7, 3), 2, 3, 3); p(&mut img, fur, 0, 0, s, xf(9, 2), 4, 2, 1);
    p(&mut img, pink, 0, 0, s, xf(7, 2), 0, 2, 2);
    p(&mut img, ink, 0, 0, s, xf(9, 1), 3, 1, 1); p(&mut img, pink, 0, 0, s, xf(11, 1), 4, 1, 1);
    p(&mut img, pink, 0, 0, s, xf(0, 2), 5, 2, 1);
    p(&mut img, ink, 0, 0, s, xf(if frame == 0 { 3 } else { 4 }, 1), 6, 1, 1); p(&mut img, ink, 0, 0, s, xf(if frame == 0 { 7 } else { 6 }, 1), 6, 1, 1);
    img
}
/// a little pixel "z" (n = 3, 4, 5 px) for the sleeping cat
pub fn zee(img: &mut Img, x: i32, y: i32, n: i32, s: i32) {
    let c = 0x465A8C;
    for i in 0..n { img.fill(x + i * s, y, s, s, c); img.fill(x + i * s, y + (n - 1) * s, s, s, c); img.fill(x + (n - 1 - i) * s, y + i * s, s, s, c); }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn every_frame_draws_a_cat() {
        for b in breeds() { for f in FRAMES { let img = cat_sprite(&b, f, 1, false); assert!(img.opaque_count() > 120, "{:?} {:?} too empty", b.name, f); } }
    }
    #[test]
    fn mirror_is_a_mirror() {
        let b = &breeds()[0]; let a = cat_sprite(b, Fr::Walk1, 1, false); let m = cat_sprite(b, Fr::Walk1, 1, true);
        for y in 0..H { for x in 0..W { assert_eq!(a.px[(y * W + x) as usize], m.px[(y * W + (W - 1 - x)) as usize]); } }
    }
    #[test]
    fn names_match_catpet() {
        assert_eq!(normalize("black", false), "Black");
        assert_eq!(normalize("tabby", false), "Orange Tabby");
        assert_eq!(normalize("nope", false), "Orange Tabby");
        assert_eq!(normalize("My Cat", true), MY_CAT);
        assert_eq!(normalize("My Cat", false), "Orange Tabby");
    }
    #[test]
    fn blend_over() { assert_eq!(blend(0xFF00_0000, 0xFFFF_FFFF), 0xFFFF_FFFF); assert_eq!(blend(0, 0x8080_8080) >> 24, 0x80); }
}
