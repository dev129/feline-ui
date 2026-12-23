using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Text;

namespace CatPet
{
    /// Plain key=value file in %APPDATA%\CatOS\catpet.ini. Never stores key presses or photos.
    class Settings
    {
        public List<string> Cats = new List<string> { "Orange Tabby" };
        public int Scale = 3;
        public bool Sound = true, Chase = true, Typing = true, Privacy = true, Alerts = true, Dnd = false;
        public int NapSeconds = 120;
        public int[] Custom;          // 6 RGB colours derived from the user's photo, or null
        public string CustomPattern = "Tabby";

        public static string Folder => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "CatOS");
        static string FilePath => Path.Combine(Folder, "catpet.ini");

        public static Settings Load()
        {
            var s = new Settings();
            try
            {
                if (!File.Exists(FilePath)) return s;
                foreach (var raw in File.ReadAllLines(FilePath))
                {
                    int i = raw.IndexOf('='); if (i <= 0) continue;
                    string k = raw.Substring(0, i).Trim(), v = raw.Substring(i + 1).Trim();
                    switch (k)
                    {
                        case "cats": s.Cats = new List<string>(v.Split(new[] { '|' }, StringSplitOptions.RemoveEmptyEntries)); break;
                        case "scale": s.Scale = Clamp(Int(v, 3), 1, 6); break;
                        case "sound": s.Sound = v == "1"; break;
                        case "chase": s.Chase = v == "1"; break;
                        case "typing": s.Typing = v == "1"; break;
                        case "privacy": s.Privacy = v == "1"; break;
                        case "alerts": s.Alerts = v == "1"; break;
                        case "dnd": s.Dnd = v == "1"; break;
                        case "nap": s.NapSeconds = Clamp(Int(v, 120), 30, 3600); break;
                        case "custompattern": s.CustomPattern = v; break;
                        case "custom":
                            var parts = v.Split(',');
                            if (parts.Length == 6) { s.Custom = new int[6]; for (int j = 0; j < 6; j++) s.Custom[j] = int.Parse(parts[j], NumberStyles.HexNumber); }
                            break;
                    }
                }
                if (s.Cats.Count == 0) s.Cats.Add("Orange Tabby");
            }
            catch { /* corrupt file: defaults */ }
            return s;
        }

        public void Save()
        {
            try
            {
                Directory.CreateDirectory(Folder);
                var sb = new StringBuilder();
                sb.AppendLine("cats=" + string.Join("|", Cats));
                sb.AppendLine("scale=" + Scale);
                sb.AppendLine("sound=" + B(Sound)); sb.AppendLine("chase=" + B(Chase));
                sb.AppendLine("typing=" + B(Typing)); sb.AppendLine("privacy=" + B(Privacy));
                sb.AppendLine("alerts=" + B(Alerts)); sb.AppendLine("dnd=" + B(Dnd));
                sb.AppendLine("nap=" + NapSeconds);
                sb.AppendLine("custompattern=" + CustomPattern);
                if (Custom != null) sb.AppendLine("custom=" + string.Join(",", Array.ConvertAll(Custom, c => c.ToString("X8"))));
                File.WriteAllText(FilePath, sb.ToString());
            }
            catch { }
        }

        static string B(bool b) => b ? "1" : "0";
        static int Int(string v, int d) => int.TryParse(v, out int r) ? r : d;
        static int Clamp(int v, int lo, int hi) => Math.Max(lo, Math.Min(hi, v));
    }
}
