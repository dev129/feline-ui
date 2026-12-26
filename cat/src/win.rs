//! Windows side of the native cat: per-pixel-alpha layered windows drawn with
//! UpdateLayeredWindow, a frame loop paced by DwmFlush (the display's own refresh), the tray
//! icon and menu, and the small watchers (typing, password box, approval alerts).
//! Window procedures only queue input; all state lives in the main loop.

use std::cell::RefCell;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::{Duration, Instant, SystemTime};

use windows::Win32::Foundation::*;
use windows::Win32::Graphics::Dwm::DwmFlush;
use windows::Win32::Graphics::Gdi::*;
use windows::Win32::Media::Audio::*;
use windows::Win32::System::Com::{COINIT_APARTMENTTHREADED, CoInitializeEx};
use windows::Win32::System::Diagnostics::ToolHelp::*;
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::System::Registry::*;
use windows::Win32::System::SystemInformation::GetTickCount;
use windows::Win32::System::Threading::{CreateMutexW, GetCurrentProcessId};
use windows::Win32::System::Variant::{VARIANT, VT_I4};
use windows::Win32::UI::Accessibility::*;
use windows::Win32::UI::HiDpi::*;
use windows::Win32::UI::Input::KeyboardAndMouse::*;
use windows::Win32::UI::Shell::*;
use windows::Win32::UI::WindowsAndMessaging::*;
use windows::core::{PCWSTR, w};

use crate::art::{self, Accessory, Img};
use crate::logic::{self, Area, Cat, Env, Event, Needs, NeedsOut, PipRun, Rng, State, Want};
use crate::settings::Ini;

// ---------------------------------------------------------------- input queue
enum Input { Down(u64, POINT), Move(u64, POINT), Up(u64, POINT), Menu(Option<u64>, POINT), Hover(u64), TrayClick, TrayDouble, Flash(HWND), DesktopSwitch }
thread_local! { static INPUT: RefCell<Vec<Input>> = const { RefCell::new(Vec::new()) }; }
fn push(i: Input) { INPUT.with(|q| q.borrow_mut().push(i)); }
static PASSWORD: AtomicBool = AtomicBool::new(false);
static SHELL_MSG: std::sync::atomic::AtomicU32 = std::sync::atomic::AtomicU32::new(0);
const WM_TRAY: u32 = WM_APP + 1;
const WM_MOUSEHOVER_: u32 = 0x02A1;
const HSHELL_FLASH_: usize = 0x8006;

fn wide(s: &str) -> Vec<u16> { s.encode_utf16().chain(std::iter::once(0)).collect() }
fn cursor() -> POINT { let mut p = POINT::default(); unsafe { let _ = GetCursorPos(&mut p); } p }
fn now_ms() -> i64 { unsafe { GetTickCount() as i64 } }

unsafe extern "system" fn cat_proc(h: HWND, msg: u32, wp: WPARAM, lp: LPARAM) -> LRESULT {
    let id = unsafe { GetWindowLongPtrW(h, GWLP_USERDATA) } as u64;
    match msg {
        WM_LBUTTONDOWN => { unsafe { SetCapture(h); } push(Input::Down(id, cursor())); LRESULT(0) }
        WM_MOUSEMOVE => {
            let mut t = TRACKMOUSEEVENT { cbSize: std::mem::size_of::<TRACKMOUSEEVENT>() as u32, dwFlags: TME_HOVER, hwndTrack: h, dwHoverTime: 400 };
            unsafe { let _ = TrackMouseEvent(&mut t); }
            push(Input::Move(id, cursor())); LRESULT(0)
        }
        WM_LBUTTONUP => { unsafe { let _ = ReleaseCapture(); } push(Input::Up(id, cursor())); LRESULT(0) }
        WM_RBUTTONUP => { push(Input::Menu(Some(id), cursor())); LRESULT(0) }
        WM_MOUSEHOVER_ => { push(Input::Hover(id)); LRESULT(0) }
        WM_MOUSEACTIVATE => LRESULT(MA_NOACTIVATE as isize),
        _ => unsafe { DefWindowProcW(h, msg, wp, lp) },
    }
}

unsafe extern "system" fn host_proc(h: HWND, msg: u32, wp: WPARAM, lp: LPARAM) -> LRESULT {
    if msg == WM_TRAY {
        match (lp.0 as u32) & 0xFFFF { WM_LBUTTONUP | WM_RBUTTONUP => push(Input::TrayClick), WM_LBUTTONDBLCLK => push(Input::TrayDouble), _ => {} }
        return LRESULT(0);
    }
    let sm = SHELL_MSG.load(Ordering::Relaxed);
    if sm != 0 && msg == sm {
        if (wp.0 & 0xFFFF) == (HSHELL_FLASH_ & 0xFFFF) && lp.0 != 0 { push(Input::Flash(HWND(lp.0 as *mut _))); }
        return LRESULT(0);
    }
    unsafe { DefWindowProcW(h, msg, wp, lp) }
}

unsafe extern "system" fn focus_event(_h: HWINEVENTHOOK, _ev: u32, hwnd: HWND, obj: i32, child: i32, _t: u32, _tm: u32) {
    // only the "is this a password box" flag is read, never the text or name
    let mut acc: Option<IAccessible> = None;
    let mut var = VARIANT::default();
    let ok = unsafe { AccessibleObjectFromEvent(hwnd, obj as u32, child as u32, &mut acc, &mut var) }.is_ok();
    let mut pw = false;
    if ok && let Some(a) = acc {
        if let Ok(st) = unsafe { a.get_accState(&var) } {
            unsafe { if st.Anonymous.Anonymous.vt == VT_I4 { pw = (st.Anonymous.Anonymous.Anonymous.lVal as u32 & STATE_SYSTEM_PROTECTED) != 0; } }
        }
    }
    PASSWORD.store(pw, Ordering::Relaxed);
}
unsafe extern "system" fn desktop_event(_h: HWINEVENTHOOK, _ev: u32, _hwnd: HWND, _o: i32, _c: i32, _t: u32, _tm: u32) { push(Input::DesktopSwitch); }

// ---------------------------------------------------------------- a layered window
struct Layer { hwnd: HWND, dc: HDC, bmp: HBITMAP, old: HGDIOBJ, bits: *mut u32, w: i32, h: i32, shown: bool, pos: POINT }
impl Layer {
    fn new(class: PCWSTR, w: i32, h: i32, click_through: bool, id: u64) -> Layer {
        unsafe {
            let mut ex = WS_EX_LAYERED | WS_EX_TOOLWINDOW | WS_EX_TOPMOST | WS_EX_NOACTIVATE;
            if click_through { ex |= WS_EX_TRANSPARENT; }
            let hwnd = CreateWindowExW(ex, class, w!("Cat"), WS_POPUP, -10000, -10000, w, h, None, None, GetModuleHandleW(None).ok().map(|m| m.into()), None).unwrap_or_default();
            SetWindowLongPtrW(hwnd, GWLP_USERDATA, id as isize);
            let mut l = Layer { hwnd, dc: HDC::default(), bmp: HBITMAP::default(), old: HGDIOBJ::default(), bits: std::ptr::null_mut(), w: 0, h: 0, shown: false, pos: POINT { x: -10000, y: -10000 } };
            l.resize(w, h); l
        }
    }
    fn resize(&mut self, w: i32, h: i32) {
        unsafe {
            if !self.dc.is_invalid() { SelectObject(self.dc, self.old); let _ = DeleteObject(self.bmp.into()); let _ = DeleteDC(self.dc); }
            let screen = GetDC(None);
            self.dc = CreateCompatibleDC(Some(screen));
            ReleaseDC(None, screen);
            let bi = BITMAPINFO { bmiHeader: BITMAPINFOHEADER { biSize: std::mem::size_of::<BITMAPINFOHEADER>() as u32, biWidth: w, biHeight: -h, biPlanes: 1, biBitCount: 32, biCompression: BI_RGB.0, ..Default::default() }, ..Default::default() };
            let mut bits: *mut core::ffi::c_void = std::ptr::null_mut();
            self.bmp = CreateDIBSection(Some(self.dc), &bi, DIB_RGB_COLORS, &mut bits, None, 0).unwrap_or_default();
            self.old = SelectObject(self.dc, self.bmp.into());
            self.bits = bits as *mut u32; self.w = w; self.h = h;
        }
    }
    fn pixels(&mut self) -> &mut [u32] { unsafe { std::slice::from_raw_parts_mut(self.bits, (self.w * self.h) as usize) } }
    /// new picture (and position)
    fn present(&mut self, img: &Img, at: POINT) {
        if img.w != self.w || img.h != self.h { self.resize(img.w, img.h); }
        self.pixels().copy_from_slice(&img.px);
        self.update(at, true);
    }
    fn update(&mut self, at: POINT, content: bool) {
        unsafe {
            let size = SIZE { cx: self.w, cy: self.h };
            let src = POINT::default();
            let blend = BLENDFUNCTION { BlendOp: AC_SRC_OVER as u8, BlendFlags: 0, SourceConstantAlpha: 255, AlphaFormat: AC_SRC_ALPHA as u8 };
            if content { let _ = UpdateLayeredWindow(self.hwnd, None, Some(&at), Some(&size), Some(self.dc), Some(&src), COLORREF(0), Some(&blend), ULW_ALPHA); }
            else {
                // move only: no source DC means the flags must be 0 (with ULW_ALPHA Windows ignores the call)
                let _ = UpdateLayeredWindow(self.hwnd, None, Some(&at), None, None, None, COLORREF(0), None, UPDATE_LAYERED_WINDOW_FLAGS(0));
            }
            self.pos = at;
            if !self.shown { let _ = ShowWindow(self.hwnd, SW_SHOWNOACTIVATE); self.shown = true; }
        }
    }
    fn hide(&mut self) { unsafe { let _ = ShowWindow(self.hwnd, SW_HIDE); } self.shown = false; }
}
impl Drop for Layer {
    fn drop(&mut self) { unsafe { SelectObject(self.dc, self.old); let _ = DeleteObject(self.bmp.into()); let _ = DeleteDC(self.dc); let _ = DestroyWindow(self.hwnd); } }
}

