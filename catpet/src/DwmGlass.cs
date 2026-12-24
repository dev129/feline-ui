using System;
using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace CatPet
{
    /// Windows 11 Mica / dark title bar for our own windows. Silently does nothing on Windows 10.
    static class DwmGlass
    {
        [DllImport("dwmapi.dll")] static extern int DwmSetWindowAttribute(IntPtr hwnd, int attr, ref int value, int size);
        const int DWMWA_USE_IMMERSIVE_DARK_MODE = 20, DWMWA_SYSTEMBACKDROP_TYPE = 38, DWMWA_WINDOW_CORNER_PREFERENCE = 33;

        public static bool IsWin11 => Environment.OSVersion.Version.Build >= 22000;

        public static void Apply(Form f, bool dark)
        {
            void Go()
            {
                try
                {
                    int d = dark ? 1 : 0; DwmSetWindowAttribute(f.Handle, DWMWA_USE_IMMERSIVE_DARK_MODE, ref d, 4);
                    int round = 2; DwmSetWindowAttribute(f.Handle, DWMWA_WINDOW_CORNER_PREFERENCE, ref round, 4);
                    int mica = 2; DwmSetWindowAttribute(f.Handle, DWMWA_SYSTEMBACKDROP_TYPE, ref mica, 4);
                }
                catch { }
            }
            if (f.IsHandleCreated) Go(); else f.HandleCreated += (s, e) => Go();
        }
    }
}
