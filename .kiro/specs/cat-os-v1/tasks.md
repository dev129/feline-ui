# Implementation Plan

> Status: NOT STARTED. Waiting for Devansh's okay on design.md before any build work.

- [ ] 1. Rebrand fork
- [ ] 1.1 Product name, identifier, icon, deep link, data dir, updater -> Cat OS; telemetry off
  - `cargo check` passes on CI; app starts as "Cat OS"
  - _Requirements: 1.1, 1.2, 1.3, 1.4_
- [ ] 2. Cat art
- [ ] 2.1 (P) Original pixel cat sprite sheets for CatPet (indexed palette, all states)
- [ ] 2.2 (P) Cat icon set (start, dock, desktop icons, empty states) as SVG + ICO
- [ ] 2.3 (P) Cat cursor set (.cur/.ani) and cat wallpapers (light/dark)
- [ ] 2.4 (P) Cat sounds from CC0 sources or self-recorded, with source list
  - _Requirements: 2.3, 3.1, 3.2_
- [ ] 3. Seelen cat resources
- [ ] 3.1 Cat theme for every bundled widget, light + dark
- [ ] 3.2 Cat icon pack, meow sound pack, cat wallpapers; defaults on first run
  - _Requirements: 2.1, 2.2, 2.4_
- [ ] 4. Windows theme pack
- [ ] 4.1 CatOS.theme + apply/undo; lock-screen + account-picture flow
  - _Requirements: 3.1-3.6_
- [ ] 5. CatPet v2
- [ ] 5.1 Recover/rewrite 1.0 core (PetManager, Sprites) + new animator states
- [ ] 5.2 ActivityWatcher (typing/nap, no hook)
- [ ] 5.3 PasswordWatcher (UIA IsPassword only)
- [ ] 5.4 AlertWatcher (HSHELL_FLASH + consent.exe)
- [ ] 5.5 PhotoPalette recolour + settings/tray
  - _Requirements: 4.1-4.3, 5.1-5.3, 6.1-6.2, 7.1-7.3, 8.1-8.3_
- [ ] 6. Installer + CI
- [ ] 6.1 build.yml on windows-latest (manual/tag): Tauri NSIS + CatPet + theme pack, release assets
- [ ] 6.2 Test on his laptop: RAM/CPU, undo works, alerts fire
  - _Requirements: 9.1-9.3, 4.3_