// ---------------------------------------------------------------- bubble text
struct Text { font: HFONT, s: i32 }
impl Text {
    fn new(s: i32) -> Text {
        let font = unsafe { CreateFontW(-(5 * s), 0, 0, 0, FW_BOLD.0 as i32, 0, 0, 0, DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS, ANTIALIASED_QUALITY, 0, w!("Segoe UI")) };
        Text { font, s }
    }
    fn measure(&self, t: &str) -> (i32, i32) {
        unsafe {
            let dc = CreateCompatibleDC(None); let old = SelectObject(dc, self.font.into());
            let mut sz = SIZE::default(); let w: Vec<u16> = t.encode_utf16().collect();
            let _ = GetTextExtentPoint32W(dc, &w, &mut sz);
            SelectObject(dc, old); let _ = DeleteDC(dc);
            (sz.cx, sz.cy)
        }
    }
}
impl Drop for Text { fn drop(&mut self) { unsafe { let _ = DeleteObject(self.font.into()); } } }

// ---------------------------------------------------------------- the app
struct CatWin { id: u64, cat: Cat, layer: Layer, sprites: [Vec<Img>; 2], key: String, img: Img, text_rect: Option<(RECT, String)>, drag: Option<Drag> }
struct Drag { press: POINT, offset: POINT, moved: bool, samples: Vec<(Instant, POINT)> }
struct PipWin { run: PipRun, layer: Layer, area: Area, frame: i32, left: bool }

struct App {
    folder: PathBuf,
    ini: Ini, ini_mtime: Option<SystemTime>,
    cats: Vec<CatWin>, pips: Vec<PipWin>, next_id: u64,
    needs: Needs,
    host: HWND, tray_added: bool,
    text: Text,
    rng: Rng,
    // activity
    last_input: u32, last_cursor: POINT, last_key_like: i64, typing: bool, idle_s: f64,
    last_mouse: POINT, last_mouse_move: i64,
    // timers
    last_slow: Instant, active_for_chase: f64, next_chase: f64, bridge_tick: u64, stroke: (i64, i32),
    uac_checks: i32, uac_next: Instant, uac_was_up: bool,
    acc: Accessory, occasion: Option<logic::Occasion>,
    /// last New Year's Eve countdown line said (said once, when it changes)
    ny_last: String,
    quitting: bool, quit_at: Option<Instant>, keep_cats: Vec<String>,
    demo: Option<Demo>,
    exe_dir: PathBuf,
    /// "full-screen app / presentation" state, refreshed twice a second
    busy: std::cell::Cell<bool>, busy_at: Instant,
    // frame stats (printed by the CI demo)
    frames: u64, max_gap: Duration, last_frame: Option<Instant>,
}
struct Demo { start: Instant, phase: i32, phase_at: Instant, seen: Vec<State>, done: Option<i32>, report: bool }

impl App {
    fn new(folder: PathBuf, demo: bool) -> App {
        let ini = Ini::parse(&std::fs::read_to_string(folder.join("catpet.ini")).unwrap_or_default());
        let exe_dir = std::env::current_exe().ok().and_then(|p| p.parent().map(Path::to_path_buf)).unwrap_or_default();
        let s = eff_scale(ini.scale());
        let mut app = App {
            ini_mtime: mtime(&folder.join("catpet.ini")), folder, ini, cats: vec![], pips: vec![], next_id: 1, needs: Needs::new(), host: HWND::default(), tray_added: false,
            text: Text::new(s), rng: Rng::new(now_ms() as u64),
            last_input: 0, last_cursor: POINT::default(), last_key_like: -1_000_000, typing: false, idle_s: 0.0, last_mouse: POINT::default(), last_mouse_move: 0,
            last_slow: Instant::now(), active_for_chase: 0.0, next_chase: 30.0, bridge_tick: 0, stroke: (0, 0),
            uac_checks: 0, uac_next: Instant::now(), uac_was_up: false, acc: Accessory::None, occasion: None, ny_last: String::new(),
            quitting: false, quit_at: None, keep_cats: vec![], demo: demo.then(|| Demo { start: Instant::now(), phase: 0, phase_at: Instant::now(), seen: vec![], done: None, report: false }),
            exe_dir, busy: std::cell::Cell::new(false), busy_at: Instant::now() - Duration::from_secs(1),
            frames: 0, max_gap: Duration::ZERO, last_frame: None,
        };
        app.next_chase = app.ini.chase_minutes() * (0.7 + 0.6 * app.rng.f());
        app.update_occasion();
        app.host = unsafe { CreateWindowExW(WS_EX_TOOLWINDOW, w!("FelineCatHost"), w!("Feline UI cat"), WS_POPUP, 0, 0, 0, 0, None, None, None, None).unwrap_or_default() };
        if !demo {
            unsafe {
                let m = RegisterWindowMessageW(w!("SHELLHOOK")); SHELL_MSG.store(m, Ordering::Relaxed);
                let _ = RegisterShellHookWindow(app.host);
                SetWinEventHook(EVENT_OBJECT_FOCUS, EVENT_OBJECT_FOCUS, None, Some(focus_event), 0, 0, WINEVENT_OUTOFCONTEXT | WINEVENT_SKIPOWNPROCESS);
                SetWinEventHook(EVENT_SYSTEM_DESKTOPSWITCH, EVENT_SYSTEM_DESKTOPSWITCH, None, Some(desktop_event), 0, 0, WINEVENT_OUTOFCONTEXT);
            }
            app.add_tray();
        }
        for b in app.ini.cats() { app.add_cat(&b, false); }
        app
    }

