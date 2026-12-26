using System;
using System.Threading;
using System.Windows.Forms;

namespace CatPet
{
    static class Program
    {
        [STAThread]
        static int Main(string[] args)
        {
            if (args.Length > 0 && args[0] == "--selftest") return SelfTest.Run();
            if (args.Length > 1 && args[0] == "--preview") return Preview.Run(args[1]);
            if (args.Length > 1 && args[0] == "--studio-json") { System.IO.File.WriteAllText(args[1], StudioData.InitJson(new Settings(), StudioData.WallpaperDir())); return 0; }   // for the Studio preview render
            if (args.Length > 1 && args[0] == "--studio-smoke") return StudioSmoke(args[1]);
            if (args.Length > 1 && args[0] == "--chase-demo") return ChaseDemo(args[1]);   // CI: real windows, Pip chase + send away, saves frames   // CI: opens Feline Studio for real, saves a screenshot
            if (args.Length > 1 && args[0] == "--helper")   // a window for the native cat (feline-cat.exe)
            {
                using (var hm = new Mutex(true, @"Local\FelineUI.CatHelper." + args[1], out bool firstHelper))
                {
                    if (!firstHelper) return 0;   // that window is already open
                    Application.EnableVisualStyles();
                    Application.SetCompatibleTextRenderingDefault(false);
                    var hmgr = new PetManager(true);
                    hmgr.RunHelper(args[1], args.Length > 2 ? args[2] : null);
                    Application.Run(hmgr);
                }
                return 0;
            }
            using (var mutex = new Mutex(true, @"Local\FelineUI.Cat", out bool first))
            {
                if (!first) return 0;   // one buddy at a time
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                Application.Run(new PetManager());
            }
            return 0;
        }

        /// Opens Feline Studio with the real WebView2, waits until the page has drawn, saves a screenshot.
        static int StudioSmoke(string png)
        {
            Application.EnableVisualStyles();
            Settings.Folder = System.IO.Path.Combine(System.IO.Path.GetTempPath(), "feline-studio-smoke");
            int code = 1;
            var mgr = new PetManager();
            var studio = new StudioForm(mgr);
            var timeout = new System.Windows.Forms.Timer { Interval = 30000 };
            timeout.Tick += (s, e) => { Console.WriteLine("STUDIO SMOKE: page never drew"); Application.Exit(); };
            studio.Rendered += () =>
            {
                var t = new System.Windows.Forms.Timer { Interval = 2500 };
                t.Tick += (s, e) =>
                {
                    t.Stop();
                    var r = studio.RectangleToScreen(studio.ClientRectangle);
                    using (var bmp = new System.Drawing.Bitmap(r.Width, r.Height))
                    {
                        using (var g = System.Drawing.Graphics.FromImage(bmp)) g.CopyFromScreen(r.Location, System.Drawing.Point.Empty, r.Size);
                        bmp.Save(png, System.Drawing.Imaging.ImageFormat.Png);
                    }
                    Console.WriteLine("STUDIO SMOKE OK: " + studio.RenderedInfo);
                    code = 0;
                    Application.Exit();
                };
                t.Start();
            };
            timeout.Start();
            studio.TopMost = true;
            studio.Show();
            Application.Run(mgr);
            return code;
        }

        /// Runs the real cat and Pip windows: a normal chase, then "send the cat away". Saves screen frames of the bottom strip.
        static int ChaseDemo(string dir)
        {
            Application.EnableVisualStyles();
            System.IO.Directory.CreateDirectory(dir);
            Settings.Folder = System.IO.Path.Combine(System.IO.Path.GetTempPath(), "feline-chase-demo");
            if (System.IO.Directory.Exists(Settings.Folder)) System.IO.Directory.Delete(Settings.Folder, true);
            var mgr = new PetManager();
            mgr.Settings.Sound = false;
            mgr.Settings.NapSeconds = 3600;   // a CI runner has had no keyboard/mouse input for minutes: don't let the cat take an idle nap mid-demo
            var seen = new System.Collections.Generic.List<string>();
            int code = 1, ms = 0, shot = 0, phase = 0, phaseAt = 0;
            var wa = System.Windows.Forms.Screen.PrimaryScreen.Bounds;
            int stripH = 160;
            bool shots = Environment.GetEnvironmentVariable("FELINE_DEMO_NOSHOTS") == null;   // perf probe: no screen grabs on the UI thread
            var t = new System.Windows.Forms.Timer { Interval = 100 };
            t.Tick += (s, e) =>
            {
                ms += 100;
                var cat = mgr.CatList.Count > 0 ? mgr.CatList[0] : null;
                string st = cat == null ? "none" : cat.State.ToString();
                if (seen.Count == 0 || seen[seen.Count - 1] != st) { seen.Add(st); Console.WriteLine($"{ms / 1000.0,6:0.0}s cat={st} pip={(mgr.PipOut ? "on" : "off")}"); }
                if (shots && ms % 300 == 0 && shot < 220)
                {
                    using (var bmp = new System.Drawing.Bitmap(wa.Width, stripH))
                    {
                        using (var g = System.Drawing.Graphics.FromImage(bmp)) g.CopyFromScreen(new System.Drawing.Point(wa.Left, wa.Bottom - stripH - (wa.Height - System.Windows.Forms.Screen.PrimaryScreen.WorkingArea.Height)), System.Drawing.Point.Empty, bmp.Size);
                        bmp.Save(System.IO.Path.Combine(dir, $"f{shot++:000}-{phase}.png"), System.Drawing.Imaging.ImageFormat.Png);
                    }
                }
                if (phase == 0 && ms >= 2500) { mgr.StartChase(); phase = 1; phaseAt = ms; Console.WriteLine("-> Pip roams"); }
                else if (phase == 1 && cat != null && cat.State == CatState.Sit && seen.Contains("Return") && ms - phaseAt > 3000) { mgr.SendAway(cat); phase = 2; phaseAt = ms; Console.WriteLine("-> send the cat away"); }
                else if (phase == 2 && mgr.CatList.Count == 0) { phase = 3; phaseAt = ms; }
                else if (phase == 3 && ms - phaseAt > 1500) { code = 0; Finish(); }
                if (ms > 75000) { Console.WriteLine("CHASE DEMO: timed out"); Finish(); }
                void Finish()
                {
                    t.Stop();
                    bool ok = code == 0 && seen.Contains("Hunt") && seen.Contains("Away") && seen.Contains("Return");
                    Console.WriteLine(ok ? $"CHASE DEMO OK: {string.Join(" > ", seen)}" : $"CHASE DEMO FAILED: {string.Join(" > ", seen)}");
                    code = ok ? 0 : 1;
                    Application.Exit();
                }
            };
            t.Start();
            Application.Run(mgr);
            return code;
        }
    }
}
