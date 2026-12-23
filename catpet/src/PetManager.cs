using System;
using System.Collections.Generic;
using System.Drawing;
using System.Linq;
using System.Windows.Forms;
using Microsoft.Win32;

namespace CatPet
{
    class PetManager : ApplicationContext
    {
        public Settings Settings { get; }
        readonly List<CatForm> cats = new List<CatForm>();
        readonly Timer timer = new Timer { Interval = 33 };     // ~30 logic ticks per second
        readonly NotifyIcon tray;
        readonly ActivityWatcher activity = new ActivityWatcher();
        readonly PasswordWatcher password;
        readonly AlertWatcher alerts;
        Point lastMouse; int lastMouseMove;
        int seed = Environment.TickCount;
        const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run", RunName = "CatOS.CatPet";

        public bool Typing => Settings.Typing && activity.Typing;
        public bool PasswordFocused => Settings.Privacy && password.IsPassword;
        public bool IdleNap => activity.IdleSeconds >= Settings.NapSeconds;

        public PetManager()
        {
            Settings = Settings.Load();
            LoadCustom();
            password = new PasswordWatcher();
            alerts = new AlertWatcher();
            alerts.Flash += OnFlash;
            alerts.Uac += OnUac;
            foreach (var b in Settings.Cats) AddCat(b, save: false);
            tray = new NotifyIcon { Text = "CatPet", Visible = true, Icon = AppIcon() };
            tray.MouseUp += (s, e) => { if (e.Button == MouseButtons.Right || e.Button == MouseButtons.Left) ShowCatMenu(null, Cursor.Position); };
            timer.Tick += Tick;
            timer.Start();
        }

