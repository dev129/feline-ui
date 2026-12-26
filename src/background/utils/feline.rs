//! Feline UI bridge.
//!
//! The cat buddy's "Feline Settings" dialog writes `%APPDATA%\FelineUI\feline.json`. This module
//! applies it to the shell (glass strength, light/dark wallpaper, occasion wallpaper, optional real
//! blur behind the dock and top bar) and installs new Feline UI releases from GitHub while the user
//! is away (checked against the release's SHA256.txt, Windows asks once for permission).

use std::{
    path::PathBuf,
    sync::Mutex,
    time::{Duration, Instant},
};

use base64::Engine;
use seelen_core::{
    resource::{ThemeId, WallpaperId},
    state::{CATOS_WALLPAPER_COLLECTION, Settings},
};
use serde::Deserialize;
use tauri::Manager;

use crate::{app::get_app_handle, error::ResultLogExt, state::feline_update_settings};

const THEME_ID: &str = "@catos/theme";

#[derive(Debug, Clone, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Bridge {
    pub glass: u32,
    pub real_blur: bool,
    pub look: String,
    pub occasions: bool,
    pub occasion: String,
    pub wallpaper_light: String,
    pub wallpaper_dark: String,
    pub auto_update: bool,
    /// Feline Studio: wallpapers picked for light and dark mode when there's no occasion
    /// ("own" = the user's own photo or video)
    pub base_light: String,
    pub base_dark: String,
    /// Feline Studio: snowfall on the Christmas wallpapers: "off", "light" or "more"
    pub snow: String,
    /// Feline Studio: dock icons grow under the pointer
    pub magnify: bool,
    /// Feline Studio: the user's own photo or video (a copy in %APPDATA%\FelineUI\my-wallpaper)
    pub own_wallpaper: String,
    /// Lite mode: "auto" (on for PCs with 8 GB RAM or less), "on" or "off". Lite = still Windows
    /// wallpaper instead of the animated web one, no blur behind panels.
    pub lite: String,
    /// worked out from `lite` and the PC when applying, never read from the file
    #[serde(skip)]
    pub lite_active: bool,
}

impl Default for Bridge {
    fn default() -> Self {
        Self {
            glass: 60,
            real_blur: false,
            look: "auto".into(),
            occasions: true,
            occasion: String::new(),
            wallpaper_light: "@catos/wallpaper-day".into(),
            wallpaper_dark: "@catos/wallpaper-night".into(),
            auto_update: true,
            base_light: "@catos/wallpaper-day".into(),
            base_dark: "@catos/wallpaper-night".into(),
            snow: "light".into(),
            magnify: true,
            own_wallpaper: String::new(),
            lite: "auto".into(),
            lite_active: false,
        }
    }
}

fn bridge_path() -> Option<PathBuf> {
    std::env::var_os("APPDATA").map(|d| PathBuf::from(d).join("FelineUI").join("feline.json"))
}

pub fn read_bridge() -> Bridge {
    bridge_path()
        .and_then(|p| std::fs::read_to_string(p).ok())
        .and_then(|s| serde_json::from_str(&s).ok())
        .unwrap_or_default()
}

fn windows_uses_light_theme() -> bool {
    use winreg::{RegKey, enums::HKEY_CURRENT_USER};
    RegKey::predef(HKEY_CURRENT_USER)
        .open_subkey(r"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize")
        .and_then(|k| k.get_value::<u32, _>("AppsUseLightTheme"))
        .map(|v| v != 0)
        .unwrap_or(true)
}

/// Pure part, unit-tested: which wallpaper should the Feline collection show.
pub fn pick_wallpaper(b: &Bridge, system_light: bool) -> String {
    let light = match b.look.as_str() {
        "light" => true,
        "dark" => false,
        _ => system_light,
    };
    let w = if light { &b.wallpaper_light } else { &b.wallpaper_dark };
    if w.starts_with('@') { w.clone() } else if light { "@catos/wallpaper-day".into() } else { "@catos/wallpaper-night".into() }
}

/// Pure part, unit-tested: is Lite mode on, given the setting and the PC's RAM in GB.
pub fn lite_on(setting: &str, ram_gb: f64) -> bool {
    match setting {
        "on" => true,
        "off" => false,
        _ => ram_gb > 0.0 && ram_gb <= 8.5,
    }
}

/// Pure part, unit-tested: the still picture (in static/feline-lite) for a wallpaper id.
pub fn lite_image_for(wallpaper_id: &str) -> &'static str {
    let id = wallpaper_id.trim_end_matches("-nosnow").trim_end_matches("-moresnow");
    match id {
        "@catos/wallpaper-christmas-day" => "christmas-day.jpg",
        "@catos/wallpaper-christmas-night" => "christmas-night.jpg",
        "@catos/wallpaper-newyear-day" => "newyear-day.jpg",
        "@catos/wallpaper-newyear-night" => "newyear-night.jpg",
        "@catos/wallpaper-night" => "night.jpg",
        "@catos/wallpaper-sunset" => "sunset.jpg",
        "@catos/wallpaper-rainy" => "rainy.jpg",
        _ => "day.jpg",
    }
}

