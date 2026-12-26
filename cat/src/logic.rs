//! Cat behaviour, ported from CatPet's CatForm/Chase/Needs and made smooth:
//! - fixed 60 Hz logic step (CatPet: 30 Hz rounded by Windows to ~21 Hz)
//! - speeds ease in and out (no instant start/stop), turning slows down first
//! - walk/run frames follow the distance moved, so paws don't slide
//! Pure code (no Windows calls), unit-tested on any OS.

use crate::art::{Accessory, Fr};

/// logic steps per second
pub const HZ: f64 = 60.0;
/// CatPet tuned everything per 30 Hz tick; this converts its numbers
const K: f64 = 30.0 / HZ;
fn ticks(t30: i32) -> i32 { t30 * 2 }

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum State { Sit, Walk, Run, Sleep, Meow, Held, Fall, Type, Cover, Alert, Eat, Groom, Hunt, Away, Return }

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Want { None, Food, Play }

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Area { pub left: f64, pub top: f64, pub right: f64, pub bottom: f64 }
impl Area { pub fn width(&self) -> f64 { self.right - self.left } pub fn height(&self) -> f64 { self.bottom - self.top } }

/// tiny deterministic random (xorshift)
#[derive(Clone)]
pub struct Rng(u64);
impl Rng {
    pub fn new(seed: u64) -> Rng { Rng(seed.wrapping_mul(0x9E37_79B9_7F4A_7C15) | 1) }
    pub fn next_u32(&mut self) -> u32 { let mut x = self.0; x ^= x << 13; x ^= x >> 7; x ^= x << 17; self.0 = x; (x >> 32) as u32 }
    pub fn f(&mut self) -> f64 { self.next_u32() as f64 / u32::MAX as f64 }
    pub fn n(&mut self, max: i32) -> i32 { if max <= 0 { 0 } else { (self.next_u32() % max as u32) as i32 } }
}

/// What the cat can see this step.
#[derive(Clone, Copy, Debug)]
pub struct Env {
    pub mouse: (f64, f64),
    pub mouse_active: bool,
    pub follow_pointer: bool,
    pub password: bool,
    pub idle_nap: bool,
    pub typing: bool,
    pub sound: bool,
    pub quiet: bool,
}

