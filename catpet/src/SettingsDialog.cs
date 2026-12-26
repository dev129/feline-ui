using System;
using System.Drawing;
using System.Linq;
using System.Threading.Tasks;
using System.Windows.Forms;

namespace CatPet
{
    /// Feline Settings: one dialog with five tabs. Changes apply right away.
    class SettingsDialog : Form
    {
        readonly PetManager mgr;
        readonly TabControl tabs = new TabControl { Dock = DockStyle.Fill, Padding = new Point(14, 6) };
        static readonly Color Bg = Color.FromArgb(250, 244, 238), Accent = Color.FromArgb(242, 140, 56), Ink = Color.FromArgb(42, 31, 38);
        Label windowsStatus;
        public const string RepoUrl = "https://github.com/dev129/feline-ui";

        Settings S => mgr.Settings;

        public SettingsDialog(PetManager mgr)
        {
            this.mgr = mgr;
            Text = "Feline Settings";
            ClientSize = new Size(560, 560);
            MinimumSize = new Size(520, 520);
            StartPosition = FormStartPosition.CenterScreen;
            Font = new Font("Segoe UI", 9.5f);
            BackColor = Bg; ForeColor = Ink;
            try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }
            tabs.TabPages.Add(CatTab()); tabs.TabPages.Add(LookTab()); tabs.TabPages.Add(WindowsTab());
            tabs.TabPages.Add(OccasionTab()); tabs.TabPages.Add(AboutTab());
            tabs.SelectedIndexChanged += (s, e) => { if (tabs.SelectedIndex == 2) RefreshWindowsStatus(); };
            Controls.Add(tabs);
            DwmGlass.Apply(this, false);
        }

        public void ShowTab(int i) { if (i >= 0 && i < tabs.TabPages.Count) tabs.SelectedIndex = i; if (i == 2) RefreshWindowsStatus(); }

        // ---------- helpers ----------
        static TabPage Page(string t) => new TabPage(t) { BackColor = Bg, Padding = new Padding(12), AutoScroll = true };
        static FlowLayoutPanel Flow() => new FlowLayoutPanel { Dock = DockStyle.Fill, FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true };
        static Label Head(string t) => new Label { Text = t, AutoSize = true, Font = new Font("Segoe UI Semibold", 11f), Margin = new Padding(0, 10, 0, 4), ForeColor = Color.FromArgb(122, 74, 58) };
        static Label Note(string t, int w = 500) => new Label { Text = t, AutoSize = true, MaximumSize = new Size(w, 0), ForeColor = Color.FromArgb(110, 100, 110), Margin = new Padding(2, 0, 0, 6) };
        CheckBox Check(string t, bool v, Action<bool> set)
        {
            var c = new CheckBox { Text = t, Checked = v, AutoSize = true, Margin = new Padding(2, 2, 0, 2) };
            c.CheckedChanged += (s, e) => { set(c.Checked); mgr.ApplyLiveSettings(); };
            return c;
        }
        static Button Btn(string t, Action a, bool primary = false)
        {
            var b = new Button { Text = t, AutoSize = true, FlatStyle = FlatStyle.Flat, Padding = new Padding(8, 2, 8, 2), Margin = new Padding(0, 2, 8, 2),
                                 BackColor = primary ? Accent : Color.White, ForeColor = primary ? Color.White : Ink };
            b.FlatAppearance.BorderColor = Color.FromArgb(220, 205, 195);
            b.Click += (s, e) => a();
            return b;
        }
        static FlowLayoutPanel Row(params Control[] cs)
        {
            var r = new FlowLayoutPanel { AutoSize = true, FlowDirection = FlowDirection.LeftToRight, WrapContents = false, Margin = new Padding(0, 2, 0, 2) };
            r.Controls.AddRange(cs); return r;
        }
        ComboBox Combo(string[] items, int sel, Action<int> set)
        {
            var c = new ComboBox { DropDownStyle = ComboBoxStyle.DropDownList, Width = 200 };
            c.Items.AddRange(items); c.SelectedIndex = Math.Max(0, Math.Min(items.Length - 1, sel));
            c.SelectedIndexChanged += (s, e) => { set(c.SelectedIndex); mgr.ApplyLiveSettings(); };
            return c;
        }
        NumericUpDown Num(int v, int lo, int hi, Action<int> set)
        {
            var n = new NumericUpDown { Minimum = lo, Maximum = hi, Value = Math.Max(lo, Math.Min(hi, v)), Width = 70, Increment = 15 };
            n.ValueChanged += (s, e) => { set((int)n.Value); mgr.ApplyLiveSettings(); };
            return n;
        }
        static Label L(string t) => new Label { Text = t, AutoSize = true, Margin = new Padding(0, 6, 6, 0) };