const BACKDROP_FULL: &str = "blur(var(--feline-blur)) saturate(150%)";

/// Applies glass + wallpaper to the settings. Returns true if anything changed.
pub fn apply_to_settings(settings: &mut Settings, b: &Bridge, system_light: bool) -> bool {
    let mut changed = false;

    // glass strength -> css variable of the cat theme (works without a variable definition)
    let glass = b.glass.min(100).to_string();
    let theme_id: ThemeId = THEME_ID.into();
    let mut vars = settings
        .by_theme
        .get(&theme_id)
        .and_then(|v| serde_json::to_value(v).ok())
        .unwrap_or_else(|| serde_json::json!({}));
    let magnify = if b.magnify { "1" } else { "0" }.to_string();
    let mut vars_changed = false;
    let backdrop = if b.lite_active { "none" } else { BACKDROP_FULL }.to_string();
    let lite_flag = if b.lite_active { "1" } else { "0" }.to_string();
    // Lite mode turns the web wallpaper off; when Lite ends, turn it back on only if Lite turned it off
    let was_lite = vars.get("--feline-lite").and_then(|v| v.as_str()) == Some("1");
    if b.lite_active && settings.by_widget.wall.enabled {
        settings.by_widget.wall.enabled = false;
        changed = true;
    } else if !b.lite_active && was_lite && !settings.by_widget.wall.enabled {
        settings.by_widget.wall.enabled = true;
        changed = true;
    }
    for (name, value) in [
        ("--feline-glass", glass),
        ("--feline-magnify", magnify),
        ("--feline-backdrop", backdrop),
        ("--feline-lite", lite_flag),
    ] {
        if vars.get(name).and_then(|v| v.as_str()) != Some(value.as_str()) {
            vars[name] = serde_json::Value::String(value);
            vars_changed = true;
        }
    }
    if vars_changed && let Ok(new_vars) = serde_json::from_value(vars) {
        settings.by_theme.insert(theme_id, new_vars);
        changed = true;
    }

    // light/dark (or occasion) wallpaper in the bundled Feline collection only; a collection the
    // user made themselves is never touched.
    let wall = pick_wallpaper(b, system_light);
    if let Some(col) = settings
        .wallpaper_collections
        .iter_mut()
        .find(|c| c.id == CATOS_WALLPAPER_COLLECTION)
    {
        let current = col
            .wallpapers
            .first()
            .and_then(|w| serde_json::to_value(w).ok())
            .and_then(|v| v.as_str().map(str::to_owned));
        if col.wallpapers.len() != 1 || current.as_deref() != Some(wall.as_str()) {
            let id: WallpaperId = wall.as_str().into();
            col.wallpapers = vec![id];
            changed = true;
        }
    }
    changed
}

/// Occasion wallpapers decided by date in the shell itself, so they work even when the cat app
/// isn't running and never stay stuck after the occasion ends. Same calendar as the cat
/// (cat/src/logic.rs and catpet/src/Occasions.cs): Christmas 18 to 25 Dec, then New Year
/// 26 Dec to 5 Jan, by the owner's choice. Returns (light, dark) wallpaper ids.
pub fn occasion_wallpapers(_year: i32, month: u8, day: u8) -> Option<(&'static str, &'static str)> {
    let md = month as u32 * 100 + day as u32;
    if (1218..=1225).contains(&md) {
        Some(("@catos/wallpaper-christmas-day", "@catos/wallpaper-christmas-night"))
    } else if (1226..=1231).contains(&md) || (101..=105).contains(&md) {
        Some(("@catos/wallpaper-newyear-day", "@catos/wallpaper-newyear-night"))
    } else {
        None
    }
}

fn local_date() -> (i32, u8, u8) {
    let now = time::OffsetDateTime::now_local().unwrap_or_else(|_| time::OffsetDateTime::now_utc());
    (now.year(), now.month() as u8, now.day())
}

/// Bundled Feline wallpapers the Studio can pick as light/dark base (not the occasion ones).
pub const BASE_WALLPAPERS: &[&str] = &[
    "@catos/wallpaper-day",
    "@catos/wallpaper-night",
    "@catos/wallpaper-rainy",
    "@catos/wallpaper-sunset",
    "@catos/wallpaper-christmas-day",
    "@catos/wallpaper-christmas-night",
];

fn snow_variant(id: &str, snow: &str) -> String {
    if !id.starts_with("@catos/wallpaper-christmas-") {
        return id.to_string();
    }
    match snow {
        "off" => format!("{id}-nosnow"),
        "more" => format!("{id}-moresnow"),
        _ => id.to_string(),
    }
}

