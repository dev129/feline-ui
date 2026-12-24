# Feline Studio: design

- Lives in the cat app (catpet, .NET 4.8 WinForms) as `StudioForm`, hosting a WebView2 (Microsoft.Web.WebView2 NuGet; the
  WebView2 runtime is already required by Feline UI). Opened from the tray / cat menu "Feline Studio..." and from Feline Settings.
- UI = one embedded HTML page (catpet/src/studio/studio.html, embedded resource) talking to C# with `postMessage`:
  - C# -> page `{type:"init", settings, wallpapers:[{id,name,html,css}], breeds, sounds}`; wallpaper HTML/CSS are read from the
    installed `static/wallpapers/*` (same files the shell renders), so the preview is the real wallpaper.
  - page -> C# `{type:"apply", settings}`, `{type:"undo"}`, `{type:"playSound", name}`, `{type:"pickOwnWallpaper"}`, `{type:"close"}`.
- Source of truth stays `Settings` (settings.ini) + `feline.json` bridge. New fields: `WallLight`, `WallDark` (base wallpapers),
  `Snow` (off/light/more), `Magnify` (bool), `OwnWallpaper` (path of a copy in %APPDATA%\FelineUI\my-wallpaper\).
- Shell (src/background/utils/feline.rs): bridge `baseLight/baseDark/snow/magnify/ownWallpaper`; no occasion -> base wallpapers;
  Christmas -> `cat-christmas-*`, `-nosnow` or `-moresnow` variant; own photo/video imported once with
  `Wallpaper::create_from_file` into the user wallpapers folder; `--feline-magnify` theme variable drives dock CSS.
- Snow variants are generated files (art/snow_variants.py) so the wallpaper itself stays plain HTML/CSS.
- Undo all: the Studio keeps a copy of the settings it opened with and re-applies it.
