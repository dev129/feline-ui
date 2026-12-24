using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Windows.Forms;

namespace CatPet
{
    enum GameKind { Laser, Mice, Yarn }

    /// Three small games in one window. Loaded only when opened, fully disposed on close.
    class GameForm : Form
    {
        readonly PetManager mgr;
        readonly Timer timer = new Timer { Interval = 33 };
        readonly Panel area = new DoubleBufferedPanel();
        readonly Label info = new Label { AutoSize = false, Dock = DockStyle.Fill, TextAlign = ContentAlignment.MiddleRight, ForeColor = Color.White, Font = new Font("Segoe UI", 10f) };
        public GameLogic Game { get; private set; }

        public GameForm(PetManager mgr)
        {
            this.mgr = mgr;
            Text = "Feline UI games";
            ClientSize = new Size(680, 460);
            StartPosition = FormStartPosition.CenterScreen;
            FormBorderStyle = FormBorderStyle.FixedSingle; MaximizeBox = false;
            BackColor = Color.FromArgb(30, 27, 58);
            Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath);
            var bar = new TableLayoutPanel { Dock = DockStyle.Top, Height = 44, ColumnCount = 4, BackColor = Color.FromArgb(59, 47, 99), Padding = new Padding(6) };
            for (int i = 0; i < 3; i++) bar.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 130));
            bar.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
            bar.Controls.Add(Btn("Laser Dot", GameKind.Laser), 0, 0);
            bar.Controls.Add(Btn("Catch the Mice", GameKind.Mice), 1, 0);
            bar.Controls.Add(Btn("Yarn Toss", GameKind.Yarn), 2, 0);
            bar.Controls.Add(info, 3, 0);
            area.Dock = DockStyle.Fill; area.BackColor = Color.FromArgb(255, 244, 230);
            Controls.Add(area); Controls.Add(bar);
            area.Paint += (s, e) => Game?.Paint(e.Graphics);
            area.MouseMove += (s, e) => { Game?.MouseMove(e.Location); SyncCursor(true); };
            area.MouseLeave += (s, e) => SyncCursor(false);
            area.MouseDown += (s, e) => Game?.MouseDown(e.Location);
            area.MouseUp += (s, e) => Game?.MouseUp(e.Location);
            timer.Tick += (s, e) => { if (Game == null) return; Game.Step(); area.Invalidate(); info.Text = Game.Status; if (Game.Over) { SaveBest(); SyncCursor(false); } };
            timer.Start();
            DwmGlass.Apply(this, true);
        }

        protected override void OnShown(EventArgs e) { base.OnShown(e); if (Game == null) Start(GameKind.Laser); }

        Button Btn(string t, GameKind k)
        {
            var b = new Button { Text = t, Dock = DockStyle.Fill, FlatStyle = FlatStyle.Flat, ForeColor = Color.White, BackColor = Color.FromArgb(242, 140, 56), Font = new Font("Segoe UI Semibold", 9.5f) };
            b.FlatAppearance.BorderSize = 0;
            b.Click += (s, e) => Start(k);
            return b;
        }

        void Start(GameKind k)
        {
            var breed = mgr.Settings.Cats.Count > 0 ? mgr.Settings.Cats[0] : Sprites.Breeds[0].Name;
            int best = k == GameKind.Laser ? mgr.Settings.BestLaser : k == GameKind.Mice ? mgr.Settings.BestMice : mgr.Settings.BestYarn;
            Game = new GameLogic(k, area.ClientSize.Width, area.ClientSize.Height, Sprites.Get(Sprites.Normalize(breed), 3), best, Environment.TickCount);
            saved = false;
            SyncCursor(false);
        }

        bool saved;
        void SaveBest()
        {
            if (saved) return; saved = true;
            switch (Game.Kind)
            {
                case GameKind.Laser: mgr.Settings.BestLaser = Math.Max(mgr.Settings.BestLaser, Game.Score); break;
                case GameKind.Mice: mgr.Settings.BestMice = Math.Max(mgr.Settings.BestMice, Game.Score); break;
                case GameKind.Yarn: mgr.Settings.BestYarn = Math.Max(mgr.Settings.BestYarn, Game.Score); break;
            }
            mgr.Needs.Played();
            mgr.Settings.Save();
        }

        bool cursorHidden;
        void SyncCursor(bool inside)
        {
            bool hide = inside && Game != null && Game.LaserMode && !Game.Over;
            if (hide && !cursorHidden) { Cursor.Hide(); cursorHidden = true; }
            else if (!hide && cursorHidden) { Cursor.Show(); cursorHidden = false; }
        }

        protected override void OnFormClosed(FormClosedEventArgs e) { SyncCursor(false); timer.Stop(); timer.Dispose(); base.OnFormClosed(e); }

        class DoubleBufferedPanel : Panel { public DoubleBufferedPanel() { DoubleBuffered = true; ResizeRedraw = true; } }
    }

    /// Game rules without any window, so the self-test can play them headless.
    class GameLogic
    {
        public GameKind Kind { get; }
        public int Score { get; private set; }
        public int CatScore { get; private set; }
        public bool Over => ticks >= limit && Kind != GameKind.Yarn || Kind == GameKind.Yarn && yarnDone;
        public int Best { get; }
        readonly int W, H; readonly Bitmap[,] cat; readonly Random rng;
        int ticks; readonly int limit;
        double catX; int facing, anim; double catVy, catY; // catY = height of a pounce
        PointF cursor; int cursorMoved;
        // laser: the pointer is the laser dot; when the pointer rests, the dot wanders by itself
        PointF dot, wander; readonly Queue<float> seenX = new Queue<float>(); int laserCooldown; float lastCatchX = -999; int lastCatchTick = -999;
        public double CatJump => catY;
        public bool LaserMode => Kind == GameKind.Laser;
        // mice
        class M { public double X, Y, V; public bool Dead; public int Poof; }
        readonly List<M> mice = new List<M>();
        // yarn
        double bx, by, bvx, bvy; bool flying, dragging, yarnDone; PointF dragStart; int dragT;
        int CatW => cat[0, 0].Width; int CatH => cat[0, 0].Height;
        double Floor => H - 8;

        public GameLogic(GameKind k, int w, int h, Bitmap[,] catFrames, int best, int seed)
        {
            Kind = k; W = Math.Max(200, w); H = Math.Max(160, h); cat = catFrames; Best = best; rng = new Random(seed);
            limit = k == GameKind.Laser ? 30 * 30 : 60 * 30;
            catX = W / 2.0; dot = new PointF(W * 0.25f, H * 0.6f); cursor = dot;
            bx = W * 0.3; by = H * 0.3;
        }

        public string Status
        {
            get
            {
                string time = Kind == GameKind.Yarn ? "" : $"   {Math.Max(0, (limit - ticks) / 30)} s left";
                string what = Kind == GameKind.Laser ? $"Pounces: {Score}" : Kind == GameKind.Mice ? $"You: {Score}   Cat: {CatScore}" : $"Rally: {Score}";
                return what + time + $"   Best: {Math.Max(Best, Score)}" + (Over ? "   (pick a game to play again)" : "");
            }
        }

        public void MouseMove(Point p) { cursor = p; cursorMoved = ticks; if (dragging) { } }
        public void MouseDown(Point p)
        {
            cursor = p;
            if (Kind == GameKind.Mice && !Over)
                foreach (var m in mice) if (!m.Dead && Math.Abs(m.X - p.X) < 22 && Math.Abs(m.Y - p.Y) < 16) { m.Dead = true; m.Poof = 10; Score++; break; }
            if (Kind == GameKind.Yarn && !yarnDone && Math.Abs(bx - p.X) < 30 && Math.Abs(by - p.Y) < 30) { dragging = true; flying = false; dragStart = p; dragT = ticks; }
        }
        public void MouseUp(Point p)
        {
            if (Kind != GameKind.Yarn || !dragging) return;
            dragging = false; flying = true;
            double dt = Math.Max(1, ticks - dragT);
            bvx = Math.Max(-18, Math.Min(18, (p.X - dragStart.X) / dt * 1.5));
            bvy = Math.Max(-22, Math.Min(6, (p.Y - dragStart.Y) / dt * 1.5));
            bx = p.X; by = p.Y;
        }

        public void Step()
        {
            if (Over) return;
            ticks++; anim++;
            // jump: catY is the height above the floor
            if (catY > 0 || catVy > 0) { catY += catVy; catVy -= 1.2; if (catY <= 0) { catY = 0; catVy = 0; } }
            switch (Kind)
            {
                case GameKind.Laser:
                    if (ticks - cursorMoved < 20) dot = new PointF(Math.Max(6, Math.Min(W - 6, cursor.X)), Math.Max(6, Math.Min((float)Floor - 4, cursor.Y)));
                    else
                    {
                        // pointer resting: the dot glides around by itself
                        float dx = wander.X - dot.X, dy = wander.Y - dot.Y; double dist = Math.Sqrt(dx * dx + dy * dy);
                        if (dist < 6 || wander.IsEmpty) wander = new PointF((float)(rng.NextDouble() * (W - 40) + 20), (float)(H * 0.35 + rng.NextDouble() * (Floor - 10 - H * 0.35)));
                        else { dot.X += (float)(dx / dist * 5); dot.Y += (float)(dy / dist * 5); }
                    }
                    // the cat reacts a moment late, so you can tease it
                    seenX.Enqueue(dot.X); while (seenX.Count > 7) seenX.Dequeue();
                    RunTo(seenX.Peek(), 5.0);
                    if (laserCooldown > 0) laserCooldown--;
                    bool reachable = dot.Y > Floor - CatH - 110;
                    bool moved = Math.Abs(dot.X - lastCatchX) > 60 || ticks - lastCatchTick > 90;
                    if (laserCooldown == 0 && catY == 0 && reachable && moved && Math.Abs(dot.X - catX) < 18)
                    {
                        Score++; catVy = 13; catY = 0.01; laserCooldown = 24; lastCatchX = dot.X; lastCatchTick = ticks;
                        wander = new PointF((float)(dot.X < W / 2 ? W - 60 : 60), dot.Y);
                    }
                    break;
                case GameKind.Mice:
                    if (ticks % 22 == 0 && mice.Count < 8)
                    {
                        bool left = rng.Next(2) == 0;
                        mice.Add(new M { X = left ? -20 : W + 20, Y = H * (0.25 + 0.6 * rng.NextDouble()), V = (left ? 1 : -1) * (3 + rng.NextDouble() * 4) });
                    }
                    M target = null;
                    foreach (var m in mice)
                    {
                        if (m.Dead) { m.Poof--; continue; }
                        m.X += m.V;
                        if (m.Y > H * 0.7 && (target == null || Math.Abs(m.X - catX) < Math.Abs(target.X - catX))) target = m;
                    }
                    if (target != null) { RunTo(target.X, 4.2); if (Math.Abs(target.X - catX) < 16) { target.Dead = true; target.Poof = 10; CatScore++; catVy = 10; catY = 1; } }
                    mice.RemoveAll(m => (m.Dead && m.Poof <= 0) || m.X < -40 || m.X > W + 40);
                    break;
                case GameKind.Yarn:
                    if (dragging) { bx = cursor.X; by = cursor.Y; break; }
                    if (!flying) { RunTo(bx, 3.0); break; }
                    bvy += 0.6; bx += bvx; by += bvy; bvx *= 0.995;
                    if (bx < 12) { bx = 12; bvx = Math.Abs(bvx) * 0.8; }
                    if (bx > W - 12) { bx = W - 12; bvx = -Math.Abs(bvx) * 0.8; }
                    if (by < 12) { by = 12; bvy = Math.Abs(bvy); }
                    RunTo(bx, 5.5);
                    double catTop = Floor - CatH * 0.75;
                    if (bvy > 0 && by >= catTop && by <= catTop + 26 && Math.Abs(bx - catX) < CatW * 0.45)
                    {
                        Score++; catVy = 12; catY = 1;
                        bvy = -(14 + rng.NextDouble() * 4); bvx = (bx - catX) * 0.25 + (rng.NextDouble() - 0.5) * 6;
                    }
                    if (by >= Floor) { by = Floor; flying = false; if (Score > 0) yarnDone = true; bvx = bvy = 0; }
                    break;
            }
        }

        void RunTo(double tx, double sp)
        {
            double d = tx - catX;
            if (Math.Abs(d) > 2) { facing = d >= 0 ? 0 : 1; catX += Math.Sign(d) * Math.Min(Math.Abs(d), sp); }
            catX = Math.Max(CatW / 2.0, Math.Min(W - CatW / 2.0, catX));
        }

        public void Paint(Graphics g)
        {
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.Clear(Color.FromArgb(255, 244, 230));
            using (var floor = new SolidBrush(Color.FromArgb(247, 181, 138))) g.FillRectangle(floor, 0, (float)Floor, W, H);
            bool moving = Kind == GameKind.Yarn ? flying || Math.Abs(bx - catX) > 4 : true;
            Fr f = catY > 0 ? Fr.Fall : moving ? (Fr)((int)Fr.Run0 + (anim / 3) % 4) : Fr.Sit;
            g.InterpolationMode = InterpolationMode.NearestNeighbor; g.PixelOffsetMode = PixelOffsetMode.Half;
            g.DrawImage(cat[facing, (int)f], (float)(catX - CatW / 2.0), (float)(Floor - CatH - catY));
            g.SmoothingMode = SmoothingMode.AntiAlias;
            switch (Kind)
            {
                case GameKind.Laser:
                    using (var glow = new SolidBrush(Color.FromArgb(90, 255, 0, 0))) g.FillEllipse(glow, dot.X - 12, dot.Y - 12, 24, 24);
                    using (var red = new SolidBrush(Color.FromArgb(230, 20, 40))) g.FillEllipse(red, dot.X - 5, dot.Y - 5, 10, 10);
                    if (ticks < 30 * 4)
                        using (var f2 = new Font("Segoe UI", 11f)) using (var b = new SolidBrush(Color.FromArgb(120, 60, 60)))
                            g.DrawString("Move your mouse here: you are the red laser dot. Tease the cat!", f2, b, 14, 12);
                    break;
                case GameKind.Mice:
                    foreach (var m in mice)
                    {
                        if (m.Dead) { using (var p = new Pen(Color.FromArgb(m.Poof * 25, 120, 120, 120), 2)) g.DrawEllipse(p, (float)m.X - 14, (float)m.Y - 10, 28, 20); continue; }
                        Overlays.Mouse(g, (int)m.X - 18, (int)m.Y - 12, 3, m.V < 0, (anim / 4) % 2);
                    }
                    break;
                case GameKind.Yarn:
                    Overlays.Yarn(g, (int)bx, (int)by, 12, anim / 6.0);
                    if (!flying && !dragging && !yarnDone)
                        using (var f2 = new Font("Segoe UI", 11f)) using (var b = new SolidBrush(Color.FromArgb(120, 60, 60)))
                            g.DrawString("Drag the yarn and let go to throw it to your cat", f2, b, 14, 12);
                    break;
            }
            if (Over)
                using (var f2 = new Font("Segoe UI Semibold", 20f)) using (var b = new SolidBrush(Color.FromArgb(59, 47, 99)))
                {
                    string t = Kind == GameKind.Mice ? (Score >= CatScore ? "You win! Meow!" : "The cat wins! :3") : $"Score {Score}" + (Score > Best ? " - new best!" : "");
                    var sz = g.MeasureString(t, f2); g.DrawString(t, f2, b, (W - sz.Width) / 2, H * 0.3f);
                }
        }
    }
}
