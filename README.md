<h1 align="center">
  <img src="site/img/logo.png" width="48" align="top" alt="Feline UI cat logo" />
  Feline UI
</h1>

<p align="center"><b>A cat-only desktop for Windows 10 and 11, free for every cat lover.</b><br/>
Cat dock, cat top bar, cat menus, cat wallpapers, cat folders, cat cursors, a cat on your sign-in screen,<br/>
and a little pixel cat who lives in the corner of your screen, gets hungry, wants to play and naps when you do.</p>

<p align="center">
  <a href="https://feline-ui.vercel.app/">Website</a> ·
  <a href="https://github.com/dev129/feline-ui/releases/download/v3.1.0/Feline-UI_3.1.0_x64.msi">Download for Windows</a> ·
  <a href="https://github.com/dev129/feline-ui/releases/download/android-v3.2.0/Feline-UI-Android-3.2.0.apk">Download for Android</a> ·
  <a href="#guide-for-everyone-no-coding-needed">Guide (no coding needed)</a> ·
  <a href="#if-the-sign-in-screen-looks-wrong">Undo &amp; recovery</a>
</p>

<p align="center">
  <img src="site/img/cat-newyear-night.jpg" width="49%" alt="New Year night wallpaper: cats in party hats watching cat-shaped fireworks over the rooftops" />
  <img src="site/img/cat-newyear-day.jpg" width="49%" alt="New Year morning wallpaper: cats in party hats with balloons and confetti" />
</p>

---

## Built on Seelen UI