    fn custom_breed(&self) -> Option<art::Breed> {
        self.ini.custom().map(|rgb| art::Breed { name: art::MY_CAT.into(), pattern: art::Pattern::parse(self.ini.custom_pattern()), rgb })
    }
    fn breed(&self, name: &str) -> art::Breed {
        let n = art::normalize(name, self.ini.custom().is_some());
        if n == art::MY_CAT { if let Some(b) = self.custom_breed() { return b; } }
        art::breeds().into_iter().find(|b| b.name == n).unwrap_or_else(|| art::breeds().remove(0))
    }
    fn add_cat(&mut self, breed: &str, save: bool) {
        let s = eff_scale(self.ini.scale());
        let id = self.next_id; self.next_id += 1;
        let area = work_area_at(cursor());
        let name = art::normalize(breed, self.ini.custom().is_some());
        let cat = Cat::new(&name, s, self.rng.next_u32() as u64 ^ id, area, self.ini.corner());
        let sprites = art::sprite_set(&self.breed(&name), s);
        let layer = Layer::new(w!("FelineCat"), cat.w as i32, cat.h as i32, false, id);
        self.cats.push(CatWin { id, img: Img::new(cat.w as i32, cat.h as i32), cat, layer, sprites, key: String::new(), text_rect: None, drag: None });
        if save { self.save_cats(); }
    }
    fn set_breed(&mut self, idx: usize, breed: &str) {
        let s = self.cats[idx].cat.s;
        let name = art::normalize(breed, self.ini.custom().is_some());
        self.cats[idx].sprites = art::sprite_set(&self.breed(&name), s);
        self.cats[idx].cat.breed = name; self.cats[idx].key.clear();
    }
    fn set_scale_all(&mut self) {
        let s = eff_scale(self.ini.scale());
        self.text = Text::new(s);
        for i in 0..self.cats.len() {
            self.cats[i].cat.set_scale(s);
            let b = self.cats[i].cat.breed.clone();
            self.cats[i].sprites = art::sprite_set(&self.breed(&b), s);
            self.cats[i].key.clear();
        }
    }
    fn save_cats(&mut self) {
        if self.quitting || self.demo.is_some() { return; }
        let c: Vec<String> = self.cats.iter().filter(|c| !c.cat.leaving).map(|c| c.cat.breed.clone()).collect();
        self.ini.set_cats(&c); self.save();
    }
    fn save(&mut self) {
        if self.demo.is_some() { return; }
        let p = self.folder.join("catpet.ini");
        let _ = std::fs::create_dir_all(&self.folder);
        let _ = std::fs::write(&p, self.ini.to_text());
        self.ini_mtime = mtime(&p);
    }
    fn write_bridge(&self) {
        if self.demo.is_some() { return; }
        let o = self.occasion.as_ref().map(|o| (o.id, o.wall_light, o.wall_dark));
        let json = self.ini.bridge_json(o);
        let p = self.folder.join("feline.json");
        if std::fs::read_to_string(&p).ok().as_deref() == Some(json.as_str()) { return; }
        let tmp = self.folder.join("feline.json.tmp");
        if std::fs::write(&tmp, &json).is_ok() { let _ = std::fs::remove_file(&p); let _ = std::fs::rename(&tmp, &p); }
    }
    fn update_occasion(&mut self) {
        let (m, d) = local_month_day();
        self.occasion = logic::occasion_on(m, d);
        self.acc = if self.ini.occasions() { self.occasion.as_ref().map(|o| o.acc).unwrap_or(Accessory::None) } else { Accessory::None };
    }
    /// 31 Dec evening: the cats count down to midnight in their speech bubbles, then wish a happy
    /// New Year (with a meow if sounds are on). Skipped while quiet (Do not disturb, full screen).
    fn new_year_countdown(&mut self) {
        if self.demo.is_some() || !self.ini.occasions() { return; }
        let (y, mo, d, h, mi, sec) = local_time();
        let line = logic::new_year_line(y, mo, d, h, mi, sec).unwrap_or_default();
        if line == self.ny_last { return; }
        if !line.is_empty() && !self.quiet() {
            let happy = line.starts_with("Happy");
            let t30 = if line.len() <= 2 { 34 } else if happy { 30 * 25 } else { 30 * 8 };
            for c in self.cats.iter_mut().filter(|c| !c.cat.leaving && !c.cat.hidden && !matches!(c.cat.state, State::Cover | State::Alert)) { c.cat.say(&line, t30); }
            if happy && self.ini.sound() { self.play_meow(); }
        }
        self.ny_last = line;
    }
    fn quiet(&self) -> bool { self.ini.dnd() || self.busy.get() }
    fn play(&self, name: &str) {
        let mut p = self.exe_dir.join("..").join("windows-theme").join("sounds").join(format!("{name}.wav"));
        if !p.exists() { p = self.exe_dir.join("sounds").join(format!("{name}.wav")); }
        if !p.exists() { return; }
        let wpath = wide(&p.to_string_lossy());
        unsafe { let _ = PlaySoundW(PCWSTR(wpath.as_ptr()), None, SND_FILENAME | SND_ASYNC | SND_NODEFAULT); }
    }
    fn play_meow(&mut self) { let n = ["meow", "mew", "mrrp"][self.rng.n(3) as usize]; self.play(n); }

    fn add_tray(&mut self) {
        unsafe {
            let mut nid = NOTIFYICONDATAW { cbSize: std::mem::size_of::<NOTIFYICONDATAW>() as u32, hWnd: self.host, uID: 1, uFlags: NIF_ICON | NIF_MESSAGE | NIF_TIP, uCallbackMessage: WM_TRAY, ..Default::default() };
            let cp = wide(&self.exe_dir.join("CatPet.exe").to_string_lossy());
            let ico = ExtractIconW(None, PCWSTR(cp.as_ptr()), 0);
            nid.hIcon = if ico.0 as usize > 1 { ico } else { LoadIconW(None, IDI_APPLICATION).unwrap_or_default() };
            for (i, c) in "Feline UI cat".encode_utf16().enumerate() { nid.szTip[i] = c; }
            self.tray_added = Shell_NotifyIconW(NIM_ADD, &nid).as_bool();
        }
    }
    fn balloon(&self, text: &str) {
        if !self.tray_added { return; }
        unsafe {
            let mut nid = NOTIFYICONDATAW { cbSize: std::mem::size_of::<NOTIFYICONDATAW>() as u32, hWnd: self.host, uID: 1, uFlags: NIF_INFO, ..Default::default() };
            for (i, c) in text.encode_utf16().take(250).enumerate() { nid.szInfo[i] = c; }
            for (i, c) in "Your cat".encode_utf16().enumerate() { nid.szInfoTitle[i] = c; }
            let _ = Shell_NotifyIconW(NIM_MODIFY, &nid);
        }
    }

    // ------------------------------------------------ one logic step (60 Hz)
    fn step(&mut self) {
        // activity: typing vs idle without a keyboard hook (only *that* input happened)
        let mut lii = LASTINPUTINFO { cbSize: std::mem::size_of::<LASTINPUTINFO>() as u32, dwTime: 0 };
        let now = now_ms(); let cur = cursor();
        if unsafe { GetLastInputInfo(&mut lii) }.as_bool() {
            let buttons = unsafe { GetAsyncKeyState(0x01) < 0 || GetAsyncKeyState(0x02) < 0 || GetAsyncKeyState(0x04) < 0 };
            if lii.dwTime != self.last_input && cur.x == self.last_cursor.x && cur.y == self.last_cursor.y && !buttons { self.last_key_like = now; }
            self.last_input = lii.dwTime; self.last_cursor = cur;
            self.typing = now - self.last_key_like < 1200;
            self.idle_s = (unsafe { GetTickCount() }.wrapping_sub(lii.dwTime)) as f64 / 1000.0;
        }
        if cur.x != self.last_mouse.x || cur.y != self.last_mouse.y { self.last_mouse = cur; self.last_mouse_move = now; }
        if self.busy_at.elapsed() >= Duration::from_millis(500) { self.busy_at = Instant::now(); self.busy.set(user_busy()); }
        let demo = self.demo.is_some();
        let env = Env {
            mouse: (cur.x as f64, cur.y as f64), mouse_active: !demo && now - self.last_mouse_move < 1500, follow_pointer: self.ini.follow() && !demo,
            password: !demo && self.ini.privacy() && PASSWORD.load(Ordering::Relaxed), idle_nap: !demo && self.idle_s >= self.ini.nap_seconds() as f64,
            typing: !demo && self.ini.typing() && self.typing, sound: self.ini.sound() && !demo, quiet: self.quiet(),
        };
        for p in self.pips.iter_mut() { p.run.step(); }
        let mut runs: Vec<PipRun> = self.pips.iter().map(|p| p.run.clone()).collect();
        let mut left = vec![];
        for (i, c) in self.cats.iter_mut().enumerate() {
            let area = work_area_at(POINT { x: c.cat.center_x() as i32, y: (c.cat.y + c.cat.h / 2.0) as i32 });
            let mut ev = vec![];
            c.cat.step(area, &env, &mut runs, &mut ev);
            for e in ev {
                match e {
                    Event::Hide => c.layer.hide(),
                    Event::Show => {}
                    Event::Left => left.push(i),
                    Event::Meow => { let n = ["meow", "mew", "mrrp"][(now as usize) % 3]; play_static(&self.exe_dir, n); }
                    Event::Sound(n) => play_static(&self.exe_dir, n),
                }
            }
        }
        // the hunt may startle Pip: copy back
        for (p, r) in self.pips.iter_mut().zip(runs) { p.run = r; }
        for i in left.into_iter().rev() { self.cats.remove(i); if self.quitting { if self.cats.is_empty() { self.quit_at = Some(Instant::now()); } } else { self.save_cats(); } }
        // a gone Pip stays known while a cat still runs after it (off the screen edge)
        let hunting = self.cats.iter().any(|c| c.cat.state == State::Hunt);
        for p in self.pips.iter_mut() { if p.run.gone && p.layer.shown { p.layer.hide(); } }
        self.pips.retain(|p| !p.run.gone || hunting);
        let action = self.demo.as_mut().map(|d| demo_step(d, &self.cats)).unwrap_or(0);
        if action == 1 { self.start_chase(); }
        if action == 2 && !self.cats.is_empty() { self.send_away(0); }
    }

