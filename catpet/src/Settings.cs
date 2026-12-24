using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Text;

namespace CatPet
{
    /// Plain key=value file in %APPDATA%\FelineUI\catpet.ini. Never stores key presses or photos.
    class Settings
    {
        public List<string> Cats = new List<string> { "Orange Tabby" };
        public int Scale = 3;
        public bool Sound = true, Chase = true, Typing = true, Privacy = true, Alerts = true, Dnd = false;
        public int NapSeconds = 120;
        public int[] Custom;          // 6 RGB colours derived from the user's photo, or null
        public string CustomPattern = "Tabby";

        // v3 (Feline UI v2)
        public string Corner = "right";            // right | left | free
        public bool Needs = true;                  // asks for food / play
        public int HungerMinutes = 120, PlayMinutes = 180;
        public bool MouseChase = true;             // Pip the mouse runs by now and then
        public int ChaseMinutes = 30;
        public bool Occasions = true;              // Christmas hat, Diwali lamp, ...
        public bool AutoUpdate = true;
        public int Glass = 60;                     // 0..100 shell translucency
        public bool RealBlur = false;              // DWM blur behind shell panels (experimental)
        public string Look = "auto";               // auto | light | dark (shell wallpaper variant)
        public double ActiveSinceMeal, ActiveSincePlay;
        public int BestLaser, BestMice, BestYarn;
        // Feline Studio
        public string WallLight = "@catos/wallpaper-day", WallDark = "@catos/wallpaper-night";   // or "own"
        public string Snow = "light";              // off | light | more (Christmas wallpapers)
        public bool Magnify = true;                // dock icons grow under the pointer
        public string OwnWallpaper = "";           // copy of the user's photo/video in %APPDATA%\FelineUI\my-wallpaper
        public string Lite = "auto";               // auto | on | off  (Lite mode: still wallpaper, no blur; auto = on with 8 GB RAM or less)

