use std::path::PathBuf;

use crate::{
    error::Result,
    resource::{SluResource, Theme},
};

#[tokio::test]
async fn test_compatibility_with_older_schemas() -> Result<()> {
    Theme::load(&PathBuf::from("./mocks/themes/v2.3.0.yml"))
        .await
        .map_err(|e| format!("v2.3.0: {e}"))?;
    Theme::load(&PathBuf::from("./mocks/themes/v2.3.12.yml"))
        .await
        .map_err(|e| format!("v2.3.12: {e}"))?;
    Ok(())
}

/// Cat OS: the bundled cat theme and cat wallpapers must parse.
#[tokio::test]
async fn test_catos_bundled_resources_load() -> Result<()> {
    let theme = Theme::load(&PathBuf::from("../../src/static/themes/cat/metadata.yml"))
        .await
        .map_err(|e| format!("cat theme: {e}"))?;
    assert_eq!(theme.id.to_string(), "@catos/theme");
    assert!(theme.shared_styles.is_some());
    assert!(theme.styles.len() >= 10);
    assert_eq!(theme.accent_override.map(|c| (c.r, c.g, c.b)), Some((242, 140, 56)));
    for id in ["day", "night"] {
        let wp = crate::resource::Wallpaper::load(&PathBuf::from(format!(
            "../../src/static/wallpapers/cat-{id}/metadata.yml"
        )))
        .await
        .map_err(|e| format!("cat-{id} wallpaper: {e}"))?;
        assert_eq!(wp.id.to_string(), format!("@catos/wallpaper-{id}"));
        assert!(wp.html.as_deref().unwrap_or_default().contains("<svg"));
    }
    let settings = crate::state::Settings::default();
    assert!(settings.active_themes.iter().any(|t| t.to_string() == "@catos/theme"));
    assert_eq!(
        settings.by_widget.wall.default_collection,
        Some(crate::state::CATOS_WALLPAPER_COLLECTION)
    );
    Ok(())
}
