using System;
using System.Collections.Generic;
using System.Drawing;

namespace CatPet
{
    /// `CatPet.exe --selftest` (used by CI on a Windows runner). Exit code 0 = all good.
    static class SelfTest
    {
        public static int Run()
        {
            int fails = 0;
            void Check(bool ok, string what) { Console.WriteLine((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }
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
            foreach (var s in new[] { "meow", "mew", "mrrp", "meow-alert", "purr" })
                Check(typeof(Sprites).Assembly.GetManifestResourceStream("sounds." + s + ".wav") != null, "sound " + s);
            var aw = new ActivityWatcher(); aw.Poll(); Check(aw.IdleSeconds >= 0, "activity watcher polls");
            Console.WriteLine(fails == 0 ? "SELFTEST OK" : $"SELFTEST FAILED ({fails})");
            return fails == 0 ? 0 : 1;
        }
    }
}
