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

    /// Offline occasion calendar. Moving festivals (Diwali, Holi) are listed per year; newer years
    /// arrive with app updates. Dates checked 24 Dec 2026 (Diwali: Lakshmi Puja, New Delhi calendar;
    /// Holi: India gazetted holiday).
    static class Occasions
    {
        static readonly Dictionary<int, DateTime> Diwali = new Dictionary<int, DateTime>
        {
            { 2026, new DateTime(2026, 11, 8) }, { 2027, new DateTime(2027, 10, 29) }, { 2028, new DateTime(2028, 10, 17) },
            { 2029, new DateTime(2029, 11, 5) }, { 2030, new DateTime(2030, 10, 26) }, { 2031, new DateTime(2031, 11, 14) },
        };
        static readonly Dictionary<int, DateTime> Holi = new Dictionary<int, DateTime>
        {
            { 2027, new DateTime(2027, 3, 22) }, { 2028, new DateTime(2028, 3, 11) }, { 2029, new DateTime(2029, 3, 1) },
            { 2030, new DateTime(2030, 3, 20) }, { 2031, new DateTime(2031, 3, 9) },
        };
        static bool Near(Dictionary<int, DateTime> table, DateTime d, int before, int after) =>
            table.TryGetValue(d.Year, out var day) && d.Date >= day.AddDays(-before) && d.Date <= day.AddDays(after);
        static bool Between(DateTime d, int m0, int d0, int m1, int d1)
        {
            int v = d.Month * 100 + d.Day; return v >= m0 * 100 + d0 && v <= m1 * 100 + d1;
        }

        public static readonly Occasion[] All =
        {
            new Occasion { Id = "newyear", Name = "New Year", Acc = Accessory.PartyHat, WallLight = "@catos/wallpaper-newyear", WallDark = "@catos/wallpaper-newyear",
                           Active = d => Between(d, 12, 31, 12, 31) || Between(d, 1, 1, 1, 2) },
            new Occasion { Id = "christmas", Name = "Christmas", Acc = Accessory.SantaHat, WallLight = "@catos/wallpaper-christmas-day", WallDark = "@catos/wallpaper-christmas-night",
                           Active = d => Between(d, 12, 18, 12, 30) },
            new Occasion { Id = "diwali", Name = "Diwali", Acc = Accessory.Diya, WallLight = "@catos/wallpaper-diwali", WallDark = "@catos/wallpaper-diwali",
                           Active = d => Near(Diwali, d, 2, 2) },
            new Occasion { Id = "holi", Name = "Holi", Acc = Accessory.ColourSplash, WallLight = "@catos/wallpaper-holi", WallDark = "@catos/wallpaper-holi",
                           Active = d => Near(Holi, d, 1, 0) },
            new Occasion { Id = "valentine", Name = "Valentine's Day", Acc = Accessory.Heart, WallLight = "@catos/wallpaper-sunset", WallDark = "@catos/wallpaper-sunset",
                           Active = d => Between(d, 2, 14, 2, 14) },
            new Occasion { Id = "catday", Name = "International Cat Day", Acc = Accessory.Crown, WallLight = "@catos/wallpaper-catday", WallDark = "@catos/wallpaper-catday",
                           Active = d => Between(d, 8, 8, 8, 8) },
            new Occasion { Id = "halloween", Name = "Halloween", Acc = Accessory.Pumpkin, WallLight = "@catos/wallpaper-night", WallDark = "@catos/wallpaper-night",
                           Active = d => Between(d, 10, 31, 10, 31) },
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
