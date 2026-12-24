# Requirements Document

## Introduction
Feline UI v2 builds on Cat OS v1 (Seelen UI fork + Windows theme pack + CatPet). It renames the product to Feline UI, takes cats further into Explorer and the sign-in screen (with safety rails), adds a settings dialog, a glass look, a living cat with needs, a cat-and-mouse chase and small games, natural cat sounds, more wallpapers including Christmas light and dark, occasion themes with signed auto-update, an honest README with a non-coder guide, a free website and launch drafts. Open source, AGPL-3.0, free for everyone.

## Boundary Context
- **In scope**: rename; Explorer folder/drive icons + cursors; sign-in look via supported admin settings; settings dialog; corner buddy; chase + 3 games; wallpapers; glass look; occasions + auto-update; real CC0/CC-BY cat sounds; living-cat needs; README; website; launch drafts; CI tests + installer.
- **Out of scope**: boot screen; patching LogonUI/authui or any system file; file-type icon/association changes; copyrighted characters (e.g. Tom & Jerry); audio taken from YouTube; posting anything publicly; paid code signing.
- **Adjacent expectations**: everything Windows-side has one-click Undo; Seelen stays syncable; light on an 8 GB laptop.

## Requirements

### Requirement 1: Feline UI name everywhere the user looks
#### Acceptance Criteria
1. The app, installer file, Start menu entry, Add/Remove Programs entry, tray, about screen and main exe shall be named Feline UI.
2. The hidden background service may keep its internal binary name; it shall not appear with a Seelen name in any window, menu or notification.
3. Feline UI shall keep its own app identifier and data folder so it can install next to stock Seelen UI.

### Requirement 2: Cat Explorer
#### Acceptance Criteria
1. When the user turns on Explorer cats, Feline UI shall show cat folder icons for normal folders, themed cat icons for Desktop, Documents, Downloads, Pictures, Music and Videos, and a cat icon for drive C:.
2. Cat cursors (v1) shall be part of the same switch.
3. When the user presses Undo, every changed registry value and desktop.ini shall return to its exact previous state and the icon cache shall refresh.
4. Feline UI shall not change file-type icons or file associations.

### Requirement 3: Cat sign-in screen (opt-in, admin)
#### Acceptance Criteria
1. The installer shall leave sign-in changes off.
2. Before enabling, Feline UI shall show a warning listing each change, that admin rights are needed, and how to undo (button + Safe Mode steps).
3. When enabled, Feline UI shall set a cat lock + sign-in background; optionally a cat greeting before sign-in and a cat default account picture for accounts without their own picture.
4. Feline UI shall never replace or patch system files for the sign-in screen and shall not touch the boot screen.
5. Undo shall restore every value it changed; uninstall shall run Undo.
6. Apply and Undo shall pass on a fresh Windows VM in CI before release.

### Requirement 4: Feline Settings dialog
#### Acceptance Criteria
1. Feline UI shall offer one settings dialog (tabs) opened from the tray, the cat's right-click menu and the dock.
2. It shall cover: cat (breed, own-cat colours, size, corner, sounds, volume, needs, chase, do-not-disturb), look (light/dark/auto, wallpaper, glass strength, real blur on/off), Windows extras (Explorer cats, cursors, sounds, sign-in danger zone), occasions and updates, about/credits.
3. Changes shall apply live without restarting where the OS allows.

### Requirement 5: Cat stays out of the way
1. The buddy shall start and rest in a screen corner (default bottom-right above the taskbar), never over the centre or the desktop icon column.
2. The user shall be able to pick any corner and drag the cat; the choice persists.

### Requirement 6: Chase and games
1. From time to time (and on demand) an original mouse character shall run along the bottom edge and the cat shall chase it; no copyrighted characters.
2. Feline UI shall include three small games: Laser Dot, Catch the Mice, Yarn Toss, each with a saved high score.
3. Games shall run only when the user opens them and close fully afterwards.

### Requirement 7: Wallpapers
1. Feline UI shall add original wallpapers including Christmas Day (light) and Christmas Night (dark), New Year, Diwali, Holi, International Cat Day, rainy window and rooftop sunset.
2. Light/dark pairs shall follow the Windows light/dark setting when "auto" is chosen.

### Requirement 8: Glass look
1. Dock, top bar, popups and the settings dialog shall be translucent with a frosted-glass style.
2. Where Windows supports it, panels shall blur what is behind them (Mica/Acrylic); otherwise a translucent tint is used.
3. Real blur shall default on for Windows 11 and off for Windows 10 and on battery saver, and the user can change it.

### Requirement 9: Occasions and auto-update
1. Feline UI shall switch wallpaper and the cat's accessory automatically for occasions (Christmas, New Year, Diwali, Holi, Valentine's, International Cat Day, Halloween) offline, from a bundled calendar; user can turn it off.
2. Feline UI shall check GitHub releases of dev129/feline-ui for updates, verify the signature with a persistent key, download in the background and install on next start after a notification; user can turn auto-update off.
3. The private signing key shall never be stored in the repository.

### Requirement 10: Natural cat sounds
1. All cat sounds shall be real recordings under CC0, public domain, CC BY or CC BY-SA, with author and licence listed in the repo and the about tab.
2. No audio shall be taken from YouTube or unlicensed sources.

### Requirement 11: Living cat
1. After a long stretch of active work (default 2 h), the cat shall ask for food (bowl bubble + soft meow); clicking the bowl feeds it.
2. The cat shall sometimes ask to play and offer a game or yarn; ignoring it is fine.
3. Clicking (tapping) the cat shall make it curl up and sleep; it wakes on its own or on another click.
4. The cat shall do idle cat things (groom, stretch, yawn, loaf, purr when stroked).
5. The cat shall stay silent and not ask for anything while muted, in do-not-disturb, or while a full-screen app or presentation is running.
6. Activity detection shall count input only, never which key.

### Requirement 12: README, guide, website, launch kit
1. README shall open by naming Seelen UI as the fork base with credit and links, then list what Feline UI added, then a step-by-step guide for non-coders (download, SmartScreen, install, settings, undo, uninstall, sign-in recovery).
2. A free website on GitHub Pages shall present Feline UI with download button and the guide.
3. Launch post drafts (Reddit, Show HN, Product Hunt, AlternativeTo, Seelen Discord) shall be written to a file; nothing posted.

### Requirement 13: Build and test
1. CI shall build the installer, run CatPet self-tests, run Explorer and sign-in apply/undo tests on a fresh Windows VM, and verify installer contents.
2. CatPet shall stay under 60 MB RAM in normal use.
