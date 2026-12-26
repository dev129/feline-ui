using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Imaging;
using System.IO;
using System.Linq;
using System.Text;

namespace CatPet
{
    /// Feline Studio data, without any window, so the self-test can check it headless.
    static class StudioData
    {
        /// wallpapers the Studio offers as light/dark base (same list as the shell's BASE_WALLPAPERS)
        public static readonly string[] BaseWallpapers =
        {
            "@catos/wallpaper-day", "@catos/wallpaper-night", "@catos/wallpaper-rainy", "@catos/wallpaper-sunset",
            "@catos/wallpaper-christmas-day", "@catos/wallpaper-christmas-night",
        };
        public static readonly string[] Sounds = { "meow", "mew", "mrrp", "meow-hungry", "purr", "chirp" };

        /// the installed static/wallpapers folder (next to the cat: ..\static\wallpapers), or the repo one when developing
        public static string WallpaperDir()
        {
            string exe = AppDomain.CurrentDomain.BaseDirectory;
            foreach (var rel in new[] { @"..\static\wallpapers", @"..\..\src\static\wallpapers", @"..\..\..\..\..\src\static\wallpapers" })
            {
                var d = Path.GetFullPath(Path.Combine(exe, rel.Replace('\\', Path.DirectorySeparatorChar)));
                if (Directory.Exists(d)) return d;
            }
            return null;
        }

        static string Folder(string id) => "cat-" + id.Substring("@catos/wallpaper-".Length);

        public static string Esc(string v)
        {
            var sb = new StringBuilder();
            foreach (char c in v ?? "")
            {
                switch (c)
                {
                    case '"': sb.Append("\\\""); break;
                    case '\\': sb.Append("\\\\"); break;
                    case '\n': sb.Append("\\n"); break;
                    case '\r': break;
                    case '\t': sb.Append("\\t"); break;
                    case '<': sb.Append("\\u003c"); break;
                    default: if (c < 32) sb.Append("\\u" + ((int)c).ToString("x4")); else sb.Append(c); break;
                }
            }
            return sb.ToString();
        }
        static string Q(string v) => "\"" + Esc(v) + "\"";

        static string DisplayName(string metadata, string fallback)
        {
            foreach (var l in metadata.Split('\n'))
            {
                var t = l.Trim();
                if (t.StartsWith("displayName:")) return t.Substring(12).Trim().Trim('"').Replace("Feline UI: ", "");
            }
            return fallback;
        }

        static string Png(Bitmap b)
        {
            using (var ms = new MemoryStream()) { b.Save(ms, ImageFormat.Png); return "data:image/png;base64," + Convert.ToBase64String(ms.ToArray()); }
        }

        /// The JSON the Studio page starts from: current settings (as ini text), wallpapers with their real HTML/CSS,
        /// breeds with a sitting sprite, sound names.
        public static string InitJson(Settings s, string wallDir)
        {
            var sb = new StringBuilder("{\"type\":\"init\",");
            sb.Append("\"ini\":").Append(Q(s.ToIni())).Append(',');
            sb.Append("\"wallpapers\":[");
            bool first = true;
            var ids = BaseWallpapers.Concat(new[] { "-nosnow", "-moresnow" }.SelectMany(x => new[] { "@catos/wallpaper-christmas-day" + x, "@catos/wallpaper-christmas-night" + x }))
                                     .Concat(new[] { "@catos/wallpaper-newyear-day", "@catos/wallpaper-newyear-night" });
            foreach (var id in ids)
            {
                string dir = wallDir == null ? null : Path.Combine(wallDir, Folder(id));
                if (dir == null || !File.Exists(Path.Combine(dir, "bg.html"))) continue;
                string meta = File.Exists(Path.Combine(dir, "metadata.yml")) ? File.ReadAllText(Path.Combine(dir, "metadata.yml")) : "";
                if (!first) sb.Append(','); first = false;
                sb.Append("{\"id\":").Append(Q(id)).Append(",\"name\":").Append(Q(DisplayName(meta, id)))
                  .Append(",\"html\":").Append(Q(File.ReadAllText(Path.Combine(dir, "bg.html"))))
                  .Append(",\"css\":").Append(Q(File.Exists(Path.Combine(dir, "styles.css")) ? File.ReadAllText(Path.Combine(dir, "styles.css")) : ""))
                  .Append(",\"thumb\":").Append(Q(File.Exists(Path.Combine(dir, "thumb.jpg")) ? "data:image/jpeg;base64," + Convert.ToBase64String(File.ReadAllBytes(Path.Combine(dir, "thumb.jpg"))) : ""))
                  .Append(",\"base\":").Append(BaseWallpapers.Contains(id) ? "true" : "false").Append('}');
            }
            sb.Append("],\"breeds\":[");
            first = true;
            foreach (var b in Sprites.Breeds)
            {
                if (!first) sb.Append(','); first = false;
                sb.Append("{\"name\":").Append(Q(b.Name)).Append(",\"img\":").Append(Q(Png(Sprites.Get(b.Name, 3)[0, (int)Fr.Sit]))).Append('}');
            }
            sb.Append("],\"sounds\":[").Append(string.Join(",", Sounds.Select(Q))).Append("]}");
            return sb.ToString();
        }

        /// Copies the user's own photo/video into %APPDATA%\FelineUI\my-wallpaper (the shell imports it from there).
        public static string CopyOwnWallpaper(string src)
        {
            string ext = Path.GetExtension(src).ToLowerInvariant();
            string[] ok = { ".jpg", ".jpeg", ".png", ".webp", ".bmp", ".gif", ".mp4", ".webm", ".mov", ".mkv" };
            if (!ok.Contains(ext)) throw new InvalidOperationException("Pick a photo (jpg, png, webp, bmp, gif) or a video (mp4, webm, mov, mkv).");
            if (new FileInfo(src).Length > 400L * 1024 * 1024) throw new InvalidOperationException("That file is bigger than 400 MB.");
            string dir = Path.Combine(Settings.Folder, "my-wallpaper");
            Directory.CreateDirectory(dir);
            string dst = Path.Combine(dir, "my-wallpaper-" + DateTime.Now.ToString("yyyyMMdd-HHmmss") + ext);
            File.Copy(src, dst, false);
            return dst;
        }

        /// Copies every public setting from `from` into `to` (used by Apply and Undo all).
        public static void CopyInto(Settings to, Settings from)
        {
            foreach (var f in typeof(Settings).GetFields()) if (!f.IsStatic) f.SetValue(to, f.GetValue(from));
        }
    }
}
