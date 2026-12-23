# Tech

- Shell: Seelen UI fork — Rust + Tauri backend (`src/background`, `src/service`), TypeScript React/Svelte widgets (`src/ui`), shared libs (`libs/`). Follow `AGENTS.md` (no `cargo build --release` for iteration, no breaking API changes, TracedMutex, etc.).
- Cat content ships as Seelen resources: Theme, IconPack, SoundPack, Wallpaper (formats under `libs/core/src/resource/*`, examples under `src/static/*`).
- Windows-side theming: a standard `.theme` file (wallpaper, cursors, sound scheme, accent colour, desktop icons) applied per-user; account picture and lock-screen image set through Windows Settings or documented user APIs only.
- Buddy: CatPet v2, C# WinForms, .NET Framework 4.8 (preinstalled on Win10/11, no runtime download), single small exe.
- Build/CI: GitHub Actions `windows-latest` runners (Tauri NSIS bundle + `dotnet build`). Upstream Seelen workflows are removed; Cat OS has its own.