        // ---------- Cat ----------
        TabPage CatTab()
        {
            var p = Page("Cat"); var f = Flow();
            var breeds = Sprites.Breeds.Select(b => b.Name).ToList(); if (Sprites.Custom != null) breeds.Add(Sprites.MyCat);
            string cur = S.Cats.Count > 0 ? S.Cats[0] : breeds[0];
            f.Controls.Add(Head("Your cat"));
            f.Controls.Add(Row(L("Breed"), Combo(breeds.ToArray(), breeds.IndexOf(cur), i => mgr.SetAllBreeds(breeds[i])), Btn("My cat from a photo…", () => mgr.PickPhotoPublic())));
            var sizes = new[] { 2, 3, 4, 5 };
            f.Controls.Add(Row(L("Size"), Combo(new[] { "Small", "Medium", "Large", "Huge" }, Array.IndexOf(sizes, S.Scale), i => S.Scale = sizes[i])));
            var corners = new[] { "right", "left", "free" };
            f.Controls.Add(Row(L("Lives in"), Combo(new[] { "Bottom-right corner", "Bottom-left corner", "Anywhere along the bottom" }, Array.IndexOf(corners, S.Corner), i => S.Corner = corners[i])));
            f.Controls.Add(Note("The cat stays in its corner so it never sits on your desktop icons. Drag it anywhere; it walks home later."));

            f.Controls.Add(Head("Living cat"));
            f.Controls.Add(Check("Asks for food and play", S.Needs, v => S.Needs = v));
            f.Controls.Add(Row(L("Hungry after"), Num(S.HungerMinutes, 15, 600, v => S.HungerMinutes = v), L("min of work, wants to play after"), Num(S.PlayMinutes, 15, 600, v => S.PlayMinutes = v), L("min")));
            f.Controls.Add(Row(Check("Pip the mouse runs by every", S.MouseChase, v => S.MouseChase = v), Num(S.ChaseMinutes, 5, 240, v => S.ChaseMinutes = v), L("min")));
            f.Controls.Add(Note("Tap the cat to make it sleep (tap again to wake it). Stroke it with the pointer and it purrs. Only time at the PC is counted, never which keys you press."));

            f.Controls.Add(Head("Behaviour"));
            f.Controls.Add(Check("Cat sounds (real recordings)", S.Sound, v => S.Sound = v));
            f.Controls.Add(Check("Follow my mouse pointer", S.Chase, v => S.Chase = v));
            f.Controls.Add(Check("Type along when I type", S.Typing, v => S.Typing = v));
            f.Controls.Add(Check("Cover eyes on password boxes", S.Privacy, v => S.Privacy = v));
            f.Controls.Add(Check("Tell me when an app or Windows needs my approval", S.Alerts, v => S.Alerts = v));
            f.Controls.Add(Check("Do not disturb (no sounds, no requests)", S.Dnd, v => S.Dnd = v));
            var auto = new CheckBox { Text = "Start with Windows", Checked = mgr.Autostart, AutoSize = true };
            auto.CheckedChanged += (s, e) => mgr.Autostart = auto.Checked;
            f.Controls.Add(auto);
            p.Controls.Add(f); return p;
        }

