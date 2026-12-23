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
            using (var mutex = new Mutex(true, @"Local\CatOS.CatPet", out bool first))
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