    // ------------------------------------------------ once a second
    fn slow(&mut self) {
        let elapsed = self.last_slow.elapsed().as_secs_f64(); self.last_slow = Instant::now();
        let active = self.idle_s < 60.0;
        // someone else (Studio, Settings, games) changed the settings file
        let p = self.folder.join("catpet.ini");
        if self.demo.is_none() && mtime(&p) != self.ini_mtime { self.reload(); }
        let (mut meal, mut play) = (self.ini.num("sincemeal"), self.ini.num("sinceplay"));
        let out = self.needs.tick(self.ini.needs() && self.demo.is_none(), if active { elapsed } else { 0.0 }, elapsed, self.quiet(), &mut meal, &mut play, self.ini.hunger_minutes(), self.ini.play_minutes());
        self.ini.set("sincemeal", format!("{:.2}", meal)); self.ini.set("sinceplay", format!("{:.2}", play));
        match out {
            NeedsOut::Ask(w) => {
                let env_sound = self.ini.sound();
                for c in self.cats.iter_mut() {
                    let a = work_area_at(POINT { x: c.cat.center_x() as i32, y: c.cat.y as i32 });
                    let mut ev = vec![]; let e = Env { mouse: (0.0, 0.0), mouse_active: false, follow_pointer: false, password: false, idle_nap: false, typing: false, sound: env_sound, quiet: false };
                    c.cat.ask(w, a, &mut ev, &e);
                    for x in ev { if let Event::Sound(n) = x { play_static(&self.exe_dir, n); } else if x == Event::Meow { play_static(&self.exe_dir, "meow"); } }
                }
                self.balloon(if w == Want::Food { "Your cat is hungry. Click the bowl to feed it." } else { "Your cat wants to play. Click the yarn!" });
            }
            NeedsOut::Sulk => for c in self.cats.iter_mut() { c.cat.sulk(); },
            NeedsOut::Nothing => {}
        }
        if self.needs.wanting == Want::None { for c in self.cats.iter_mut() { if c.cat.want != Want::None { c.cat.clear_want(); } } }
        if active { self.active_for_chase += elapsed / 60.0; }
        if self.demo.is_none() && self.ini.mouse_chase() && self.pips.is_empty() && !self.cats.is_empty() && self.active_for_chase >= self.next_chase && !self.quiet() && self.needs.wanting == Want::None { self.start_chase(); }
        self.new_year_countdown();
        self.bridge_tick += 1;
        if self.bridge_tick % 60 == 1 {
            let before = self.acc; self.update_occasion();
            if before != self.acc { for c in self.cats.iter_mut() { c.key.clear(); } }
            self.write_bridge();
            if self.bridge_tick % 600 == 1 { self.save(); }
        }
    }
    fn reload(&mut self) {
        let p = self.folder.join("catpet.ini");
        self.ini = Ini::parse(&std::fs::read_to_string(&p).unwrap_or_default());
        self.ini_mtime = mtime(&p);
        let want = self.ini.cats();
        while self.cats.len() > want.len() { self.cats.pop(); }
        let old_s = self.cats.first().map(|c| c.cat.s);
        for (i, b) in want.iter().enumerate() {
            if i < self.cats.len() { self.set_breed(i, b); } else { self.add_cat(b, false); }
        }
        if old_s != Some(eff_scale(self.ini.scale())) { self.set_scale_all(); }
        for c in self.cats.iter_mut() { c.cat.corner = self.ini.corner().to_string(); c.key.clear(); }
        self.update_occasion();
        self.write_bridge();   // the shell picks up Lite mode, glass and wallpapers within seconds
    }

    fn start_chase(&mut self) {
        if !self.pips.is_empty() || self.cats.is_empty() { return; }
        let Some(first) = self.cats.iter().position(|c| !c.cat.leaving) else { return };
        self.active_for_chase = 0.0; self.next_chase = self.ini.chase_minutes() * (0.7 + 0.6 * self.rng.f());
        let a = work_area_at(POINT { x: self.cats[first].cat.center_x() as i32, y: self.cats[first].cat.y as i32 });
        let s = eff_scale(self.ini.scale());
        let run = PipRun::roam(a, s, self.rng.n(2) == 0, Rng::new(self.rng.next_u32() as u64));
        self.spawn_pip(run, a);
        for c in self.cats.iter_mut() { if !c.cat.leaving { c.cat.start_hunt(0, a, false); } }
    }
    fn spawn_pip(&mut self, run: PipRun, a: Area) {
        let s = eff_scale(self.ini.scale()).max(2);
        let layer = Layer::new(w!("FelineCat"), 12 * s, 8 * s, true, 0);
        self.pips.push(PipWin { left: run.left, run, layer, area: a, frame: -1 });
    }
    fn send_away(&mut self, idx: usize) {
        if idx >= self.cats.len() || self.cats[idx].cat.leaving { return; }
        let a = work_area_at(POINT { x: self.cats[idx].cat.center_x() as i32, y: self.cats[idx].cat.y as i32 });
        if self.pips.is_empty() {
            let s = eff_scale(self.ini.scale());
            let run = PipRun::lure(a, s, self.cats[idx].cat.center_x(), Rng::new(self.rng.next_u32() as u64));
            self.spawn_pip(run, a);
        }
        if !self.cats[idx].cat.start_hunt(0, a, true) { self.cats.remove(idx); }
        self.save_cats();
    }
    fn quit_with_chase(&mut self) {
        if self.quitting { return; }
        self.keep_cats = self.ini.cats();
        self.quitting = true;
        if self.cats.is_empty() || self.quiet() { self.quit_at = Some(Instant::now()); return; }
        self.pips.clear();
        let a = work_area_at(POINT { x: self.cats[0].cat.center_x() as i32, y: self.cats[0].cat.y as i32 });
        let s = eff_scale(self.ini.scale());
        let run = PipRun::lure(a, s, self.cats[0].cat.center_x(), Rng::new(7));
        self.spawn_pip(run, a);
        let mut i = 0;
        while i < self.cats.len() { if !self.cats[i].cat.start_hunt(0, a, true) { self.cats.remove(i); } else { i += 1; } }
        if self.cats.is_empty() { self.quit_at = Some(Instant::now()); }
        else { self.quit_at = Some(Instant::now() + Duration::from_secs(20)); }   // never hang on quit
    }

