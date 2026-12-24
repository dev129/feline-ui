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
            if (args.Length > 1 && args[0] == "--studio-smoke") return StudioSmoke(args[1]);   // CI: opens Feline Studio for real, saves a screenshot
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
    }
}
