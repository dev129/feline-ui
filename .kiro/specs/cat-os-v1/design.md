# Design: Cat OS v1

## Overview
Three parts ship in one installer:
1. **Cat OS shell** — Seelen UI fork, rebranded, with cat resources bundled and enabled by default.
2. **Cat Windows theme pack** — standard per-user `CatOS.theme` + cursors + sounds + images for what Seelen doesn't draw.
3. **CatPet v2** — separate C# WinForms buddy (.NET Framework 4.8), started by Cat OS.

### Goals
- Cats on every surface Windows safely allows; one-click undo.
- Light on an 8 GB / HD 520 laptop.
- Stay close to upstream Seelen so updates can be merged.

### Non-Goals
- Replacing the login UI, patching Explorer or system files, boot screen.
- Licence restrictions on who may use it (AGPL forbids it).

## Boundary Commitments
### This Spec Owns
Rebrand config, cat resources, Windows theme pack, CatPet v2, installer, CI.
### Out of Boundary
Seelen core features (window manager, workspaces logic) — used as-is.
### Allowed Dependencies
Seelen UI (AGPL-3.0), Windows APIs (UI Automation, Shell hook, SystemParametersInfo, theme files), .NET Framework 4.8, Tauri.
### Revalidation Triggers
Upstream Seelen changes to resource formats (`libs/core/src/resource`), widget ids, or bundle config.

## Architecture

| Layer | What | Tech | How it's cat |
|---|---|---|---|
| Shell | Dock, start/apps menu, top bar, popups, settings | Seelen (Rust/Tauri + web widgets) | Cat theme CSS, cat icon pack, meow sound pack, cat wallpapers |
| Windows look | Wallpaper, cursors, sounds, accent, desktop icons | `CatOS.theme` (per-user, Microsoft format) | Original `.cur/.ani`, `.wav`, `.ico` |
| Lock / account | Lock-screen image, account picture | Supported user API or Settings deep link | Cat images |
| Buddy | Pixel cat on desktop | CatPet v2 C# exe | Animations + reactions |
| Install | Setup, autostart, undo | Tauri NSIS + CI | Cat installer art |

### Rebrand (fork changes, kept minimal for upstream merges)
- `src/tauri.conf.json`: productName "Cat OS", identifier `io.github.dev129.catos`, publisher, icon, deep-link scheme `cat-os.uri`, updater endpoints -> Cat OS GitHub releases with our own pubkey.
- `telemetry.rs`: endpoint disabled (no-op unless `CATOS_TELEMETRY_URL` set at build).
- Data dir name changed so it doesn't share settings with an installed Seelen.
- Default settings: Cat theme, cat icon pack, meow sounds, cat wallpaper selected on first run.
- Credits: about page + README + `UPSTREAM.md`.

### CatPet v2

| Module | Job | Windows API | Privacy |
|---|---|---|---|
| Animator | Frame loop 15 fps, states (walk, run, sit, sleep, meow, held, fall, **type, cover-eyes, alert**) | WinForms layered window | — |
| ActivityWatcher | Typing vs idle | `GetLastInputInfo` + cursor position: input changed while cursor still = typing | No keyboard hook, no key values ever |
| PasswordWatcher | Cover eyes | UI Automation focus-changed event, reads only `IsPassword` | Never reads value/name |
| AlertWatcher | Approval alerts | Shell hook `HSHELL_FLASH` (any app flashing taskbar); poll for `consent.exe` (UAC) every 500 ms | Reads window title for the bubble only |
| PhotoPalette | Own-cat recolour | k-means (k=4) on photo pixels -> fur/secondary/stripe/eye slots -> palette swap on sprite sheet | Photo stays local; only palette saved |
| Settings + tray | Breeds, scale, sound, nap delay, alerts on/off, DND, autostart | `HKCU\...\Run` | — |

- Sprites: all original pixel art, sprite sheets with indexed palette so recolouring is a palette swap.
- CatPet 1.0 source is partly missing (only `CatForm.cs`); v2 recovers the rest from his own 1.0 exe or rewrites `Sprites`/`PetManager`.
- UAC note: the prompt is on the secure desktop, so the cat can't appear inside it; it meows/jumps on the normal desktop as the prompt starts.

### Windows theme pack
- `CatOS.theme`: `[Control Panel\Desktop]` wallpaper, `[Control Panel\Cursors]` cat cursor scheme, `[AppEvents\Schemes]` cat sounds, `[VisualStyles]` accent colour, `[CLSID\...\DefaultIcon]` desktop icons.
- Apply = open the `.theme` (Windows applies it per-user). Undo = re-apply the user's saved previous theme (`%LOCALAPPDATA%\Microsoft\Windows\Themes\Custom.theme` copied before apply).

## File Structure Plan
```
src/static/themes/cat/        metadata.yml + styles per widget + i18n
src/static/iconpacks/cat/     icon pack (svg/png)
src/static/sounds/meows/      sound pack
src/static/wallpapers/cat-*/  wallpapers
windows-theme/                CatOS.theme, cursors/, sounds/, icons/, images/
catpet/                       CatPet v2 C# project
art/                          source art + generator scripts
.github/workflows/build.yml   manual/tag Windows build
```

## Requirements Traceability
| Req | Covered by |
|---|---|
| 1 | Rebrand |
| 2 | Cat theme, icon pack, sound pack, wallpapers |
| 3 | Windows theme pack, lock/account flow |
| 4-8 | CatPet v2 modules |
| 9 | Installer + CI |

## Risks
| Risk | Mitigation |
|---|---|
| Seelen + WebView2 RAM on 8 GB | Measure on his laptop; disable unused widgets by default |
| Unsigned installer -> SmartScreen warning | Document "More info > Run anyway"; signing later |
| Antivirus flags | No keyboard hook in CatPet; plain .NET exe |
| Private-repo Actions minutes (Windows = extra) | Manual/tag builds only; cache Rust/npm |
| Upstream merges | Keep fork edits small and listed in `UPSTREAM.md` |
