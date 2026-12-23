using System;
using System.IO;
namespace CatPet
{
    static class Preview
    {
        static void Main(string[] args)
        {
            int s = 3, n = Enum.GetValues(typeof(Fr)).Length, nb = Grid.Breeds.Length;
            int cw = Grid.W * s + 4, ch = Grid.H * s + 4, Wd = cw * n, Ht = ch * nb;
            var img = new byte[Wd * Ht * 3];
            for (int i = 0; i < img.Length; i += 3) { img[i] = 200; img[i + 1] = 205; img[i + 2] = 215; }
            for (int b = 0; b < nb; b++)
            {
                var pal = Grid.Palette(Grid.Breeds[b]);
                for (int f = 0; f < n; f++)
                {
                    var g = Grid.Frame((Fr)f, Grid.Breeds[b].Pattern);
                    for (int y = 0; y < Grid.H; y++) for (int x = 0; x < Grid.W; x++)
                        {
                            if (g[y, x] == 0) continue; int c = pal[g[y, x]];
                            for (int dy = 0; dy < s; dy++) for (int dx = 0; dx < s; dx++)
                                {
                                    int px = f * cw + 2 + x * s + dx, py = b * ch + 2 + y * s + dy, o = (py * Wd + px) * 3;
                                    img[o] = (byte)(c >> 16); img[o + 1] = (byte)(c >> 8); img[o + 2] = (byte)c;
                                }
                        }
                }
            }
            using (var fs = File.Create(args[0]))
            {
                var hdr = System.Text.Encoding.ASCII.GetBytes($"P6\n{Wd} {Ht}\n255\n");
                fs.Write(hdr, 0, hdr.Length); fs.Write(img, 0, img.Length);
            }
            Console.WriteLine($"{n} frames x {nb} breeds");
        }
    }
}
