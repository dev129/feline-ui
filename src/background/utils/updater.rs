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
