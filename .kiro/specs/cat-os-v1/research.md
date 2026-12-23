# Discovery notes (23 Dec 2026)

Decisions taken with Devansh (discovery questions, answered "Sab theek, aage badho"):
1. Repo: `dev129/cat-os`, private until he says public.
2. File Explorer: safe route only (icons, cursors, colours, sounds). No system-file patching.
3. Art: original pixel/SVG cats made for this project. No copyrighted characters.
4. Buddy: CatPet v2 as a separate small C# app that starts with Cat OS.

Earlier picks for CatPet v2: animated; types while he types / naps when idle (count key presses only, never which key); covers eyes on a password box; system-wide alert when any app/Windows needs his approval; own-cat photo -> offline recolour; rest defaults.

Verified facts:
- Seelen UI licence: AGPL-3.0 (LICENSE file, upstream commit 65d9acb, 16 Dec 2026).
- Seelen resource kinds present: Theme, IconPack, SoundPack, Wallpaper, Plugin, Widget (`libs/core/src/resource`).
- Seelen ships telemetry (`src/background/telemetry.rs` -> telemetry.seelen.io) and a Tauri updater + `seelen-ui.uri` deep link; a fork must rebrand these so it never updates into, or reports to, upstream Seelen.
- Upstream CI included a daily `msix.yml` cron and Discord/release workflows; removed from this repo so they don't burn Actions minutes or need upstream secrets.
- CatPet 1.0 (main channel files): only `CatForm.cs` + `CatPet.csproj` source survive; `PetManager`, `Sprites`, `Program`, `app.manifest` source are missing. The 1.0.0 exe is his own build (.NET Framework 4.8), so missing classes can be recovered by decompiling it or rewritten.

Windows limits (by design, not workarounds):
- Login/lock screen UI: only the lock-screen background and account picture can be changed safely.
- UAC prompt runs on the secure desktop: no user app can draw over it. The buddy can alert at the moment it starts (sound + cat jumps up on the normal desktop), not inside the prompt.
- File Explorer's own window chrome/ribbon can't be redrawn safely; only icons, cursors, colours, sounds.
- Boot screen: firmware level, out of scope.

Not yet verified (check during build):
- Whether `Windows.System.UserProfile.LockScreen.SetImageFileAsync` works from an unpackaged app on Win10 22H2/Win11; fallback = open Settings > Lock screen with the image ready.
- Real RAM use of Seelen + cat theme on his 8 GB laptop.
- GitHub Actions minutes for a private repo on his plan (Windows runners count extra).

Build results (23 Dec 2026):
- Core tests 30/30 on Linux and Windows CI (incl. new test that the cat theme, both cat wallpapers and the defaults load).
- CatPet v2 `--selftest` passed on windows-2025 (8 breeds x 20 frames, photo palette, sounds, activity watcher).
- Windows build (Tauri NSIS) succeeded; installer listed on CI: CatPet, windows-theme, cat theme, wallpapers, SHA256SUMS(+sig), hook DLL, service all present.
- Fixes needed on the way: @tauri-apps/api pinned to 2.12.x (upstream lock had 2.13 vs tauri crate 2.12); wallpaper names with ':' quoted.
- Still unverified until he installs: app starts and passes its integrity check with the per-build key; theme apply/undo; UAC/flash alerts; RAM on his laptop.