        static Icon AppIcon() { try { return Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { return SystemIcons.Application; } }

        void LoadCustom()
        {
            if (Settings.Custom == null) { Sprites.Custom = null; return; }
            Enum.TryParse(Settings.CustomPattern, out Pattern p);
            Sprites.Custom = new Breed(Sprites.MyCat, p, Settings.Custom);
        }

        void Tick(object sender, EventArgs e)
        {
            activity.Poll();
            var m = Cursor.Position;
            if (m != lastMouse) { lastMouse = m; lastMouseMove = Environment.TickCount; }
            bool mouseActive = unchecked(Environment.TickCount - lastMouseMove) < 1500;
            foreach (var c in cats.ToArray()) c.Step(m, mouseActive);
        }

        bool AlertsAllowed => Settings.Alerts && !Settings.Dnd && !AlertWatcher.UserBusy();

        void OnFlash(string title, int x)
        {
            if (!AlertsAllowed || cats.Count == 0) return;
            string t = string.IsNullOrWhiteSpace(title) ? "Psst!" : (title.Length > 14 ? title.Substring(0, 13) + "…" : title) + "!";
            cats.OrderBy(c => Math.Abs(c.Left + c.Width / 2 - x)).First().Alert(t, x, false);
            if (Settings.Sound) Sprites.Play("meow-alert");
        }

        void OnUac()
        {
            if (!Settings.Alerts || Settings.Dnd) return;
            foreach (var c in cats) c.Alert("Approve?", null, true);
            if (Settings.Sound) Sprites.Play("meow-alert");
        }

        void AddCat(string breed, bool save = true)
        {
            var c = new CatForm(this, breed, Settings.Scale, seed++);
            cats.Add(c); c.Show();
            if (save) SaveCats();
        }

        void SaveCats() { Settings.Cats = cats.Select(c => c.Breed).ToList(); Settings.Save(); }

        // ---------- menu ----------
        public void ShowCatMenu(CatForm target, Point at)
        {
            var menu = new ContextMenuStrip();
            var breeds = Sprites.Breeds.Select(b => b.Name).ToList();
            if (Sprites.Custom != null) breeds.Add(Sprites.MyCat);

            var add = new ToolStripMenuItem("Add a cat");
            foreach (var b in breeds) add.DropDownItems.Add(b, null, (s, e) => AddCat(b));
            menu.Items.Add(add);

            var breed = new ToolStripMenuItem(target != null ? "This cat's breed" : "All cats' breed");
            foreach (var b in breeds)
            {
                var it = new ToolStripMenuItem(b) { Checked = target != null && target.Breed == b };
                it.Click += (s, e) => { foreach (var c in target != null ? new List<CatForm> { target } : cats) c.SetBreed(b); SaveCats(); };
                breed.DropDownItems.Add(it);
            }
            menu.Items.Add(breed);

            var size = new ToolStripMenuItem("Size");
            foreach (var (name, v) in new[] { ("Small", 2), ("Medium", 3), ("Large", 4), ("Huge", 5) })
            {
                var it = new ToolStripMenuItem(name) { Checked = Settings.Scale == v };
                it.Click += (s, e) => { Settings.Scale = v; foreach (var c in cats) c.SetScale(v); Settings.Save(); };
                size.DropDownItems.Add(it);
            }
            menu.Items.Add(size);

            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add("My cat from a photo…", null, (s, e) => PickPhoto());
            if (Sprites.Custom != null)
            {
                var adj = new ToolStripMenuItem("Adjust my cat's colours");
                string[] parts = { "Fur", "Light parts", "Markings", "Eyes", "Points (ears, tail tip)", "Patches" };
                for (int i = 0; i < parts.Length; i++) { int idx = i; adj.DropDownItems.Add(parts[i], null, (s, e) => AdjustColour(idx)); }
                menu.Items.Add(adj);
                menu.Items.Add("Forget my cat (use a stock breed)", null, (s, e) =>
                {
                    Settings.Custom = null; LoadCustom(); Sprites.ClearCache();
                    foreach (var c in cats.Where(c => c.Breed == Sprites.MyCat)) c.SetBreed(Sprites.Breeds[0].Name);
                    foreach (var c in cats) c.SetBreed(c.Breed);
                    SaveCats();
                });
            }

            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(Toggle("Sounds", () => Settings.Sound, v => Settings.Sound = v));
            menu.Items.Add(Toggle("Chase my cursor", () => Settings.Chase, v => Settings.Chase = v));
            menu.Items.Add(Toggle("Type along when I type", () => Settings.Typing, v => Settings.Typing = v));
            menu.Items.Add(Toggle("Cover eyes on password boxes", () => Settings.Privacy, v => Settings.Privacy = v));
            menu.Items.Add(Toggle("Alert me when something needs approval", () => Settings.Alerts, v => Settings.Alerts = v));
            menu.Items.Add(Toggle("Do not disturb", () => Settings.Dnd, v => Settings.Dnd = v));
            var nap = new ToolStripMenuItem("Nap when I'm away for");
            foreach (var (name, sec) in new[] { ("1 minute", 60), ("2 minutes", 120), ("5 minutes", 300), ("10 minutes", 600), ("30 minutes", 1800) })
            {
                var it = new ToolStripMenuItem(name) { Checked = Settings.NapSeconds == sec };
                it.Click += (s, e) => { Settings.NapSeconds = sec; Settings.Save(); };
                nap.DropDownItems.Add(it);
            }
            menu.Items.Add(nap);

            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add("Meow", null, (s, e) => { foreach (var c in target != null ? new List<CatForm> { target } : cats) c.ForceState(CatState.Meow); });
            menu.Items.Add("Nap time", null, (s, e) => { foreach (var c in target != null ? new List<CatForm> { target } : cats) c.ForceState(CatState.Sleep); });
            if (target != null && cats.Count > 1)
                menu.Items.Add("Send this cat home", null, (s, e) => { cats.Remove(target); target.Close(); SaveCats(); });
            var look = new ToolStripMenuItem("Cat Windows look (cursors, sounds, wallpaper)") { Enabled = ThemeScript != null };
            look.DropDownItems.Add("Apply", null, (s, e) => RunTheme(""));
            look.DropDownItems.Add("Apply with cat lock screen", null, (s, e) => RunTheme("-LockScreen"));
            look.DropDownItems.Add("Undo (my old theme back)", null, (s, e) => RunTheme("-Undo"));
            look.DropDownItems.Add("Pick a cat account picture…", null, (s, e) => OpenAccountPicture());
            menu.Items.Add(look);
            var auto = new ToolStripMenuItem("Start with Windows") { Checked = Autostart };
            auto.Click += (s, e) => Autostart = !Autostart;
            menu.Items.Add(auto);
            menu.Items.Add("Quit CatPet", null, (s, e) => Quit());

            menu.Closed += (s, e) => BeginInvokeDispose(menu);
            menu.Show(at);
        }

        static void BeginInvokeDispose(ContextMenuStrip m) { var t = new Timer { Interval = 200 }; t.Tick += (s, e) => { t.Dispose(); m.Dispose(); }; t.Start(); }

        ToolStripMenuItem Toggle(string text, Func<bool> get, Action<bool> set)
        {
            var it = new ToolStripMenuItem(text) { Checked = get() };
            it.Click += (s, e) => { set(!get()); Settings.Save(); };
            return it;
        }

        void PickPhoto()
        {
            using (var dlg = new OpenFileDialog { Title = "Pick a photo of your cat", Filter = "Photos|*.jpg;*.jpeg;*.png;*.bmp;*.gif" })
            {
                if (dlg.ShowDialog() != DialogResult.OK) return;
                try
                {
                    using (var img = Image.FromFile(dlg.FileName))
                    {
                        var (rgb, pat) = PhotoPalette.FromImage(img);
                        Settings.Custom = rgb; Settings.CustomPattern = pat.ToString();
                    }
                    LoadCustom(); Sprites.ClearCache();
                    var target = cats.FirstOrDefault();
                    if (target != null) target.SetBreed(Sprites.MyCat);
                    foreach (var c in cats) c.SetBreed(c.Breed);
                    SaveCats();
                }
                catch (Exception ex) { MessageBox.Show("Couldn't read that photo: " + ex.Message, "CatPet"); }
            }
        }

        void AdjustColour(int idx)
        {
            if (Settings.Custom == null) return;
            int v = Settings.Custom[idx];
            using (var dlg = new ColorDialog { Color = Color.FromArgb((v >> 16) & 255, (v >> 8) & 255, v & 255), FullOpen = true })
            {
                if (dlg.ShowDialog() != DialogResult.OK) return;
                Settings.Custom[idx] = (dlg.Color.R << 16) | (dlg.Color.G << 8) | dlg.Color.B;
                LoadCustom(); Sprites.ClearCache(); foreach (var c in cats) c.SetBreed(c.Breed); Settings.Save();
            }
        }

        static string ThemeDir
        {
            get
            {
                var exeDir = System.IO.Path.GetDirectoryName(Application.ExecutablePath);
                foreach (var d in new[] { System.IO.Path.Combine(exeDir, "..", "windows-theme"), System.IO.Path.Combine(exeDir, "windows-theme") })
                    if (System.IO.File.Exists(System.IO.Path.Combine(d, "Apply-CatOSTheme.ps1"))) return System.IO.Path.GetFullPath(d);
                return null;
            }
        }
        static string ThemeScript => ThemeDir == null ? null : System.IO.Path.Combine(ThemeDir, "Apply-CatOSTheme.ps1");

        static void RunTheme(string args)
        {
            var script = ThemeScript; if (script == null) return;
            try
            {
                System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("powershell.exe",
                    $"-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File \"{script}\" {args}") { UseShellExecute = false, CreateNoWindow = true });
            }
            catch (Exception ex) { MessageBox.Show("Couldn't change the Windows look: " + ex.Message, "CatPet"); }
        }

        static void OpenAccountPicture()
        {
            try
            {
                if (ThemeDir != null) System.Diagnostics.Process.Start("explorer.exe", "\"" + System.IO.Path.Combine(ThemeDir, "images") + "\"");
                System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("ms-settings:yourinfo") { UseShellExecute = true });
            }
            catch { }
        }

        bool Autostart
        {
            get { using (var k = Registry.CurrentUser.OpenSubKey(RunKey)) return k?.GetValue(RunName) != null; }
            set
            {
                using (var k = Registry.CurrentUser.CreateSubKey(RunKey))
                {
                    if (value) k.SetValue(RunName, "\"" + Application.ExecutablePath + "\"");
                    else k.DeleteValue(RunName, false);
                }
            }
        }

        void Quit()
        {
            timer.Stop();
            Settings.Save();
            password.Dispose(); alerts.Dispose();
            tray.Visible = false; tray.Dispose();
            foreach (var c in cats.ToArray()) c.Close();
            ExitThread();
        }
    }
}
