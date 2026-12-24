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
        /// helper = only a window (Feline Studio, Settings, games, photo) for the native cat (feline-cat.exe);
        /// no cats, tray, watchers or timers. Settings go through catpet.ini, which the native cat watches.
        readonly bool helper;
        Point lastMouse; int lastMouseMove;
        int seed = Environment.TickCount;
        const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run", RunName = "FelineUI.Cat", OldRunName = "CatOS.CatPet";

        public bool Typing => Settings.Typing && activity.Typing;
        public bool PasswordFocused => Settings.Privacy && password != null && password.IsPassword;
        public bool IdleNap => activity.IdleSeconds >= Settings.NapSeconds;

        // ---------- v3 ----------
        public NeedsEngine Needs { get; }
        public Accessory Accessory { get; private set; }
        public Occasion Today { get; private set; }
        /// quiet = do-not-disturb, or a full-screen app / presentation / game is running
        public bool Quiet => Settings.Dnd || AlertWatcher.UserBusy();
        readonly Timer slow = new Timer { Interval = 1000 };
        int lastSlow = Environment.TickCount; double activeForChase; double nextChase; int bridgeTick;
        MouseForm pip; GameForm games; SettingsDialog dialog;
        readonly Random rnd = new Random();

        public PetManager() : this(false) { }

        public PetManager(bool helper)
        {
            this.helper = helper;
            Settings = Settings.Load();
            LoadCustom();
            if (helper)
            {
                Needs = new NeedsEngine(Settings);
                UpdateOccasion();
                return;
            }
            password = new PasswordWatcher();
            alerts = new AlertWatcher();
            alerts.Flash += OnFlash;
            alerts.Uac += OnUac;
            Needs = new NeedsEngine(Settings);
            Needs.Ask += w => { foreach (var c in cats) c.Ask(w); tray?.ShowBalloonTip(4000, "Your cat", w == Want.Food ? "Your cat is hungry. Click the bowl to feed it." : "Your cat wants to play. Click the yarn!", ToolTipIcon.None); };
            Needs.Sulk += () => { foreach (var c in cats) c.Sulk(); };
            UpdateOccasion();
            nextChase = Settings.ChaseMinutes * (0.7 + 0.6 * rnd.NextDouble());
            foreach (var b in Settings.Cats) AddCat(b, save: false);
            tray = new NotifyIcon { Text = "Feline UI cat", Visible = true, Icon = AppIcon() };
            tray.DoubleClick += (s, e) => OpenSettings();
            MigrateAutostart();
            slow.Tick += SlowTick; slow.Start();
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
            if (pip != null && !pip.Step()) { pip.Close(); pip.Dispose(); pip = null; }
        }

        void UpdateOccasion()
        {
            Today = Occasions.On(DateTime.Now);
            Accessory = Settings.Occasions && Today != null ? Today.Acc : Accessory.None;
        }

        /// once a second: needs, Pip the mouse, occasions, shell bridge file
        void SlowTick(object sender, EventArgs e)
        {
            int now = Environment.TickCount;
            double elapsed = Math.Max(0, unchecked(now - lastSlow) / 1000.0); lastSlow = now;
            bool active = activity.IdleSeconds < 60;
            Needs.Tick(active ? elapsed : 0, elapsed, Quiet);
            if (Needs.Wanting == Want.None) foreach (var c in cats) if (c.Showing != Want.None) c.ClearWant();

            if (active) activeForChase += elapsed / 60.0;
            if (Settings.MouseChase && pip == null && cats.Count > 0 && activeForChase >= nextChase && !Quiet && Needs.Wanting == Want.None)
                StartChase();

            if (++bridgeTick % 60 == 1)
            {
                var before = Accessory; UpdateOccasion();
                if (before != Accessory) foreach (var c in cats) c.Invalidate();
                Settings.WriteBridge(Today);
                if (bridgeTick % 600 == 1) Settings.Save();   // keep hunger across restarts
            }
        }

        /// Pip roams across the screen; every cat on that screen chases it off-stage, then trots back.
        public void StartChase()
        {
            if (pip != null) return;
            var cat = cats.FirstOrDefault(c => !c.Leaving);
            if (cat == null) return;
            activeForChase = 0; nextChase = Settings.ChaseMinutes * (0.7 + 0.6 * rnd.NextDouble());
            var wa = Screen.FromControl(cat).WorkingArea;
            var run = PipRun.Roam(wa.Left, wa.Right, Settings.Scale, rnd.Next(2) == 0, rnd);
            pip = new MouseForm(wa, run, Settings.Scale);
            pip.Show();
            foreach (var c in cats) if (!c.Leaving && Screen.FromControl(c).WorkingArea == wa) c.StartHunt(run, wa);
        }

        /// "Send the cat away": Pip pops up next to the cat and both run off-stage. The cat doesn't come back.
        public void SendAway(CatForm target)
        {
            if (target == null || target.Leaving) return;
            var wa = Screen.FromControl(target).WorkingArea;
            PipRun run;
            if (pip != null && !pip.Gone && pip.Area == wa) run = pip.Run;
            else
            {
                if (pip != null) { pip.Close(); pip.Dispose(); }
                run = PipRun.Lure(wa.Left, wa.Right, Settings.Scale, target.Left + target.Width / 2.0, rnd);
                pip = new MouseForm(wa, run, Settings.Scale);
                pip.Show();
            }
            if (!target.StartHunt(run, wa, leave: true)) CatLeft(target);   // busy guarding a password box: just go
            else SaveCats();
        }

        /// a cat that was sent away has left the screen
        public void CatLeft(CatForm c)
        {
            cats.Remove(c); c.Close();
            if (quitting) { if (cats.Count == 0) Quit(); }
            else SaveCats();
        }

        bool quitting;
        /// "Quit the cat": all cats chase Pip off-stage, then the app closes (cats are kept for next start).
        void QuitWithChase()
        {
            if (quitting) return;
            quitting = true;
            var keep = Settings.Cats.ToList();
            var first = cats.FirstOrDefault();
            if (first == null || Quiet) { Quit(); return; }
            var wa = Screen.FromControl(first).WorkingArea;
            if (pip != null) { pip.Close(); pip.Dispose(); }
            var run = PipRun.Lure(wa.Left, wa.Right, Settings.Scale, first.Left + first.Width / 2.0, rnd);
            pip = new MouseForm(wa, run, Settings.Scale);
            pip.Show();
            foreach (var c in cats.ToArray()) if (!c.StartHunt(run, wa, leave: true)) CatLeft(c);
            Settings.Cats = keep;
            var safety = new Timer { Interval = 20000 };   // never hang on quit
            safety.Tick += (s, e) => { safety.Stop(); Quit(); };
            safety.Start();
        }

        /// for the CI chase demo
        public IReadOnlyList<CatForm> CatList => cats;
        public bool PipOut => pip != null;

        public void OpenGames()
        {
            if (games == null || games.IsDisposed) { games = new GameForm(this); games.FormClosed += (s, e) => { games.Dispose(); games = null; }; }
            games.Show(); games.Activate();
        }

        public void OpenSettings(int tab = 0)
        {
            if (dialog == null || dialog.IsDisposed) { dialog = new SettingsDialog(this); dialog.FormClosed += (s, e) => { dialog.Dispose(); dialog = null; }; }
            dialog.ShowTab(tab); dialog.Show(); dialog.Activate();
        }

        public void FeedNow() { Needs.Feed(); foreach (var c in cats) c.ClearWant(); Settings.Save(); }
        public void ApplyLiveSettings()
        {
            UpdateOccasion();
            foreach (var c in cats) { c.SetScale(Settings.Scale); c.Invalidate(); }
            Settings.WriteBridge(Today);
            Settings.Save();
        }
        public IEnumerable<CatForm> Cats => cats;
        public void SetAllBreeds(string b)
        {
            if (helper) { Settings.Cats = Settings.Cats.Select(_ => b).ToList(); Settings.Save(); return; }
            foreach (var c in cats) c.SetBreed(b); SaveCats();
        }
        public void AddCatPublic(string b) => AddCat(b);
        /// Feline Studio: exactly these cats (breeds) on screen
        public void SetCats(List<string> want)
        {
            if (want == null || want.Count == 0) want = new List<string> { Sprites.Breeds[0].Name };
            if (helper) { Settings.Cats = want.ToList(); Settings.Save(); return; }
            while (cats.Count > want.Count) { var c = cats[cats.Count - 1]; cats.RemoveAt(cats.Count - 1); c.Close(); }
            for (int i = 0; i < want.Count; i++)
                if (i < cats.Count) { if (cats[i].Breed != want[i]) cats[i].SetBreed(want[i]); }
                else AddCat(want[i], false);
            SaveCats();
        }
        StudioForm studio;
        public void OpenStudio()
        {
            if (studio == null || studio.IsDisposed) { studio = new StudioForm(this); studio.FormClosed += (s, e) => { studio.Dispose(); studio = null; }; }
            studio.Show(); studio.Activate();
        }
        public void PickPhotoPublic() => PickPhoto();

        void MigrateAutostart()
        {
            try
            {
                using (var k = Registry.CurrentUser.OpenSubKey(RunKey, true))
                    if (k?.GetValue(OldRunName) != null) { k.DeleteValue(OldRunName, false); k.SetValue(RunName, "\"" + Application.ExecutablePath + "\""); }
            }
            catch { }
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

        void SaveCats() { if (helper) { Settings.Save(); return; } if (quitting) return; Settings.Cats = cats.Where(c => !c.Leaving).Select(c => c.Breed).ToList(); Settings.Save(); }

        // ---------- menu ----------
        public void ShowCatMenu(CatForm target, Point at)
        {
            var menu = new ContextMenuStrip();
            menu.Items.Add("Feline Studio… (customise your desktop)", null, (s, e) => OpenStudio());
            menu.Items.Add("Feline Settings…", null, (s, e) => OpenSettings());
            menu.Items.Add("Play a game…", null, (s, e) => { Needs.Played(); OpenGames(); });
            menu.Items.Add("Feed the cat", null, (s, e) => FeedNow());
            menu.Items.Add("Send Pip the mouse", null, (s, e) => StartChase());
            menu.Items.Add(new ToolStripSeparator());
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
            if (target != null && cats.Count(c => !c.Leaving) > 1)
                menu.Items.Add("Send this cat away (it chases Pip off)", null, (s, e) => SendAway(target));
            menu.Items.Add("Cat Windows look (Explorer, cursors, sign-in)…", null, (s, e) => OpenSettings(2));
            var auto = new ToolStripMenuItem("Start with Windows") { Checked = Autostart };
            auto.Click += (s, e) => Autostart = !Autostart;
            menu.Items.Add(auto);
            menu.Items.Add("Quit the cat (it chases Pip off)", null, (s, e) => QuitWithChase());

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
                    if (helper && Settings.Cats.Count > 0) Settings.Cats[0] = Sprites.MyCat;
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
                    if (System.IO.File.Exists(System.IO.Path.Combine(d, "Feline.ps1"))) return System.IO.Path.GetFullPath(d);
                return null;
            }
        }
        public static string PackScript => ThemeDir == null ? null : System.IO.Path.Combine(ThemeDir, "Feline.ps1");

        /// Runs the Windows pack. elevated = Windows asks for admin permission (UAC).
        /// Returns the exit code (0 ok, 2 needed admin, 1 error, -1 cancelled/not started) and the output.
        public static (int code, string output) RunPack(string module, string action, string extra, bool elevated)
        {
            var script = PackScript; if (script == null) return (-1, "Windows pack not found next to the cat.");
            string log = System.IO.Path.Combine(System.IO.Path.GetTempPath(), "feline-pack-" + Guid.NewGuid().ToString("N") + ".txt");
            string args = $"-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -Command \"& '{script}' -Module {module} -Action {action} {extra} *> '{log}'; exit $LASTEXITCODE\"";
            try
            {
                var psi = new System.Diagnostics.ProcessStartInfo("powershell.exe", args) { WindowStyle = System.Diagnostics.ProcessWindowStyle.Hidden };
                if (elevated) { psi.UseShellExecute = true; psi.Verb = "runas"; } else { psi.UseShellExecute = false; psi.CreateNoWindow = true; }
                using (var p = System.Diagnostics.Process.Start(psi))
                {
                    p.WaitForExit(120000);
                    string outp = System.IO.File.Exists(log) ? System.IO.File.ReadAllText(log).Trim() : "";
                    try { System.IO.File.Delete(log); } catch { }
                    return (p.HasExited ? p.ExitCode : 1, outp);
                }
            }
            catch (System.ComponentModel.Win32Exception) { return (-1, "Windows permission was not given, nothing changed."); }
            catch (Exception ex) { return (1, ex.Message); }
        }

        public static void OpenAccountPicture()
        {
            try
            {
                if (ThemeDir != null) System.Diagnostics.Process.Start("explorer.exe", "\"" + System.IO.Path.Combine(ThemeDir, "images") + "\"");
                System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("ms-settings:yourinfo") { UseShellExecute = true });
            }
            catch { }
        }

        /// the native cat when it is installed next to CatPet.exe, else CatPet itself
        static string CatExe
        {
            get
            {
                var native = System.IO.Path.Combine(System.IO.Path.GetDirectoryName(Application.ExecutablePath), "feline-cat.exe");
                return System.IO.File.Exists(native) ? native : Application.ExecutablePath;
            }
        }

        /// helper mode: opens one window and ends when it closes
        public void RunHelper(string what, string arg)
        {
            switch (what)
            {
                case "studio": OpenStudio(); studio.FormClosed += (s, e) => ExitThread(); break;
                case "settings": OpenSettings(int.TryParse(arg, out int t) ? t : 0); dialog.FormClosed += (s, e) => ExitThread(); break;
                case "games": OpenGames(); games.FormClosed += (s, e) => { Settings.Save(); ExitThread(); }; break;
                case "photo": PickPhoto(); ExitThreadSoon(); break;
                case "colour": AdjustColour(int.TryParse(arg, out int i) ? Math.Max(0, Math.Min(5, i)) : 0); ExitThreadSoon(); break;
                default: ExitThreadSoon(); break;
            }
        }
        void ExitThreadSoon() { var t = new Timer { Interval = 50 }; t.Tick += (s, e) => { t.Stop(); ExitThread(); }; t.Start(); }

        public bool Autostart
        {
            get { using (var k = Registry.CurrentUser.OpenSubKey(RunKey)) return k?.GetValue(RunName) != null; }
            set
            {
                using (var k = Registry.CurrentUser.CreateSubKey(RunKey))
                {
                    if (value) k.SetValue(RunName, "\"" + CatExe + "\"");
                    else k.DeleteValue(RunName, false);
                }
            }
        }

        bool quitDone;
        void Quit()
        {
            if (quitDone) return; quitDone = true;
            timer.Stop(); slow.Stop();
            pip?.Close(); games?.Close(); dialog?.Close(); studio?.Close();
            Settings.Save();
            password?.Dispose(); alerts?.Dispose();
            if (tray != null) { tray.Visible = false; tray.Dispose(); }
            foreach (var c in cats.ToArray()) c.Close();
            ExitThread();
        }
    }
}
