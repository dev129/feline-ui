//! Feline UI: start the cat buddy (bundled at `<install>/catpet/`) together with Feline UI.
//! The cat keeps a single instance itself, so starting it twice is harmless.
//!
//! Sign-in is the busiest moment of the day, so the cat waits: at least a few seconds after the
//! shell is up, then until the PC calms down (or 25 s at most).

use std::time::{Duration, Instant};

use tauri::Manager;

use crate::app::get_app_handle;

const MIN_WAIT: Duration = Duration::from_secs(6);
const MAX_WAIT: Duration = Duration::from_secs(25);
/// "calm" = the whole PC used less than this share of CPU over the last second
const CALM_CPU: f64 = 0.30;

/// Pure part, unit-tested: may the cat start now?
pub fn may_start(waited: Duration, cpu_busy: Option<f64>) -> bool {
    if waited < MIN_WAIT {
        return false;
    }
    if waited >= MAX_WAIT {
        return true;
    }
    matches!(cpu_busy, Some(b) if b < CALM_CPU)
}

fn system_times() -> Option<(u64, u64)> {
    use windows::Win32::{Foundation::FILETIME, System::Threading::GetSystemTimes};
    let (mut idle, mut kernel, mut user) = (FILETIME::default(), FILETIME::default(), FILETIME::default());
    unsafe { GetSystemTimes(Some(&mut idle), Some(&mut kernel), Some(&mut user)).ok()? };
    let v = |f: FILETIME| ((f.dwHighDateTime as u64) << 32) | f.dwLowDateTime as u64;
    // kernel time includes idle time
    Some((v(idle), v(kernel) + v(user)))
}

/// share of CPU in use over the last `window`
async fn cpu_busy(window: Duration) -> Option<f64> {
    let (i0, t0) = system_times()?;
    tokio::time::sleep(window).await;
    let (i1, t1) = system_times()?;
    let total = t1.saturating_sub(t0);
    if total == 0 {
        return None;
    }
    Some(1.0 - (i1.saturating_sub(i0) as f64 / total as f64))
}

pub fn launch_catpet_when_calm() {
    crate::get_tokio_handle().spawn(async {
        let start = Instant::now();
        loop {
            let busy = if start.elapsed() >= MIN_WAIT { cpu_busy(Duration::from_secs(1)).await } else { None };
            if may_start(start.elapsed(), busy) {
                log::info!("Starting the cat after {:.1} s (CPU {:?})", start.elapsed().as_secs_f64(), busy);
                launch_catpet();
                return;
            }
            if start.elapsed() < MIN_WAIT {
                tokio::time::sleep(Duration::from_millis(500)).await;
            }
        }
    });
}

pub fn launch_catpet() {
    let Ok(dir) = get_app_handle().path().resource_dir() else {
        return;
    };
    // the native cat (Feline UI 3) first, the .NET one as fallback
    let exe = ["feline-cat.exe", "CatPet.exe"]
        .iter()
        .map(|f| dir.join("catpet").join(f))
        .find(|p| p.exists());
    let Some(exe) = exe else {
        log::debug!("Cat not bundled in {}", dir.join("catpet").display());
        return;
    };
    if let Err(err) = std::process::Command::new(&exe).spawn() {
        log::warn!("Could not start the cat: {err:?}");
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn cat_waits_for_a_calm_pc() {
        assert!(!may_start(Duration::from_secs(2), Some(0.05)), "never in the first seconds");
        assert!(!may_start(Duration::from_secs(8), Some(0.80)), "PC busy: wait");
        assert!(!may_start(Duration::from_secs(8), None), "unknown: wait");
        assert!(may_start(Duration::from_secs(8), Some(0.10)), "calm: go");
        assert!(may_start(Duration::from_secs(26), Some(0.95)), "never wait forever");
    }
}