    // ------------------------------------------------ input from the windows
    fn handle_input(&mut self) {
        let q: Vec<Input> = INPUT.with(|q| std::mem::take(&mut *q.borrow_mut()));
        for i in q {
            match i {
                Input::Down(id, p) => if let Some(c) = self.cats.iter_mut().find(|c| c.id == id) {
                    if c.cat.leaving { continue; }
                    c.drag = Some(Drag { press: p, offset: POINT { x: p.x - c.layer.pos.x, y: p.y - c.layer.pos.y }, moved: false, samples: vec![(Instant::now(), p)] });
                },
                Input::Move(id, p) => {
                    let Some(c) = self.cats.iter_mut().find(|c| c.id == id) else { continue };
                    match c.drag.as_mut() {
                        Some(d) => {
                            if !d.moved && ((p.x - d.press.x).abs() > 4 || (p.y - d.press.y).abs() > 4) { d.moved = true; c.cat.begin_drag(); }
                            if d.moved {
                                c.cat.drag_to((p.x - d.offset.x) as f64, (p.y - d.offset.y) as f64);
                                d.samples.push((Instant::now(), p)); if d.samples.len() > 6 { d.samples.remove(0); }
                            }
                        }
                        None => {
                            // stroking the cat makes it purr
                            let now = now_ms();
                            if now - self.stroke.0 > 1500 { self.stroke.1 = 0; }
                            self.stroke = (now, self.stroke.1 + 1);
                            if self.stroke.1 > 12 { self.stroke.1 = 0; let mut ev = vec![]; c.cat.purr(now, &mut ev, self.ini.sound() && !self.ini.dnd()); for e in ev { if let Event::Sound(n) = e { play_static(&self.exe_dir, n); } } }
                        }
                    }
                }
                Input::Up(id, p) => {
                    let Some(idx) = self.cats.iter().position(|c| c.id == id) else { continue };
                    let Some(d) = self.cats[idx].drag.take() else { continue };
                    if d.moved {
                        let (vx, vy) = match (d.samples.first(), d.samples.last()) {
                            (Some(a), Some(b)) if b.0 > a.0 => { let dt = (b.0 - a.0).as_secs_f64().max(0.008); ((b.1.x - a.1.x) as f64 / dt, (b.1.y - a.1.y) as f64 / dt) }
                            _ => (0.0, 0.0),
                        };
                        let _ = p; self.cats[idx].cat.end_drag(vx, vy);
                    } else {
                        let mut ev = vec![];
                        let sound = self.ini.sound();
                        if self.cats[idx].cat.want == Want::Food {
                            let (mut m, mut pl) = (self.ini.num("sincemeal"), self.ini.num("sinceplay"));
                            self.needs.feed(&mut m, &mut pl, self.ini.play_minutes());
                            self.ini.set("sincemeal", format!("{m:.2}")); self.ini.set("sinceplay", format!("{pl:.2}"));
                        }
                        let games = self.cats[idx].cat.tap(&mut ev, sound);
                        if games { let mut pl = self.ini.num("sinceplay"); self.needs.played(&mut pl); self.ini.set("sinceplay", format!("{pl:.2}")); self.save(); self.helper(&["--helper", "games"]); }
                        for e in ev { match e { Event::Meow => self.play_meow(), Event::Sound(n) => self.play(n), _ => {} } }
                        if self.cats[idx].cat.want == Want::None { self.save(); }
                    }
                }
                Input::Hover(id) => if let Some(c) = self.cats.iter_mut().find(|c| c.id == id) {
                    if c.drag.is_none() { let mut ev = vec![]; c.cat.purr(now_ms(), &mut ev, self.ini.sound() && !self.ini.dnd()); for e in ev { if let Event::Sound(n) = e { play_static(&self.exe_dir, n); } } }
                },
                Input::Menu(id, p) => { let idx = id.and_then(|id| self.cats.iter().position(|c| c.id == id)); self.menu(idx, p); }
                Input::TrayClick => self.menu(None, cursor()),
                Input::TrayDouble => self.helper(&["--helper", "settings"]),
                Input::Flash(h) => self.on_flash(h),
                Input::DesktopSwitch => { self.uac_checks = 5; self.uac_next = Instant::now(); }
            }
        }
        // UAC: re-check a few times right after a desktop switch (no polling otherwise)
        if self.uac_checks > 0 && Instant::now() >= self.uac_next {
            self.uac_checks -= 1; self.uac_next = Instant::now() + Duration::from_millis(400);
            let up = process_running("consent.exe");
            if up && !self.uac_was_up && self.ini.alerts() && !self.ini.dnd() {
                for c in self.cats.iter_mut() { let a = work_area_at(POINT { x: c.cat.center_x() as i32, y: c.cat.y as i32 }); c.cat.alert("Approve?", None, true, a); }
                if self.ini.sound() { self.play("meow-alert"); }
            }
            self.uac_was_up = up;
        }
    }
    fn on_flash(&mut self, h: HWND) {
        if !self.ini.alerts() || self.ini.dnd() || user_busy() || self.cats.is_empty() { return; }
        let mut pid = 0u32; unsafe { GetWindowThreadProcessId(h, Some(&mut pid)); }
        if pid == unsafe { GetCurrentProcessId() } { return; }
        let mut buf = [0u16; 256]; let n = unsafe { GetWindowTextW(h, &mut buf) } as usize;
        let title = String::from_utf16_lossy(&buf[..n]);
        let t = if title.trim().is_empty() { "Psst!".to_string() } else if title.chars().count() > 14 { format!("{}…!", title.chars().take(13).collect::<String>()) } else { format!("{title}!") };
        let mut r = RECT::default();
        let x = if unsafe { GetWindowRect(h, &mut r) }.is_ok() && r.right > r.left { (r.left + r.right) as f64 / 2.0 } else { work_area_at(cursor()).width() / 2.0 };
        let best = (0..self.cats.len()).min_by(|a, b| (self.cats[*a].cat.center_x() - x).abs().total_cmp(&(self.cats[*b].cat.center_x() - x).abs())).unwrap();
        let a = work_area_at(POINT { x: x as i32, y: self.cats[best].cat.y as i32 });
        self.cats[best].cat.alert(&t, Some(x), false, a);
        if self.ini.sound() { self.play("meow-alert"); }
    }
    fn helper(&self, args: &[&str]) {
        let exe = self.exe_dir.join("CatPet.exe");
        if exe.exists() { let _ = std::process::Command::new(exe).args(args).spawn(); }
    }