/// The bridge as written by the cat, with the occasion wallpapers decided by today's date.
/// `own` is the wallpaper id of the user's own photo/video once it has been imported.
pub fn effective_bridge_with(mut b: Bridge, date: (i32, u8, u8), own: Option<&str>) -> Bridge {
    let base = |w: &str, fallback: &'static str| -> String {
        if w == "own" {
            return own.map(str::to_owned).unwrap_or_else(|| fallback.to_string());
        }
        if BASE_WALLPAPERS.contains(&w) { w.to_string() } else { fallback.to_string() }
    };
    let (light, dark) = match (b.occasions, occasion_wallpapers(date.0, date.1, date.2)) {
        (true, Some((l, d))) => (l.to_string(), d.to_string()),
        _ => (base(&b.base_light, "@catos/wallpaper-day"), base(&b.base_dark, "@catos/wallpaper-night")),
    };
    b.wallpaper_light = snow_variant(&light, &b.snow);
    b.wallpaper_dark = snow_variant(&dark, &b.snow);
    b
}

pub fn effective_bridge(b: Bridge, date: (i32, u8, u8)) -> Bridge {
    effective_bridge_with(b, date, None)
}

static LAST: Mutex<Option<(Bridge, bool)>> = Mutex::new(None);

/// The user's own photo/video (Feline Studio) becomes a normal wallpaper resource, imported once
/// per file. Returns its wallpaper id once the import has finished.
static OWN: Mutex<Option<(String, Option<String>)>> = Mutex::new(None);

fn own_wallpaper_id(path: &str) -> Option<String> {
    if path.is_empty() {
        return None;
    }
    let mut own = OWN.lock().ok()?;
    if let Some((p, id)) = own.as_ref()
        && p == path
    {
        return id.clone();
    }
    // new file: remember it and import it in the background
    *own = Some((path.to_string(), None));
    let path = path.to_string();
    crate::get_tokio_handle().spawn(async move {
        let src = PathBuf::from(&path);
        let name = format!("feline-own-{:x}", path.bytes().fold(0u64, |h, c| h.wrapping_mul(31).wrapping_add(c as u64)));
        let folder = crate::utils::constants::SEELEN_COMMON.user_wallpapers_path().join(name);
        let result = if folder.join("metadata.yml").exists() {
            <seelen_core::resource::Wallpaper as seelen_core::resource::SluResource>::load(&folder)
                .await
                .map(|w| w.id.to_string())
        } else {
            seelen_core::resource::Wallpaper::create_from_file(&src, &folder, true).await.map(|w| w.id.to_string())
        };
        match result {
            Ok(id) => {
                log::info!("Feline Studio: own wallpaper ready as {id}");
                if let Ok(mut own) = OWN.lock() {
                    *own = Some((path, Some(id)));
                }
            }
            Err(err) => log::warn!("Feline Studio: own wallpaper not imported: {err:?}"),
        }
    });
    None
}

fn apply_now(force: bool) {
    let raw = read_bridge();
    let own = own_wallpaper_id(&raw.own_wallpaper);
    let mut b = effective_bridge_with(raw, local_date(), own.as_deref());
    b.lite_active = lite_on(&b.lite, ram_gb());
    let light = windows_uses_light_theme();
    {
        let mut last = LAST.lock().unwrap();
        if !force && last.as_ref() == Some(&(b.clone(), light)) {
            return;
        }
        *last = Some((b.clone(), light));
    }
    feline_update_settings(|s| apply_to_settings(s, &b, light));
    apply_real_blur(b.real_blur && !b.lite_active);
    apply_lite_wallpaper(&b, light);
}

fn ram_gb() -> f64 {
    use windows::Win32::System::SystemInformation::{GlobalMemoryStatusEx, MEMORYSTATUSEX};
    let mut m = MEMORYSTATUSEX {
        dwLength: std::mem::size_of::<MEMORYSTATUSEX>() as u32,
        ..Default::default()
    };
    unsafe {
        if GlobalMemoryStatusEx(&mut m).is_ok() {
            m.ullTotalPhys as f64 / (1024.0 * 1024.0 * 1024.0)
        } else {
            0.0
        }
    }
}

fn lite_backup_path() -> Option<PathBuf> {
    bridge_path().map(|p| p.with_file_name("lite-wallpaper-backup.txt"))
}

fn windows_wallpaper() -> Option<String> {
    use windows::Win32::UI::WindowsAndMessaging::{
        SPI_GETDESKWALLPAPER, SYSTEM_PARAMETERS_INFO_UPDATE_FLAGS, SystemParametersInfoW,
    };
    let mut buf = [0u16; 1024];
    unsafe {
        SystemParametersInfoW(
            SPI_GETDESKWALLPAPER,
            buf.len() as u32,
            Some(buf.as_mut_ptr() as *mut _),
            SYSTEM_PARAMETERS_INFO_UPDATE_FLAGS(0),
        )
        .ok()?;
    }
    let len = buf.iter().position(|c| *c == 0).unwrap_or(buf.len());
    Some(String::from_utf16_lossy(&buf[..len]))
}

