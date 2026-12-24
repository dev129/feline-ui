//! Feline UI bridge.
//!
//! The cat buddy's "Feline Settings" dialog writes `%APPDATA%\FelineUI\feline.json`. This module
//! applies it to the shell (glass strength, light/dark wallpaper, occasion wallpaper, optional real
//! blur behind the dock and top bar) and runs signed auto-updates while the user is away.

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
    if vars.get("--feline-glass").and_then(|v| v.as_str()) != Some(glass.as_str()) {
        vars["--feline-glass"] = serde_json::Value::String(glass);
        if let Ok(new_vars) = serde_json::from_value(vars) {
            settings.by_theme.insert(theme_id, new_vars);
            changed = true;
        }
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
/// (catpet/src/Occasions.cs). Returns (light, dark) wallpaper ids.
pub fn occasion_wallpapers(year: i32, month: u8, day: u8) -> Option<(&'static str, &'static str)> {
    let md = month as u32 * 100 + day as u32;
    const DIWALI: &[(i32, u8, u8)] = &[(2026, 11, 8), (2027, 10, 29), (2028, 10, 17), (2029, 11, 5), (2030, 10, 26), (2031, 11, 14)];
    const HOLI: &[(i32, u8, u8)] = &[(2027, 3, 22), (2028, 3, 11), (2029, 3, 1), (2030, 3, 20), (2031, 3, 9)];
    let ord = |y: i32, m: u8, d: u8| -> i64 {
        time::Date::from_calendar_date(y, time::Month::try_from(m).unwrap_or(time::Month::January), d)
            .map(|x| x.to_julian_day() as i64)
            .unwrap_or(i64::MIN / 2)
    };
    let today = ord(year, month, day);
    let near = |table: &[(i32, u8, u8)], before: i64, after: i64| {
        table.iter().any(|&(y, m, d)| y == year && today >= ord(y, m, d) - before && today <= ord(y, m, d) + after)
    };
    if md == 1231 || md == 101 || md == 102 {
        Some(("@catos/wallpaper-newyear", "@catos/wallpaper-newyear"))
    } else if (1218..=1230).contains(&md) {
        Some(("@catos/wallpaper-christmas-day", "@catos/wallpaper-christmas-night"))
    } else if near(DIWALI, 2, 2) {
        Some(("@catos/wallpaper-diwali", "@catos/wallpaper-diwali"))
    } else if near(HOLI, 1, 0) {
        Some(("@catos/wallpaper-holi", "@catos/wallpaper-holi"))
    } else if md == 214 {
        Some(("@catos/wallpaper-sunset", "@catos/wallpaper-sunset"))
    } else if md == 808 {
        Some(("@catos/wallpaper-catday", "@catos/wallpaper-catday"))
    } else if md == 1031 {
        Some(("@catos/wallpaper-night", "@catos/wallpaper-night"))
    } else {
        None
    }
}

fn local_date() -> (i32, u8, u8) {
    let now = time::OffsetDateTime::now_local().unwrap_or_else(|_| time::OffsetDateTime::now_utc());
    (now.year(), now.month() as u8, now.day())
}

/// The bridge as written by the cat, with the occasion wallpapers decided by today's date.
pub fn effective_bridge(mut b: Bridge, date: (i32, u8, u8)) -> Bridge {
    let (light, dark) = match (b.occasions, occasion_wallpapers(date.0, date.1, date.2)) {
        (true, Some(pair)) => pair,
        _ => ("@catos/wallpaper-day", "@catos/wallpaper-night"),
    };
    b.wallpaper_light = light.into();
    b.wallpaper_dark = dark.into();
    b
}

static LAST: Mutex<Option<(Bridge, bool)>> = Mutex::new(None);

fn apply_now(force: bool) {
    let b = effective_bridge(read_bridge(), local_date());
    let light = windows_uses_light_theme();
    {
        let mut last = LAST.lock().unwrap();
        if !force && last.as_ref() == Some(&(b.clone(), light)) {
            return;
        }
        *last = Some((b.clone(), light));
    }
    feline_update_settings(|s| apply_to_settings(s, &b, light));
    apply_real_blur(b.real_blur);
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

async fn auto_update_loop() {
    // first check a few minutes after start, then once a day
    tokio::time::sleep(Duration::from_secs(5 * 60)).await;
    loop {
        if read_bridge().auto_update {
            match super::updater::check_for_updates().await {
                Ok(Some(update)) => {
                    log::info!("Feline UI update {} available, waiting until the user is away", update.version);
                    let since = Instant::now();
                    // wait (max 24 h) for 15 minutes without input and nothing full-screen
                    while since.elapsed() < Duration::from_secs(24 * 3600) {
                        if !read_bridge().auto_update {
                            break;
                        }
                        if idle_seconds() >= 15 * 60 && !user_busy() {
                            super::updater::trace_update_intallation(update).await.log_error();
                            return; // the installer restarts Feline UI
                        }
                        tokio::time::sleep(Duration::from_secs(60)).await;
                    }
                }
                Ok(None) => {}
                Err(err) => log::warn!("Feline UI update check failed: {err:?}"),
            }
        }
        tokio::time::sleep(Duration::from_secs(24 * 3600)).await;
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
        assert_eq!(occasion_wallpapers(2026, 12, 31).unwrap().0, "@catos/wallpaper-newyear");
        assert_eq!(occasion_wallpapers(2027, 10, 27).unwrap().0, "@catos/wallpaper-diwali");
        assert_eq!(occasion_wallpapers(2027, 3, 22).unwrap().0, "@catos/wallpaper-holi");
        assert!(occasion_wallpapers(2027, 6, 3).is_none());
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
}