/// Things the cat asks the app to do (sounds, leaving).
#[derive(Clone, Debug, PartialEq)]
pub enum Event { Sound(&'static str), Meow, Left, Hide, Show }

// ---------------- Pip ----------------
#[derive(Clone)]
pub struct PipRun {
    pub x: f64, pub w: f64, pub left: bool, pub gone: bool, pub exit_edge: i32, pub turns: i32,
    s: f64, legs: Vec<f64>, leg: usize, pause: i32, boost: i32, tick: i32, rng: Rng,
}
impl PipRun {
    pub fn center(&self) -> f64 { self.x + self.w / 2.0 }
    pub fn sniffing(&self) -> bool { self.pause > 0 }
    fn new(scale: i32, start: f64, exit_edge: i32, rng: Rng) -> PipRun {
        let s = scale.max(2) as f64;
        PipRun { x: start, w: 12.0 * s, left: exit_edge < 0, gone: false, exit_edge, turns: 0, s, legs: vec![], leg: 0, pause: 0, boost: 0, tick: 0, rng }
    }
    pub fn roam(a: Area, scale: i32, from_right: bool, mut rng: Rng) -> PipRun {
        let w = 12.0 * scale.max(2) as f64; let width = a.width();
        let start = if from_right { a.right } else { a.left - w };
        let f = |fr: f64| if from_right { a.right - width * fr } else { a.left + width * fr };
        let l1 = f(0.62 + 0.14 * rng.f()); let l2 = f(0.30 + 0.12 * rng.f()); let l3 = f(0.55 + 0.10 * rng.f());
        let mut r = PipRun::new(scale, start, if from_right { -1 } else { 1 }, rng);
        r.legs = vec![l1, l2, l3, if from_right { a.left - w * 2.0 } else { a.right + w }];
        r
    }
    pub fn lure(a: Area, scale: i32, cat_center: f64, rng: Rng) -> PipRun {
        let s = scale.max(2) as f64; let w = 12.0 * s;
        let edge = if cat_center - a.left < a.right - cat_center { -1 } else { 1 };
        let fit = |v: f64| v.max(a.left).min((a.right - w).max(a.left));
        let start = fit(cat_center - edge as f64 * 30.0 * s);
        let mut r = PipRun::new(scale, start, edge, rng);
        r.legs = vec![fit(start - edge as f64 * 14.0 * s), if edge < 0 { a.left - w * 2.0 } else { a.right + w }];
        r.pause = ticks(15);
        r
    }
    pub fn startle(&mut self) { if self.pause > 0 { self.pause = 0; } self.boost = ticks(24); }
    pub fn step(&mut self) -> bool {
        if self.gone { return false; }
        self.tick += 1;
        if self.pause > 0 { self.pause -= 1; return true; }
        let target = self.legs[self.leg]; let last = self.leg == self.legs.len() - 1;
        let sp = (if last { 3.6 } else { 3.0 }) * self.s * (if self.boost > 0 { 1.4 } else { 1.0 }) * K;
        if self.boost > 0 { self.boost -= 1; }
        let d = target - self.x; let was = self.left; self.left = d < 0.0;
        if self.left != was && self.tick > 1 { self.turns += 1; }
        if d.abs() <= sp {
            self.x = target;
            if last { self.gone = true; return false; }
            self.leg += 1; self.pause = ticks(18 + self.rng.n(22));
        } else { self.x += d.signum() * sp; }
        true
    }
    /// legs move at running speed: 2 frames
    pub fn frame(&self) -> i32 { if self.sniffing() { 0 } else { ((self.x / (6.0 * self.s)).floor() as i64).rem_euclid(2) as i32 } }
}

pub const CAT_HUNT_SPEED: f64 = 2.7;

/// One hunt step; returns true when the cat has left the area (Pip gone).
pub fn hunt_step(cat_x: &mut f64, cat_w: f64, pip: &mut PipRun, a: Area, s: f64, close: &mut bool) -> bool {
    *close = false;
    let cx = *cat_x + cat_w / 2.0; let sp = CAT_HUNT_SPEED * s * K;
    if !pip.gone {
        let d = pip.center() - cx;
        if d.abs() < 10.0 * s { *close = true; if pip.sniffing() { pip.startle(); } }
        if d.abs() > 4.0 * s { *cat_x += d.signum() * sp.min(d.abs() - 4.0 * s); }
        return false;
    }
    *cat_x += pip.exit_edge as f64 * sp * 1.15;
    if pip.exit_edge < 0 { *cat_x + cat_w < a.left } else { *cat_x > a.right }
}

// ---------------- the cat ----------------
pub struct Cat {
    pub breed: String,
    pub s: i32,
    pub w: f64, pub h: f64,
    pub state: State,
    pub x: f64, pub y: f64,
    /// position at the previous logic step (for smooth drawing between steps)
    pub px: f64, pub py: f64,
    pub vx: f64, pub vy: f64,
    pub facing: i32,
    pub frame: Fr,
    pub bubble: Option<String>,
    pub want: Want,
    pub leaving: bool,
    pub hidden: bool,
    pub dragging: bool,
    state_ticks: i32, anim: i64, blink: i32, next_blink: i32,
    target_x: f64, stride: f64, idle_nap: bool, last_was_sleep: bool,
    bubble_ticks: i32, eat_ticks: i32,
    pending_alert: Option<String>, after_fall_alert: Option<String>,
    pub prey: Option<usize>, hunt_area: Option<Area>, away_edge: i32,
    pub corner: String,
    rng: Rng,
    last_purr: i64,
}

impl Cat {
    pub fn new(breed: &str, scale: i32, seed: u64, a: Area, corner: &str) -> Cat {
        let s = scale.max(1);
        let (w, h) = ((crate::art::W * s) as f64, ((crate::art::H + crate::art::HEAD_ROOM) * s) as f64);
        let mut c = Cat {
            breed: breed.into(), s, w, h, state: State::Fall, x: 0.0, y: 0.0, px: 0.0, py: 0.0, vx: 0.0, vy: 0.0, facing: 0, frame: Fr::Fall,
            bubble: None, want: Want::None, leaving: false, hidden: false, dragging: false,
            state_ticks: 0, anim: 0, blink: 0, next_blink: ticks(90), target_x: 0.0, stride: 0.0, idle_nap: false, last_was_sleep: false,
            bubble_ticks: 0, eat_ticks: 0, pending_alert: None, after_fall_alert: None, prey: None, hunt_area: None, away_edge: 1,
            corner: corner.into(), rng: Rng::new(seed), last_purr: -1_000_000,
        };
        let (lo, hi) = c.strip(a);
        c.x = lo + (hi - lo - c.w) * c.rng.f();
        c.y = a.bottom - a.height() * 0.35;
        c.facing = c.rng.n(2);
        c.px = c.x; c.py = c.y;
        c
    }
    pub fn set_scale(&mut self, scale: i32) {
        let cx = self.x + self.w / 2.0;
        self.s = scale.max(1);
        self.w = (crate::art::W * self.s) as f64; self.h = ((crate::art::H + crate::art::HEAD_ROOM) * self.s) as f64;
        self.x = cx - self.w / 2.0; self.px = self.x;
    }
    fn sf(&self) -> f64 { self.s as f64 }
    pub fn center_x(&self) -> f64 { self.x + self.w / 2.0 }
    fn grounded(&self) -> bool { self.state != State::Fall && self.state != State::Held }
    pub fn on_chase(&self) -> bool { matches!(self.state, State::Hunt | State::Away | State::Return) }
    pub fn moving(&self) -> bool {
        self.dragging || matches!(self.state, State::Walk | State::Run | State::Fall | State::Hunt | State::Return | State::Held) || self.vx.abs() > 0.01
    }
    pub fn strip(&self, a: Area) -> (f64, f64) {
        let w = (a.width() * 0.26).max(self.w * 5.0);
        match self.corner.as_str() {
            "left" => { let l = a.left + (a.width() * 0.12).min(160.0); (l, l + w) }
            "free" => (a.left, a.right),
            _ => (a.right - w, a.right),
        }
    }
    pub fn at_home(&self, a: Area) -> bool { let (lo, hi) = self.strip(a); self.x >= lo - 2.0 && self.x + self.w <= hi + 2.0 }
    fn home_target(&mut self, a: Area) -> f64 { let (lo, hi) = self.strip(a); lo + self.w / 2.0 + self.rng.f() * (hi - lo - self.w).max(1.0) }
    fn go(&mut self, st: State, t: i32) { self.last_was_sleep = self.state == State::Sleep; self.state = st; self.state_ticks = t; self.anim = 0; }
    pub fn say(&mut self, text: &str, t30: i32) { self.bubble = Some(text.into()); self.bubble_ticks = ticks(t30); }

    /// Smooth horizontal move toward target_x at top speed `sp` (px per step).
    /// Speeds up gently, slows down before arriving. Returns true when arrived.
    fn ease_to(&mut self, sp: f64) -> bool {
        let d = self.target_x - self.center_x();
        let arrive = sp * 10.0;                                   // start braking ~10 steps out
        let want = d.signum() * sp * (d.abs() / arrive).min(1.0).max(0.15);
        self.vx += (want - self.vx) * 0.16;                       // ease in/out
        if d.abs() <= sp.max(1.0) * 0.6 && self.vx.abs() < sp * 0.5 { self.vx = 0.0; return true; }
        self.x += self.vx;
        self.stride += self.vx.abs();
        if self.vx.abs() > 0.05 { self.facing = if self.vx >= 0.0 { 0 } else { 1 }; }
        false
    }
    fn walk_frame(&self, per_frame_px: f64) -> Fr { Fr::walk((self.stride / (per_frame_px * self.sf())) as usize) }
    fn run_frame(&self, per_frame_px: f64) -> Fr { Fr::run((self.stride / (per_frame_px * self.sf())) as usize) }

    pub fn ask(&mut self, w: Want, a: Area, ev: &mut Vec<Event>, env: &Env) {
        if self.dragging { return; }
        self.want = w;
        if self.state == State::Sleep { self.idle_nap = false; }
        if !self.at_home(a) { self.target_x = self.home_target(a); self.go(State::Walk, ticks(30 * 12)); } else { self.go(State::Sit, ticks(30 * 6)); }
        self.say(if w == Want::Food { "Food? :3" } else { "Play? :3" }, 30 * 8);
        if env.sound && !env.quiet { ev.push(if w == Want::Food { Event::Sound("meow-hungry") } else { Event::Meow }); }
    }
    pub fn clear_want(&mut self) { self.want = Want::None; }
    pub fn sulk(&mut self) { self.want = Want::None; self.say("hmph", 40); self.go(State::Sleep, ticks(30 * 60)); }
    pub fn feed(&mut self, ev: &mut Vec<Event>, sound: bool) {
        self.want = Want::None; self.eat_ticks = ticks(30 * 5);
        self.go(State::Eat, self.eat_ticks); self.say("nom nom", 30 * 3);
        if sound { ev.push(Event::Sound("mrrp")); }
    }
    /// Pip showed up: chase it (not while covering a password box or alerting).
    pub fn start_hunt(&mut self, pip: usize, a: Area, leave: bool) -> bool {
        if self.dragging || self.state == State::Cover || self.state == State::Alert { return false; }
        if self.on_chase() && !leave { return false; }
        self.prey = Some(pip); self.hunt_area = Some(a); self.leaving |= leave; self.idle_nap = false; self.want = Want::None;
        self.say(if leave { "!!" } else { "!" }, 20); self.go(State::Hunt, ticks(30 * 40));
        true
    }
    pub fn alert(&mut self, text: &str, screen_x: Option<f64>, jump: bool, a: Area) {
        if self.dragging { return; }
        if let Some(sx) = screen_x {
            self.target_x = sx.max(a.left + self.w / 2.0).min((a.right - self.w / 2.0).max(a.left + self.w / 2.0));
            if (self.target_x - self.center_x()).abs() > 30.0 * self.sf() { self.go(State::Run, ticks(30 * 6)); self.say("!", 20); self.pending_alert = Some(text.into()); return; }
        }
        self.start_alert(text, jump, a);
    }
    fn start_alert(&mut self, text: &str, jump: bool, a: Area) {
        self.pending_alert = None;
        self.go(State::Alert, ticks(30 * 4)); self.say(text, 30 * 5);
        if jump { self.vy = -5.0 * self.sf() * K; self.y = a.bottom - self.h - 1.0; self.go(State::Fall, 0); self.after_fall_alert = Some(text.into()); }
    }
    pub fn force(&mut self, st: State, a: Area, ev: &mut Vec<Event>, sound: bool) {
        match st {
            State::Sleep => self.go(st, ticks(30 * 30)),
            State::Meow => self.do_meow(ev, sound),
            _ => { self.target_x = self.home_target(a); self.go(st, ticks(90)); }
        }
    }
    fn do_meow(&mut self, ev: &mut Vec<Event>, sound: bool) {
        self.go(State::Meow, ticks(36));
        let words = ["Meow!", "Mew!", "Meow~", "Mrrow!"]; let w = words[self.rng.n(4) as usize]; self.say(w, 36);
        if sound { ev.push(Event::Meow); }
    }
    /// click on the cat
    pub fn tap(&mut self, ev: &mut Vec<Event>, sound: bool) -> bool {
        if self.want == Want::Food { self.feed(ev, sound); return false; }
        if self.want == Want::Play { self.want = Want::None; self.say("yay!", 30); return true; }   // true = open games
        self.idle_nap = false; self.do_meow(ev, sound); false
    }
    pub fn purr(&mut self, now_ms: i64, ev: &mut Vec<Event>, sound: bool) {
        if now_ms - self.last_purr < 4000 || !self.grounded() || self.state == State::Hunt { return; }
        self.last_purr = now_ms;
        self.say("purr <3", 45);
        if self.state != State::Sleep { self.go(State::Sit, ticks(90)); self.blink = ticks(40); }
        if sound { ev.push(Event::Sound("purr")); }
    }
    pub fn begin_drag(&mut self) { self.dragging = true; self.idle_nap = false; self.go(State::Held, 0); self.bubble = None; }
    pub fn drag_to(&mut self, x: f64, y: f64) { self.x = x; self.y = y; self.px = x; self.py = y; }
    /// throw velocity in px per second
    pub fn end_drag(&mut self, vx_ps: f64, vy_ps: f64) {
        self.dragging = false;
        let s = self.sf();
        self.vx = (vx_ps / HZ).clamp(-12.0 * s * K, 12.0 * s * K); self.vy = (vy_ps / HZ).clamp(-8.0 * s * K, 4.0 * s * K);
        self.go(State::Fall, 0);
    }

    /// one logic step at HZ. `pips` = the running Pips (by index).
    pub fn step(&mut self, a: Area, env: &Env, pips: &mut [PipRun], ev: &mut Vec<Event>) {
        self.px = self.x; self.py = self.y;
        let wa = if self.on_chase() { self.hunt_area.unwrap_or(a) } else { a };
        let s = self.sf();
        let ground = wa.bottom - self.h;
        self.anim += 1;
        if self.bubble_ticks > 0 { self.bubble_ticks -= 1; if self.bubble_ticks == 0 { self.bubble = None; } }
        if self.dragging { self.state = State::Held; self.frame = if (self.anim / 24) % 2 == 0 { Fr::Held } else { Fr::Fall }; return; }

        if self.grounded() && self.state != State::Alert && self.state != State::Eat && !self.on_chase() {
            if env.password { if self.state != State::Cover { self.go(State::Cover, 0); self.bubble = None; } }
            else if self.state == State::Cover { self.go(State::Sit, ticks(30)); }
            else if env.idle_nap { if self.state != State::Sleep { self.go(State::Sleep, i32::MAX / 2); self.idle_nap = true; } }
            else if self.idle_nap && self.state == State::Sleep { self.idle_nap = false; self.go(State::Sit, ticks(60)); self.say("*yawn*", 40); }
            else if env.typing && self.state != State::Run { if self.state != State::Type { self.go(State::Type, 0); } }
            else if self.state == State::Type { self.go(State::Sit, ticks(45)); }
        }

        let (mx, my) = env.mouse;
        let dmx = mx - self.center_x();
        let mouse_near = mx >= wa.left && mx <= wa.right && my >= wa.top && my < wa.bottom + 60.0 * s;
        let chase_now = env.follow_pointer && env.mouse_active && mouse_near
            && !matches!(self.state, State::Type | State::Cover | State::Alert | State::Eat) && !self.on_chase() && !self.idle_nap && self.want == Want::None;

        match self.state {
            State::Fall => {
                self.vy += 0.35 * s * K * K;
                self.x += self.vx; self.y += self.vy; self.vx *= 0.98f64.powf(K);
                if self.x < wa.left { self.x = wa.left; self.vx = -self.vx * 0.5; }
                if self.x > wa.right - self.w { self.x = wa.right - self.w; self.vx = -self.vx * 0.5; }
                if self.y >= ground {
                    self.y = ground; self.vx = 0.0; self.vy = 0.0;
                    if let Some(t) = self.after_fall_alert.take() { self.go(State::Alert, ticks(30 * 4)); self.say(&t, 30 * 5); }
                    else { let n = ticks(60 + self.rng.n(60)); self.go(State::Sit, n); self.say("Mrrp!", 30); }
                }
                self.frame = Fr::Fall;
            }
            State::Held => self.go(State::Fall, 0),
            State::Eat => {
                self.y = ground; self.frame = if (self.anim / 12) % 2 == 0 { Fr::Blink } else { Fr::Meow };
                self.state_ticks -= 1;
                if self.state_ticks <= 0 { self.go(State::Sit, ticks(60)); self.say("purr~", 40); if env.sound { ev.push(Event::Sound("purr")); } }
            }
            State::Groom => {
                self.y = ground; self.frame = if (self.anim / 14) % 2 == 0 { Fr::Cover } else { Fr::Blink };
                self.state_ticks -= 1; if self.state_ticks <= 0 { let n = ticks(60 + self.rng.n(60)); self.go(State::Sit, n); }
            }
            State::Hunt => {
                self.y = wa.bottom - self.h;
                match self.prey.and_then(|i| pips.get_mut(i)) {
                    None => self.go(State::Sit, ticks(60)),
                    Some(pip) => {
                        let before = self.x; let mut close = false;
                        let mut x = self.x;
                        let off = hunt_step(&mut x, self.w, pip, wa, s, &mut close);
                        // ease the hunt too: blend toward the hunt position
                        let step = x - before; self.vx += (step - self.vx) * 0.35; self.x = before + self.vx;
                        if !pip.gone && (pip.center() - self.center_x()).abs() < 4.0 * s { self.x = x; }
                        self.stride += self.vx.abs();
                        if close && pip.sniffing() && self.bubble_ticks == 0 { let t = if self.rng.n(2) == 0 { "so close!" } else { "!!" }; self.say(t, 25); }
                        if self.vx.abs() > 0.05 { self.facing = if self.vx > 0.0 { 0 } else { 1 }; }
                        self.state_ticks -= 1;
                        if off || self.state_ticks <= 0 {
                            self.away_edge = pip.exit_edge; self.prey = None; self.bubble = None; self.vx = 0.0;
                            self.hidden = true; ev.push(Event::Hide);
                            let t = if self.leaving { ticks(30) } else { ticks(30 * (3 + self.rng.n(4))) };
                            self.go(State::Away, t);
                        }
                    }
                }
                self.frame = self.run_frame(6.0);
            }
            State::Away => {
                self.state_ticks -= 1;
                if self.state_ticks > 0 { return; }
                if self.leaving { ev.push(Event::Left); return; }
                self.x = if self.away_edge < 0 { wa.left - self.w } else { wa.right };
                self.px = self.x;
                self.y = wa.bottom - self.h; self.py = self.y;
                self.target_x = self.home_target(wa);
                self.hidden = false; ev.push(Event::Show);
                self.go(State::Return, ticks(30 * 30));
                let t = match self.rng.n(3) { 0 => "Got it! :3", 1 => "next time!", _ => "it got away" }; self.say(t, 50);
                if self.rng.n(3) == 0 && env.sound && !env.quiet { ev.push(Event::Sound("chirp")); }
            }
            State::Return => {
                self.y = wa.bottom - self.h;
                let arrived = self.ease_to(1.1 * s * K);
                self.state_ticks -= 1;
                if arrived || self.state_ticks <= 0 { self.x = self.x.max(wa.left).min((wa.right - self.w).max(wa.left)); let n = ticks(60 + self.rng.n(90)); self.go(State::Sit, n); }
                self.frame = self.walk_frame(4.4);
            }
            State::Sleep => {
                self.y = ground; self.frame = if (self.anim / 70) % 2 == 0 { Fr::Sleep0 } else { Fr::Sleep1 };
                if !self.idle_nap { self.state_ticks -= 1; if self.state_ticks <= 0 { self.go(State::Sit, ticks(90)); self.say("*yawn*", 40); } }
            }
            State::Meow => { self.y = ground; self.frame = Fr::Meow; self.state_ticks -= 1; if self.state_ticks <= 0 { let n = ticks(60 + self.rng.n(90)); self.go(State::Sit, n); } }
            State::Type => { self.y = ground; self.frame = if (self.anim / 8) % 2 == 0 { Fr::Type0 } else { Fr::Type1 }; }
            State::Cover => { self.y = ground; self.frame = Fr::Cover; }
            State::Alert => {
                self.y = ground; self.frame = if (self.anim / 16) % 2 == 0 { Fr::Alert0 } else { Fr::Alert1 };
                self.state_ticks -= 1; if self.state_ticks <= 0 { self.go(State::Sit, ticks(60)); }
            }
            State::Run => {
                self.y = ground;
                if chase_now && self.pending_alert.is_none() { self.target_x = mx; self.state_ticks = self.state_ticks.max(ticks(30 * 2)); }
                let sp = 2.0 * s * K;
                let arrived = self.ease_to(sp) || (self.target_x - self.center_x()).abs() <= 4.0 * s && self.vx.abs() < sp * 0.4;
                self.state_ticks -= 1;
                if arrived || self.state_ticks <= 0 {
                    self.vx *= 0.5;
                    if let Some(t) = self.pending_alert.clone() { self.start_alert(&t, false, wa); }
                    else {
                        let near = (self.target_x - self.center_x()).abs() <= sp + 4.0 * s;
                        let n = ticks(60 + self.rng.n(120)); self.go(State::Sit, n);
                        if near && chase_now { self.say("<3", 25); }
                    }
                }
                self.frame = self.run_frame(6.0);
            }
            State::Walk => {
                self.y = ground;
                if chase_now { self.start_chase(mx); }
                else {
                    let arrived = self.ease_to(0.45 * s * K);
                    self.state_ticks -= 1;
                    if arrived || self.state_ticks <= 0 { let n = ticks(60 + self.rng.n(150)); self.go(State::Sit, n); }
                    self.frame = self.walk_frame(2.7);
                }
            }
            State::Sit => {
                self.y = ground;
                // finish braking smoothly after a run/walk ended
                if self.vx.abs() > 0.02 { self.x += self.vx; self.stride += self.vx.abs(); self.vx *= 0.8; } else { self.vx = 0.0; }
                if chase_now && dmx.abs() > 10.0 * s { self.start_chase(mx); }
                else {
                    if env.mouse_active && mouse_near { self.facing = if dmx >= 0.0 { 0 } else { 1 }; }
                    if self.blink > 0 { self.blink -= 1; } else { self.next_blink -= 1; if self.next_blink <= 0 { self.blink = ticks(5); self.next_blink = ticks(60 + self.rng.n(120)); } }
                    self.frame = if self.blink > 0 { Fr::Blink } else { Fr::Sit };
                    self.state_ticks -= 1;
                    if self.state_ticks <= 0 { self.pick_next(wa); }
                }
            }
        }
        if self.state == State::Away { return; }
        if !self.on_chase() { self.x = self.x.max(wa.left).min((wa.right - self.w).max(wa.left)); }
    }

    fn start_chase(&mut self, mouse_x: f64) {
        if self.state != State::Run { self.say("!", 18); }
        self.target_x = mouse_x; self.go(State::Run, ticks(30 * 8));
    }
    fn pick_next(&mut self, a: Area) {
        let r = self.rng.f();
        if !self.at_home(a) { self.target_x = self.home_target(a); self.go(State::Walk, ticks(30 * 20)); return; }
        if self.want != Want::None {
            self.go(State::Sit, ticks(30 * 4));
            if self.rng.n(3) == 0 { let t = if self.want == Want::Food { "Food? :3" } else { "Play? :3" }; self.say(t, 60); }
            return;
        }
        if r < 0.45 { self.target_x = self.home_target(a); let n = ticks(30 * (6 + self.rng.n(10))); self.go(State::Walk, n); }
        else if r < 0.62 || self.last_was_sleep { let n = ticks(30 * (3 + self.rng.n(6))); self.go(State::Sit, n); }
        else if r < 0.74 { let n = ticks(30 * (3 + self.rng.n(4))); self.go(State::Groom, n); }
        else if r < 0.92 { let n = ticks(30 * (20 + self.rng.n(40))); self.go(State::Sleep, n); }
        else { self.target_x = self.home_target(a); self.go(State::Run, ticks(30 * 4)); }
    }
    /// time step for the "z"s of a sleeping cat (0..2)
    pub fn zz_phase(&self) -> i32 { ((self.anim / 30) % 3) as i32 }
    pub fn eating(&self) -> bool { self.state == State::Eat }
    pub fn yarn_spin(&self) -> f64 { self.anim as f64 / 20.0 }
}

// ---------------- needs ----------------
pub struct Needs { pub wanting: Want, pub asks_left: i32, since_ask: f64, sulk: f64 }
pub enum NeedsOut { Nothing, Ask(Want), Sulk }
impl Needs {
    pub fn new() -> Needs { Needs { wanting: Want::None, asks_left: 0, since_ask: 0.0, sulk: 0.0 } }
    /// once a second. meal/play = active minutes since the last meal/play (kept in settings)
    #[allow(clippy::too_many_arguments)]
    pub fn tick(&mut self, on: bool, active_s: f64, elapsed_s: f64, quiet: bool, meal: &mut f64, play: &mut f64, hunger_min: f64, play_min: f64) -> NeedsOut {
        if !on { self.wanting = Want::None; return NeedsOut::Nothing; }
        let am = active_s / 60.0; *meal += am; *play += am;
        if self.wanting == Want::None {
            if quiet { return NeedsOut::Nothing; }
            if *meal >= hunger_min { return self.start(Want::Food); }
            if *play >= play_min { return self.start(Want::Play); }
            return NeedsOut::Nothing;
        }
        self.since_ask += am;
        if self.wanting == Want::Play {
            self.sulk += elapsed_s / 60.0;
            if self.sulk >= 5.0 { self.wanting = Want::None; *play = play_min * 0.5; return NeedsOut::Sulk; }
        }
        if !quiet && self.asks_left > 0 && self.since_ask >= 15.0 { self.since_ask = 0.0; self.asks_left -= 1; return NeedsOut::Ask(self.wanting); }
        NeedsOut::Nothing
    }
    fn start(&mut self, w: Want) -> NeedsOut { self.wanting = w; self.asks_left = 2; self.since_ask = 0.0; self.sulk = 0.0; NeedsOut::Ask(w) }
    pub fn feed(&mut self, meal: &mut f64, play: &mut f64, play_min: f64) { *meal = 0.0; *play = play.max(play_min * 0.9); if self.wanting == Want::Food { self.wanting = Want::None; } }
    pub fn played(&mut self, play: &mut f64) { *play = 0.0; if self.wanting == Want::Play { self.wanting = Want::None; } }
}

// ---------------- occasions ----------------
pub struct Occasion { pub id: &'static str, pub acc: Accessory, pub wall_light: &'static str, pub wall_dark: &'static str }
/// Christmas 18 to 25 Dec, New Year 26 Dec to 5 Jan (the owner's choice). Same calendar as CatPet
/// and the shell (src/background/utils/feline.rs).
pub fn occasion_on(month: u32, day: u32) -> Option<Occasion> {
    let v = month * 100 + day;
    if (1218..=1225).contains(&v) {
        return Some(Occasion { id: "christmas", acc: Accessory::SantaHat, wall_light: "@catos/wallpaper-christmas-day", wall_dark: "@catos/wallpaper-christmas-night" });
    }
    if (1226..=1231).contains(&v) || (101..=105).contains(&v) {
        return Some(Occasion { id: "newyear", acc: Accessory::PartyHat, wall_light: "@catos/wallpaper-newyear-day", wall_dark: "@catos/wallpaper-newyear-night" });
    }
    None
}

/// New Year's Eve countdown line for the cat's speech bubble at this local time, or None.
/// 31 Dec: every half hour from 6 PM, every 10 minutes after 11 PM, every minute from 11:55,
/// 10..1 in the last ten seconds; 1 Jan just after midnight: "Happy New Year <year>!".
/// The caller says a line once, when it changes.
pub fn new_year_line(year: i32, month: u32, day: u32, h: u32, mi: u32, s: u32) -> Option<String> {
    if month == 1 && day == 1 && h == 0 && mi < 2 { return Some(format!("Happy New Year {year}!")); }
    if month != 12 || day != 31 || h < 18 { return None; }
    let next = year + 1;
    let left_min = 24 * 60 - (h * 60 + mi);   // whole minutes until midnight, counting this one
    if h == 23 && mi == 59 && s >= 50 { return Some(format!("{}", 60 - s)); }
    if h == 23 && mi >= 55 { return Some(if left_min == 1 { format!("1 minute to {next}!") } else { format!("{left_min} minutes to {next}!") }); }
    if h == 23 && mi % 10 == 0 { return Some(format!("{left_min} minutes to {next}!")); }
    if h < 23 && mi % 30 == 0 {
        let (hh, mm) = (left_min / 60, left_min % 60);
        let hrs = if hh == 1 { "1 hour".to_string() } else { format!("{hh} hours") };
        return Some(if mm == 0 { format!("{hrs} to {next}!") } else { format!("{hrs} {mm} min to {next}!") });
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;
    fn area() -> Area { Area { left: 0.0, top: 0.0, right: 1920.0, bottom: 1040.0 } }
    fn env() -> Env { Env { mouse: (0.0, 0.0), mouse_active: false, follow_pointer: true, password: false, idle_nap: false, typing: false, sound: false, quiet: false } }

    #[test]
    fn falls_lands_and_sits() {
        let mut c = Cat::new("Black", 3, 7, area(), "right"); let mut ev = vec![];
        for _ in 0..600 { c.step(area(), &env(), &mut [], &mut ev); }
        assert_eq!(c.y, area().bottom - c.h);
        assert!(matches!(c.state, State::Sit | State::Walk | State::Groom | State::Sleep | State::Run));
    }

    #[test]
    fn follows_the_pointer_in_small_even_steps() {
        let mut c = Cat::new("Black", 3, 1, area(), "right"); let mut ev = vec![];
        for _ in 0..600 { c.step(area(), &env(), &mut [], &mut ev); }
        let mut e = env(); e.mouse = (200.0, 1000.0); e.mouse_active = true;
        let mut steps = vec![];
        for _ in 0..900 { let before = c.x; c.step(area(), &e, &mut [], &mut ev); steps.push((c.x - before).abs()); }
        let max = steps.iter().cloned().fold(0.0, f64::max);
        assert!(max <= 3.0 + 1e-9, "max step {max} px (2.9.3: 6 px)");
        assert!((c.center_x() - 200.0).abs() < 40.0, "reached the pointer: {}", c.center_x());
        // eases: the first steps are smaller than top speed
        let first_moving = steps.iter().position(|s| *s > 0.0).unwrap();
        assert!(steps[first_moving] < 1.5, "starts gently");
    }

    #[test]
    fn walk_frames_follow_distance() {
        let mut c = Cat::new("Black", 3, 3, area(), "free"); let mut ev = vec![];
        c.state = State::Walk; c.state_ticks = 10_000; c.target_x = c.center_x() + 500.0;
        let mut changes = 0; let mut last = c.frame; let mut dist = 0.0;
        for _ in 0..400 { let b = c.x; c.step(area(), &env(), &mut [], &mut ev); dist += (c.x - b).abs(); if c.frame != last { changes += 1; last = c.frame; } }
        let per = dist / changes.max(1) as f64;
        assert!((per - 2.7 * 3.0).abs() < 3.0, "about one walk frame per 8 px, got {per}");
    }

    #[test]
    fn chase_and_return() {
        let a = area(); let mut c = Cat::new("Black", 3, 9, a, "right"); let mut ev = vec![];
        for _ in 0..600 { c.step(a, &env(), &mut [], &mut ev); }
        let mut pips = vec![PipRun::roam(a, 3, true, Rng::new(5))];
        assert!(c.start_hunt(0, a, false));
        let mut seen = vec![];
        for _ in 0..(60 * 90) {
            for p in pips.iter_mut() { p.step(); }
            c.step(a, &env(), &mut pips, &mut ev);
            if seen.last() != Some(&c.state) { seen.push(c.state); }
            if c.state == State::Sit && seen.contains(&State::Return) { break; }
        }
        assert!(seen.contains(&State::Hunt) && seen.contains(&State::Away) && seen.contains(&State::Return), "{seen:?}");
        assert!(ev.contains(&Event::Hide) && ev.contains(&Event::Show));
    }

    #[test]
    fn send_away_leaves() {
        let a = area(); let mut c = Cat::new("Black", 3, 9, a, "right"); let mut ev = vec![];
        for _ in 0..600 { c.step(a, &env(), &mut [], &mut ev); }
        let mut pips = vec![PipRun::lure(a, 3, c.center_x(), Rng::new(2))];
        assert!(c.start_hunt(0, a, true));
        for _ in 0..(60 * 60) { for p in pips.iter_mut() { p.step(); } c.step(a, &env(), &mut pips, &mut ev); if ev.contains(&Event::Left) { break; } }
        assert!(ev.contains(&Event::Left));
    }

    #[test]
    fn pip_steps_are_half_of_catpet() {
        let a = area(); let mut p = PipRun::roam(a, 3, false, Rng::new(1)); let mut max: f64 = 0.0;
        loop { let b = p.x; if !p.step() { break; } max = max.max((p.x - b).abs()); }
        assert!(max <= 8.0, "Pip max {max} px per step (2.9.3: 16 px)");
    }

    #[test]
    fn password_cover_and_nap() {
        let a = area(); let mut c = Cat::new("Black", 3, 4, a, "right"); let mut ev = vec![];
        for _ in 0..600 { c.step(a, &env(), &mut [], &mut ev); }
        let mut e = env(); e.password = true; c.step(a, &e, &mut [], &mut ev); assert_eq!(c.state, State::Cover);
        e.password = false; c.step(a, &e, &mut [], &mut ev); assert_eq!(c.state, State::Sit);
        e.idle_nap = true; c.step(a, &e, &mut [], &mut ev); assert_eq!(c.state, State::Sleep);
    }

    #[test]
    fn needs_ask_and_sulk() {
        let mut n = Needs::new(); let (mut meal, mut play) = (0.0, 0.0);
        assert!(matches!(n.tick(true, 60.0 * 121.0, 1.0, false, &mut meal, &mut play, 120.0, 180.0), NeedsOut::Ask(Want::Food)));
        n.feed(&mut meal, &mut play, 180.0); assert_eq!(n.wanting, Want::None);
        play = 200.0; assert!(matches!(n.tick(true, 0.0, 1.0, false, &mut meal, &mut play, 120.0, 180.0), NeedsOut::Ask(Want::Play)));
        let mut sulked = false; for _ in 0..400 { if let NeedsOut::Sulk = n.tick(true, 0.0, 1.0, false, &mut meal, &mut play, 120.0, 180.0) { sulked = true; break; } }
        assert!(sulked);
    }

    #[test]
    fn christmas_dates() {
        assert_eq!(occasion_on(12, 24).unwrap().id, "christmas"); assert_eq!(occasion_on(12, 25).unwrap().id, "christmas");
        assert_eq!(occasion_on(12, 26).unwrap().id, "newyear"); assert_eq!(occasion_on(1, 1).unwrap().id, "newyear");
        assert_eq!(occasion_on(1, 5).unwrap().acc, Accessory::PartyHat);
        assert!(occasion_on(12, 17).is_none()); assert!(occasion_on(1, 6).is_none());
    }

    #[test]
    fn new_year_countdown() {
        assert_eq!(new_year_line(2026, 12, 31, 17, 30, 0), None);
        assert_eq!(new_year_line(2026, 12, 31, 18, 0, 0).as_deref(), Some("6 hours to 2027!"));
        assert_eq!(new_year_line(2026, 12, 31, 21, 30, 5).as_deref(), Some("2 hours 30 min to 2027!"));
        assert_eq!(new_year_line(2026, 12, 31, 22, 30, 0).as_deref(), Some("1 hour 30 min to 2027!"));
        assert_eq!(new_year_line(2026, 12, 31, 22, 15, 0), None);
        assert_eq!(new_year_line(2026, 12, 31, 23, 0, 0).as_deref(), Some("60 minutes to 2027!"));
        assert_eq!(new_year_line(2026, 12, 31, 23, 40, 0).as_deref(), Some("20 minutes to 2027!"));
        assert_eq!(new_year_line(2026, 12, 31, 23, 41, 0), None);
        assert_eq!(new_year_line(2026, 12, 31, 23, 57, 30).as_deref(), Some("3 minutes to 2027!"));
        assert_eq!(new_year_line(2026, 12, 31, 23, 59, 10).as_deref(), Some("1 minute to 2027!"));
        assert_eq!(new_year_line(2026, 12, 31, 23, 59, 50).as_deref(), Some("10"));
        assert_eq!(new_year_line(2026, 12, 31, 23, 59, 59).as_deref(), Some("1"));
        assert_eq!(new_year_line(2027, 1, 1, 0, 0, 3).as_deref(), Some("Happy New Year 2027!"));
        assert_eq!(new_year_line(2027, 1, 1, 0, 2, 0), None);
        assert_eq!(new_year_line(2026, 12, 30, 23, 59, 55), None);
    }
}