fn set_windows_wallpaper(path: &str) {
    use windows::Win32::UI::WindowsAndMessaging::{
        SPI_SETDESKWALLPAPER, SPIF_SENDCHANGE, SPIF_UPDATEINIFILE, SystemParametersInfoW,
    };
    let mut wide: Vec<u16> = path.encode_utf16().chain(std::iter::once(0)).collect();
    let r = unsafe {
        SystemParametersInfoW(
            SPI_SETDESKWALLPAPER,
            0,
            Some(wide.as_mut_ptr() as *mut _),
            SPIF_UPDATEINIFILE | SPIF_SENDCHANGE,
        )
    };
    if let Err(err) = r {
        log::warn!("Lite mode: could not set the Windows wallpaper: {err:?}");
    }
}

static LITE_WALL: Mutex<Option<String>> = Mutex::new(None);

/// Lite mode: a still cat picture as the normal Windows wallpaper (the web wallpaper is off).
/// The user's own Windows wallpaper is saved once and put back when Lite mode ends.
fn apply_lite_wallpaper(b: &Bridge, system_light: bool) {
    let Some(backup) = lite_backup_path() else { return };
    if !b.lite_active {
        if backup.exists() {
            if let Ok(old) = std::fs::read_to_string(&backup) {
                set_windows_wallpaper(old.trim());
            }
            let _ = std::fs::remove_file(&backup);
        }
        *LITE_WALL.lock().unwrap() = None;
        return;
    }
    let Ok(dir) = get_app_handle().path().resource_dir() else { return };
    let img = dir
        .join("static")
        .join("feline-lite")
        .join(lite_image_for(&pick_wallpaper(b, system_light)));
    if !img.exists() {
        return;
    }
    let img = img.to_string_lossy().trim_start_matches(r"\\?\").to_string();
    let mut last = LITE_WALL.lock().unwrap();
    if last.as_deref() == Some(img.as_str()) {
        return;
    }
    if !backup.exists() {
        let current = windows_wallpaper().unwrap_or_default();
        if !current.contains("feline-lite") {
            let _ = std::fs::write(&backup, current);
        }
    }
    set_windows_wallpaper(&img);
    *last = Some(img);
}

fn is_win11() -> bool {
    windows_version_build() >= 22000
}

fn windows_version_build() -> u32 {
    use winreg::{RegKey, enums::HKEY_LOCAL_MACHINE};
    RegKey::predef(HKEY_LOCAL_MACHINE)
        .open_subkey(r"SOFTWARE\Microsoft\Windows NT\CurrentVersion")
        .and_then(|k| k.get_value::<String, _>("CurrentBuildNumber"))
        .ok()
        .and_then(|s| s.parse().ok())
        .unwrap_or(0)
}

/// Experimental: DWM acrylic behind the dock and the top bar (Windows 11 only).
fn apply_real_blur(on: bool) {
    let on = on && is_win11();
    for (label, window) in get_app_handle().webview_windows() {
        let Ok(decoded) = base64::engine::general_purpose::URL_SAFE_NO_PAD.decode(label.as_bytes()) else {
            continue;
        };
        let decoded = String::from_utf8_lossy(&decoded);
        if !(decoded.starts_with("@seelen/fancy-toolbar") || decoded.starts_with("@seelen/weg")) {
            continue;
        }
        let result = if on {
            window.set_effects(
                tauri::window::EffectsBuilder::new()
                    .effect(tauri::window::Effect::Acrylic)
                    .build(),
            )
        } else {
            window.set_effects(None::<tauri::utils::config::WindowEffectsConfig>)
        };
        result.log_error();
    }
}

// ---------------- auto-update ----------------

fn idle_seconds() -> u64 {
    use windows::Win32::{
        System::SystemInformation::GetTickCount,
        UI::Input::KeyboardAndMouse::{GetLastInputInfo, LASTINPUTINFO},
    };
    unsafe {
        let mut info = LASTINPUTINFO {
            cbSize: std::mem::size_of::<LASTINPUTINFO>() as u32,
            dwTime: 0,
        };
        if !GetLastInputInfo(&mut info).as_bool() {
            return 0;
        }
        (GetTickCount().wrapping_sub(info.dwTime) / 1000) as u64
    }
}

/// true while a full-screen app, game or presentation runs (Windows "busy" states)
fn user_busy() -> bool {
    use windows::Win32::UI::Shell::{QUNS_ACCEPTS_NOTIFICATIONS, SHQueryUserNotificationState};
    unsafe { SHQueryUserNotificationState().map(|s| s != QUNS_ACCEPTS_NOTIFICATIONS).unwrap_or(false) }
}

// ---------- auto-update from Feline UI's own GitHub releases ----------
//
// No signing key needed: the app only accepts files from https://github.com/dev129/feline-ui/releases,
// checks each download against the SHA256.txt of the same release, and runs the installer through
// Windows (one "Yes" on the Windows permission prompt). Pure parts below are unit-tested.

/// all releases (Windows "v2.9.2" and Android "android-v3.0.0" share the repo, so "latest" may be the Android one)
pub const RELEASES_API: &str = "https://api.github.com/repos/dev129/feline-ui/releases?per_page=30";
pub const DOWNLOAD_PREFIX: &str = "https://github.com/dev129/feline-ui/releases/download/";

pub fn parse_version(v: &str) -> Option<(u64, u64, u64)> {
    let v = v.trim().trim_start_matches('v');
    let mut it = v.split(['.', '-', '+']);
    Some((it.next()?.parse().ok()?, it.next()?.parse().ok()?, it.next()?.parse().ok()?))
}

#[derive(Debug, Clone, PartialEq)]
pub struct ReleaseUpdate {
    pub version: String,
    pub installer_name: String,
    pub installer_url: String,
    pub sums_url: String,
}

fn safe_asset_url(u: &str) -> bool {
    u.starts_with(DOWNLOAD_PREFIX) && !u.contains("..") && !u.contains('?') && !u.contains('#') && !u[8..].contains("//")
}

/// From the GitHub releases JSON (a list, or one release): the newest Windows release ("vX.Y.Z")
/// that is newer than `current`, with the installer to use (.msi for MSI installs, the setup .exe otherwise).
pub fn pick_release_update(releases_json: &str, current: &str, msi: bool) -> Option<ReleaseUpdate> {
    let v: serde_json::Value = serde_json::from_str(releases_json).ok()?;
    let list = match v {
        serde_json::Value::Array(a) => a,
        one @ serde_json::Value::Object(_) => vec![one],
        _ => return None,
    };
    let cur = parse_version(current)?;
    list.iter()
        .filter_map(|r| {
            let tag = r["tag_name"].as_str()?;
            let is_windows_tag = tag.starts_with('v') && tag[1..].split('.').count() == 3;
            let ver = parse_version(tag)?;
            (is_windows_tag && ver > cur).then(|| (ver, r))
        })
        .filter_map(|(ver, r)| pick_from_release(r, msi).map(|u| (ver, u)))
        .max_by_key(|(ver, _)| *ver)
        .map(|(_, u)| u)
}

fn pick_from_release(r: &serde_json::Value, msi: bool) -> Option<ReleaseUpdate> {
    if r["draft"].as_bool().unwrap_or(false) || r["prerelease"].as_bool().unwrap_or(false) {
        return None;
    }
    let tag = r["tag_name"].as_str()?;
    let suffix = if msi { "_x64.msi" } else { "_x64-setup.exe" };
    let assets = r["assets"].as_array()?;
    let find = |pred: &dyn Fn(&str) -> bool| {
        assets.iter().find_map(|a| {
            let name = a["name"].as_str()?;
            let url = a["browser_download_url"].as_str()?;
            (pred(name) && safe_asset_url(url) && url.ends_with(&format!("/{name}"))).then(|| (name.to_string(), url.to_string()))
        })
    };
    let (installer_name, installer_url) =
        find(&|n: &str| n.starts_with("Feline-UI_") && n.ends_with(suffix) && !n.contains(['/', '\\']))?;
    let (_, sums_url) = find(&|n: &str| n == "SHA256.txt")?;
    Some(ReleaseUpdate { version: tag.trim_start_matches('v').to_string(), installer_name, installer_url, sums_url })
}

/// The hash for `name` in a `sha256sum` style file ("<64 hex>  <name>").
pub fn expected_sha256(sums: &str, name: &str) -> Option<String> {
    sums.lines().find_map(|l| {
        let mut parts = l.split_whitespace();
        let hash = parts.next()?;
        let file = parts.next()?.trim_start_matches('*');
        (file == name && hash.len() == 64 && hash.chars().all(|c| c.is_ascii_hexdigit())).then(|| hash.to_ascii_lowercase())
    })
}

async fn auto_update_loop() {
    // then every 6 hours
    // first check 10 minutes after start, so it never competes with signing in
    tokio::time::sleep(Duration::from_secs(10 * 60)).await;
    loop {
        if read_bridge().auto_update {
            match super::updater::feline_release_update().await {
                Ok(Some((update, file))) => {
                    log::info!("Feline UI {} downloaded and checked, waiting until the user is away", update.version);
                    let since = Instant::now();
                    // wait (max 24 h) for 15 minutes without input and nothing full-screen
                    while since.elapsed() < Duration::from_secs(24 * 3600) {
                        if !read_bridge().auto_update {
                            break;
                        }
                        if idle_seconds() >= 15 * 60 && !user_busy() {
                            match super::updater::feline_run_installer(&file) {
                                Ok(()) => return, // the installer closes and restarts Feline UI
                                Err(err) => {
                                    log::warn!("Feline UI update not started: {err:?}");
                                    break;
                                }
                            }
                        }
                        tokio::time::sleep(Duration::from_secs(60)).await;
                    }
                }
                Ok(None) => {}
                Err(err) => log::warn!("Feline UI update check failed: {err:?}"),
            }
        }
        tokio::time::sleep(Duration::from_secs(6 * 3600)).await;
    }
}

pub fn start() {
    crate::get_tokio_handle().spawn(async {
        apply_now(true);
        loop {
            // every 3 s: Feline Settings changes, Windows light/dark switch and the date are
            // re-checked; apply_now only touches the shell when something actually changed
            tokio::time::sleep(Duration::from_secs(3)).await;
            apply_now(false);
        }
    });
    crate::get_tokio_handle().spawn(auto_update_loop());
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn lite_mode_rules() {
        assert!(lite_on("auto", 7.9));
        assert!(lite_on("auto", 8.0));
        assert!(!lite_on("auto", 16.0));
        assert!(!lite_on("auto", 0.0), "unknown RAM: stay normal");
        assert!(lite_on("on", 32.0));
        assert!(!lite_on("off", 4.0));
        assert_eq!(lite_image_for("@catos/wallpaper-christmas-night-moresnow"), "christmas-night.jpg");
        assert_eq!(lite_image_for("@catos/wallpaper-christmas-day-nosnow"), "christmas-day.jpg");
        assert_eq!(lite_image_for("@catos/wallpaper-newyear-night"), "newyear-night.jpg");
        assert_eq!(lite_image_for("@catos/wallpaper-newyear-day"), "newyear-day.jpg");
        assert_eq!(lite_image_for("@catos/wallpaper-night"), "night.jpg");
        assert_eq!(lite_image_for("@user/my-photo"), "day.jpg");
    }

    #[test]
    fn lite_turns_web_wallpaper_off_and_back() {
        let mut s = Settings::default();
        s.by_widget.wall.enabled = true;
        let mut b = Bridge::default();
        b.lite_active = true;
        assert!(apply_to_settings(&mut s, &b, true));
        assert!(!s.by_widget.wall.enabled, "lite: web wallpaper off");
        b.lite_active = false;
        assert!(apply_to_settings(&mut s, &b, true));
        assert!(s.by_widget.wall.enabled, "lite ended: back on");
        // the user turned the wallpaper off themselves: leaving normal mode alone keeps it off
        s.by_widget.wall.enabled = false;
        apply_to_settings(&mut s, &b, true);
        assert!(!s.by_widget.wall.enabled);
    }

    #[test]
    fn picks_light_dark_and_occasions() {
        let mut b = Bridge::default();
        assert_eq!(pick_wallpaper(&b, true), "@catos/wallpaper-day");
        assert_eq!(pick_wallpaper(&b, false), "@catos/wallpaper-night");
        b.look = "dark".into();
        assert_eq!(pick_wallpaper(&b, true), "@catos/wallpaper-night");
        b.look = "auto".into();
        b.wallpaper_light = "@catos/wallpaper-christmas-day".into();
        b.wallpaper_dark = "@catos/wallpaper-christmas-night".into();
        assert_eq!(pick_wallpaper(&b, false), "@catos/wallpaper-christmas-night");
        b.wallpaper_dark = "not-a-resource".into();
        assert_eq!(pick_wallpaper(&b, false), "@catos/wallpaper-night");
    }

    #[test]
    fn christmas_follows_light_and_dark() {
        let b = effective_bridge(Bridge::default(), (2026, 12, 24));
        assert_eq!(pick_wallpaper(&b, true), "@catos/wallpaper-christmas-day");
        assert_eq!(pick_wallpaper(&b, false), "@catos/wallpaper-christmas-night");
        // cat app wrote a stale Christmas bridge, but it's March now: back to normal
        let mut stale = Bridge::default();
        stale.wallpaper_light = "@catos/wallpaper-christmas-day".into();
        let b = effective_bridge(stale, (2027, 3, 5));
        assert_eq!(pick_wallpaper(&b, true), "@catos/wallpaper-day");
        // occasions off in Feline Settings
        let mut off = Bridge::default();
        off.occasions = false;
        assert_eq!(pick_wallpaper(&effective_bridge(off, (2026, 12, 25)), false), "@catos/wallpaper-night");
        // Christmas 18 to 25 Dec, New Year 26 Dec to 5 Jan, nothing else
        assert_eq!(occasion_wallpapers(2026, 12, 18).unwrap().1, "@catos/wallpaper-christmas-night");
        assert_eq!(occasion_wallpapers(2026, 12, 25).unwrap().0, "@catos/wallpaper-christmas-day");
        assert_eq!(occasion_wallpapers(2026, 12, 26).unwrap(), ("@catos/wallpaper-newyear-day", "@catos/wallpaper-newyear-night"));
        assert_eq!(occasion_wallpapers(2026, 12, 31).unwrap().1, "@catos/wallpaper-newyear-night");
        assert_eq!(occasion_wallpapers(2027, 1, 1).unwrap().0, "@catos/wallpaper-newyear-day");
        assert_eq!(occasion_wallpapers(2027, 1, 5).unwrap().1, "@catos/wallpaper-newyear-night");
        assert!(occasion_wallpapers(2027, 1, 6).is_none());
        assert!(occasion_wallpapers(2026, 12, 17).is_none());
        for (y, m, d) in [(2027, 10, 29), (2027, 3, 22), (2027, 8, 8), (2027, 2, 14), (2027, 10, 31), (2027, 6, 3)] {
            assert!(occasion_wallpapers(y, m, d).is_none(), "no other festival on {y}-{m}-{d}");
        }
    }

    #[test]
    fn new_year_follows_light_and_dark_and_ignores_snow() {
        let mut b = Bridge::default();
        b.snow = "more".into();
        let e = effective_bridge(b.clone(), (2026, 12, 31));
        assert_eq!(pick_wallpaper(&e, true), "@catos/wallpaper-newyear-day");
        assert_eq!(pick_wallpaper(&e, false), "@catos/wallpaper-newyear-night");
        // Christmas Day still has its own wallpaper, with the snow level
        assert_eq!(pick_wallpaper(&effective_bridge(b.clone(), (2026, 12, 25)), false), "@catos/wallpaper-christmas-night-moresnow");
        // after 5 Jan: the Studio picks again
        assert_eq!(pick_wallpaper(&effective_bridge(b, (2027, 1, 6)), true), "@catos/wallpaper-day");
    }

    #[test]
    fn apply_switches_collection_wallpaper() {
        let mut s = Settings::default();
        let b = effective_bridge(Bridge::default(), (2026, 12, 24));
        assert!(apply_to_settings(&mut s, &b, false));
        let col = s.wallpaper_collections.iter().find(|c| c.id == CATOS_WALLPAPER_COLLECTION).unwrap();
        assert_eq!(serde_json::to_value(&col.wallpapers[0]).unwrap(), "@catos/wallpaper-christmas-night");
        assert!(!apply_to_settings(&mut s, &b, false), "no change the second time");
        assert!(apply_to_settings(&mut s, &b, true), "mode switch changes it");
        let col = s.wallpaper_collections.iter().find(|c| c.id == CATOS_WALLPAPER_COLLECTION).unwrap();
        assert_eq!(serde_json::to_value(&col.wallpapers[0]).unwrap(), "@catos/wallpaper-christmas-day");
    }

    #[test]
    fn bridge_parses_partial_json() {
        let b: Bridge = serde_json::from_str(r#"{"glass": 35, "look": "light"}"#).unwrap();
        assert_eq!(b.glass, 35);
        assert_eq!(b.look, "light");
        assert!(b.auto_update);
    }

    fn release_json(tag: &str, url_override: Option<&str>) -> String {
        let v = tag.trim_start_matches('v');
        let exe = format!("Feline-UI_{v}_x64-setup.exe");
        let msi = format!("Feline-UI_{v}_x64.msi");
        let base = format!("{DOWNLOAD_PREFIX}{tag}/");
        serde_json::json!({
            "tag_name": tag, "draft": false, "prerelease": false,
            "assets": [
                {"name": exe, "browser_download_url": url_override.map(String::from).unwrap_or(format!("{base}{exe}"))},
                {"name": msi, "browser_download_url": format!("{base}{msi}")},
                {"name": "SHA256.txt", "browser_download_url": format!("{base}SHA256.txt")}
            ]
        })
        .to_string()
    }

    #[test]
    fn feline_update_picks_newer_release_and_right_installer() {
        assert_eq!(parse_version("v2.9.10"), Some((2, 9, 10)));
        let u = pick_release_update(&release_json("v2.9.3", None), "2.9.2", false).unwrap();
        assert_eq!(u.version, "2.9.3");
        assert_eq!(u.installer_name, "Feline-UI_2.9.3_x64-setup.exe");
        assert_eq!(u.installer_url, format!("{DOWNLOAD_PREFIX}v2.9.3/Feline-UI_2.9.3_x64-setup.exe"));
        let m = pick_release_update(&release_json("v2.9.3", None), "2.9.2", true).unwrap();
        assert_eq!(m.installer_name, "Feline-UI_2.9.3_x64.msi");
        assert!(m.sums_url.ends_with("/v2.9.3/SHA256.txt"));
        // same or older: nothing to do
        assert!(pick_release_update(&release_json("v2.9.2", None), "2.9.2", false).is_none());
        assert!(pick_release_update(&release_json("v2.9.1", None), "2.9.2", false).is_none());
        // a download from anywhere but Feline UI's own releases is refused
        assert!(pick_release_update(&release_json("v2.9.3", Some("https://evil.example/Feline-UI_2.9.3_x64-setup.exe")), "2.9.2", false).is_none());
        assert!(pick_release_update(&release_json("v2.9.3", Some("https://github.com/dev129/feline-ui/releases/download/../../x/Feline-UI_2.9.3_x64-setup.exe")), "2.9.2", false).is_none());
        assert!(pick_release_update("not json", "2.9.2", false).is_none());
    }

    #[test]
    fn feline_update_reads_checksums() {
        let h = "a".repeat(64);
        let sums = format!("{h}  Feline-UI_2.9.3_x64-setup.exe\n{}  Feline-UI_2.9.3_x64.msi\n", "B".repeat(64));
        assert_eq!(expected_sha256(&sums, "Feline-UI_2.9.3_x64-setup.exe"), Some(h));
        assert_eq!(expected_sha256(&sums, "Feline-UI_2.9.3_x64.msi"), Some("b".repeat(64)));
        assert_eq!(expected_sha256(&sums, "other.exe"), None);
        assert_eq!(expected_sha256("xyz  Feline-UI_2.9.3_x64.msi", "Feline-UI_2.9.3_x64.msi"), None);
    }

    #[test]
    fn feline_studio_base_wallpapers_snow_and_own() {
        let mut b = Bridge::default();
        b.base_light = "@catos/wallpaper-sunset".into();
        b.base_dark = "@catos/wallpaper-rainy".into();
        // no occasion: the Studio picks
        let e = effective_bridge(b.clone(), (2027, 6, 3));
        assert_eq!(pick_wallpaper(&e, true), "@catos/wallpaper-sunset");
        assert_eq!(pick_wallpaper(&e, false), "@catos/wallpaper-rainy");
        // Christmas wins, with the snow level picked in the Studio
        b.snow = "more".into();
        let e = effective_bridge(b.clone(), (2026, 12, 24));
        assert_eq!(pick_wallpaper(&e, false), "@catos/wallpaper-christmas-night-moresnow");
        b.snow = "off".into();
        let e = effective_bridge(b.clone(), (2026, 12, 24));
        assert_eq!(pick_wallpaper(&e, true), "@catos/wallpaper-christmas-day-nosnow");
        // an unknown id from the file never reaches the shell
        b.base_light = "@someone/else".into();
        assert_eq!(pick_wallpaper(&effective_bridge(b.clone(), (2027, 6, 3)), true), "@catos/wallpaper-day");
        // own photo: used once imported, plain default before that
        b.base_dark = "own".into();
        assert_eq!(pick_wallpaper(&effective_bridge_with(b.clone(), (2027, 6, 3), None), false), "@catos/wallpaper-night");
        assert_eq!(pick_wallpaper(&effective_bridge_with(b, (2027, 6, 3), Some("@user/xabc")), false), "@user/xabc");
    }

    #[test]
    fn feline_studio_magnify_var() {
        let mut s = Settings::default();
        let mut b = effective_bridge(Bridge::default(), (2027, 6, 3));
        b.magnify = false;
        assert!(apply_to_settings(&mut s, &b, true));
        let vars = serde_json::to_value(s.by_theme.get(&ThemeId::from(THEME_ID)).unwrap()).unwrap();
        assert_eq!(vars["--feline-magnify"], "0");
        assert_eq!(vars["--feline-glass"], "60");
    }

    #[test]
    fn feline_update_ignores_android_releases_and_picks_newest() {
        let list = format!(
            "[{}, {}, {}]",
            release_json("v2.9.3", None),
            r#"{"tag_name":"android-v3.1.0","draft":false,"prerelease":false,"assets":[{"name":"Feline-UI-Android-3.1.0.apk","browser_download_url":"https://github.com/dev129/feline-ui/releases/download/android-v3.1.0/Feline-UI-Android-3.1.0.apk"}]}"#,
            release_json("v2.9.4", None)
        );
        let u = pick_release_update(&list, "2.9.2", true).unwrap();
        assert_eq!(u.version, "2.9.4");
        assert_eq!(u.installer_name, "Feline-UI_2.9.4_x64.msi");
        let only_android = r#"[{"tag_name":"android-v3.1.0","draft":false,"prerelease":false,"assets":[]}]"#;
        assert!(pick_release_update(only_android, "2.9.2", false).is_none());
    }
}
