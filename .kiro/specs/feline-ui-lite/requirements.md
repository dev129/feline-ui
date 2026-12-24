# Requirements: Feline UI Lite (Windows)

## Introduction
The owner reports that Feline UI 2.9.3 makes his laptop (i5-6300U, 8 GB, Intel HD 520) slow, that sign-in
to a usable desktop is slow, and that the cat's animations feel abrupt. He asked for the UI "in Rust".
Measurements are in research.md. This spec makes Feline UI start about as fast as plain Seelen UI, move
smoothly, and use less memory, without losing features he picked.

## Boundary Context
- **In scope**: startup order and delays; a Lite mode; a new native Rust cat buddy replacing CatPet (.NET);
  smooth animation (60 fps, easing); cheaper snow/blur; perf tests in CI with pass/fail budgets.
- **Out of scope (this spec)**: rewriting Seelen's bar/dock/popups natively (stays WebView2, see design
  option C); new features; Android.
- **Adjacent**: Feline Studio stays a web window but opens only on demand. Settings file
  `%APPDATA%\FelineUI\feline.json` stays compatible (new fields only).

## Requirement 1: Fast sign-in
1. From the logon task start, all shell windows shall be up within 1.2x upstream Seelen's time on the CI VM (today 9.6 s vs 5.0 s).
2. CPU time in the first 60 s shall be within 1.3x Seelen's (today 12.1 s vs 6.6 s).
3. The cat shall start only after the shell is up and Windows is idle (or 20 s after sign-in at most).
4. Update checks and other background work shall not run in the first 10 minutes after sign-in.

## Requirement 2: Smooth animation
1. While the cat or Pip moves, frames shall come every display frame (60 fps on a 60 Hz screen): median gap <= 17.5 ms, p95 <= 25 ms on the CI probe (today 47/49 ms).
2. Moves shall be at most half the size of 2.9.3's at the same speed: <= 3 px per frame when following the pointer (today 6 px), <= 8 px in the Pip chase (today 16 px).
3. Starts, stops and turns shall ease in/out (no instant speed changes), and walk/run frames shall follow the distance moved (no sliding paws). The original 4-frame pixel art stays.
4. Cat and Pip edges shall be soft (per-pixel alpha), not 1-bit cut-outs.

## Requirement 3: Light on memory and CPU
1. The cat buddy shall use <= 15 MB private memory idle and <= 0.5% CPU while moving on the CI VM (today 39 MB, 0.7%).
2. DWM CPU while the cat moves shall be <= 1.2x Seelen's (today 2.31% vs 0.66%).
3. No polling of the process list; UAC shall be detected by an event.
4. The password-cover feature shall not make other apps slower: it shall use a scoped WinEvent hook, not a global UI Automation focus handler.

## Requirement 4: Lite mode
1. A "Lite mode" switch (Feline Studio + tray) shall: use a still Windows wallpaper instead of the web wallpaper, turn off snow and blur, and stop cat sounds' preloading.
2. Lite mode shall be on by default on PCs with 8 GB RAM or less or with no dedicated GPU, and the user can turn it off.
3. Animated wallpaper and snow shall pause when a window covers the desktop, in full-screen apps, and on battery saver.

## Requirement 5: Proof in CI
1. perf.yml shall run on every release build and fail if Requirement 1, 2 or 3 budgets are missed.
2. The release notes shall show the before/after table.
