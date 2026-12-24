# Design: Feline UI Lite

## Options considered
| Option | What changes | Effort | Gain (from research.md) | Risk |
|---|---|---|---|---|
| A. Quick fixes in today's app | Delayed cat + updater start, lazy popups, Lite mode (still wallpaper, no snow/blur), UAC by event, 60 fps timer + easing in C# | Small (1 release) | Startup close to Seelen; some smoothness, but edges stay hard and window moves still cost DWM | Low |
| B. Cat buddy rewritten natively in Rust | New `feline-cat` exe: per-pixel alpha layered window, vsync-paced 60 fps, fixed-timestep motion with easing, 8+ frame cycles; same features, same settings file | Medium-large (port of ~3,300 lines C#) | Smooth motion (main complaint), cat ~39 MB -> ~10-15 MB (target), no .NET start at sign-in | Medium: features must be re-tested one by one |
| C. Bar, dock and wallpaper rewritten natively in Rust (drop WebView2) | New shell UI in Rust (e.g. Slint or Direct2D), new theme format | Very large (a new desktop shell) | Up to ~290 MB less RAM, faster start | High: loses Seelen themes/plugins/updates, AGPL fork drifts, months of work |

**Recommendation: A then B ("Feline UI Lite", 3.0).** A fixes sign-in and load quickly and safely. B is the
"Rust" part he asked for and is what makes animation smooth. C is not worth it now: Seelen's own web UI
is the same size, and a native shell is a different product. Revisit C only if Lite mode still feels heavy
on his laptop.

## A. Quick fixes (2.10)
- **Startup order**: `main.rs` starts `launch_catpet()` and `feline::start()` right after the shell. Change to
  a delayed task: wait until all shell windows report ready, then until CPU is idle (<20% for 3 s) or 20 s,
  then start the cat. Updater first check moves to 10 min after start.
- **Lazy popups**: create settings/dialog/context-menu/tooltip WebViews on first use, not at start (check
  Seelen's loader; keep upstream behaviour behind a flag so syncing stays easy).
- **Lite mode** (`feline.json`: `"lite": true|false|null`, null = auto by RAM/GPU): wallpaper via Windows
  itself (`SystemParametersInfo(SPI_SETDESKWALLPAPER)` with the cat PNG for light/dark) and the Seelen
  wallpaper widget off; `--feline-blur: 0` and no `backdrop-filter`; snow off.
- **Pause rules** for the web wallpaper when not in Lite mode: hidden when a maximized/full-screen window
  covers it (`SHQueryUserNotificationState`, foreground window rect), and on battery saver.
- **UAC by event**: `SetWinEventHook(EVENT_SYSTEM_DESKTOPSWITCH)` (the secure desktop switch) instead of
  the 500 ms process poll.

## B. Native Rust cat (`feline-cat`, 3.0)
- **Crate** `src/feline_cat` in the workspace: `windows` crate (Win32), `tiny-skia` for drawing,
  `serde_json` for `feline.json`, no async runtime, no WebView.
- **Window**: `WS_EX_LAYERED | WS_EX_TOOLWINDOW | WS_EX_TOPMOST | WS_EX_NOACTIVATE`, drawn with
  `UpdateLayeredWindow` (premultiplied BGRA) -> soft edges. One small window per cat and one for Pip.
- **Frame pacing**: render loop waits on `DwmFlush()` (one wake per display frame, vsync), and sleeps
  fully when nothing moves (idle cat = 0 wakes except blink/breath timers at 4 Hz).
- **Motion**: fixed 120 Hz simulation step with interpolation to the frame time; velocity eased with
  critically-damped springs for start/stop/turn; position kept as float, window moves only when the
  rounded position changes (<= 4 px per frame at 60 fps).
- **Sprites**: the same procedural pixel art as CatPet (40x32 grid, 8 breeds + own-photo colours), ported
  1:1 to Rust (`cat/src/art.rs`), pre-scaled per DPI, cached as premultiplied bitmaps. Smoothness comes from
  60 fps motion, easing and distance-synced frames, not from new art.
- **Features kept**: breeds, needs, occasions (Christmas), Pip chase/send away, typing reaction (key count
  only), password cover, approval alerts, sounds (`PlaySound` async, loaded on first play), tray menu,
  games, Settings, Feline Studio, own-photo and colour pickers open on demand through
  `CatPet.exe --helper studio|settings [tab]|games|photo|colour <i>` (the .NET part runs only while such a
  window is open); they write catpet.ini, which the native cat watches.
- **Password cover without global UIA**: `SetWinEventHook(EVENT_OBJECT_FOCUS)` out-of-context, then read
  only the MSAA `STATE_SYSTEM_PROTECTED` flag of that one focused object.
- **Migration**: installer replaces `catpet\CatPet.exe` with `feline-cat.exe`; settings read from the same
  files; CatPet code stays in git until B passes every test, then removed.

## Tests and budgets
- `perf.yml` gets pass/fail budgets from requirements.md and runs inside build.yml before release.
- Pace probe (`scripts/perf/pace.ps1`) for follow, chase, walk; startup probe for cold/warm; memory/CPU per part.
- Existing self-tests ported to Rust unit tests (chase logic, needs, occasions).

## Caveats told to the owner
- CI VM has no GPU and may run with animations off, so snow and blur cost on his laptop is a guess; Lite mode removes them anyway.
- Steady CPU was already small; the felt slowness is mostly sign-in work, memory (~390 MB, same as Seelen) and jerky motion.