        // ---------- Look ----------
        TabPage LookTab()
        {
            var p = Page("Look"); var f = Flow();
            f.Controls.Add(Head("Light or dark"));
            var looks = new[] { "auto", "light", "dark" };
            f.Controls.Add(Row(L("Wallpaper"), Combo(new[] { "Follow Windows (light day / dark night)", "Always light", "Always dark" }, Array.IndexOf(looks, S.Look), i => S.Look = looks[i])));
            f.Controls.Add(Head("Glass"));
            var tb = new TrackBar { Minimum = 0, Maximum = 100, TickFrequency = 10, Value = S.Glass, Width = 320 };
            var val = L(S.Glass + "%");
            tb.ValueChanged += (s, e) => { S.Glass = tb.Value; val.Text = tb.Value + "%"; };
            tb.MouseUp += (s, e) => mgr.ApplyLiveSettings();
            f.Controls.Add(Row(L("Clear"), tb, L("Frosted"), val));
            f.Controls.Add(Note("How see-through and frosted the dock, top bar and menus are."));
            f.Controls.Add(Check("Real blur behind panels (Windows 11, experimental)", S.RealBlur, v => S.RealBlur = v));
            f.Controls.Add(Note(DwmGlass.IsWin11 ? "Uses the Windows Mica/Acrylic effect. Turn it off if anything feels slow." : "Your Windows version is older than Windows 11, so a soft see-through tint is used instead (real blur can lag here)."));
            p.Controls.Add(f); return p;
        }

        // ---------- Windows ----------
        TabPage WindowsTab()
        {
            var p = Page("Windows"); var f = Flow();
            windowsStatus = Note("Checking…");
            f.Controls.Add(Head("Wallpaper, cursors, sounds"));
            f.Controls.Add(Row(Btn("Apply cat Windows theme", () => Pack("Theme", "Apply", "", false), true), Btn("Undo", () => Pack("Theme", "Undo", "", false)),
                               Btn("Cat lock screen (just me)", () => Pack("Theme", "Apply", "-LockScreen", false))));
            f.Controls.Add(Btn("Pick a cat account picture…", PetManager.OpenAccountPicture));

            f.Controls.Add(Head("File Explorer"));
            f.Controls.Add(Note("Cat icons for your Desktop, Documents, Downloads, Pictures, Music and Videos folders. Windows then asks for permission to give every other folder and drive C: a cat icon too."));
            f.Controls.Add(Row(Btn("Turn on Explorer cats", () => Pack("Explorer", "Apply", "", true), true), Btn("Undo", () => Pack("Explorer", "Undo", "", true))));

            f.Controls.Add(Head("Sign-in screen (careful)"));
            f.Controls.Add(Note("Puts a cat picture on the lock and sign-in screens for everyone on this PC. Optional: a cat greeting before sign-in and a cat picture for accounts without their own picture. Needs admin permission. Feline UI never patches Windows system files, and Undo puts everything back."));
            var greet = new CheckBox { Text = "Cat greeting before sign-in (you press OK once each time)", AutoSize = true };
            var pic = new CheckBox { Text = "Cat picture for accounts without their own", AutoSize = true };
            f.Controls.Add(greet); f.Controls.Add(pic);
            f.Controls.Add(Row(Btn("Turn on cat sign-in…", () => SignInOn(greet.Checked, pic.Checked), true), Btn("Turn off", () => Pack("SignIn", "Undo", "", true))));
            var help = new LinkLabel { Text = "If sign-in ever looks wrong: recovery steps", AutoSize = true };
            help.LinkClicked += (s, e) => Open(RepoUrl + "#if-the-sign-in-screen-looks-wrong");
            f.Controls.Add(help);
            f.Controls.Add(Head("Status")); f.Controls.Add(windowsStatus);
            p.Controls.Add(f); return p;
        }

        void SignInOn(bool greeting, bool picture)
        {
            string list = "• Cat picture on the lock screen and the sign-in screen (all accounts)\n" +
                          (greeting ? "• A cat greeting before sign-in (press OK to continue)\n" : "") +
                          (picture ? "• Cat picture for accounts that have no picture of their own\n" : "");
            var r = MessageBox.Show(this,
                "Feline UI will change these sign-in settings:\n\n" + list +
                "\nWindows will ask for admin permission. Nothing in Windows' own files is patched, and \"Turn off\" restores the old settings exactly.\n\n" +
                "If anything ever looks wrong: start Windows in Safe Mode, open PowerShell as admin and run\n  Feline.ps1 -Module SignIn -Action Undo\n(the steps are in the README).\n\nTurn on the cat sign-in screen?",
                "Cat sign-in screen", MessageBoxButtons.YesNo, MessageBoxIcon.Warning, MessageBoxDefaultButton.Button2);
            if (r != DialogResult.Yes) return;
            // re-apply from a clean state so greeting/picture choices match the boxes exactly
            Pack("SignIn", "Undo", "-Quiet", true, then: () => Pack("SignIn", "Apply", (greeting ? "-Greeting " : "") + (picture ? "-AccountPicture" : ""), true));
        }

