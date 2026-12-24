using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Imaging;
using System.IO;
using System.Media;
using System.Runtime.InteropServices;

namespace CatPet
{
    static class Sprites
    {
        public const int W = Grid.W, H = Grid.H;
        public static Breed[] Breeds => Grid.Breeds;
        public const string MyCat = "My Cat";
        public static Breed Custom;   // set from the photo palette

        public static string Normalize(string name)
        {
            if (string.Equals(name, MyCat, StringComparison.OrdinalIgnoreCase) && Custom != null) return MyCat;
            foreach (var b in Breeds) if (string.Equals(b.Name, name, StringComparison.OrdinalIgnoreCase)) return b.Name;
            foreach (var b in Breeds) if (!string.IsNullOrEmpty(name) && b.Name.IndexOf(name, StringComparison.OrdinalIgnoreCase) >= 0) return b.Name;
            return Breeds[0].Name;
        }
        static Breed Find(string name) => name == MyCat && Custom != null ? Custom : Array.Find(Breeds, b => b.Name == name) ?? Breeds[0];

        static readonly Dictionary<string, Bitmap[,]> cache = new Dictionary<string, Bitmap[,]>();
        public static void ClearCache() { foreach (var v in cache.Values) foreach (var b in v) b.Dispose(); cache.Clear(); }

        public static Bitmap[,] Get(string breed, int s)
        {
            string key = breed + "|" + s;
            if (cache.TryGetValue(key, out var hit)) return hit;
            var br = Find(breed);
            int n = Enum.GetValues(typeof(Fr)).Length;
            var res = new Bitmap[2, n];
            for (int f = 0; f < n; f++)
            {
                var g = Grid.Frame((Fr)f, br.Pattern);
                res[0, f] = Paint(g, br, s, false);
                res[1, f] = Paint(g, br, s, true);
            }
            cache[key] = res;
            return res;
        }


        static Bitmap Paint(byte[,] g, Breed b, int s, bool mirror)
        {
            var pal = Grid.Palette(b);
            var colors = new Color[pal.Length];
            for (int i = 1; i < pal.Length; i++)
            {
                int v = pal[i]; if (v == 0xFF00FF) v = 0xFE00FE;   // never the window key colour
                colors[i] = Color.FromArgb(255, (v >> 16) & 255, (v >> 8) & 255, v & 255);
            }
            var bmp = new Bitmap(W * s, H * s, PixelFormat.Format32bppArgb);
            var data = bmp.LockBits(new Rectangle(0, 0, bmp.Width, bmp.Height), ImageLockMode.WriteOnly, PixelFormat.Format32bppArgb);
            var buf = new int[bmp.Width * bmp.Height];
            for (int y = 0; y < H; y++)
                for (int x = 0; x < W; x++)
                {
                    byte v = g[y, mirror ? W - 1 - x : x];
                    if (v == Grid.T) continue;
                    int argb = colors[v].ToArgb();
                    for (int dy = 0; dy < s; dy++)
                        for (int dx = 0; dx < s; dx++) buf[(y * s + dy) * bmp.Width + x * s + dx] = argb;
                }
            Marshal.Copy(buf, 0, data.Scan0, buf.Length);
            bmp.UnlockBits(data);
            return bmp;
        }

        // ---------------- sounds ----------------
        static readonly Dictionary<string, SoundPlayer> players = new Dictionary<string, SoundPlayer>();
        public static void Play(string name)
        {
            try
            {
                if (!players.TryGetValue(name, out var p))
                {
                    var s = typeof(Sprites).Assembly.GetManifestResourceStream("sounds." + name + ".wav");
                    if (s == null) return;
                    var ms = new MemoryStream(); s.CopyTo(ms); ms.Position = 0;
                    p = new SoundPlayer(ms); p.Load(); players[name] = p;
                }
                p.Play();
            }
            catch { }
        }
        public static string Credits()
        {
            try
            {
                using (var st = typeof(Sprites).Assembly.GetManifestResourceStream("credits.txt"))
                    if (st != null) using (var r = new StreamReader(st)) return r.ReadToEnd().Replace("\r\n", "\n").Replace("\n", "\r\n");
            }
            catch { }
            return "See SOUNDS-CREDITS.md in the Feline UI repository.";
        }
        static readonly Random rnd = new Random();
        public static void PlayMeow() => Play(new[] { "meow", "mew", "mrrp" }[rnd.Next(3)]);
    }
}
