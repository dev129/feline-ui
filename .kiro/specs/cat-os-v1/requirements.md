# Requirements Document

## Introduction
Cat OS turns a Windows 10/11 desktop into a cat-themed environment for cat lovers: a rebranded Seelen UI shell with an all-cat theme, icons, sounds and wallpapers; a per-user Windows theme for the parts Seelen doesn't draw; and CatPet v2, an animated pixel cat buddy that reacts to the user's work. Open source under AGPL-3.0.

## Boundary Context
- **In scope**: Seelen fork rebrand; cat Theme/IconPack/SoundPack/Wallpaper resources; Windows `.theme` (wallpaper, cursors, sounds, accent, desktop icons); lock-screen image + account picture (supported routes); CatPet v2; installer + autostart; CI on Windows runners.
- **Out of scope**: login/credential UI replacement, Explorer binary/resource patching, boot screen, restricting users by licence, third-party/copyrighted cat art, KuroCat assets.
- **Adjacent expectations**: Upstream Seelen stays syncable (`UPSTREAM.md`); Windows built-in settings remain the way to undo anything.

## Requirements

### Requirement 1: Rebranded Cat OS shell
**Objective:** As a cat lover, I want the shell to be Cat OS, so that it never looks or behaves like stock Seelen.
#### Acceptance Criteria
1. The Cat OS app shall use its own product name, app identifier, icon, deep-link scheme and data folder. (v1 note: internal exe/service names are still Seelen's, so Cat OS replaces Seelen UI rather than installing side by side.)
2. The Cat OS app shall not send telemetry to Seelen endpoints; telemetry shall be off unless a Cat OS endpoint is configured.
3. The Cat OS app shall not auto-update from Seelen release feeds; updates shall come only from Cat OS releases.
4. The about screen and README shall credit Seelen UI and state AGPL-3.0 with a link to the source.

### Requirement 2: Cat theme everywhere Seelen draws
**Objective:** As a user, I want the taskbar/dock, start menu, top bar, popups and settings to be cat-styled, so that the desktop feels like cats.
#### Acceptance Criteria
1. When Cat OS first runs, it shall enable the Cat theme, cat icon pack, meow sound pack and a cat wallpaper by default.
2. The Cat theme shall style every bundled Seelen widget (dock/weg, fancy toolbar, apps menu, power menu, quick settings, tray, notifications, calendar, media, task switcher, workspaces, context menu, settings).
3. The start button and dock shall use cat icons (cat head start button, paw/fish/yarn motifs); window minimise/close and empty states shall use cat art.
4. Where the user picks light or dark mode, the Cat theme shall provide both palettes.

### Requirement 3: Windows-side cat theming (safe route)
**Objective:** As a user, I want cursors, sounds, wallpaper, lock screen and account picture to be cats, so that the parts Seelen doesn't draw match too.
#### Acceptance Criteria
1. Cat OS shall install a per-user `CatOS.theme` containing cat wallpaper, a full cat cursor set (normal, busy, working, text, link, resize, move, unavailable, precision, hand), a cat sound scheme and a cat accent colour.
2. Cat OS shall set desktop icons (This PC, Recycle Bin empty/full, user folder, network) to cat icons through the theme file only.
3. When the user chooses "Cat lock screen", Cat OS shall set the lock-screen image through a supported per-user API, or open Windows Settings with the image ready if the API isn't available.
4. Cat OS shall offer cat account pictures and open Windows Settings > Accounts to apply one; it shall not write account-picture files directly.
5. The Cat OS uninstaller and an "Undo Windows theme" button shall restore the user's previous theme.
6. Cat OS shall not modify files under `C:\Windows`, replace system DLLs, or install credential providers.

### Requirement 4: CatPet v2 buddy basics
**Objective:** As a user, I want a pixel cat always on my desktop, so that a cat is with me while I work.
#### Acceptance Criteria
1. CatPet v2 shall start with Cat OS (and on its own via an autostart toggle) and stay above the taskbar without stealing focus.
2. CatPet v2 shall keep CatPet 1.0 behaviour: walk, run, sit, blink, sleep, meow, drag-and-throw, chase cursor, 8 breeds, scale and sound settings.
3. CatPet v2 shall be smoothly animated at ≥ 12 fps with idle CPU under 1% and RAM under 40 MB on the target laptop.

### Requirement 5: Typing and idle reactions
**Objective:** As a user, I want the cat to type when I type and nap when I stop, so that it feels alive.
#### Acceptance Criteria
1. While the user is typing, CatPet shall play a typing animation.
2. When there has been no keyboard or mouse input for the nap delay (default 2 min), CatPet shall go to sleep, and wake on the next input.
3. CatPet shall only measure that input happened; it shall never record, store or transmit which key was pressed, and shall not install a keyboard hook.

### Requirement 6: Password privacy reaction
**Objective:** As a user, I want the cat to cover its eyes when I type a password, so that it feels trustworthy.
#### Acceptance Criteria
1. When keyboard focus moves to a password field (UI Automation `IsPassword`), CatPet shall play a cover-eyes animation until focus leaves it.
2. CatPet shall read only the focused element's password flag, never its value or name.

### Requirement 7: Approval alerts
**Objective:** As a user, I want the cat to alert me when Windows or any app needs my approval, so that I don't miss prompts.
#### Acceptance Criteria
1. When a UAC prompt starts (consent.exe), CatPet shall play an alert sound and jump/wave animation.
2. When any app flashes its taskbar button to ask for attention, CatPet shall run to that side and show an alert bubble with the app name.
3. If the user turns alerts off or sets Do Not Disturb, CatPet shall not alert.

### Requirement 8: Your own cat
**Objective:** As a user, I want CatPet to look like my own cat from a photo, so that the buddy is personal.
#### Acceptance Criteria
1. When the user picks a photo, CatPet shall extract the main fur, secondary and eye colours offline and recolour the pixel cat sprite sheet.
2. CatPet shall keep the photo only on the device and store only the derived palette.
3. The user shall be able to adjust each colour and revert to a stock breed.

### Requirement 9: Packaging, install and CI
**Objective:** As a user, I want one installer, so that I can set up Cat OS easily.
#### Acceptance Criteria
1. GitHub Actions on `windows-latest` shall build the Cat OS installer (Tauri NSIS) and CatPet.exe and attach them to a release.
2. The installer shall include CatPet and the Windows theme pack, and offer them as checkboxes (on by default).
3. Builds shall be triggered manually or by version tags only, to save Actions minutes.
