# Cat sound credits

Feline UI uses only sounds that are free to share: original sounds made for this project
(art/gen_cursors_sounds.py, AGPL-3.0) and real cat recordings under CC0, public domain,
CC BY or CC BY-SA. Every recording is listed below with its author, licence and source.

| File | What | Author | Licence | Source |
|---|---|---|---|---|
| `meow.wav` | Siamese cat meow | freemaster2 | CC0 1.0 | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Meow_of_a_Siamese_cat_-_freemaster2.wav) |
| `mew.wav` | British Shorthair asking for food (2nd meow) | PantheraLeo1359531 | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Weibliche_Britisch_Kurzhaar_will_Futter_C1277_MIAUEN.wav) |
| `meow-hungry.wav` | British Shorthair asking for food (1st meow) | PantheraLeo1359531 | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Weibliche_Britisch_Kurzhaar_will_Futter_C1277_MIAUEN.wav) |
| `mrrp.wav` | Short meow when touched | Tsester | CC0 1.0 | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:2015-11-24.%CE%BD%CE%B9%CE%B1%CE%BF%CF%8D%CF%81%CE%B9%CF%83%CE%BC%CE%B1.%CE%9D%CE%B9%CE%AC%CE%BF%CF%85.noise_reduced.flac) |
| `meow-alert.wav` | British Shorthair asking for food (2nd meow, same clip as `mew.wav`) | PantheraLeo1359531 | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Weibliche_Britisch_Kurzhaar_will_Futter_C1277_MIAUEN.wav) |
| `purr.wav` | "Whiskers" purring while being petted | Adam Cuerden | Public domain | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Whiskers%27_purr.ogg) |
| `chirp.wav`, `meow-sad.wav` | Short chirp, sad meow | Feline UI (synthesised by `art/gen_cursors_sounds.py`) | AGPL-3.0 | this repository |

Changes made by Feline UI to the recordings: cut to one call, background noise reduced (spectral
noise gate; `meow.wav`, `meow-hungry.wav` and `mrrp.wav` also low-passed at 7-8 kHz to remove hiss),
silence trimmed, loudness normalised to -3 dBFS peak, short fades added, mono 22.05 kHz WAV. Fetched with `art/fetch_sounds.py`
(`.github/workflows/fetch-sounds.yml`), which keeps only CC0, public domain, CC BY and CC BY-SA files.
