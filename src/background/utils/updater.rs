use seelen_core::state::UpdateChannel;
use slu_ipc::{IPC, ServiceIpc, messages::SvcAction};
use tauri_plugin_updater::{Update, UpdaterExt};

use crate::{
    app::get_app_handle,
    error::Result,
    platform::info::{has_fixed_runtime, was_installed_using_nsis},
    state::FULL_STATE,
};

/// Feline UI release signing key (minisign public key, base64). Compiled in by the release
/// workflow from the repo variable FELINE_UPDATER_PUBKEY; builds without it never self-update.
pub static SIGN_PUB_KEY: Option<&str> = option_env!("FELINE_UPDATER_PUBKEY");

pub const FELINE_RELEASE_FEED: &str = "https://github.com/dev129/feline-ui/releases/latest/download/latest.json";

pub async fn check_for_updates() -> Result<Option<Update>> {
    // Feline UI: only from Feline UI's own GitHub releases, never from Seelen UI feeds.
    let Some(pubkey) = SIGN_PUB_KEY.filter(|k| !k.trim().is_empty()) else {
        return Ok(None);
    };
    // Only the NSIS installer build self-updates through the Tauri updater.
    if !was_installed_using_nsis() || has_fixed_runtime() {
        return Ok(None);
    }
    let _channel: UpdateChannel = FULL_STATE.load().settings.updater.channel;
    let updater: tauri_plugin_updater::Updater = get_app_handle()
        .updater_builder()
        .pubkey(pubkey)
        .endpoints(vec![FELINE_RELEASE_FEED.try_into().expect("Failed to parse url")])?
        .build()?;
    Ok(updater.check().await?)
}

pub async fn trace_update_intallation(update: Update) -> Result<()> {
    log::trace!("Update: downloading");
    let bytes = update
        .download(
            |_chunk_length, _content_length| {},
            || log::trace!("Update: download finished"),
        )
        .await?;

    // Send Stop synchronously and wait for the service to actually exit before
    // handing off to the NSIS installer. Using fire-and-forget here means the
    // Tokio runtime can shut down before the IPC message is delivered, leaving
    // the service's app-monitoring loop alive to fight the installer.
    if let Err(err) = ServiceIpc::send(SvcAction::Stop).await {
        log::warn!("Failed to send stop to service before update: {err}");
    } else {
        // Poll until the service IPC is no longer reachable (process exited)
        // or we time out after ~2 s and let the NSIS PREINSTALL handle it.
        let mut waited_ms = 0u32;
        while ServiceIpc::can_stablish_connection() && waited_ms < 2000 {
            tokio::time::sleep(std::time::Duration::from_millis(100)).await;
            waited_ms += 100;
        }
    }

    update.install(bytes)?;
    log::trace!("Update: intallation finished");
    Ok(())
}

// ---------- Feline UI: updates from its own GitHub releases (no signing key needed) ----------

fn feline_installed_with_msi() -> bool {
    // the NSIS setup leaves uninstall.exe next to the app, the .msi doesn't
    !was_installed_using_nsis()
}

/// Checks Feline UI's latest GitHub release; if it is newer, downloads the matching installer to
/// %TEMP%\FelineUI-update and checks it against the release's SHA256.txt.
pub async fn feline_release_update() -> Result<Option<(super::feline::ReleaseUpdate, std::path::PathBuf)>> {
    use super::feline::{RELEASES_API, expected_sha256, pick_release_update};
    if crate::platform::info::was_installed_using_msix() || has_fixed_runtime() {
        return Ok(None);
    }
    let current = get_app_handle().package_info().version.to_string();
    let client = reqwest::Client::builder()
        .user_agent(format!("FelineUI/{current} (auto-update)"))
        .timeout(std::time::Duration::from_secs(600))
        .build()?;
    let json = client
        .get(RELEASES_API)
        .header("Accept", "application/vnd.github+json")
        .send()
        .await?
        .error_for_status()?
        .text()
        .await?;
    let Some(update) = pick_release_update(&json, &current, feline_installed_with_msi()) else {
        return Ok(None);
    };
    let sums = client.get(&update.sums_url).send().await?.error_for_status()?.text().await?;
    let Some(expected) = expected_sha256(&sums, &update.installer_name) else {
        return Err("release has no checksum for its installer".into());
    };
    let bytes = client.get(&update.installer_url).send().await?.error_for_status()?.bytes().await?;
    if slu_utils::checksums::calculate_sha256(&bytes) != expected {
        return Err("downloaded installer does not match SHA256.txt, not installing".into());
    }
    let dir = std::env::temp_dir().join("FelineUI-update");
    let _ = std::fs::remove_dir_all(&dir);
    std::fs::create_dir_all(&dir)?;
    let file = dir.join(&update.installer_name);
    std::fs::write(&file, &bytes)?;
    Ok(Some((update, file)))
}

/// Runs the checked installer through Windows (asks once for permission). The installer closes
/// Feline UI, updates it and starts it again.
pub fn feline_run_installer(file: &std::path::Path) -> Result<()> {
    let path = file.to_string_lossy().to_string();
    if path.to_ascii_lowercase().ends_with(".msi") {
        let args = format!("/i \"{path}\" /passive /norestart AUTOLAUNCHAPP=1");
        crate::platform::shell::execute("msiexec.exe", Some(&args), None, true)
    } else {
        crate::platform::shell::execute(&path, Some("/S /UPDATE /R"), None, true)
    }
}