        void Pack(string module, string action, string extra, bool elevated, Action then = null)
        {
            windowsStatus.Text = "Working…";
            Task.Run(() => PetManager.RunPack(module, action, extra, elevated)).ContinueWith(t =>
            {
                if (IsDisposed) return;
                var (code, output) = t.Result;
                BeginInvoke(new Action(() =>
                {
                    if (then != null && code >= 0 && code != 1) { then(); return; }
                    windowsStatus.Text = (code == 0 ? "Done. " : code == 2 ? "Done for your account. Some parts need admin permission. " : code < 0 ? "" : "Something went wrong. ") + output;
                    RefreshWindowsStatus(append: true);
                }));
            });
        }

        void RefreshWindowsStatus(bool append = false)
        {
            if (windowsStatus == null) return;
            string before = append ? windowsStatus.Text + "\n\n" : "";
            Task.Run(() => PetManager.RunPack("All", "Status", "", false)).ContinueWith(t =>
            {
                if (IsDisposed) return;
                BeginInvoke(new Action(() => windowsStatus.Text = before + (t.Result.code < 0 ? t.Result.output : t.Result.output)));
            });
        }

        // ---------- Occasions & updates ----------
        TabPage OccasionTab()
        {
            var p = Page("Occasions & updates"); var f = Flow();
            f.Controls.Add(Head("Occasions"));
            f.Controls.Add(Check("Change the wallpaper and dress up the cat for occasions", S.Occasions, v => S.Occasions = v));
            var today = Occasions.On(DateTime.Now);
            f.Controls.Add(Note(today != null ? $"Today: {today.Name}!" : "No occasion today."));
            var lv = new ListView { View = View.Details, Width = 480, Height = 190, HeaderStyle = ColumnHeaderStyle.Nonclickable, FullRowSelect = true };
            lv.Columns.Add("Coming up", 260); lv.Columns.Add("Starts", 180);
            foreach (var (o, when) in Occasions.Upcoming(DateTime.Now)) lv.Items.Add(new ListViewItem(new[] { o.Name, when.ToString("ddd d MMM yyyy") }));
            f.Controls.Add(lv);
            f.Controls.Add(Note("Christmas (18 to 25 Dec) and New Year (26 Dec to 5 Jan). Works offline."));
            f.Controls.Add(Head("Updates"));
            f.Controls.Add(Check("Update Feline UI by itself", S.AutoUpdate, v => S.AutoUpdate = v));
            f.Controls.Add(Note("New versions come only from Feline UI's GitHub releases and are checked before installing. It installs while you're away; Windows asks once for permission."));
            f.Controls.Add(Btn("See new versions", () => Open(RepoUrl + "/releases")));
            p.Controls.Add(f); return p;
        }

        // ---------- About ----------
        TabPage AboutTab()
        {
            var p = Page("About"); var f = Flow();
            f.Controls.Add(Head("Feline UI"));
            f.Controls.Add(Note($"Cat buddy version {Application.ProductVersion}. Free and open source (GNU AGPL-3.0) for every cat lover."));
            f.Controls.Add(Note("Feline UI is built on Seelen UI by eythaann and contributors (AGPL-3.0). The dock, top bar, menus and window manager come from Seelen UI; Feline UI adds the cat theme, art, sounds, this cat, the games and the Windows cat pack."));
            var credits = new TextBox { Multiline = true, ReadOnly = true, ScrollBars = ScrollBars.Vertical, Width = 480, Height = 170, BackColor = Color.White, Text = Sprites.Credits() };
            f.Controls.Add(Head("Cat sound credits")); f.Controls.Add(credits);
            f.Controls.Add(Row(Btn("Feline UI on GitHub", () => Open(RepoUrl)), Btn("Seelen UI", () => Open("https://github.com/eythaann/seelen-ui"))));
            p.Controls.Add(f); return p;
        }

        static void Open(string url) { try { System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(url) { UseShellExecute = true }); } catch { } }
    }
}