> **Feline UI is a fork of [Seelen UI](https://github.com/eythaann/seelen-ui) by
> [eythaann](https://github.com/eythaann) and the Seelen UI contributors**, licensed under the
> GNU AGPL-3.0. The whole desktop engine comes from Seelen UI: the dock, the top bar, the app menu,
> the popups, the window manager, workspaces, settings and the widget system. Feline UI would not exist
> without their work. If you like the engine itself, please support and star Seelen UI.
>
> Imported from Seelen UI commit `65d9acb` (16 Dec 2026). How to sync with upstream: [UPSTREAM.md](UPSTREAM.md).

## What Feline UI adds

Everything below was made for Feline UI on top of Seelen UI. All art is original and drawn by the
scripts in [`art/`](art); no copyrighted characters.

| Area | What you get |
|---|---|
| **Cat theme** | Cream-and-orange days, purple cat nights. Cat ears on the dock, paw-print open-app dots, a cat tail on the top bar, paw watermarks in menus. Light and dark. |
| **Glass look** | Translucent, frosted panels for the dock, top bar and menus. Choose how see-through in Feline Settings. Optional real blur behind the dock and top bar on Windows 11 (experimental). |
| **Wallpapers** | 8 original animated wallpapers: Sunny hill, Rooftop moon, Christmas morning, Christmas night, New Year morning, New Year night, Rainy window, Rooftop sunset. Follows Windows light/dark. |
| **Christmas** | From 18 to 25 Dec the wallpaper turns Christmassy by itself (Christmas morning in light mode, Christmas night in dark mode, switching live) and your cat wears a Santa hat. Works offline. |
| **New Year** | From 26 Dec to 5 Jan: New Year morning (confetti, balloons) in light mode, New Year night (cat-shaped fireworks) in dark mode, and a party hat on your cat. On 31 Dec the cat counts down to midnight in its speech bubble and wishes you a happy New Year. |
| **The cat** | A pixel cat (8 breeds, or recoloured from a photo of *your* cat, offline) that lives in a bottom corner, away from your desktop icons. It types along when you type, naps when you're away, covers its eyes on password boxes and tells you when an app or Windows needs your approval. |
| **Living cat** | After a long stretch of work it asks for food (click the bowl), sometimes wants to play (click the yarn), purrs when you stroke it with the pointer, grooms itself, naps on its own, and meows back when you click it. Quiet in do-not-disturb and while a full-screen app or presentation runs. |
| **Pip the mouse** | Now and then Pip, a little grey mouse, runs along the bottom of the screen and your cat chases it. Sometimes it even catches Pip. |
| **Games** | Three small games: **Laser Dot**, **Catch the Mice** and **Yarn Toss**, with high scores. |
| **Feline Studio** | One simple window to make the desktop yours: wallpaper for light and dark mode (or your own photo/video) with a live preview, cat breed and how many cats, glass, dock icons that grow under the pointer, sounds, snowfall, and one-click looks. Nothing changes until you press Apply; Undo all goes back. |
| **Feline Settings** | One dialog box with tabs for the cat, the look, Windows extras, occasions and updates. |
| **Cat File Explorer** | Cat folder icons (Desktop, Documents, Downloads, Pictures, Music and Videos each get their own), cat icons for every folder and drive C:, cat cursors. One click to undo. |
| **Cat sign-in screen** | Cat picture on the lock and sign-in screens, an optional cat greeting before sign-in and an optional cat picture for accounts without their own picture. Off until you turn it on; one click to undo. Windows system files are never patched. |
| **Real cat sounds** | Recordings of real cats, only from free licences (CC0 / CC BY), credited in [SOUNDS-CREDITS.md](SOUNDS-CREDITS.md). |
| **Privacy** | No telemetry. The cat only counts *that* you're active, never which keys you press. Your cat photo never leaves your PC. |

<p align="center">
  <img src="site/img/cats/cat-santa.png" height="96" alt="cat in a Santa hat" />
  <img src="site/img/cats/cat-hungry.png" height="96" alt="hungry cat with a food bowl" />
  <img src="site/img/cats/cat-play.png" height="96" alt="cat that wants to play with yarn" />
  <img src="site/img/cats/cat-sleep.png" height="96" alt="sleeping cat" />
  <img src="site/img/cats/pip.png" height="48" alt="Pip the mouse" />
</p>

---

## Guide for everyone (no coding needed)

### What you need
- A Windows 10 or Windows 11 PC. 8 GB of RAM is fine.
- About 200 MB of free space.

### 1. Download
1. Click **[Download Feline UI for Windows](https://github.com/dev129/feline-ui/releases/download/v3.1.0/Feline-UI_3.1.0_x64.msi)** (`Feline-UI_3.1.0_x64.msi`, 45 MB). It's a normal Windows installer, no zip and no sign-in.
   Prefer a classic setup wizard? [`Feline-UI_3.1.0_x64-setup.exe`](https://github.com/dev129/feline-ui/releases/download/v3.1.0/Feline-UI_3.1.0_x64-setup.exe) (50 MB) installs the same app.
2. Newer versions show up on the [Releases page](https://github.com/dev129/feline-ui/releases).

### 2. Install
1. Double-click the file you downloaded.
2. Windows may show a blue box that says **"Windows protected your PC"**. That's because Feline UI is new and not
   signed with a paid certificate yet. Click **More info**, then **Run anyway**.
3. Windows asks for permission (the installer sets up a small background helper). Click **Yes**.
4. Click **Install**. When it's done, Feline UI starts and your cat drops into the bottom-right corner.

### 3. Use it
- **Talk to your cat**: right-click the cat (or the cat icon near the clock) for its menu.
- **Feline Studio**: right-click the cat, then **Feline Studio…** to change wallpaper, cat, glass, dock and sounds with a live preview.
- **Feline Settings**: right-click the cat, then **Feline Settings…** (or double-click the cat icon near the clock).
- **Power mode**: click the battery icon in the top bar and drag the slider (battery, balanced, speed).
- **Feed it**: when it says *Food?*, click the bowl next to it.
- **Play**: when it says *Play?*, click the yarn, or pick **Play a game…** from its menu.
- **Say hi**: click the cat and it meows back (a real cat recording). Stroke it with the pointer to hear it purr.
- **Move it**: drag it anywhere; it walks back to its corner later. Change the corner in **Feline Settings > Cat**.
- **Make File Explorer cat**: **Feline Settings > Windows > Turn on Explorer cats**. Windows asks once for permission.
- **Cat cursors, sounds, wallpaper for Windows itself**: **Feline Settings > Windows > Apply cat Windows theme**.
- **Cat sign-in screen**: **Feline Settings > Windows > Turn on cat sign-in…**. Read the list, click **Yes**, allow the permission prompt.
  You'll see it next time you lock the PC (Windows key + L) or restart.
- **More or less glass**: **Feline Settings > Look**, move the slider.
- **Quiet time**: **Feline Settings > Cat > Do not disturb**.

### 4. Undo anything
Every change has its own **Undo** / **Turn off** button in **Feline Settings > Windows**. It puts back exactly
what you had before.

### Updating
From 2.9.2 on, Feline UI updates itself: it checks its [Releases page](https://github.com/dev129/feline-ui/releases)
every few hours, downloads a new version, checks it against that release's `SHA256.txt`, and installs it while
you're away from the PC. Windows asks once for permission ("Yes"). Your settings and your cat stay. Turn it off
in Feline Settings > Occasions & updates. If you have 2.9.1, install the new version once by hand.

### 5. Uninstall
**Settings > Apps > Installed apps > Feline UI > Uninstall.** The uninstaller first undoes the Explorer icons,
the sign-in screen and the Windows theme, then removes Feline UI.

### If the sign-in screen looks wrong
Feline UI only changes documented Windows settings (no system files), so this should never happen. If it does:

1. Sign in as usual; the cat picture is only a background. If you can't, hold **Shift** and click **Restart** on the
   sign-in screen, then **Troubleshoot > Advanced options > Startup Settings > Restart > 4 (Safe Mode)**.
2. Open **PowerShell as administrator** (right-click Start > Terminal (Admin)).
3. Run:
   ```powershell
   & "C:\Program Files\Feline UI\windows-theme\Feline.ps1" -Module SignIn -Action Undo
   ```
4. Restart. Everything is back to the Windows default.

### Things to know
- Feline UI replaces the Windows taskbar look with its own dock and top bar while it runs (that's the Seelen UI engine).
- The boot screen (before Windows starts) can't be changed safely, so Feline UI doesn't touch it.
- Lock-screen picture for all users needs Windows Pro or newer in some versions; on Windows Home Feline UI can still set
  *your* lock-screen picture (**Apply cat Windows theme** > **Cat lock screen (just me)**).
- The installer isn't code-signed yet, hence the SmartScreen box on install.

---

## Feline UI for Android

The same pixel cat on your phone (Android 8.0 or newer, light enough for 4 GB RAM phones, no internet permission).

1. On the phone, open **[Feline-UI-Android-3.2.0.apk](https://github.com/dev129/feline-ui/releases/download/android-v3.2.0/Feline-UI-Android-3.2.0.apk)** and tap **Install** (allow installs from your browser once; if Play Protect asks, **More details > Install anyway**). Have 3.1.0 or older? Uninstall it once first (test signature). From 3.1.1 on, updates install straight over the old version and keep your settings.
2. Open **Feline UI** > **Let me roam your screen** and allow **Display over other apps**.
3. Optional: **Set me as live wallpaper**, add the **Feline cat** widget, add the Quick Settings tile, and turn on **Charging Cover** (on Samsung also tap **Keep me awake**).

What it does: floating cat over your apps (tap = meow + purr vibration, drag and drop), Charging Cover (opens over the lock screen / Always On Display when you plug in; the cat eats, battery = its energy), pixel or smooth 2D cat,
live wallpaper, widget with Feed / Play, Quick Settings tile, Laser Dot, Feline Studio (live preview, looks, colours, voice, Apply / Undo), 8 breeds, Christmas hat and snow (18 Dec – 1 Jan).
Code: [`android/`](android) (Java + Jetpack Compose with Material 3 Expressive for the app screens). Spec: `.kiro/specs/feline-android`.

## For developers

| Path | What |
|---|---|
| `src/`, `libs/` | Seelen UI engine (Rust + Tauri + web widgets). Feline UI changes are small and marked `Feline UI:` |
| `src/static/themes/cat` | Cat theme (`@catos/theme`) with the glass variables |
| `src/static/wallpapers/cat-*` | Wallpapers (generated by `art/gen_icons.py` and `art/gen_v2.py`) |
| `src/background/utils/feline.rs` | Bridge from Feline Settings to the shell (glass, light/dark and occasion wallpaper, blur) |
| `catpet/` | The cat (C#, .NET Framework 4.8, no extra runtime). `CatPet.exe --selftest` runs its tests |
| `windows-theme/` | `Feline.ps1`: Windows theme, Explorer and sign-in modules with exact undo; `tests/` run on a fresh Windows VM in CI |
| `.kiro/specs/` | Specs (requirements, design, tasks) |
| `site/` | The website (GitHub Pages) |

Build: GitHub Actions **Build Feline UI** (manual or `v*` tag). Upstream build docs: [Seelen UI](https://github.com/eythaann/seelen-ui).

## Licence

GNU AGPL-3.0, same as Seelen UI ([LICENSE](LICENSE)). Feline UI is free for everyone, forever. Cat sound credits:
[SOUNDS-CREDITS.md](SOUNDS-CREDITS.md).
