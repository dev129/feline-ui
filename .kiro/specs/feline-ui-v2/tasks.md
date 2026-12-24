# Implementation Plan

> Status (24 Dec 2026): 1-6 implemented. Tested in CI: cat self-test (37 checks) + 60 s run (54 MB), Windows pack apply/undo on fresh windows-2025 and windows-2022 VMs. 5.3 secret pending owner approval; 6.2 Pages needs owner to enable Pages (Source: GitHub Actions). 7.2 = laptop test.


- [x] 1. Rename to Feline UI
- [x] 1.1 tauri config, binary/installer names, strings, service display name; build passes; installer named Feline-UI
  - _Requirements: 1.1, 1.2, 1.3_
- [x] 2. Content
- [x] 2.1 (P) Wallpapers: Christmas day/night, New Year, Diwali, Holi, Cat Day, rainy window, rooftop sunset (art scripts)
- [x] 2.2 (P) Accessories + mouse sprite + game sprites; folder/drive cat icons
- [x] 2.3 (P) fetch-sounds workflow, review licences, commit sounds + credits
  - _Requirements: 6.1, 7.1, 7.2, 10.1, 10.2, 2.1_
- [x] 3. Windows pack
- [x] 3.1 Split modules, Explorer module with backup/undo
- [x] 3.2 SignIn module (off by default) + recovery guide
- [x] 3.3 VM apply/undo tests in CI pass
  - _Requirements: 2.1-2.4, 3.1-3.6_
- [x] 4. Feline Cat (CatPet v3)
- [x] 4.1 Corner home + walk strip
- [x] 4.2 NeedsEngine + quiet gate + sleep/feed/play/stroke
- [x] 4.3 Chase + 3 games
- [x] 4.4 Settings dialog (5 tabs, glass)
- [x] 4.5 Occasions engine + accessories
- [x] 4.6 Self-tests cover 4.1-4.5; RAM check
  - _Requirements: 4.1-4.3, 5.1, 5.2, 6.1-6.3, 9.1, 11.1-11.6, 13.2_
- [x] 5. Shell look + updates
- [x] 5.1 Glass CSS + theme settings
- [x] 5.2 DWM backdrop helper with setting
- [ ] 5.3 Updater on, persistent key secret, release workflow with signed latest.json
  - _Requirements: 8.1-8.3, 9.2, 9.3_
- [x] 6. Docs and site
- [x] 6.1 (P) README rewrite + non-coder guide
- [x] 6.2 (P) site/ + Pages workflow
- [x] 6.3 (P) launch-kit drafts
  - _Requirements: 12.1-12.3_
- [ ] 7. Build + verify
- [ ] 7.1 Installer build, content verify, release draft
- [ ] 7.2 Laptop test checklist for him
  - _Requirements: 13.1_
