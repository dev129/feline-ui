# Feline UI for Android 3.0 — requirements

Source: Devansh, 24 Dec 2026 (cat-os channel): "android version 8.0+ ke hisaab se features jo atleast 4gb ram wale phone
par bhi smoothly chal paaye woh wali hee banao, uska link website par upload kardo", "cat ko click karne par woh meow kare",
"something simple karo", "saare festivals mat add karo, right now i want christmas one only", "doomscroll guard is not that important".

## Must
1. Runs on Android 8.0+ (minSdk 26), targets Android 15 (targetSdk 35); smooth on a 4 GB RAM phone: no AndroidX, no game engine, APK < 3 MB.
2. Floating cat over other apps (needs "Display over other apps"): walks along the bottom, sits, blinks, naps when idle.
   Tap = meow sound + meow pose + short purr vibration (never a "Zzz" on tap). Long-press drag, release = falls back down.
   Pauses drawing when the screen is off. Quiet when the phone is on silent/vibrate.
3. Cat Cover: full-screen cat scene (clock, battery as a milk bowl, sleeping cat) as an Android screen saver while charging,
   plus a "Cat Cover now" button that opens the same scene and keeps the screen on.
4. Cat live wallpaper: same cat on the home screen; tap the cat = meow pose, tap elsewhere = cat walks there; draws only when visible.
5. Home screen widget (cat + mood + Feed / Play) and a Quick Settings tile that shows/hides the floating cat.
6. One small game: Laser Dot.
7. Simple needs: hungry after 4 h without food (asks with a meow pose), fed from the widget or the notification.
8. Occasions: Christmas only (Santa hat + snow, 15 Dec – 6 Jan, can be turned off).
9. Same original pixel cats as Windows CatPet (8 breeds), same CC0/CC-BY/public-domain sounds with credits shown in the app.
10. No data leaves the phone; no internet permission.

## Won't (this version)
Doomscroll guard, notification reading, AR, PC sync, step counter, icon pack, auto-update.
