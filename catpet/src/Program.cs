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
            using (var mutex = new Mutex(true, @"Local\FelineUI.Cat", out bool first))
            {
                if (!first) return 0;   // one buddy at a time
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                Application.Run(new PetManager());
            }
            return 0;
        }
    }
}
