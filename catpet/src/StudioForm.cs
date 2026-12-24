using System;
using System.Drawing;
using System.IO;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace CatPet
{
    /// Feline Studio: one simple window to customise wallpaper, cat, glass, dock and sounds.
    /// The web view only exists while this window is open.
    class StudioForm : Form
    {
        readonly PetManager mgr;
        readonly WebView2 web = new WebView2 { Dock = DockStyle.Fill, DefaultBackgroundColor = Color.FromArgb(30, 27, 58) };
        readonly Settings opened;
        /// raised once the page has drawn its first view (used by the CI smoke test)
        public event Action Rendered;
        public string RenderedInfo { get; private set; } = "";

        public StudioForm(PetManager mgr)
        {
            this.mgr = mgr;
            opened = mgr.Settings.Clone();
            Text = "Feline Studio";
            ClientSize = new Size(1200, 740);
            MinimumSize = new Size(980, 640);
            StartPosition = FormStartPosition.CenterScreen;
            BackColor = Color.FromArgb(30, 27, 58);
            try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }
            Controls.Add(web);
            Shown += async (s, e) =>
            {
                try
                {
                    var env = await CoreWebView2Environment.CreateAsync(null, Path.Combine(Settings.Folder, "studio-webview"));
                    await web.EnsureCoreWebView2Async(env);
                    var cw = web.CoreWebView2;
                    cw.Settings.AreDevToolsEnabled = false;
                    cw.Settings.AreDefaultContextMenusEnabled = false;
                    cw.Settings.IsStatusBarEnabled = false;
                    cw.Settings.IsZoomControlEnabled = false;
                    cw.NewWindowRequested += (o, a) => a.Handled = true;           // the page never opens other windows
                    cw.NavigationStarting += (o, a) => { if (!a.Uri.StartsWith("data:") && !a.Uri.StartsWith("about:")) a.Cancel = true; };
                    cw.WebMessageReceived += OnMessage;
                    cw.NavigateToString(Page());
                }
                catch (Exception ex)
                {
                    MessageBox.Show(this, "Feline Studio needs the Microsoft Edge WebView2 runtime (Feline UI installs it).\n\n" + ex.Message, "Feline Studio");
                    Close();
                }
            };
        }

        static string Page()
        {
            using (var st = typeof(StudioForm).Assembly.GetManifestResourceStream("studio.html"))
            using (var r = new StreamReader(st)) return r.ReadToEnd();
        }

        void Send(string json) { try { web.CoreWebView2?.PostWebMessageAsJson(json); } catch { } }

        void OnMessage(object sender, CoreWebView2WebMessageReceivedEventArgs e)
        {
            string msg;
            try { msg = e.TryGetWebMessageAsString(); } catch { return; }
            if (msg == null) return;
            int nl = msg.IndexOf('\n');
            string cmd = nl < 0 ? msg.Trim() : msg.Substring(0, nl).Trim();
            string body = nl < 0 ? "" : msg.Substring(nl + 1);
            switch (cmd)
            {
                case "ready":
                    Send(StudioData.InitJson(mgr.Settings, StudioData.WallpaperDir()));
                    break;
                case "apply":
                    Apply(Settings.FromIni(body));
                    Send("{\"type\":\"applied\"}");
                    break;
                case "undo":
                    Apply(opened.Clone());
                    Send(StudioData.InitJson(mgr.Settings, StudioData.WallpaperDir()).Replace("\"type\":\"init\"", "\"type\":\"undone\""));
                    break;
                case "play":
                    if (Array.IndexOf(StudioData.Sounds, body.Trim()) >= 0) Sprites.Play(body.Trim());
                    break;
                case "pickown":
                    PickOwn();
                    break;
                case "rendered":
                    RenderedInfo = body.Trim();
                    Rendered?.Invoke();
                    break;
                case "close":
                    Close();
                    break;
            }
        }

        void Apply(Settings next)
        {
            // keep things the Studio doesn't edit (game scores, needs timers, photo colours)
            next.BestLaser = mgr.Settings.BestLaser; next.BestMice = mgr.Settings.BestMice; next.BestYarn = mgr.Settings.BestYarn;
            next.ActiveSinceMeal = mgr.Settings.ActiveSinceMeal; next.ActiveSincePlay = mgr.Settings.ActiveSincePlay;
            next.Custom = mgr.Settings.Custom; next.CustomPattern = mgr.Settings.CustomPattern;
            var cats = next.Cats;
            StudioData.CopyInto(mgr.Settings, next);
            mgr.SetCats(cats);
            mgr.ApplyLiveSettings();
        }

        void PickOwn()
        {
            using (var d = new OpenFileDialog { Title = "Pick your own wallpaper (photo or video)", Filter = "Photos and videos|*.jpg;*.jpeg;*.png;*.webp;*.bmp;*.gif;*.mp4;*.webm;*.mov;*.mkv" })
            {
                if (d.ShowDialog(this) != DialogResult.OK) return;
                try
                {
                    string copy = StudioData.CopyOwnWallpaper(d.FileName);
                    string preview = "";
                    string ext = Path.GetExtension(copy).ToLowerInvariant();
                    if (ext != ".mp4" && ext != ".webm" && ext != ".mov" && ext != ".mkv")
                        using (var img = Image.FromFile(copy))
                        using (var thumb = new Bitmap(img, new Size(480, Math.Max(1, 480 * img.Height / Math.Max(1, img.Width)))))
                        using (var ms = new MemoryStream()) { thumb.Save(ms, System.Drawing.Imaging.ImageFormat.Jpeg); preview = "data:image/jpeg;base64," + Convert.ToBase64String(ms.ToArray()); }
                    Send("{\"type\":\"own\",\"path\":\"" + StudioData.Esc(copy) + "\",\"name\":\"" + StudioData.Esc(Path.GetFileName(d.FileName)) + "\",\"preview\":\"" + preview + "\"}");
                }
                catch (Exception ex) { MessageBox.Show(this, ex.Message, "Feline Studio"); }
            }
        }

        protected override void OnFormClosed(FormClosedEventArgs e) { web.Dispose(); base.OnFormClosed(e); }
    }
}
