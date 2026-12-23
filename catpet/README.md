# CatPet v2 (Cat OS buddy)

Pixel cats that live above your taskbar. C# WinForms, .NET Framework 4.8 (already on Windows 10/11), one small exe.

| Feature | How it works | Privacy |
|---|---|---|
| Walk, run, sit, blink, nap, meow, drag & throw, chase cursor | CatPet 1.0 behaviour, 30 ticks/s | - |
| 8 breeds (Orange Tabby, Black, White, Grey Tabby, Calico, Siamese, Tuxedo, Indian Street Cat) | original procedural pixel art (`src/SpriteGrid.cs`) | - |
| Types along when you type | `GetLastInputInfo` + cursor didn't move = keyboard | no keyboard hook, never reads which key |
| Naps when you're away (1-30 min, default 2) | idle time from `GetLastInputInfo` | - |
| Covers eyes on password boxes | UI Automation focus event, reads only `IsPassword` | never reads the field's value |
| Alert when something needs approval | shell hook `HSHELL_FLASH` (any app flashing its taskbar button) + UAC (`consent.exe`) | reads window title for the bubble only |
| My cat from a photo | offline k-means -> 6 colours, recolours the pixel cat; tweak each colour | photo never copied or stored |
| Do not disturb | menu toggle; alerts also stay quiet when Windows says you're busy (full screen, presentation) | - |

UAC prompts appear on Windows' secure desktop, which no app can draw on, so the cat jumps and meows on the normal desktop as the prompt opens.

Settings: `%APPDATA%\CatOS\catpet.ini`. Autostart: menu "Start with Windows" (HKCU Run key).

Build: `dotnet build src -c Release` (works on Windows or Linux). Self-test on Windows: `CatPet.exe --selftest`.
Preview sheet of all frames (any OS): `dotnet run --project preview -- sheet.ppm`.

CatPet 1.0 left only `CatForm.cs`; `PetManager`, `Sprites`, `Program` were rewritten for v2.
