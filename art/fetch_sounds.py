"""Fetch REAL cat recordings for Feline UI from Wikimedia Commons (runs on a GitHub runner).

Only files whose Commons licence is CC0, public domain, CC BY or CC BY-SA are kept, with author,
licence and source page saved for the credits. Nothing from YouTube or other unlicensed places.
Output: sounds-candidates/<n>-<slug>.wav (trimmed, mono 44.1 kHz, loudness-normalised) + manifest.json
"""
import json, re, subprocess, sys, time, urllib.parse, urllib.request
from pathlib import Path

API = "https://commons.wikimedia.org/w/api.php"
UA = "FelineUI-sound-fetch/1.0 (open-source project; github.com/dev129/feline-ui)"
OUT = Path("sounds-candidates"); OUT.mkdir(exist_ok=True)
OK = re.compile(r"^(cc0|cc-zero|public domain|pd|cc by(-sa)? ?[0-9.]*|cc-by(-sa)?-[0-9.]+)$", re.I)

def get(params):
    params = {**params, "format": "json", "formatversion": "2", "maxlag": "5"}
    url = API + "?" + urllib.parse.urlencode(params)
    for attempt in range(6):
        time.sleep(2 + attempt * 6)          # be gentle with Wikimedia (429 otherwise)
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=60) as r:
                d = json.load(r)
            if "error" in d:
                print("api error", d["error"].get("code"), d["error"].get("info", "")[:120]); continue
            return d
        except Exception as e:
            print("retry", attempt, e)
    return {}

def titles_from_category(cat, depth=1, seen=None):
    seen = seen or set(); out = []
    cont = {}
    while True:
        d = get({"action": "query", "list": "categorymembers", "cmtitle": cat, "cmlimit": "500", "cmtype": "file|subcat", **cont})
        print(cat, len(d.get("query", {}).get("categorymembers", [])))
        for m in d.get("query", {}).get("categorymembers", []):
            t = m["title"]
            if t.startswith("Category:") and depth > 0 and t not in seen:
                seen.add(t); out += titles_from_category(t, depth - 1, seen)
            elif t.startswith("File:"):
                out.append(t)
        if "continue" not in d: break
        cont = d["continue"]
    return out

def search(q):
    d = get({"action": "query", "list": "search", "srsearch": q + " filemime:audio", "srnamespace": "6", "srlimit": "50"})
    res = [x["title"] for x in d.get("query", {}).get("search", [])]
    print("search", q, len(res))
    return res

titles = set()
for c in ("Category:Meowing", "Category:Cat sounds", "Category:Sounds of cats", "Category:Purring", "Category:Audio files of cats", "Category:Felis catus sounds"):
    try: titles.update(titles_from_category(c))
    except Exception as e: print("category", c, e)
for q in ("cat meow", "cat meowing", "kitten meow", "cat purring", "cat purr", "cat chirp", "cat trill", "cat eating", "cat hiss"):
    try: titles.update(search(q))
    except Exception as e: print("search", q, e)
titles = sorted(t for t in titles if re.search(r"\.(ogg|oga|wav|flac|mp3|opus|webm)$", t, re.I))
print(len(titles), "audio files found")

manifest = []
for i in range(0, len(titles), 40):
    batch = titles[i:i + 40]
    d = get({"action": "query", "titles": "|".join(batch), "prop": "imageinfo", "iiprop": "url|extmetadata|size|mime"})
    for p in d.get("query", {}).get("pages", []):
        if "imageinfo" not in p: continue
        ii = p["imageinfo"][0]; md = ii.get("extmetadata", {})
        lic = (md.get("LicenseShortName", {}).get("value") or "").strip()
        artist = re.sub("<[^>]+>", "", md.get("Artist", {}).get("value") or "unknown").strip()
        desc = re.sub("<[^>]+>", "", md.get("ImageDescription", {}).get("value") or "").strip()[:200]
        manifest.append({"title": p["title"], "url": ii["url"], "page": ii.get("descriptionurl"), "licence": lic,
                         "licenceUrl": md.get("LicenseUrl", {}).get("value", ""), "author": artist, "description": desc,
                         "duration": ii.get("duration"), "ok": bool(OK.match(lic))})
    time.sleep(1)

kept = []
for n, m in enumerate([m for m in manifest if m["ok"]]):
    slug = re.sub(r"[^a-z0-9]+", "-", m["title"][5:].rsplit(".", 1)[0].lower()).strip("-")[:50]
    raw = OUT / f"raw-{n}"
    try:
        time.sleep(2)
        req = urllib.request.Request(m["url"], headers={"User-Agent": UA})
        raw.write_bytes(urllib.request.urlopen(req, timeout=120).read())
        dst = OUT / f"{n:02d}-{slug}.wav"
        # trim leading/trailing silence, mono 44.1 kHz 16-bit, EBU R128 loudness, max 8 s
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(raw), "-af",
                        "silenceremove=start_periods=1:start_threshold=-45dB,areverse,silenceremove=start_periods=1:start_threshold=-45dB,areverse,loudnorm=I=-20:TP=-2",
                        "-ac", "1", "-ar", "44100", "-sample_fmt", "s16", "-t", "8", str(dst)], check=True)
        dur = float(subprocess.check_output(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(dst)]).strip() or 0)
        vol = subprocess.run(["ffmpeg", "-i", str(dst), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
        mean = re.search(r"mean_volume: (-?[0-9.]+)", vol); peak = re.search(r"max_volume: (-?[0-9.]+)", vol)
        m.update({"file": dst.name, "seconds": round(dur, 2), "meanDb": float(mean.group(1)) if mean else None, "peakDb": float(peak.group(1)) if peak else None})
        kept.append(m)
    except Exception as e:
        print("skip", m["title"], e)
    finally:
        raw.unlink(missing_ok=True)

(OUT / "manifest.json").write_text(json.dumps({"all": manifest, "kept": kept}, indent=1), encoding="utf-8")
print(f"{len(kept)} licensed recordings kept of {len(manifest)}")
for m in kept: print(f'{m["file"]:60s} {m["seconds"]:5}s  {m["licence"]:14s} {m["author"][:30]}')
