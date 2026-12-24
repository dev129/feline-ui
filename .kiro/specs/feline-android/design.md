# Feline UI for Android 3.0 — design

Native Java, plain Android SDK (no AndroidX), `android/` folder, package `io.github.dev129.felineui`.

| Part | Class | Android API | Cost |
|---|---|---|---|
| Pixel cat art | `CatArt` (port of `catpet/src/SpriteGrid.cs` + Santa hat) | Bitmap 40x38 per frame, scaled without filtering | ~100 KB cached |
| State | `CatState` (SharedPreferences) | — | — |
| Sound + purr | `Sfx` | SoundPool, VibrationEffect | 5 short WAVs |
| Floating cat | `CatOverlayService` + `FloatingCatView` | foreground service (specialUse on 34+), TYPE_APPLICATION_OVERLAY | 10 fps walking, 2 fps idle, 0 when screen off |
| Cat Cover | `CoverRenderer`, `CoverDream`, `CoverActivity` | DreamService | 1–4 fps |
| Live wallpaper | `CatWallpaperService` | WallpaperService | 10 fps only while visible |
| Widget | `CatWidget` | AppWidgetProvider, RemoteViews | updates on tap / 30 min |
| Tile | `CatTileService` | TileService (API 24+) | — |
| Game | `GameActivity` | custom View | only while open |
| Settings | `MainActivity` (views built in code) | — | — |
| CI self test | `SelfTestActivity` renders every surface to PNG | — | debug use only |

Starting the overlay service always happens from a visible activity (app or tile → activity), so Android 14/15
background-start limits don't apply. CI (`.github/workflows/android.yml`) builds the APK, runs the self test and an
overlay/wallpaper check on API 26 and API 34 emulators, and on manual dispatch publishes a GitHub Release `android-v<ver>`.
APK signing: a keystore kept only as GitHub Actions secrets; never committed.
