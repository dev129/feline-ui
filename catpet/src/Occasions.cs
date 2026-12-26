using System;
using System.Collections.Generic;

namespace CatPet
{
    enum Accessory { None, SantaHat, PartyHat, Diya, ColourSplash, Heart, Crown, Pumpkin }

    class Occasion
    {
        public string Id, Name, WallLight, WallDark; public Accessory Acc;
        public Func<DateTime, bool> Active;
    }

    /// Offline occasion calendar: Christmas (18 to 25 Dec) and New Year (26 Dec to 5 Jan), by the
    /// owner's choice. Same dates as the shell (src/background/utils/feline.rs, occasion_wallpapers)
    /// and the native cat (cat/src/logic.rs, occasion_on).
    static class Occasions
    {
        static bool Between(DateTime d, int m0, int d0, int m1, int d1)
        {
            int v = d.Month * 100 + d.Day; return v >= m0 * 100 + d0 && v <= m1 * 100 + d1;
        }

        public static readonly Occasion[] All =
        {
            new Occasion { Id = "christmas", Name = "Christmas", Acc = Accessory.SantaHat, WallLight = "@catos/wallpaper-christmas-day", WallDark = "@catos/wallpaper-christmas-night",
                           Active = d => Between(d, 12, 18, 12, 25) },
            new Occasion { Id = "newyear", Name = "New Year", Acc = Accessory.PartyHat, WallLight = "@catos/wallpaper-newyear-day", WallDark = "@catos/wallpaper-newyear-night",
                           Active = d => Between(d, 12, 26, 12, 31) || Between(d, 1, 1, 1, 5) },
        };

        public static Occasion On(DateTime d)
        {
            foreach (var o in All) if (o.Active(d)) return o;
            return null;
        }

        /// Next start date of each occasion from `from` (for the settings dialog).
        public static List<(Occasion o, DateTime when)> Upcoming(DateTime from, int days = 400)
        {
            var res = new List<(Occasion, DateTime)>();
            var seen = new HashSet<string>();
            bool wasActive = false; string last = null;
            for (int i = 0; i < days; i++)
            {
                var d = from.Date.AddDays(i);
                var o = On(d);
                bool starts = o != null && (o.Id != last || !wasActive);
                if (starts && !seen.Contains(o.Id) && i > 0) { seen.Add(o.Id); res.Add((o, d)); }
                if (i == 0 && o != null) seen.Add(o.Id);
                wasActive = o != null; last = o?.Id;
            }
            return res;
        }
    }
}
