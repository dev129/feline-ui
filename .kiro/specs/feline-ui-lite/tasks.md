# Tasks: Feline UI Lite

## Phase A (release 2.10)
- [x] 1. Delay cat start until shell ready + idle (max 20 s); updater first check after 10 min. _Req 1.3, 1.4_
- [x] 2. Popups were already lazy upstream (checked); Lite mode turns off the web wallpaper window instead. _Req 1.1, 1.2_
- [x] 3. Lite mode in feline.json + Studio + tray; auto-on for <= 8 GB RAM or no dedicated GPU. _Req 4.1, 4.2_
- [ ] 4. Pause web wallpaper animation when covered, full screen, battery saver. _Req 4.3_
- [x] 5. UAC detection by desktop-switch event in CatPet. _Req 3.3_
- [ ] 6. perf.yml budgets for startup; run inside build.yml. _Req 5.1_

## Phase B (release 3.0)
- [x] 7. `feline-cat` crate: layered window, UpdateLayeredWindow, DwmFlush loop, idle sleep. _Req 2.1, 2.4, 3.1_
- [x] 8. Motion: fixed step + interpolation + spring easing; <= 4 px per frame. _Req 2.1-2.3_
- [x] 9. Same pixel art ported to Rust, distance-synced walk/run frames, DPI pre-scale. _Req 2.3_
- [x] 10. Port behaviours: needs, occasions, Pip chase/send away, typing, alerts, sounds, tray, multi-cat. _Req 3_
- [x] 11. Password cover via WinEvent focus hook (no global UIA). _Req 3.4_
- [x] 12. Games + Feline Studio as on-demand child windows. _Req 3.1_
- [x] 13. Installer swap CatPet -> feline-cat, settings migration, upgrade test 2.10 -> 3.0. _Req 3_
- [ ] 14. Pace + memory budgets in CI; before/after table in release notes. _Req 2, 3, 5_
