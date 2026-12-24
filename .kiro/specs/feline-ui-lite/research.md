# Research: what makes Feline UI 2.9.3 feel slow (measured)

Measured with `.github/workflows/perf.yml` (run 51637452813, 24 Dec 2026) on a GitHub Windows VM:
Xeon 8370C, 4 cores, 16 GB, **no GPU** (Hyper-V video), Windows Server 2025. Released 2.9.3 .msi vs
plain upstream Seelen UI 2.9.0. CPU % = share of the whole machine. Memory = private bytes.

## Startup (app started by its logon task, like at sign-in)
| | Feline 2.9.3 cold | Feline warm | Seelen 2.9.0 cold |
|---|---|---|---|
| All 5 shell windows up | 9.6 s | 4.3 s | 5.0 s |
| Cat window up | 6.1 s | 2.6 s | - |
| CPU time used in first 60 s | 12.1 s | 5.4 s | 6.6 s |
| Disk read | 8.0 MB | 7.4 MB | 6.6 MB |
| Processes | 9 | - | 8 |

Cold Feline start costs about **2x** Seelen (time and CPU). At sign-in Windows is busy with everything else too,
so on a 2-core laptop this stretches further. Startup chain: logon task `\FelineUI\Feline UI Service` ->
`slu-service --startup` -> `feline-ui.exe` (WebView2 windows) -> `CatPet.exe` (.NET 4.8).

## Steady state
| Part | Feline idle | Feline in use | Seelen idle | Seelen in use |
|---|---|---|---|---|
| Shell (feline-ui / seelen-ui) | 0.12% CPU, 58 MB | 0.86%, 60 MB | 0.85%, 53 MB | 0.71%, 56 MB |
| WebView2 (11 processes: bar, dock, wallpaper, popups) | 0.31%, 289 MB | 1.19%, 301 MB | 0.27%, 321 MB | 1.10%, 341 MB |
| Cat (CatPet .NET) | 0%, 39 MB | 0.70%, 41 MB | - | - |
| Service | 0.01%, 3 MB | 0.77%, 3 MB | 0.01%, 3 MB | 0.54%, 3 MB |
| DWM (Windows compositor) | 0.07% | **2.31%** | 0.07% | 0.66% |
| Total of the app | ~390 MB | ~405 MB | ~377 MB | ~400 MB |

"In use" = pointer moving in circles + typing into Notepad for 60 s. A hashing benchmark (one thread) ran
at the same speed with and without Feline (23.0 vs 23.5/s), so steady CPU is not the slow part.

## Animation smoothness (window position polled every ~1 ms)
| | Frames/s while moving | Gap between moves (median / p95) | Jump per move |
|---|---|---|---|
| Cat following the pointer | 21.3 | 47 / 49 ms | 6 px every time |
| Pip chase | 21.5 | 47 / 49 ms | 8 px median, up to 16 px |

The cat's 33 ms WinForms timer is rounded by Windows' 15.6 ms timer to 47 ms, so it moves at ~21 fps in
6-16 px jumps. That is the "direct"/jerky feel. Sprites have 2-4 frames per move and states switch with
no easing. The window uses `TransparencyKey` (hard 1-bit edges, no soft alpha), and every move is a
whole-window move through DWM, which is why DWM work is 3.5x Seelen's while the cat moves.

## Code-level findings
- CatPet polls `Process.GetProcessesByName("consent")` every 500 ms (lists every process) to spot UAC.
- CatPet registers a global UI Automation focus handler (password cover); this makes every app answer
  UIA focus events and can slow other apps, which this VM test can't show.
- The Christmas wallpaper (default 18 Dec-1 Jan) is a full-screen WebView2 page with endless CSS
  animations, and the bar/dock/popups use `backdrop-filter: blur`. On the VM both looked cheap, but the VM
  has no GPU and Windows Server may run with animations off (`prefers-reduced-motion`), so **their cost on
  an Intel HD 520 laptop is not measured**. Treat as suspects.
- WebView2 is ~75% of the app's memory (289-301 MB). Upstream Seelen is the same; it is the price of a web UI.

## Not measurable here
Real boot from power-on, an integrated GPU, a hard disk, 8 GB under Chrome load. The laptop (i5-6300U,
8 GB, no dGPU) will show bigger numbers than this 4-core VM.
