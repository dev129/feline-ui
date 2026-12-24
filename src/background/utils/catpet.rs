//! Feline UI: start the CatPet buddy (bundled at `<install>/catpet/CatPet.exe`) together with Feline UI.
//! CatPet keeps a single instance itself, so starting it twice is harmless.

use tauri::Manager;

use crate::app::get_app_handle;

pub fn launch_catpet() {
    let Ok(dir) = get_app_handle().path().resource_dir() else {
        return;
    };
    let exe = dir.join("catpet").join("CatPet.exe");
    if !exe.exists() {
        log::debug!("CatPet not bundled at {}", exe.display());
        return;
    }
    if let Err(err) = std::process::Command::new(&exe).spawn() {
        log::warn!("Could not start CatPet: {err:?}");
    }
}