        public static string Folder { get; set; } = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "FelineUI");
        static string OldFolder => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "CatOS");
        static string FilePath => Path.Combine(Folder, "catpet.ini");
        public static string BridgePath => Path.Combine(Folder, "feline.json");

        public static Settings Load()
        {
            string path = FilePath;
            if (!File.Exists(path) && File.Exists(Path.Combine(OldFolder, "catpet.ini"))) path = Path.Combine(OldFolder, "catpet.ini");   // v1 -> v2
            try { return File.Exists(path) ? FromIni(File.ReadAllText(path)) : new Settings(); } catch { return new Settings(); }
        }

        static bool IsWall(string v) => v == "own" || v.StartsWith("@catos/wallpaper-");

        public static Settings FromIni(string ini)
        {
            var s = new Settings();
            try
            {
                foreach (var raw in ini.Split(new[] { "\r\n", "\n" }, StringSplitOptions.None))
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
                        case "corner": s.Corner = v == "left" || v == "free" ? v : "right"; break;
                        case "needs": s.Needs = v == "1"; break;
                        case "hunger": s.HungerMinutes = Clamp(Int(v, 120), 15, 600); break;
                        case "play": s.PlayMinutes = Clamp(Int(v, 180), 15, 600); break;
                        case "mousechase": s.MouseChase = v == "1"; break;
                        case "chaseevery": s.ChaseMinutes = Clamp(Int(v, 30), 5, 240); break;
                        case "occasions": s.Occasions = v == "1"; break;
                        case "autoupdate": s.AutoUpdate = v == "1"; break;
                        case "glass": s.Glass = Clamp(Int(v, 60), 0, 100); break;
                        case "realblur": s.RealBlur = v == "1"; break;
                        case "look": s.Look = v == "light" || v == "dark" ? v : "auto"; break;
                        case "sincemeal": s.ActiveSinceMeal = Dbl(v); break;
                        case "sinceplay": s.ActiveSincePlay = Dbl(v); break;
                        case "bestlaser": s.BestLaser = Int(v, 0); break;
                        case "bestmice": s.BestMice = Int(v, 0); break;
                        case "bestyarn": s.BestYarn = Int(v, 0); break;
                        case "walllight": if (IsWall(v)) s.WallLight = v; break;
                        case "walldark": if (IsWall(v)) s.WallDark = v; break;
                        case "snow": s.Snow = v == "off" || v == "more" ? v : "light"; break;
                        case "magnify": s.Magnify = v == "1"; break;
                        case "ownwallpaper": s.OwnWallpaper = v; break;
                        case "lite": s.Lite = v == "on" || v == "off" ? v : "auto"; break;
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
                File.WriteAllText(FilePath, ToIni());
            }
            catch { }
        }

        public Settings Clone() => FromIni(ToIni());

        public string ToIni()
        {
            {
                var sb = new StringBuilder();
                sb.AppendLine("cats=" + string.Join("|", Cats));
                sb.AppendLine("scale=" + Scale);
                sb.AppendLine("sound=" + B(Sound)); sb.AppendLine("chase=" + B(Chase));
                sb.AppendLine("typing=" + B(Typing)); sb.AppendLine("privacy=" + B(Privacy));
                sb.AppendLine("alerts=" + B(Alerts)); sb.AppendLine("dnd=" + B(Dnd));
                sb.AppendLine("nap=" + NapSeconds);
                sb.AppendLine("custompattern=" + CustomPattern);
                if (Custom != null) sb.AppendLine("custom=" + string.Join(",", Array.ConvertAll(Custom, c => c.ToString("X8"))));
                sb.AppendLine("corner=" + Corner); sb.AppendLine("needs=" + B(Needs));
                sb.AppendLine("hunger=" + HungerMinutes); sb.AppendLine("play=" + PlayMinutes);
                sb.AppendLine("mousechase=" + B(MouseChase)); sb.AppendLine("chaseevery=" + ChaseMinutes);
                sb.AppendLine("occasions=" + B(Occasions)); sb.AppendLine("autoupdate=" + B(AutoUpdate));
                sb.AppendLine("glass=" + Glass); sb.AppendLine("realblur=" + B(RealBlur)); sb.AppendLine("look=" + Look);
                sb.AppendLine("sincemeal=" + ActiveSinceMeal.ToString("0.##", CultureInfo.InvariantCulture));
                sb.AppendLine("sinceplay=" + ActiveSincePlay.ToString("0.##", CultureInfo.InvariantCulture));
                sb.AppendLine("bestlaser=" + BestLaser); sb.AppendLine("bestmice=" + BestMice); sb.AppendLine("bestyarn=" + BestYarn);
                sb.AppendLine("walllight=" + WallLight); sb.AppendLine("walldark=" + WallDark);
                sb.AppendLine("snow=" + Snow); sb.AppendLine("magnify=" + B(Magnify));
                sb.AppendLine("ownwallpaper=" + OwnWallpaper);
                sb.AppendLine("lite=" + Lite);
                return sb.ToString();
            }
        }

        static string Esc(string v) => (v ?? "").Replace("\\", "\\\\").Replace("\"", "\\\"");

        /// Settings the Feline UI shell reads (glass, blur, wallpaper look, occasions, updates).
        public string BridgeJson(Occasion today)
        {
            bool occ = Occasions && today != null;
            return "{\n" +
                   $"  \"glass\": {Glass},\n" +
                   $"  \"realBlur\": {(RealBlur ? "true" : "false")},\n" +
                   $"  \"look\": \"{Look}\",\n" +
                   $"  \"occasions\": {(Occasions ? "true" : "false")},\n" +
                   $"  \"occasion\": \"{(occ ? today.Id : "")}\",\n" +
                   $"  \"wallpaperLight\": \"{(occ ? today.WallLight : "@catos/wallpaper-day")}\",\n" +
                   $"  \"wallpaperDark\": \"{(occ ? today.WallDark : "@catos/wallpaper-night")}\",\n" +
                   $"  \"autoUpdate\": {(AutoUpdate ? "true" : "false")},\n" +
                   $"  \"baseLight\": \"{Esc(WallLight)}\",\n" +
                   $"  \"baseDark\": \"{Esc(WallDark)}\",\n" +
                   $"  \"snow\": \"{Snow}\",\n" +
                   $"  \"magnify\": {(Magnify ? "true" : "false")},\n" +
                   $"  \"lite\": \"{Lite}\",\n" +
                   $"  \"ownWallpaper\": \"{Esc(OwnWallpaper)}\"\n" +
                   "}\n";
        }

        public void WriteBridge(Occasion today)
        {
            try
            {
                Directory.CreateDirectory(Folder);
                string json = BridgeJson(today);
                if (File.Exists(BridgePath) && File.ReadAllText(BridgePath) == json) return;
                File.WriteAllText(BridgePath + ".tmp", json);
                if (File.Exists(BridgePath)) File.Delete(BridgePath);
                File.Move(BridgePath + ".tmp", BridgePath);
            }
            catch { }
        }

        static string B(bool b) => b ? "1" : "0";
        static int Int(string v, int d) => int.TryParse(v, out int r) ? r : d;
        static double Dbl(string v) => double.TryParse(v, NumberStyles.Float, CultureInfo.InvariantCulture, out double r) ? Math.Max(0, r) : 0;
        static int Clamp(int v, int lo, int hi) => Math.Max(lo, Math.Min(hi, v));
    }
}