    // ------------------------------------------------ menu (same items as CatPet)
    fn menu(&mut self, target: Option<usize>, at: POINT) {
        use MenuId::*;
        let breeds: Vec<String> = { let mut v: Vec<String> = art::breeds().into_iter().map(|b| b.name).collect(); if self.ini.custom().is_some() { v.push(art::MY_CAT.into()); } v };
        unsafe {
            let m = CreatePopupMenu().unwrap();
            let item = |m: HMENU, id: usize, text: &str, checked: bool| { let t = wide(text); let _ = AppendMenuW(m, MF_STRING | if checked { MF_CHECKED } else { MF_UNCHECKED }, id, PCWSTR(t.as_ptr())); };
            let sep = |m: HMENU| { let _ = AppendMenuW(m, MF_SEPARATOR, 0, PCWSTR::null()); };
            let sub = |m: HMENU, s: HMENU, text: &str| { let t = wide(text); let _ = AppendMenuW(m, MF_POPUP, s.0 as usize, PCWSTR(t.as_ptr())); };
            item(m, Studio as usize, "Feline Studio… (customise your desktop)", false);
            item(m, Settings as usize, "Feline Settings…", false);
            item(m, Games as usize, "Play a game…", false);
            item(m, Feed as usize, "Feed the cat", false);
            item(m, Pip as usize, "Send Pip the mouse", false);
            sep(m);
            let add = CreatePopupMenu().unwrap();
            for (i, b) in breeds.iter().enumerate() { item(add, ADD + i, b, false); }
            sub(m, add, "Add a cat");
            let br = CreatePopupMenu().unwrap();
            for (i, b) in breeds.iter().enumerate() { item(br, BREED + i, b, target.is_some_and(|t| self.cats[t].cat.breed == *b)); }
            sub(m, br, if target.is_some() { "This cat's breed" } else { "All cats' breed" });
            let size = CreatePopupMenu().unwrap();
            for (i, (n, v)) in [("Small", 2), ("Medium", 3), ("Large", 4), ("Huge", 5)].iter().enumerate() { item(size, SIZE + i, n, self.ini.scale() == *v); }
            sub(m, size, "Size");
            sep(m);
            item(m, Photo as usize, "My cat from a photo…", false);
            if self.ini.custom().is_some() {
                let adj = CreatePopupMenu().unwrap();
                for (i, n) in ["Fur", "Light parts", "Markings", "Eyes", "Points (ears, tail tip)", "Patches"].iter().enumerate() { item(adj, COLOUR + i, n, false); }
                sub(m, adj, "Adjust my cat's colours");
                item(m, Forget as usize, "Forget my cat (use a stock breed)", false);
            }
            sep(m);
            item(m, Sound as usize, "Sounds", self.ini.sound());
            item(m, Follow as usize, "Chase my cursor", self.ini.follow());
            item(m, Typing as usize, "Type along when I type", self.ini.typing());
            item(m, Privacy as usize, "Cover eyes on password boxes", self.ini.privacy());
            item(m, Alerts as usize, "Alert me when something needs approval", self.ini.alerts());
            item(m, Dnd as usize, "Do not disturb", self.ini.dnd());
            let nap = CreatePopupMenu().unwrap();
            for (i, (n, s)) in NAPS.iter().enumerate() { item(nap, NAP + i, n, self.ini.nap_seconds() == *s); }
            sub(m, nap, "Nap when I'm away for");
            sep(m);
            item(m, Meow as usize, "Meow", false);
            item(m, NapNow as usize, "Nap time", false);
            if target.is_some() && self.cats.iter().filter(|c| !c.cat.leaving).count() > 1 { item(m, SendAway as usize, "Send this cat away (it chases Pip off)", false); }
            item(m, WinLook as usize, "Cat Windows look (Explorer, cursors, sign-in)…", false);
            item(m, Autostart as usize, "Start with Windows", autostart());
            item(m, Quit as usize, "Quit the cat (it chases Pip off)", false);
            let _ = SetForegroundWindow(self.host);
            let cmd = TrackPopupMenu(m, TPM_RETURNCMD | TPM_RIGHTBUTTON | TPM_NONOTIFY, at.x, at.y, None, self.host, None).0 as usize;
            let _ = DestroyMenu(m);
            let _ = PostMessageW(Some(self.host), WM_NULL, WPARAM(0), LPARAM(0));
            self.command(cmd, target, &breeds);
        }
    }
    fn command(&mut self, cmd: usize, target: Option<usize>, breeds: &[String]) {
        use MenuId::*;
        let targets: Vec<usize> = match target { Some(t) => vec![t], None => (0..self.cats.len()).collect() };
        let toggle = |app: &mut App, k: &str, def: bool| { let v = !app.ini.flag(k, def); app.ini.set_flag(k, v); app.save(); };
        match cmd {
            0 => {}
            c if c == Studio as usize => self.helper(&["--helper", "studio"]),
            c if c == Settings as usize => self.helper(&["--helper", "settings"]),
            c if c == WinLook as usize => self.helper(&["--helper", "settings", "2"]),
            c if c == Games as usize => { let mut p = self.ini.num("sinceplay"); self.needs.played(&mut p); self.ini.set("sinceplay", format!("{p:.2}")); self.save(); self.helper(&["--helper", "games"]); }
            c if c == Feed as usize => {
                let (mut m, mut p) = (self.ini.num("sincemeal"), self.ini.num("sinceplay")); self.needs.feed(&mut m, &mut p, self.ini.play_minutes());
                self.ini.set("sincemeal", format!("{m:.2}")); self.ini.set("sinceplay", format!("{p:.2}")); for c in self.cats.iter_mut() { c.cat.clear_want(); } self.save();
            }
            c if c == Pip as usize => self.start_chase(),
            c if c == Photo as usize => self.helper(&["--helper", "photo"]),
            c if c == Forget as usize => { self.ini.remove("custom"); for i in 0..self.cats.len() { let b = if self.cats[i].cat.breed == art::MY_CAT { art::breeds()[0].name.clone() } else { self.cats[i].cat.breed.clone() }; self.set_breed(i, &b); } self.save_cats(); }
            c if c == Sound as usize => toggle(self, "sound", true),
            c if c == Follow as usize => toggle(self, "chase", true),
            c if c == Typing as usize => toggle(self, "typing", true),
            c if c == Privacy as usize => toggle(self, "privacy", true),
            c if c == Alerts as usize => toggle(self, "alerts", true),
            c if c == Dnd as usize => toggle(self, "dnd", false),
            c if c == Meow as usize || c == NapNow as usize => {
                let st = if c == Meow as usize { State::Meow } else { State::Sleep };
                let sound = self.ini.sound();
                for i in targets { let a = work_area_at(POINT { x: self.cats[i].cat.center_x() as i32, y: self.cats[i].cat.y as i32 }); let mut ev = vec![]; self.cats[i].cat.force(st, a, &mut ev, sound); if !ev.is_empty() { self.play_meow(); } }
            }
            c if c == SendAway as usize => if let Some(t) = target { self.send_away(t); },
            c if c == Autostart as usize => set_autostart(!autostart()),
            c if c == Quit as usize => self.quit_with_chase(),
            c if (ADD..ADD + 50).contains(&c) => { if let Some(b) = breeds.get(c - ADD) { let b = b.clone(); self.add_cat(&b, true); } }
            c if (BREED..BREED + 50).contains(&c) => { if let Some(b) = breeds.get(c - BREED) { let b = b.clone(); for i in targets { self.set_breed(i, &b); } self.save_cats(); } }
            c if (SIZE..SIZE + 4).contains(&c) => { self.ini.set("scale", (2 + (c - SIZE)).to_string()); self.set_scale_all(); self.save(); }
            c if (NAP..NAP + NAPS.len()).contains(&c) => { self.ini.set("nap", NAPS[c - NAP].1.to_string()); self.save(); }
            c if (COLOUR..COLOUR + 6).contains(&c) => self.helper(&["--helper", "colour", &(c - COLOUR).to_string()]),
            _ => {}
        }
    }

    // ------------------------------------------------ drawing
    fn render(&mut self, alpha: f64) {
        for c in self.cats.iter_mut() {
            if c.cat.hidden || c.cat.state == State::Away { if c.layer.shown { c.layer.hide(); } continue; }
            let s = c.cat.s;
            let zz = if c.cat.state == State::Sleep { c.cat.zz_phase() } else { -1 };
            let spin = if c.cat.want == Want::Play { (c.cat.yarn_spin() * 4.0) as i32 } else { 0 };
            let key = format!("{:?}|{}|{:?}|{}|{:?}|{:?}|{}|{}", c.cat.frame, c.cat.facing, c.cat.bubble, zz, c.cat.want, self.acc, c.cat.eating(), spin);
            let (x, y) = if c.cat.dragging { (c.cat.x, c.cat.y) } else { (c.cat.px + (c.cat.x - c.cat.px) * alpha, c.cat.py + (c.cat.y - c.cat.py) * alpha) };
            let at = POINT { x: x.round() as i32, y: y.round() as i32 };
            if key != c.key {
                c.key = key;
                compose(&mut c.img, &c.cat, &c.sprites, self.acc, zz, &self.text, &mut c.text_rect);
                c.layer.present(&c.img, at);
                if let Some((r, t)) = &c.text_rect { draw_text(&mut c.layer, &self.text, r, t); c.layer.update(at, true); }
            } else if at.x != c.layer.pos.x || at.y != c.layer.pos.y || !c.layer.shown {
                c.layer.update(at, false);
            }
            let _ = s;
        }
        for p in self.pips.iter_mut() {
            if p.run.gone { continue; }
            let s = (p.layer.w / 12).max(1);
            let frame = p.run.frame();
            let at = POINT { x: p.run.x.round() as i32, y: (p.area.bottom as i32) - p.layer.h };
            if frame != p.frame || p.left != p.run.left {
                p.frame = frame; p.left = p.run.left;
                let img = art::pip(s, p.run.left, frame); p.layer.present(&img, at);
            } else if at.x != p.layer.pos.x { p.layer.update(at, false); }
        }
    }
    fn frame_done(&mut self) {
        let now = Instant::now();
        if let Some(l) = self.last_frame { let g = now - l; if self.animating() && g > self.max_gap && self.frames > 30 { self.max_gap = g; } }
        self.last_frame = Some(now); if self.animating() { self.frames += 1; }
    }
    fn animating(&self) -> bool { !self.pips.is_empty() || self.cats.iter().any(|c| c.cat.moving() || c.drag.is_some()) }
}

