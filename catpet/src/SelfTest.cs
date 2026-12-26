using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;

namespace CatPet
{
    /// `CatPet.exe --selftest` (used by CI on a Windows runner). Exit code 0 = all good.
    static class SelfTest
    {
        public static int Run()
        {
            int fails = 0;
            void Check(bool ok, string what) { Console.WriteLine((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }
            void Try(string what, Action a) { try { a(); Check(true, what); } catch (Exception ex) { Check(false, what + ": " + ex.GetType().Name + " " + ex.Message); } }

            int frames = Enum.GetValues(typeof(Fr)).Length;
            foreach (var b in Sprites.Breeds)
                for (int s = 1; s <= 4; s++)
                {
                    var bm = Sprites.Get(b.Name, s);
                    bool ok = bm.GetLength(1) == frames;
                    for (int f = 0; f < frames && ok; f++)
                    {
                        ok &= bm[0, f].Width == Sprites.W * s && bm[0, f].Height == Sprites.H * s;
                        var c = bm[0, f].GetPixel(bm[0, f].Width / 2, bm[0, f].Height - s);
                        ok &= !(c.R == 255 && c.G == 0 && c.B == 255);
                    }
                    if (s == 3) Check(ok, $"sprites {b.Name} ({frames} frames)");
                }
            // own-cat palette: a mostly orange "photo" must give an orange-ish fur colour
            var px = new List<double[]>();
            var rnd = new Random(1);
            for (int i = 0; i < 2000; i++) px.Add(i % 5 == 0 ? new double[] { 250, 235, 220 } : new double[] { 230 + rnd.Next(10), 130 + rnd.Next(10), 50 + rnd.Next(10) });
            var (rgb, pat) = PhotoPalette.FromPixels(px);
            int r = (rgb[0] >> 16) & 255, g = (rgb[0] >> 8) & 255, bl = rgb[0] & 255;
            Check(r > 200 && g > 110 && g < 160 && bl < 80, $"photo palette fur = #{rgb[0]:X6} ({pat})");
            using (var photo = new Bitmap(100, 100)) { using (var gr = Graphics.FromImage(photo)) gr.Clear(Color.FromArgb(60, 60, 70)); Check(PhotoPalette.FromImage(photo).rgb.Length == 6, "photo palette from image"); }
            foreach (var s in new[] { "meow", "mew", "mrrp", "meow-alert", "meow-hungry", "purr", "chirp" })
                Check(typeof(Sprites).Assembly.GetManifestResourceStream("sounds." + s + ".wav") != null, "sound " + s);
            Check(Sprites.Credits().Contains("freemaster2") && Sprites.Credits().Contains("CC BY 4.0"), "sound credits embedded");
            if (Environment.OSVersion.Platform == PlatformID.Win32NT) { var aw = new ActivityWatcher(); aw.Poll(); Check(aw.IdleSeconds >= 0, "activity watcher polls"); }
            else Console.WriteLine("SKIP activity watcher (not Windows)");

            // ---- v3: occasions ----
            Check(Occasions.On(new DateTime(2026, 12, 25))?.Id == "christmas", "25 Dec = Christmas");
            Check(Occasions.On(new DateTime(2026, 12, 18))?.Id == "christmas" && Occasions.On(new DateTime(2026, 12, 26))?.Id == "newyear" && Occasions.On(new DateTime(2026, 12, 31))?.Id == "newyear" && Occasions.On(new DateTime(2027, 1, 5))?.Id == "newyear" && Occasions.On(new DateTime(2027, 1, 6)) == null, "Christmas 18-25 Dec, New Year 26 Dec-5 Jan");
            Check(Occasions.On(new DateTime(2027, 6, 3)) == null && Occasions.On(new DateTime(2027, 10, 29)) == null && Occasions.On(new DateTime(2027, 3, 22)) == null && Occasions.On(new DateTime(2027, 8, 8)) == null, "no other festivals (Christmas + New Year only)");
            var up = Occasions.Upcoming(new DateTime(2027, 1, 10));
            Check(up.Count == 2 && up[0].o.Id == "christmas" && up[0].when == new DateTime(2027, 12, 18) && up[1].o.Id == "newyear" && up[1].when == new DateTime(2027, 12, 26), $"upcoming occasions listed ({up.Count})");

            // ---- v3: settings + bridge round trip in a temp folder ----
            string tmp = Path.Combine(Path.GetTempPath(), "feline-selftest-" + Guid.NewGuid().ToString("N"));
            Settings.Folder = tmp;
            var st = new Settings { Corner = "left", HungerMinutes = 15, Glass = 35, RealBlur = true, Look = "dark", BestMice = 7 };
            st.Save();
            var st2 = Settings.Load();
            Check(st2.Corner == "left" && st2.HungerMinutes == 15 && st2.Glass == 35 && st2.RealBlur && st2.Look == "dark" && st2.BestMice == 7, "settings round trip");
            st2.WriteBridge(Occasions.On(new DateTime(2026, 12, 24)));
            string json = File.ReadAllText(Settings.BridgePath);
            Check(json.Contains("\"occasion\": \"christmas\"") && json.Contains("@catos/wallpaper-christmas-night") && json.Contains("\"glass\": 35"), "shell bridge file (feline.json)");
            st2.Occasions = false; st2.WriteBridge(Occasions.On(new DateTime(2026, 12, 24)));
            Check(File.ReadAllText(Settings.BridgePath).Contains("@catos/wallpaper-night"), "occasions off -> normal wallpaper");

            // ---- v3: needs ----
            var ns = new Settings { HungerMinutes = 15, PlayMinutes = 30 };
            var needs = new NeedsEngine(ns); var asked = new List<Want>();
            needs.Ask += w => asked.Add(w);
            for (int i = 0; i < 14 * 60; i++) needs.Tick(1, 1, false);
            Check(asked.Count == 0, "not hungry before 15 active minutes");
            for (int i = 0; i < 120; i++) needs.Tick(1, 1, true);
            Check(asked.Count == 0, "quiet (DND / full screen) blocks requests");
            needs.Tick(1, 1, false);
            Check(asked.Count == 1 && asked[0] == Want.Food && needs.Wanting == Want.Food, "asks for food after 15 active minutes");
            needs.Feed();
            Check(needs.Wanting == Want.None && ns.ActiveSinceMeal == 0, "feeding resets hunger");
            for (int i = 0; i < 4 * 60; i++) needs.Tick(1, 1, false);
            Check(needs.Wanting == Want.Play, "wants to play after eating");
            bool sulked = false; needs.Sulk += () => sulked = true;
            for (int i = 0; i < 6 * 60; i++) needs.Tick(0, 1, false);
            Check(sulked && needs.Wanting == Want.None, "ignored play request -> sulk, no nagging");
            var off = new NeedsEngine(new Settings { Needs = false, HungerMinutes = 15 }); bool any = false; off.Ask += w => any = true;
            for (int i = 0; i < 20 * 60; i++) off.Tick(1, 1, false);
            Check(!any, "needs off -> never asks");

            // ---- Pip chase (headless: same numbers the windows use) ----
            foreach (var screenW in new[] { 1366, 1920, 3840 })
                foreach (var fromRight in new[] { false, true })
                    Try($"Pip chase {screenW}px from {(fromRight ? "right" : "left")}: Pip roams, cat chases, both leave by the same edge", () =>
                    {
                        int sc = screenW >= 3840 ? 4 : 3; double catW = Sprites.W * sc;
                        var rr = new Random(7 + screenW);
                        double catX = screenW - catW - 60;                 // cat at home, bottom right
                        var run = PipRun.Roam(0, screenW, sc, fromRight, rr);
                        int t = 0, catOffAt = -1, pipGoneAt = -1, closeTicks = 0, startledOnce = 0; double maxGap = 0;
                        bool catLeftOtherEdge = false;
                        while (t < 30 * 60 && catOffAt < 0)
                        {
                            t++;
                            bool wasSniff = run.Sniffing;
                            run.Step();
                            if (run.Gone && pipGoneAt < 0) pipGoneAt = t;
                            bool off = Hunt.Step(ref catX, catW, run, 0, screenW, sc, out bool close);
                            if (close) closeTicks++;
                            if (wasSniff && !run.Sniffing && close) startledOnce++;
                            if (closeTicks > 0 && !run.Gone && run.CenterX > 0 && run.CenterX < screenW) maxGap = Math.Max(maxGap, Math.Abs(run.CenterX - (catX + catW / 2)));
                            if (off) catOffAt = t;
                            if ((run.ExitEdge > 0 && catX + catW < -catW) || (run.ExitEdge < 0 && catX > screenW + catW)) catLeftOtherEdge = true;
                        }
                        double secs = t / 30.0;
                        if (run.Turns < 2) throw new Exception($"Pip only turned {run.Turns} times (should roam back and forth)");
                        if (pipGoneAt < 0) throw new Exception("Pip never left the screen");
                        if (catOffAt < 0) throw new Exception("the cat never left the screen after Pip");
                        if (catLeftOtherEdge) throw new Exception("the cat left by the wrong edge");
                        if (catOffAt - pipGoneAt > 30 * 8) throw new Exception($"the cat took {(catOffAt - pipGoneAt) / 30.0:0.0}s to follow Pip out");
                        if (secs < 5 || secs > 40) throw new Exception($"chase took {secs:0.0}s (want 5-40 s)");
                        if (closeTicks == 0) throw new Exception("the cat never got close to Pip");
                        if (maxGap > screenW * 0.5) throw new Exception($"after catching up, the cat fell {maxGap:0} px behind");
                        Console.WriteLine($"     chase {secs:0.0}s, Pip turned {run.Turns}x, cat close for {closeTicks / 30.0:0.0}s, max gap after catching up {maxGap:0}px");
                    });
            Try("Send the cat away: Pip pops up next to the cat and both run off the nearest edge", () =>
            {
                foreach (var catCx0 in new[] { 300.0, 1650.0 })
                {
                    int sc = 3; double catW = Sprites.W * sc, catX = catCx0 - catW / 2;
                    var run = PipRun.Lure(0, 1920, sc, catCx0, new Random(3));
                    int want = catCx0 < 960 ? -1 : 1;
                    if (run.ExitEdge != want) throw new Exception($"Pip runs to edge {run.ExitEdge}, nearest is {want}");
                    if (Math.Abs(run.CenterX - catCx0) > 60 * sc) throw new Exception("Pip did not appear next to the cat");
                    int t = 0; bool off = false;
                    while (t < 30 * 20 && !off) { t++; run.Step(); off = Hunt.Step(ref catX, catW, run, 0, 1920, sc, out _); }
                    if (!off) throw new Exception("the cat did not leave within 20 s");
                    if (t > 30 * 12) throw new Exception($"leaving took {t / 30.0:0.0}s (want under 12 s)");
                    Console.WriteLine($"     cat at {catCx0:0}: both gone in {t / 30.0:0.0}s");
                }
            });

            // ---- v3: games (headless) ----
            var frames3 = Sprites.Get(Sprites.Breeds[0].Name, 3);
            Try("Laser Dot plays 30 s", () =>
            {
                var lg = new GameLogic(GameKind.Laser, 680, 416, frames3, 0, 5);
                for (int i = 0; i < 30 * 31; i++) { if (i % 3 == 0) lg.MouseMove(new Point(100 + (i * 7) % 480, 300)); lg.Step(); }
                if (!lg.Over || lg.Score < 1) throw new Exception($"over={lg.Over} score={lg.Score}");
            });
            Try("Laser Dot: pounce jumps up, holding the dot on the cat doesn't farm points", () =>
            {
                var lg = new GameLogic(GameKind.Laser, 680, 416, frames3, 0, 8);
                double maxJump = 0;
                // park the dot right on the cat for 10 s (the old bug scored almost every frame)
                for (int i = 0; i < 30 * 10; i++) { lg.MouseMove(new Point(340, 380)); lg.Step(); maxJump = Math.Max(maxJump, lg.CatJump); }
                if (maxJump < 20) throw new Exception($"jump height {maxJump:0}");
                if (lg.Score < 1 || lg.Score > 5) throw new Exception($"parked dot scored {lg.Score}");
                // resting pointer: the dot wanders and the cat still catches it
                var lw = new GameLogic(GameKind.Laser, 680, 416, frames3, 0, 9);
                for (int i = 0; i < 30 * 30; i++) lw.Step();
                if (lw.Score < 2) throw new Exception($"wandering dot score {lw.Score}");
                Console.WriteLine($"  laser: parked={lg.Score} wander={lw.Score} jump={maxJump:0}px");
            });
            Try("Catch the Mice plays 60 s and counts clicks", () =>
            {
                var mg = new GameLogic(GameKind.Mice, 680, 416, frames3, 0, 6);
                for (int i = 0; i < 60 * 31; i++) { mg.Step(); if (i % 5 == 0) for (int x = 0; x < 680; x += 20) for (int y = 80; y < 380; y += 20) mg.MouseDown(new Point(x, y)); }
                if (!mg.Over || mg.Score < 5) throw new Exception($"over={mg.Over} score={mg.Score}");
            });
            Try("Yarn Toss: a throw lands and ends the rally", () =>
            {
                var yg = new GameLogic(GameKind.Yarn, 680, 416, frames3, 0, 7);
                for (int i = 0; i < 30; i++) yg.Step();
                yg.MouseDown(new Point(204, 124)); yg.Step(); yg.MouseMove(new Point(260, 60)); yg.Step(); yg.MouseUp(new Point(300, 40));
                for (int i = 0; i < 30 * 60 && !yg.Over; i++) yg.Step();
                using (var bmp = new Bitmap(680, 416)) using (var gg = Graphics.FromImage(bmp)) yg.Paint(gg);
            });

            // ---- Feline Studio ----
            Try("Studio: new settings round trip + bridge", () =>
            {
                var a = new Settings { WallLight = "@catos/wallpaper-sunset", WallDark = "own", Snow = "more", Magnify = false, OwnWallpaper = @"C:\Users\a b\x.jpg" };
                var b = Settings.FromIni(a.ToIni());
                if (b.WallLight != a.WallLight || b.WallDark != "own" || b.Snow != "more" || b.Magnify || b.OwnWallpaper != a.OwnWallpaper) throw new Exception("round trip");
                if (Settings.FromIni("walllight=https://evil.example/x\nsnow=blizzard").WallLight != "@catos/wallpaper-day" || Settings.FromIni("snow=blizzard").Snow != "light") throw new Exception("bad values accepted");
                string j = a.BridgeJson(null);
                if (!j.Contains("\"baseLight\": \"@catos/wallpaper-sunset\"") || !j.Contains("\"snow\": \"more\"") || !j.Contains("\"magnify\": false") || !j.Contains(@"C:\\Users\\a b\\x.jpg")) throw new Exception(j);
                var c = new Settings(); StudioData.CopyInto(c, a);
                if (c.Snow != "more" || c.WallDark != "own") throw new Exception("copy");
            });
            Try("Studio: page data has the real wallpapers, breeds and sounds", () =>
            {
                string dir = StudioData.WallpaperDir();
                if (dir == null) { Console.WriteLine("  (no wallpaper folder next to the cat, skipped)"); return; }
                string j = StudioData.InitJson(new Settings(), dir);
                int walls = j.Split(new[] { "\"html\":" }, StringSplitOptions.None).Length - 1;
                if (walls != 12) throw new Exception($"{walls} wallpapers in {dir}");
                if (!j.Contains("@catos/wallpaper-christmas-night-moresnow") || !j.Contains("@catos/wallpaper-newyear-night") || !j.Contains("data:image/png;base64,") || !j.Contains("data:image/jpeg;base64,") || !j.Contains("\"purr\"")) throw new Exception("missing parts");
                if (j.Contains("</script")) throw new Exception("unescaped html");
                Console.WriteLine($"  studio init: {walls} wallpapers, {j.Length / 1024} KB");
            });
            Check(typeof(SelfTest).Assembly.GetManifestResourceStream("studio.html") != null, "Studio page embedded");


            Try("accessories, bowl, yarn and Pip draw", () =>
            {
                using (var bmp = new Bitmap(200, 200)) using (var gg = Graphics.FromImage(bmp))
                    foreach (Accessory a in Enum.GetValues(typeof(Accessory)))
                        for (int s = 2; s <= 5; s++)
                        {
                            Overlays.Accessory(gg, a, 80, 60, s, s % 2); Overlays.GroundProp(gg, a, 20, 190, s);
                            Overlays.Bowl(gg, 100, 190, s, true); Overlays.Yarn(gg, 150, 150, 3 * s, 1.0); Overlays.Mouse(gg, 10, 10, s, s % 2 == 0, s % 2);
                        }
            });

            try { Directory.Delete(tmp, true); } catch { }
            Console.WriteLine(fails == 0 ? "SELFTEST OK" : $"SELFTEST FAILED ({fails})");
            return fails == 0 ? 0 : 1;
        }
    }
}
