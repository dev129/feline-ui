using System;
using System.Diagnostics;
using System.Drawing;
using System.Runtime.InteropServices;
using System.Text;
using System.Windows.Automation;
using System.Windows.Forms;

namespace CatPet
{
    static class Native
    {
        [StructLayout(LayoutKind.Sequential)] public struct LASTINPUTINFO { public uint cbSize; public uint dwTime; }
        [DllImport("user32.dll")] public static extern bool GetLastInputInfo(ref LASTINPUTINFO plii);
        [DllImport("user32.dll")] public static extern short GetAsyncKeyState(int vKey);
        [DllImport("user32.dll")] public static extern bool RegisterShellHookWindow(IntPtr hWnd);
        [DllImport("user32.dll")] public static extern bool DeregisterShellHookWindow(IntPtr hWnd);
        [DllImport("user32.dll", CharSet = CharSet.Unicode)] public static extern uint RegisterWindowMessage(string s);
        [DllImport("user32.dll", CharSet = CharSet.Unicode)] public static extern int GetWindowText(IntPtr h, StringBuilder sb, int max);
        [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
        [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
        [DllImport("shell32.dll")] public static extern int SHQueryUserNotificationState(out int state);
        [StructLayout(LayoutKind.Sequential)] public struct RECT { public int Left, Top, Right, Bottom; }
    }

    /// Typing vs idle WITHOUT a keyboard hook: Windows only tells us *that* input happened
    /// (GetLastInputInfo). If input happened while the mouse didn't move or click, it was the keyboard.
    /// No key value is ever read, stored or sent.
    class ActivityWatcher
    {
        uint lastInput; Point lastCursor; int lastKeyLike = int.MinValue / 2;
        public bool Typing { get; private set; }
        public double IdleSeconds { get; private set; }

        public void Poll()
        {
            var lii = new Native.LASTINPUTINFO { cbSize = (uint)Marshal.SizeOf(typeof(Native.LASTINPUTINFO)) };
            if (!Native.GetLastInputInfo(ref lii)) return;
            int now = Environment.TickCount;
            var cur = Cursor.Position;
            bool mouseButtons = Native.GetAsyncKeyState(0x01) < 0 || Native.GetAsyncKeyState(0x02) < 0 || Native.GetAsyncKeyState(0x04) < 0;
            if (lii.dwTime != lastInput && cur == lastCursor && !mouseButtons) lastKeyLike = now;
            lastInput = lii.dwTime; lastCursor = cur;
            Typing = unchecked(now - lastKeyLike) < 1200;
            IdleSeconds = unchecked((uint)now - lii.dwTime) / 1000.0;
        }
    }

    /// Reads only the IsPassword flag of the focused UI element (never its value or name).
    class PasswordWatcher : IDisposable
    {
        volatile bool isPassword;
        readonly int ownPid = Process.GetCurrentProcess().Id;
        readonly AutomationFocusChangedEventHandler handler;
        public bool IsPassword => isPassword;

        public PasswordWatcher()
        {
            handler = (sender, e) =>
            {
                try
                {
                    var el = sender as AutomationElement;
                    if (el == null) { isPassword = false; return; }
                    if (el.Current.ProcessId == ownPid) return;
                    isPassword = el.Current.IsPassword;
                }
                catch { isPassword = false; }
            };
            try { Automation.AddAutomationFocusChangedEventHandler(handler); } catch { }
        }
        public void Dispose() { try { Automation.RemoveAutomationFocusChangedEventHandler(handler); } catch { } }
    }

    /// Approval alerts: any app flashing its taskbar button (shell hook HSHELL_FLASH) and UAC (consent.exe).
    class AlertWatcher : NativeWindow, IDisposable
    {
        const int HSHELL_FLASH = 0x8006;
        readonly uint shellMsg;
        // UAC shows on the secure desktop: one Windows event per desktop switch, no polling
        delegate void WinEventProc(IntPtr hook, uint ev, IntPtr hwnd, int idObject, int idChild, uint thread, uint time);
        [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr SetWinEventHook(uint min, uint max, IntPtr mod, WinEventProc proc, uint pid, uint tid, uint flags);
        [System.Runtime.InteropServices.DllImport("user32.dll")] static extern bool UnhookWinEvent(IntPtr hook);
        const uint EVENT_SYSTEM_DESKTOPSWITCH = 0x0020, WINEVENT_OUTOFCONTEXT = 0;
        readonly WinEventProc desktopProc;   // kept alive for the hook
        IntPtr desktopHook;
        readonly Timer uacTimer = new Timer { Interval = 400 };   // short re-checks only right after a switch
        int uacChecks;
        bool uacWasUp;
        readonly System.Collections.Generic.Dictionary<IntPtr, int> lastFlash = new System.Collections.Generic.Dictionary<IntPtr, int>();
        readonly int ownPid = Process.GetCurrentProcess().Id;
        public event Action<string, int> Flash;   // title, screen x
        public event Action Uac;

        public AlertWatcher()
        {
            CreateHandle(new CreateParams { Caption = "CatPet shell hook" });
            shellMsg = Native.RegisterWindowMessage("SHELLHOOK");
            Native.RegisterShellHookWindow(Handle);
            uacTimer.Tick += (s, e) =>
            {
                bool up;
                try { up = Process.GetProcessesByName("consent").Length > 0; } catch { up = false; }
                if (up && !uacWasUp) Uac?.Invoke();
                uacWasUp = up;
                if (--uacChecks <= 0) uacTimer.Stop();
            };
            desktopProc = (h, ev, hwnd, o, c, t, tm) => { uacChecks = 5; uacTimer.Stop(); uacTimer.Start(); };
            desktopHook = SetWinEventHook(EVENT_SYSTEM_DESKTOPSWITCH, EVENT_SYSTEM_DESKTOPSWITCH, IntPtr.Zero, desktopProc, 0, 0, WINEVENT_OUTOFCONTEXT);
        }

        protected override void WndProc(ref Message m)
        {
            if (m.Msg == shellMsg && (m.WParam.ToInt64() & 0xFFFF) == (HSHELL_FLASH & 0xFFFF) && m.LParam != IntPtr.Zero)
            {
                var hwnd = m.LParam; int now = Environment.TickCount;
                Native.GetWindowThreadProcessId(hwnd, out uint pid);
                if (pid != ownPid && (!lastFlash.TryGetValue(hwnd, out int t) || unchecked(now - t) > 10000))
                {
                    lastFlash[hwnd] = now;
                    var sb = new StringBuilder(256); Native.GetWindowText(hwnd, sb, sb.Capacity);
                    int x = Screen.PrimaryScreen.WorkingArea.Left + Screen.PrimaryScreen.WorkingArea.Width / 2;
                    if (Native.GetWindowRect(hwnd, out var r) && r.Right > r.Left) x = (r.Left + r.Right) / 2;
                    Flash?.Invoke(sb.ToString(), x);
                }
            }
            base.WndProc(ref m);
        }

        /// True when Windows says the user is busy (full-screen app, presentation, quiet time).
        public static bool UserBusy()
        {
            try { return Native.SHQueryUserNotificationState(out int st) == 0 && st != 5 && st != 1; } catch { return false; }
        }

        public void Dispose() { uacTimer.Dispose(); if (desktopHook != IntPtr.Zero) UnhookWinEvent(desktopHook); try { Native.DeregisterShellHookWindow(Handle); } catch { } DestroyHandle(); }
    }
}
