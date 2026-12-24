# Design: Feline UI v2

## Overview
Same three parts as v1, extended: **Feline UI shell** (Seelen fork), **Feline Windows pack** (theme, Explorer, sign-in scripts) and **Feline Cat** (CatPet v3, C# .NET Framework 4.8). CatPet becomes the "control centre": tray, settings dialog, games, occasions; it calls the PowerShell pack for Windows-side changes and edits the shell's settings file for look options.

### Goals
- Cats in Explorer and on the sign-in screen without touching system files; every change reversible.
- The cat feels alive but never annoying (corner, quiet rules).
- Signed updates and occasion themes; honest credits.
- Light: CatPet < 60 MB RAM, games load only when opened.

### Non-Goals
Boot screen, LogonUI/authui patching, file associations, copyrighted characters, YouTube audio, paid signing, posting launch content.

## Architecture

| Layer | Component | Tech | v2 change |
|---|---|---|---|
| Shell | Dock, top bar, apps menu, popups | Seelen (Rust/Tauri + web) | Rename, glass CSS + theme settings, DWM backdrop, updater on |
| Windows pack | `Apply-FelineTheme.ps1` | PowerShell 5.1 (inbox) | Split into modules: `Theme`, `Explorer`, `SignIn`; each `-Apply/-Undo/-Status`; backups in `%LOCALAPPDATA%\FelineUI\backup\*.json` |
| Buddy | Feline Cat (CatPet v3) | WinForms layered window | Corner home, needs engine, chase, games, settings dialog, occasions, real sounds |
| Content | Art, wallpapers, sounds | `art/*.py` (cairosvg+Pillow), `sounds/` | New wallpapers, Santa hat etc., mouse sprite, CC0/CC-BY recordings |
| Delivery | Installer, updater, website | Tauri NSIS, GitHub Releases, Pages | Signed `latest.json`, `site/` |

### Rename
- `tauri.conf.json`: productName "Feline UI", identifier `io.github.dev129.felineui`, `mainBinaryName` "feline-ui", installer `Feline-UI_<ver>_x64-setup.exe`, deep link `feline-ui`.
- i18n/about strings "Cat OS"/"Seelen UI" (as product name) -> "Feline UI"; credits keep "built on Seelen UI".
- Service binary keeps internal name (59 references; renaming breaks IPC + upstream merges). Its service display name becomes "Feline UI Service".

### Explorer cats (`Explorer` module)
| Item | Mechanism | Admin | Undo |
|---|---|---|---|
| Normal folders | `HKLM\...\Explorer\Shell Icons` `3`, `4` -> `%ProgramFiles%\Feline UI\icons\folder*.ico` | yes | restore saved values / delete key if it didn't exist |
| User folders | `desktop.ini` `[.ShellClassInfo] IconResource=` + `+s` attribute on folder | no | restore original desktop.ini bytes + attributes |
| Drive C: | `HKLM\...\Explorer\DriveIcons\C\DefaultIcon` | yes | delete what we added |
| Cursors | v1 cursor scheme | no | v1 undo |
| Refresh | `ie4uinit.exe -show` | no | same |

### Sign-in (`SignIn` module, off by default)
| Item | Mechanism | Default when enabled |
|---|---|---|
| Lock + sign-in background | `PersonalizationCSP` `LockScreenImagePath/Url/Status`; ensures `DisableLogonBackgroundImage`=0 | on |
| Cat greeting before sign-in | `legalnoticecaption` / `legalnoticetext` | off (adds an OK click) |
| Cat default account picture | copy to `User Account Pictures` + `UseDefaultTile`=1; never touches a user's own picture | off |
- Flow: Settings dialog "Danger zone" -> warning dialog listing each change + Safe Mode recovery -> UAC -> apply -> status shown. Uninstaller calls `-Undo`.
- Recovery guide: Safe Mode -> PowerShell -> `Apply-FelineTheme.ps1 -Module SignIn -Undo` (or `reg delete` lines) in README.
- **Not done**: patching `Windows.UI.Logon` resources / `authui.dll` (TrustedInstaller-owned, SFC/updates revert it, failure can block sign-in).

### Feline Settings dialog
WinForms dialog, Mica backdrop on Win11 (`DwmSetWindowAttribute`), translucent fallback; tabs:
| Tab | Controls | Writes to |
|---|---|---|
| Cat | breed, own-cat photo, size, corner, sounds/volume, needs on/off + timers, chase on/off, DND | `catpet.json` |
| Look | light/dark/auto, wallpaper, glass strength, tint, real blur | shell `settings.json` (Cat theme variables + wallpaper collection), live reload |
| Windows | Explorer cats, cursors, sounds, Danger zone (sign-in) | PowerShell pack + backup files |
| Occasions & updates | auto occasions, list of next dates, auto-update, "check now" | `catpet.json`, shell updater setting |
| About | version, credits (Seelen UI, sound authors), licence, links | — |

### Buddy placement
Home = chosen corner (default bottom-right of the primary work area). Walk zone = strip of ~25% screen width from that corner along the taskbar edge. Drag to move; position saved. No centre spawning.

### Living cat (`NeedsEngine`)
| Need | Rises when | Cat asks | User answers |
|---|---|---|---|
| Hunger | active-input minutes (GetLastInputInfo), default 120 | walks home, bowl bubble, soft meow, repeats every 15 min max 3 | click bowl -> eat + crunch, hunger 0 |
| Play | 180 active min or after eating | drops yarn, "play?" bubble | opens a game or bats yarn; ignore -> sulks then naps |
| Sleep | idle > nap delay, or single click on cat | curls up, z's | click again / input after 10 min wakes |
| Affection | hover-stroke over cat | purr + heart | — |
Quiet gate: muted, DND, `SHQueryUserNotificationState` = busy/presentation/fullscreen D3D -> no sounds, no requests (needs pause). Privacy: input counted only, never key values (v1 rule).

### Chase and games
- Chase: original mouse "Pip" (grey, round ears, pixel art). Random every 20-40 active min (setting) or from menu; runs along the walk strip; cat catch chance 50%.
- Games open in one small window (loaded on demand, disposed on close):
| Game | Play |
|---|---|
| Laser Dot | red dot follows your cursor, cat chases it 30 s; score = pounces |
| Catch the Mice | click mice running across before the cat gets them, 60 s |
| Yarn Toss | flick yarn with mouse drag, cat bats it back; longest rally |

### Glass look
- Cat theme CSS: panels `rgba(base, var(--glass-alpha))`, `backdrop-filter: blur(var(--glass-blur)) saturate(140%)`, light inner border. Theme settings: `glass-strength` (0-100), `tint`.
- Real blur: new Rust helper sets DWM backdrop on toolbar/dock/popup windows (`window-vibrancy`: `apply_mica` Win11, `apply_acrylic` Win10) when setting on; webview background stays transparent.

### Occasions + auto-update
- `occasions.json` (bundled): id, date rule or explicit dates 2027-2031 (Diwali, Holi), wallpaper pair, cat accessory (Santa hat, party hat, diya, colour splash, heart, pumpkin, crown for Cat Day). CatPet checks daily, switches shell wallpaper collection + accessory, restores user's choice after.
- Updater: enable Seelen's Tauri updater with endpoint `https://github.com/dev129/feline-ui/releases/latest/download/latest.json`, persistent pubkey compiled in. Release workflow signs with `FELINE_UPDATER_KEY` secret. Behaviour: check at start + daily, download in background, toast "Update ready, installs on next start".

### Natural sounds
`.github/workflows/fetch-sounds.yml` (manual, ubuntu): Commons API search -> keep only licence CC0/PD/CC BY/CC BY-SA -> ffmpeg trim/normalise to short WAV -> artifact + `SOUNDS-CREDITS.md`. Reviewed, then committed to `sounds/`. Sounds: meow (3), chirp, purr loop, eating crunch, hiss-free (no scary sounds).

### README, website, launch kit
- README: title + one line, "Built on Seelen UI" box first, "What Feline UI adds", screenshots, Non-coder guide, Undo/uninstall, sign-in recovery, credits, licence.
- `site/`: one static page (hero art, features grid, download -> latest release, guide, FAQ), deployed on Vercel (project feline-ui, git-linked) -> `https://feline-ui.vercel.app/` (GitHub Pages retired 24 Dec).
- `docs/launch-kit.md`: drafts for r/Windows11, r/cats, r/desktops, Show HN, Product Hunt, AlternativeTo, Seelen Discord.

## Build-time decisions (24 Dec)
- Real blur (DWM acrylic) is **off by default** everywhere and labelled experimental: its look on the real dock/top-bar windows can only be judged on a real PC. CSS glass is on by default.
- Cat home is bottom-right, bottom-left or anywhere along the bottom (a walking cat needs a floor, so no top corners). Volume control dropped (WinForms SoundPlayer has none).
- Eating plays a real short meow (no free-licence crunch recording found); no hiss/scary sounds.
- Auto-update installs when the PC has been idle 15 min and nothing is full-screen, instead of "next start" (Tauri's NSIS updater restarts the app itself).
- Updates are only enabled in builds signed with the persistent key from the repo secret; builds without it work but never self-update.
- Owner decision (24 Dec): no signing key in the repo's secrets for now, so v2 ships **without self-update**. Occasions are fully offline (bundled calendar 2026-2031). The updater code stays dormant; it turns on only if a release key is added later.

## File Structure Plan
```
catpet/src/{NeedsEngine,Chase,Games/*,SettingsDialog,Occasions,Sound,Glass}.cs
windows-theme/Feline/{Theme,Explorer,SignIn}.psm1, Apply-FelineTheme.ps1
windows-theme/tests/*.Tests.ps1          VM apply/undo tests
src/static/themes/cat/                     glass CSS + settings
src/static/wallpapers/feline-*/            new wallpapers
sounds/ + SOUNDS-CREDITS.md
site/  docs/launch-kit.md
.github/workflows/{build,windows-pack-tests,fetch-sounds,pages,release}.yml
```

## Testing
| What | Where |
|---|---|
| CatPet unit/self-test (needs, occasions, chase, games logic, settings load/save) | CI windows |
| Explorer + SignIn apply/undo leaves registry/files identical | CI fresh Windows VM |
| Shell builds, theme parses, core tests | CI |
| Installer contents + names | CI |
| Signature verify of update manifest | CI |
| Visual: sign-in screen, Explorer icons, glass, RAM, sounds | His laptop |

## Risks
| Risk | Mitigation |
|---|---|
| Lock image via PersonalizationCSP may not apply on Home edition | Fall back to per-user lock image; status shown in dialog |
| Shell Icons override can show stale icons | icon cache refresh; undo + refresh |
| Acrylic lag on weak GPU | off on Win10/battery; toggle |
| Updater key lost | secret only in repo; rotate by shipping new pubkey in a manual install |
| Unsigned installer -> SmartScreen | guide; free OSS signing (SignPath) later if he applies |
| CC0 cat recordings limited/quality | review list; keep v1 sounds as fallback |
