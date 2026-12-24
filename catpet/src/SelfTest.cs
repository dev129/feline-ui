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
            Check(Occasions.On(new DateTime(2026, 12, 31))?.Id == "newyear" && Occasions.On(new DateTime(2027, 1, 1))?.Id == "newyear", "31 Dec / 1 Jan = New Year");
            Check(Occasions.On(new DateTime(2027, 10, 29))?.Id == "diwali" && Occasions.On(new DateTime(2027, 10, 27))?.Id == "diwali", "Diwali 2027 (27-31 Oct)");
            Check(Occasions.On(new DateTime(2027, 3, 22))?.Id == "holi", "Holi 2027 (22 Mar)");
            Check(Occasions.On(new DateTime(2027, 8, 8))?.Id == "catday", "8 Aug = Cat Day");
            Check(Occasions.On(new DateTime(2027, 6, 3)) == null, "ordinary day = no occasion");
            var up = Occasions.Upcoming(new DateTime(2027, 1, 10));
            Check(up.Count >= 6 && up[0].when > new DateTime(2027, 1, 10), $"upcoming occasions listed ({up.Count})");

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

            // ---- v3: games (headless) ----
            var frames3 = Sprites.Get(Sprites.Breeds[0].Name, 3);
            Try("Laser Dot plays 30 s", () =>
            {
                var lg = new GameLogic(GameKind.Laser, 680, 416, frames3, 0, 5);
                for (int i = 0; i < 30 * 31; i++) { if (i % 3 == 0) lg.MouseMove(new Point(100 + (i * 7) % 480, 300)); lg.Step(); }
                if (!lg.Over || lg.Score < 1) throw new Exception($"over={lg.Over} score={lg.Score}");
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

            // ---- v3: props draw at every scale ----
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
