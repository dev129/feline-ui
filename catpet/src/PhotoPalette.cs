using System;
using System.Collections.Generic;
using System.Drawing;
using System.Linq;

namespace CatPet
{
    /// "My cat from a photo": offline k-means on a small copy of the photo. Only 6 colours are kept;
    /// the photo itself is never copied or stored.
    static class PhotoPalette
    {
        public static (int[] rgb, Pattern pattern) FromImage(Image photo)
        {
            const int N = 64;
            var px = new List<double[]>();
            using (var small = new Bitmap(N, N))
            {
                using (var g = Graphics.FromImage(small)) g.DrawImage(photo, 0, 0, N, N);
                for (int y = N / 6; y < N - N / 6; y++)          // centre of the picture, where the cat usually is
                    for (int x = N / 6; x < N - N / 6; x++)
                    {
                        var c = small.GetPixel(x, y);
                        if (c.A > 200) px.Add(new double[] { c.R, c.G, c.B });
                    }
            }
            return FromPixels(px);
        }

        public static (int[] rgb, Pattern pattern) FromPixels(List<double[]> px)
        {
            const int K = 5;
            if (px.Count < K) return (new[] { 0xF28C38, 0xFFE3C4, 0xC9651E, 0xC9A227, 0xF28C38, 0xC9651E }, Pattern.Tabby);
            var sorted = px.OrderBy(Lum).ToList();
            var cent = Enumerable.Range(0, K).Select(i => (double[])sorted[(int)((i + 0.5) * sorted.Count / K)].Clone()).ToArray();
            var assign = new int[px.Count];
            for (int it = 0; it < 12; it++)
            {
                for (int i = 0; i < px.Count; i++)
                {
                    int best = 0; double bd = double.MaxValue;
                    for (int k = 0; k < K; k++) { double d = Dist(px[i], cent[k]); if (d < bd) { bd = d; best = k; } }
                    assign[i] = best;
                }
                for (int k = 0; k < K; k++)
                {
                    var m = px.Where((p, i) => assign[i] == k).ToList();
                    if (m.Count > 0) cent[k] = new[] { m.Average(p => p[0]), m.Average(p => p[1]), m.Average(p => p[2]) };
                }
            }
            var counts = Enumerable.Range(0, K).Select(k => assign.Count(a => a == k)).ToArray();
            var order = Enumerable.Range(0, K).OrderByDescending(k => counts[k]).ToArray();
            var fur = cent[order[0]];
            var others = order.Skip(1).Where(k => counts[k] > px.Count * 0.04).ToList();
            var light = others.Select(k => cent[k]).Where(c => Lum(c) > Lum(fur) + 15).OrderByDescending(Lum).FirstOrDefault() ?? Shade(fur, 1.3);
            var mark = others.Select(k => cent[k]).Where(c => Lum(c) < Lum(fur) - 15).OrderBy(Lum).FirstOrDefault() ?? Shade(fur, 0.72);
            var eye = cent.OrderByDescending(Sat).First(); if (Sat(eye) < 0.35) eye = new double[] { 0xC9, 0xA2, 0x27 };
            var patch = others.Select(k => cent[k]).FirstOrDefault(c => Dist(c, fur) > 60 * 60 && Dist(c, light) > 50 * 50 && Dist(c, mark) > 50 * 50);
            Pattern pat = patch != null ? Pattern.Calico : Math.Abs(Lum(fur) - Lum(mark)) > 30 ? Pattern.Tabby : Pattern.Plain;
            int[] rgb = { Rgb(fur), Rgb(light), Rgb(mark), Rgb(eye), Rgb(mark), Rgb(patch ?? mark) };
            if (pat == Pattern.Calico) { rgb[2] = Rgb(patch); rgb[5] = Rgb(mark); }
            return (rgb, pat);
        }

        static double Lum(double[] c) => 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2];
        static double Dist(double[] a, double[] b) { double r = a[0] - b[0], g = a[1] - b[1], bl = a[2] - b[2]; return r * r + g * g + bl * bl; }
        static double Sat(double[] c) { double mx = c.Max(), mn = c.Min(); return mx <= 0 ? 0 : (mx - mn) / mx; }
        static double[] Shade(double[] c, double f) => c.Select(v => Math.Max(0, Math.Min(255, v * f))).ToArray();
        static int Rgb(double[] c) => ((int)Math.Round(c[0]) << 16) | ((int)Math.Round(c[1]) << 8) | (int)Math.Round(c[2]);
    }
}
