using System;
using System.Drawing;

namespace CatPet
{
    /// Small original pixel props drawn with rectangles at the cat's pixel scale.
    static class Overlays
    {
        static void P(Graphics g, Brush b, int ox, int oy, int s, int x, int y, int w = 1, int h = 1) => g.FillRectangle(b, ox + x * s, oy + y * s, w * s, h * s);

        /// (hx, top) = head centre x and head top in screen px of the cat bitmap; facing 1 = left.
        public static void Accessory(Graphics g, Accessory a, int hx, int top, int s, int facing)
        {
            switch (a)
            {
                case CatPet.Accessory.SantaHat:
                    using (var red = new SolidBrush(Color.FromArgb(215, 38, 61))) using (var white = new SolidBrush(Color.White))
                    {
                        int ox = hx - 6 * s, oy = top - 6 * s, d = facing == 1 ? -1 : 1;
                        P(g, white, ox, oy, s, 0, 5, 12, 2);
                        P(g, red, ox, oy, s, 1, 3, 10, 2); P(g, red, ox, oy, s, 3, 1, 7, 2);
                        P(g, red, ox + d * 2 * s, oy, s, 6, 0, 4, 1);
                        P(g, white, ox + d * 2 * s, oy, s, 9, -1, 2, 2);
                    }
                    break;
                case CatPet.Accessory.PartyHat:
                    using (var b1 = new SolidBrush(Color.FromArgb(91, 192, 235))) using (var b2 = new SolidBrush(Color.FromArgb(255, 211, 110))) using (var b3 = new SolidBrush(Color.FromArgb(255, 107, 154)))
                    {
                        int ox = hx - 4 * s, oy = top - 8 * s;
                        P(g, b1, ox, oy, s, 0, 7, 8, 1); P(g, b2, ox, oy, s, 1, 5, 6, 2); P(g, b1, ox, oy, s, 2, 3, 4, 2); P(g, b2, ox, oy, s, 3, 1, 2, 2);
                        P(g, b3, ox, oy, s, 3, -1, 2, 2);
                    }
                    break;
                case CatPet.Accessory.Crown:
                    using (var gold = new SolidBrush(Color.FromArgb(255, 190, 40))) using (var gem = new SolidBrush(Color.FromArgb(255, 107, 154)))
                    {
                        int ox = hx - 5 * s, oy = top - 4 * s;
                        P(g, gold, ox, oy, s, 0, 2, 10, 2); P(g, gold, ox, oy, s, 0, 0, 1, 2); P(g, gold, ox, oy, s, 4, -1, 2, 3); P(g, gold, ox, oy, s, 9, 0, 1, 2);
                        P(g, gem, ox, oy, s, 4, 2, 2, 1);
                    }
                    break;
                case CatPet.Accessory.Heart:
                    using (var pink = new SolidBrush(Color.FromArgb(255, 90, 130)))
                    {
                        int ox = hx + (facing == 1 ? -14 : 6) * s, oy = top - 7 * s;
                        P(g, pink, ox, oy, s, 0, 0, 2, 1); P(g, pink, ox, oy, s, 3, 0, 2, 1); P(g, pink, ox, oy, s, 0, 1, 5, 1); P(g, pink, ox, oy, s, 1, 2, 3, 1); P(g, pink, ox, oy, s, 2, 3, 1, 1);
                    }
                    break;
                case CatPet.Accessory.ColourSplash:
                    var cols = new[] { Color.FromArgb(255, 107, 154), Color.FromArgb(91, 192, 235), Color.FromArgb(155, 229, 100), Color.FromArgb(167, 139, 250) };
                    for (int i = 0; i < 4; i++)
                        using (var b = new SolidBrush(Color.FromArgb(200, cols[i])))
                            g.FillEllipse(b, hx + (i * 7 - 12) * s, top + (6 + (i % 2) * 8) * s, 3 * s, 3 * s);
                    break;
            }
        }

        /// Props on the ground next to the cat (diya, pumpkin, bowl, yarn). gx = x of the cat's front paws, gy = ground line.
        public static void GroundProp(Graphics g, Accessory a, int gx, int gy, int s)
        {
            if (a == CatPet.Accessory.Diya)
                using (var clay = new SolidBrush(Color.FromArgb(201, 101, 30))) using (var flame = new SolidBrush(Color.FromArgb(255, 211, 110)))
                {
                    P(g, clay, gx, gy, s, 0, -2, 6, 1); P(g, clay, gx, gy, s, 1, -1, 4, 1);
                    P(g, flame, gx, gy, s, 2, -5, 2, 3);
                }
            else if (a == CatPet.Accessory.Pumpkin)
                using (var o = new SolidBrush(Color.FromArgb(242, 140, 56))) using (var st = new SolidBrush(Color.FromArgb(46, 139, 87)))
                {
                    P(g, o, gx, gy, s, 0, -5, 7, 5); P(g, st, gx, gy, s, 3, -6, 1, 1);
                }
        }

        public static void Bowl(Graphics g, int gx, int gy, int s, bool full)
        {
            using (var bowl = new SolidBrush(Color.FromArgb(91, 108, 255))) using (var rim = new SolidBrush(Color.FromArgb(160, 172, 255))) using (var food = new SolidBrush(Color.FromArgb(150, 92, 50)))
            {
                if (full) P(g, food, gx, gy, s, 1, -4, 7, 1);
                P(g, rim, gx, gy, s, 0, -3, 9, 1); P(g, bowl, gx, gy, s, 0, -2, 9, 1); P(g, bowl, gx, gy, s, 1, -1, 7, 1);
            }
        }

        public static void Yarn(Graphics g, int cx, int cy, int r, double spin)
        {
            using (var b = new SolidBrush(Color.FromArgb(255, 107, 154))) using (var line = new Pen(Color.FromArgb(200, 70, 110), Math.Max(1, r / 5)))
            {
                g.FillEllipse(b, cx - r, cy - r, 2 * r, 2 * r);
                for (int i = 0; i < 3; i++)
                {
                    double a = spin + i * Math.PI / 3;
                    g.DrawArc(line, cx - r * 0.8f, cy - r * 0.8f, r * 1.6f, r * 1.6f, (float)(a * 57.3), 140);
                }
                g.DrawLine(line, cx + r * 0.7f, cy + r * 0.7f, cx + r * 1.6f, cy + r * 1.3f);
            }
        }

        /// Pip, the original grey mouse (12x8 logical px). frame 0/1 = running legs.
        public static void Mouse(Graphics g, int ox, int oy, int s, bool left, int frame)
        {
            using (var fur = new SolidBrush(Color.FromArgb(156, 150, 166))) using (var pink = new SolidBrush(Color.FromArgb(255, 143, 171))) using (var ink = new SolidBrush(Color.FromArgb(42, 31, 38)))
            {
                int X(int x, int w = 1) => left ? 12 - x - w : x;
                P(g, fur, ox, oy, s, X(2, 7), 3, 7, 3); P(g, fur, ox, oy, s, X(7, 3), 2, 3, 3); P(g, fur, ox, oy, s, X(9, 2), 4, 2, 1);
                P(g, pink, ox, oy, s, X(7, 2), 0, 2, 2);
                P(g, ink, ox, oy, s, X(9), 3); P(g, pink, ox, oy, s, X(11), 4);
                P(g, pink, ox, oy, s, X(0, 2), 5, 2, 1);
                P(g, ink, ox, oy, s, X(frame == 0 ? 3 : 4), 6); P(g, ink, ox, oy, s, X(frame == 0 ? 7 : 6), 6);
            }
        }
    }
}