#[derive(Clone, Copy)]
#[repr(usize)]
enum MenuId { Studio = 1, Settings, Games, Feed, Pip, Photo, Forget, Sound, Follow, Typing, Privacy, Alerts, Dnd, Meow, NapNow, SendAway, WinLook, Autostart, Quit }
const ADD: usize = 100; const BREED: usize = 200; const SIZE: usize = 300; const NAP: usize = 400; const COLOUR: usize = 500;
const NAPS: [(&str, i32); 5] = [("1 minute", 60), ("2 minutes", 120), ("5 minutes", 300), ("10 minutes", 600), ("30 minutes", 1800)];

fn play_static(dir: &Path, name: &str) {
    let mut p = dir.join("..").join("windows-theme").join("sounds").join(format!("{name}.wav"));
    if !p.exists() { p = dir.join("sounds").join(format!("{name}.wav")); }
    if !p.exists() { return; }
    let w = wide(&p.to_string_lossy());
    unsafe { let _ = PlaySoundW(PCWSTR(w.as_ptr()), None, SND_FILENAME | SND_ASYNC | SND_NODEFAULT); }
}

/// draws the cat picture with its props and speech bubble box; text is added by GDI afterwards
fn compose(img: &mut Img, cat: &Cat, sprites: &[Vec<Img>; 2], acc: Accessory, zz: i32, text: &Text, text_rect: &mut Option<(RECT, String)>) {
    let s = cat.s;
    if img.w != cat.w as i32 || img.h != cat.h as i32 { *img = Img::new(cat.w as i32, cat.h as i32); }
    img.clear();
    let f = cat.frame; let facing = cat.facing.clamp(0, 1) as usize;
    img.blit(&sprites[facing][art::frame_index(f)], 0, art::HEAD_ROOM * s);
    let mut hx = art::head_x(f); if facing == 1 { hx = art::W - hx; }
    let top = (art::HEAD_ROOM + art::head_top(f)) * s;
    art::accessory(img, acc, hx * s, top, s, facing as i32);
    let gy = img.h; let prop_x = if facing == 0 { img.w - 10 * s } else { s };
    if cat.want == Want::Food || cat.eating() { art::bowl(img, prop_x, gy, s, cat.want == Want::Food); }
    else if cat.want == Want::Play { art::yarn(img, prop_x + 4 * s, gy - 4 * s, 3 * s, cat.yarn_spin()); }
    else { art::ground_prop(img, acc, prop_x, gy, s); }
    if zz >= 0 && !cat.dragging {
        for i in 0..=zz { let zx = hx * s + (if facing == 0 { 1 } else { -1 }) * (2 + i * 3) * s - if facing == 1 { 3 * s } else { 0 }; art::zee(img, zx, top - (4 + i * 4) * s, 3 + i, (s / 2).max(1)); }
    }
    *text_rect = None;
    if let Some(b) = cat.bubble.as_deref().filter(|b| !b.is_empty()) {
        let (tw, th) = text.measure(b);
        let bw = (tw + 2 * s).max(6 * s).min(img.w - 1); let bh = th + s;
        let bx = clampi(hx * s - bw / 2, 0, img.w - bw - 1); let by = (top - bh - 3 * s).max(0);
        let ink = art::INK_RGB;
        img.fill(bx + s, by, bw - 2 * s, bh, ink); img.fill(bx, by + s, bw, bh - 2 * s, ink);
        img.fill(bx + s, by + s, bw - 2 * s, bh - 2 * s, 0xFFFFFF);
        let tx = clampi(hx * s - s, bx + s, bx + bw - 3 * s);
        img.fill(tx, by + bh - s, 2 * s, 2 * s, ink); img.fill(tx + s / 2, by + bh - s, s, s, 0xFFFFFF);
        *text_rect = Some((RECT { left: bx + s, top: by + s / 2, right: bx + bw - s, bottom: by + bh }, b.to_string()));
    }
}

/// clamp that never panics when the range is empty (tiny bubbles, tiny screens)
fn clampi(v: i32, lo: i32, hi: i32) -> i32 { if hi < lo { lo } else { v.clamp(lo, hi) } }

fn draw_text(layer: &mut Layer, text: &Text, r: &RECT, t: &str) {
    unsafe {
        let old = SelectObject(layer.dc, text.font.into());
        SetBkMode(layer.dc, TRANSPARENT);
        SetTextColor(layer.dc, COLORREF(0x261F2A));
        let mut w: Vec<u16> = t.encode_utf16().collect();
        let mut rr = *r;
        DrawTextW(layer.dc, &mut w, &mut rr, DT_SINGLELINE | DT_NOPREFIX | DT_END_ELLIPSIS | DT_LEFT | DT_TOP);
        let _ = GdiFlush();
        SelectObject(layer.dc, old);
    }
    // GDI leaves alpha at 0 where it drew: the bubble is opaque, so make it all opaque again
    let (w, h) = (layer.w, layer.h);
    let px = layer.pixels();
    for y in r.top.max(0)..r.bottom.min(h) { for x in r.left.max(0)..r.right.min(w) { px[(y * w + x) as usize] |= 0xFF00_0000; } }
    let _ = text.s;
}

/// returns 1 = start Pip, 2 = send the cat away, 0 = nothing
fn demo_step(d: &mut Demo, cats: &[CatWin]) -> i32 {
    let mut action = 0;
    let st = cats.first().map(|c| c.cat.state);
    if let Some(st) = st { if d.seen.last() != Some(&st) { d.seen.push(st); println!("{:6.1}s cat={:?}", d.start.elapsed().as_secs_f64(), st); } }
    let ms = d.start.elapsed().as_millis();
    match d.phase {
        0 if ms >= 2500 => { d.phase = 1; d.phase_at = Instant::now(); println!("-> Pip roams"); action = 1; }
        1 if st == Some(State::Sit) && d.seen.contains(&State::Return) && d.phase_at.elapsed() > Duration::from_secs(3) => { d.phase = 2; d.phase_at = Instant::now(); println!("-> send the cat away"); action = 2; }
        2 if cats.is_empty() => { d.phase = 3; d.phase_at = Instant::now(); }
        3 if d.phase_at.elapsed() > Duration::from_millis(1500) => {
            let ok = d.seen.contains(&State::Hunt) && d.seen.contains(&State::Away) && d.seen.contains(&State::Return);
            println!("{} {:?}", if ok { "CHASE DEMO OK:" } else { "CHASE DEMO FAILED:" }, d.seen);
            d.report = true;
            d.done = Some(if ok { 0 } else { 1 });
        }
        _ => {}
    }
    if ms > 75_000 && d.done.is_none() { println!("CHASE DEMO: timed out {:?}", d.seen); d.done = Some(1); }
    action
}

