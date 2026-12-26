# Feline UI 3.1.0: New Year edition (design note)

Ask (owner, 26 Dec 2026): "Make a new year version also and launch by today". Builds on 3.0.0 (Rust cat, Lite mode), which was never published, so 3.1.0 ships both.

## Calendar (same in all three places)
| Occasion | Dates | Cat prop | Wallpapers (light / dark) |
|---|---|---|---|
| Christmas | 18 to 25 Dec | Santa hat | christmas-day / christmas-night (+ snow variants) |
| New Year | 26 Dec to 5 Jan | Party hat | newyear-day / newyear-night |

Code: `src/background/utils/feline.rs` (`occasion_wallpapers`, shell, works without the cat), `cat/src/logic.rs` (`occasion_on`), `catpet/src/Occasions.cs` (Settings dialog, Studio data). Studio preview: `catpet/src/studio/studio.html` (`occasionNow`). Snow setting stays Christmas-only.

## Art
`art/gen_newyear.py` (original shapes, cairosvg + Pillow). Writes only the New Year files: `src/static/wallpapers/cat-newyear-{day,night}` (layered SVG + CSS, transform/opacity animations only, `prefers-reduced-motion` stops them), Lite stills `src/static/feline-lite/newyear-*.jpg` (2560x1440), `windows-theme/images`, `site/img`. Christmas files are hand-tuned and not regenerated.

## Countdown
`logic::new_year_line(y, m, d, h, min, s)` (pure, unit-tested): 31 Dec from 18:00 every 30 min, from 23:00 every 10 min, from 23:55 every minute, 23:59:50 to :59 "10".."1"; 1 Jan 00:00-00:01 "Happy New Year <year>!" + meow if sounds on. `win.rs` says each line once when it changes; skipped when quiet (Do not disturb / full screen), during the password cover or an approval alert, or when occasions are off.

## Tests (Windows CI)
Rust + CatPet self-tests (dates), shell bridge tests, msi-test, msi-upgrade-test (2.9.3 -> 3.1.0), lite-test (New Year still picture), newyear-test (setup.exe install/uninstall; real desktop light -> dark with screenshots on branch `newyear-shots`).
