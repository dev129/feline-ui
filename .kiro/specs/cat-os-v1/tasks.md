# Implementation Plan

> Status (23 Dec 2026): 1-6.1 done and built on CI (installer verified to contain CatPet, theme pack, cat theme, wallpapers, signed checksums). 6.2 = test on his laptop.

- [x] 1. Rebrand fork
- [x] 1.1 Product name, identifier, icon, deep link, data dir, updater -> Cat OS; telemetry off
  - `cargo check` passes on CI; app starts as "Cat OS"
  - _Requirements: 1.1, 1.2, 1.3, 1.4_
- [x] 2. Cat art
- [x] 2.1 (P) Original pixel cat sprite sheets for CatPet (indexed palette, all states)
- [x] 2.2 (P) Cat icon set (start, dock, desktop icons, empty states) as SVG + ICO
- [x] 2.3 (P) Cat cursor set (.cur/.ani) and cat wallpapers (light/dark)
- [x] 2.4 (P) Cat sounds synthesised by art/gen_cursors_sounds.py (original, no third-party audio)
  - _Requirements: 2.3, 3.1, 3.2_
- [x] 3. Seelen cat resources
- [x] 3.1 Cat theme for every bundled widget, light + dark
- [x] 3.2 Cat icons in the bundled system icon pack, cat wallpapers; defaults on first run (Seelen has no live sound-pack support, so meows live in the Windows theme + CatPet)
  - _Requirements: 2.1, 2.2, 2.4_
- [x] 4. Windows theme pack
- [x] 4.1 CatOS.theme + apply/undo; lock-screen + account-picture flow
  - _Requirements: 3.1-3.6_
- [x] 5. CatPet v2
- [x] 5.1 Recover/rewrite 1.0 core (PetManager, Sprites) + new animator states
- [x] 5.2 ActivityWatcher (typing/nap, no hook)
- [x] 5.3 PasswordWatcher (UIA IsPassword only)
- [x] 5.4 AlertWatcher (HSHELL_FLASH + consent.exe)
- [x] 5.5 PhotoPalette recolour + settings/tray
  - _Requirements: 4.1-4.3, 5.1-5.3, 6.1-6.2, 7.1-7.3, 8.1-8.3_
- [x] 6. Installer + CI
- [x] 6.1 build.yml on windows-latest (manual/tag): Tauri NSIS + CatPet + theme pack, release assets
- [ ] 6.2 Test on his laptop: RAM/CPU, undo works, alerts fire
  - _Requirements: 9.1-9.3, 4.3_