// ---------------------------------------------------------------- helpers
fn mtime(p: &Path) -> Option<SystemTime> { std::fs::metadata(p).and_then(|m| m.modified()).ok() }
fn eff_scale(scale: i32) -> i32 {
    // physical pixels (we're DPI aware): keep the cat the same size on 125%/150% screens
    let dpi = unsafe { GetDpiForSystem() }.max(96) as f64;
    ((scale as f64 * dpi / 96.0).round() as i32).clamp(1, 12)
}
fn work_area_at(p: POINT) -> Area {
    unsafe {
        let m = MonitorFromPoint(p, MONITOR_DEFAULTTONEAREST);
        let mut mi = MONITORINFO { cbSize: std::mem::size_of::<MONITORINFO>() as u32, ..Default::default() };
        let _ = GetMonitorInfoW(m, &mut mi);
        let r = mi.rcWork; Area { left: r.left as f64, top: r.top as f64, right: r.right as f64, bottom: r.bottom as f64 }
    }
}
fn user_busy() -> bool { unsafe { SHQueryUserNotificationState().map(|s| s != QUNS_ACCEPTS_NOTIFICATIONS && s != QUNS_NOT_PRESENT).unwrap_or(false) } }
fn process_running(name: &str) -> bool {
    unsafe {
        let Ok(snap) = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0) else { return false };
        let mut e = PROCESSENTRY32W { dwSize: std::mem::size_of::<PROCESSENTRY32W>() as u32, ..Default::default() };
        let mut found = false;
        if Process32FirstW(snap, &mut e).is_ok() {
            loop {
                let n = e.szExeFile.iter().position(|c| *c == 0).unwrap_or(e.szExeFile.len());
                if String::from_utf16_lossy(&e.szExeFile[..n]).eq_ignore_ascii_case(name) { found = true; break; }
                if Process32NextW(snap, &mut e).is_err() { break; }
            }
        }
        let _ = CloseHandle(snap);
        found
    }
}
fn local_time() -> (i32, u32, u32, u32, u32, u32) {
    let st = unsafe { windows::Win32::System::SystemInformation::GetLocalTime() };
    (st.wYear as i32, st.wMonth as u32, st.wDay as u32, st.wHour as u32, st.wMinute as u32, st.wSecond as u32)
}
fn local_month_day() -> (u32, u32) { let st = unsafe { windows::Win32::System::SystemInformation::GetLocalTime() }; (st.wMonth as u32, st.wDay as u32) }
const RUN_KEY: PCWSTR = w!("Software\\Microsoft\\Windows\\CurrentVersion\\Run");
fn autostart() -> bool { unsafe { RegGetValueW(HKEY_CURRENT_USER, RUN_KEY, w!("FelineUI.Cat"), RRF_RT_REG_SZ, None, None, None) == ERROR_SUCCESS } }
fn set_autostart(on: bool) {
    unsafe {
        let mut k = HKEY::default();
        if RegOpenKeyExW(HKEY_CURRENT_USER, RUN_KEY, None, KEY_SET_VALUE, &mut k) != ERROR_SUCCESS { return; }
        if on {
            let exe = std::env::current_exe().map(|p| format!("\"{}\"", p.display())).unwrap_or_default();
            let w = wide(&exe); let bytes = std::slice::from_raw_parts(w.as_ptr() as *const u8, w.len() * 2);
            let _ = RegSetValueExW(k, w!("FelineUI.Cat"), None, REG_SZ, Some(bytes));
        } else { let _ = RegDeleteValueW(k, w!("FelineUI.Cat")); }
        let _ = RegCloseKey(k);
    }
}

// ---------------------------------------------------------------- main loop
pub fn run(args: Vec<String>) -> i32 {
    std::panic::set_hook(Box::new(|info| {
        let msg = format!("feline-cat crashed: {info}");
        println!("{msg}");
        let _ = std::fs::write(std::env::temp_dir().join("feline-cat-crash.txt"), &msg);
    }));
    let demo = args.first().map(String::as_str) == Some("--chase-demo");
    unsafe {
        let _ = SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
        let _ = CoInitializeEx(None, COINIT_APARTMENTTHREADED);
    }
    let _mutex = if demo { None } else {
        let m = unsafe { CreateMutexW(None, true, w!("Local\\FelineUI.Cat")) };
        if unsafe { GetLastError() } == ERROR_ALREADY_EXISTS { return 0; }   // one buddy at a time
        m.ok()
    };
    unsafe {
        let hinst: HINSTANCE = GetModuleHandleW(None).map(|m| m.into()).unwrap_or_default();
        let cursor = LoadCursorW(None, IDC_HAND).unwrap_or_default();
        let wc = WNDCLASSW { lpfnWndProc: Some(cat_proc), hInstance: hinst, lpszClassName: w!("FelineCat"), hCursor: cursor, ..Default::default() };
        RegisterClassW(&wc);
        let hc = WNDCLASSW { lpfnWndProc: Some(host_proc), hInstance: hinst, lpszClassName: w!("FelineCatHost"), ..Default::default() };
        RegisterClassW(&hc);
    }
    let folder = if demo {
        let d = std::env::temp_dir().join("feline-cat-demo"); let _ = std::fs::remove_dir_all(&d); let _ = std::fs::create_dir_all(&d);
        let _ = std::fs::write(d.join("catpet.ini"), "cats=Orange Tabby\r\nsound=0\r\nneeds=0\r\nmousechase=0\r\n"); d
    } else {
        std::env::var_os("APPDATA").map(PathBuf::from).unwrap_or_default().join("FelineUI")
    };
    let mut app = App::new(folder, demo);
    app.write_bridge();

    let step = Duration::from_secs_f64(1.0 / logic::HZ);
    let mut last = Instant::now(); let mut acc = Duration::ZERO; let mut last_slow = Instant::now();
    let timer = unsafe {
        windows::Win32::System::Threading::CreateWaitableTimerExW(None, PCWSTR::null(), windows::Win32::System::Threading::CREATE_WAITABLE_TIMER_HIGH_RESOLUTION, windows::Win32::System::Threading::TIMER_ALL_ACCESS.0)
            .or_else(|_| windows::Win32::System::Threading::CreateWaitableTimerExW(None, PCWSTR::null(), 0, windows::Win32::System::Threading::TIMER_ALL_ACCESS.0))
            .ok()
    };
    let frame = Duration::from_micros(16_667);
    let mut next_frame = Instant::now();
    loop {
        // messages
        let mut msg = MSG::default();
        unsafe {
            while PeekMessageW(&mut msg, None, 0, 0, PM_REMOVE).as_bool() {
                if msg.message == WM_QUIT { return 0; }
                let _ = TranslateMessage(&msg); DispatchMessageW(&msg);
            }
        }
        app.handle_input();
        // fixed-step logic, drawn in between at the display's own pace
        let now = Instant::now(); acc += now - last; last = now;
        if acc > step * 8 { acc = step * 8; }   // after a long pause don't fast-forward
        while acc >= step { app.step(); acc -= step; }
        if last_slow.elapsed() >= Duration::from_secs(1) { last_slow = Instant::now(); app.slow(); }
        app.render(acc.as_secs_f64() / step.as_secs_f64());
        app.frame_done();
        if app.demo.as_ref().is_some_and(|d| d.report) {
            let secs = app.demo.as_ref().unwrap().start.elapsed().as_secs_f64();
            println!("FRAMES: {} moving frames, max gap {:.1} ms (in {:.0} s)", app.frames, app.max_gap.as_secs_f64() * 1000.0, secs);
            app.demo.as_mut().unwrap().report = false;
        }
        if let Some(code) = app.demo.as_ref().and_then(|d| d.done) { return code; }
        if app.quit_at.is_some_and(|t| Instant::now() >= t) {
            let keep = app.keep_cats.clone(); app.quitting = false; app.ini.set_cats(&keep); app.save();
            if app.tray_added { unsafe { let nid = NOTIFYICONDATAW { cbSize: std::mem::size_of::<NOTIFYICONDATAW>() as u32, hWnd: app.host, uID: 1, ..Default::default() }; let _ = Shell_NotifyIconW(NIM_DELETE, &nid); } }
            return 0;
        }
        if app.animating() {
            // steady 60 frames a second on a high-resolution timer; input still wakes us at once
            next_frame += frame;
            let now = Instant::now();
            if next_frame < now { next_frame = now + frame / 4; }
            let wait = next_frame - now;
            match timer {
                Some(t) => unsafe {
                    let due = -((wait.as_nanos() / 100) as i64).max(1);
                    let _ = windows::Win32::System::Threading::SetWaitableTimer(t, &due, 0, None, None, false);
                    MsgWaitForMultipleObjects(Some(&[t]), false, 50, QS_ALLINPUT);
                },
                None => if unsafe { DwmFlush() }.is_err() { std::thread::sleep(wait); },
            }
        } else {
            next_frame = Instant::now();
            // nothing moves: wake for input or every 33 ms for blinks and timers
            unsafe { MsgWaitForMultipleObjects(None, false, 33, QS_ALLINPUT); }
        }
    }
}
