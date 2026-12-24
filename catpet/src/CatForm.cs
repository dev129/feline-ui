using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Text;
using System.Windows.Forms;

namespace CatPet
{
    enum CatState { Sit, Walk, Run, Sleep, Meow, Held, Fall, Type, Cover, Alert, Eat, Groom, Hunt, Away, Return }

    /// One cat window. Behaviour from CatPet 1.0 plus v2 reactions (typing, nap, privacy, alerts).
    class CatForm : Form
    {
        const int HeadRoom = 14;                    // logical pixels of headroom for the speech bubble / Zzz
        static readonly Color Key = Color.FromArgb(255, 0, 255);
        static readonly Color Ink = Color.FromArgb(42, 31, 38);

        readonly PetManager mgr;
        readonly Random rng;
        public string Breed { get; private set; }
        int s;
        Bitmap[,] frames;

        public CatState State { get; private set; } = CatState.Fall;
        int stateTicks, animTick, blinkTicks, nextBlink = 90;
        int facing;                            // 0 = right, 1 = left
        double x, y, vx, vy, targetX;
        string bubble; int bubbleTicks;
        bool pressed, dragging; Point pressCursor, pressOffset;
        readonly Queue<Point> recent = new Queue<Point>();
        string lastRenderKey = "";
        Fr frame = Fr.Fall;
        bool lastWasSleep, idleNap;

        public CatForm(PetManager mgr, string breed, int scale, int seed)
        {
            this.mgr = mgr;
            rng = new Random(seed);
            FormBorderStyle = FormBorderStyle.None;
            ShowInTaskbar = false;
            TopMost = true;
            StartPosition = FormStartPosition.Manual;
            BackColor = Key;
            TransparencyKey = Key;
            DoubleBuffered = true;
            Text = "Cat";
            SetBreed(breed);
            SetScale(scale);
            var wa = Screen.PrimaryScreen.WorkingArea;
            var (lo, hi) = Strip(wa);
            x = lo + (hi - lo - Width) * rng.NextDouble();
            y = wa.Bottom - wa.Height * 0.35;
            facing = rng.Next(2);
            Place();
        }

        protected override bool ShowWithoutActivation => true;

        protected override CreateParams CreateParams
        {
            get
            {
                var cp = base.CreateParams;
                cp.ExStyle |= 0x00000080;      // WS_EX_TOOLWINDOW
                cp.ExStyle |= 0x08000000;      // WS_EX_NOACTIVATE
                return cp;
            }
        }

        public void SetBreed(string breed)
        {
            Breed = Sprites.Normalize(breed);
            if (s > 0) frames = Sprites.Get(Breed, s);
            lastRenderKey = "";
            Invalidate();
        }

        public void SetScale(int scale)
        {
            double cx = x + Width / 2.0;
            s = Math.Max(1, scale);
            frames = Sprites.Get(Breed, s);
            ClientSize = new Size(Sprites.W * s, (Sprites.H + HeadRoom) * s);
            Size = ClientSize;
            if (cx > 0) x = cx - Width / 2.0;
            lastRenderKey = "";
            Invalidate();
        }

        Rectangle Area => Screen.FromPoint(new Point((int)(x + Width / 2), (int)(y + Height / 2))).WorkingArea;
        double Ground => Area.Bottom - Height;
        double CenterX => x + Width / 2.0;
        bool Grounded => State != CatState.Fall && State != CatState.Held;

        /// v3: the cat lives in a strip at one bottom corner so it never sits on the desktop icons
        /// (left column) or the middle of the screen.
        public (double lo, double hi) Strip(Rectangle wa)
        {
            double w = Math.Max(wa.Width * 0.26, Width * 5.0);
            switch (mgr.Settings.Corner)
            {
                case "left": return (wa.Left + Math.Min(wa.Width * 0.12, 160), wa.Left + Math.Min(wa.Width * 0.12, 160) + w);
                case "free": return (wa.Left, wa.Right);
                default: return (wa.Right - w, wa.Right);
            }
        }
        public bool AtHome { get { var (lo, hi) = Strip(Area); return x >= lo - 2 && x + Width <= hi + 2; } }
        double HomeTarget(Rectangle wa) { var (lo, hi) = Strip(wa); return lo + Width / 2 + rng.NextDouble() * Math.Max(1, hi - lo - Width); }

        // ---------- v3: living cat ----------
        Want want; int eatTicks; PipRun prey; Rectangle huntArea; bool leaving; int awayEdge; double strokeDist; int strokeTick;
        public bool Leaving => leaving;
        bool OnChase => State == CatState.Hunt || State == CatState.Away || State == CatState.Return;
        public Want Showing => want;
        public void Ask(Want w)
        {
            if (dragging) return;
            want = w;
            if (State == CatState.Sleep) { idleNap = false; }
            if (!AtHome) { targetX = HomeTarget(Area); Go(CatState.Walk, 30 * 12); }
            else Go(CatState.Sit, 30 * 6);
            Say(w == Want.Food ? "Food? :3" : "Play? :3", 30 * 8);
            if (mgr.Settings.Sound && !mgr.Quiet) { if (w == Want.Food) Sprites.Play("meow-hungry"); else Sprites.PlayMeow(); }
        }
        public void ClearWant() { want = Want.None; }
        public void Sulk() { want = Want.None; Say("hmph", 40); Go(CatState.Sleep, 30 * 60); }
        /// Pip showed up: drop everything (except covering a password box or an alert) and chase it.
        /// leave = "send the cat away": the cat chases Pip off-stage and doesn't come back.
        public bool StartHunt(PipRun run, Rectangle area, bool leave = false)
        {
            if (dragging || State == CatState.Cover || State == CatState.Alert) return false;
            if (OnChase && !leave) return false;
            prey = run; huntArea = area; leaving |= leave; idleNap = false; want = Want.None;
            Say(leave ? "!!" : "!", 20); Go(CatState.Hunt, 30 * 40);
            return true;
        }
        void Feed()
        {
            mgr.Needs.Feed(); want = Want.None; eatTicks = 30 * 5;
            Go(CatState.Eat, eatTicks); Say("nom nom", 30 * 3);
            if (mgr.Settings.Sound) Sprites.Play("mrrp");
            mgr.Settings.Save();
        }

        void Place()
        {
            var p = new Point((int)Math.Round(x), (int)Math.Round(y));
            if (Location != p) Location = p;
        }

        void Go(CatState st, int ticks)
        {
            lastWasSleep = State == CatState.Sleep;
            State = st; stateTicks = ticks; animTick = 0;
        }

        void Say(string text, int ticks) { bubble = text; bubbleTicks = ticks; }

        // ---------- v2 reactions (called by PetManager) ----------
        /// Approval alert: run towards screenX (or stay if null), wave and show the text.
        public void Alert(string text, int? screenX, bool jump)
        {
            if (dragging) return;
            if (screenX.HasValue)
            {
                var wa = Area;
                targetX = Math.Max(wa.Left + Width / 2, Math.Min(wa.Right - Width / 2, screenX.Value));
                if (Math.Abs(targetX - CenterX) > 30 * s) { Go(CatState.Run, 30 * 6); Say("!", 20); pendingAlert = text; return; }
            }
            StartAlert(text, jump);
        }
        string pendingAlert;
        void StartAlert(string text, bool jump)
        {
            pendingAlert = null;
            Go(CatState.Alert, 30 * 4);
            Say(text, 30 * 5);
            if (jump) { vy = -5 * s; y = Ground - 1; Go(CatState.Fall, 0); afterFallAlert = text; }
        }
        string afterFallAlert;

        // ---------- behaviour ----------
        public void Step(Point mouse, bool mouseActive)
        {
            var wa = OnChase ? huntArea : Area;
            animTick++;
            if (bubbleTicks > 0 && --bubbleTicks == 0) bubble = null;

            if (dragging)
            {
                State = CatState.Held;
                frame = (animTick / 12) % 2 == 0 ? Fr.Held : Fr.Fall;
                Render();
                return;
            }

            // v2: privacy beats everything, then nap, then typing
            if (Grounded && State != CatState.Alert && State != CatState.Eat && !OnChase)
            {
                if (mgr.PasswordFocused) { if (State != CatState.Cover) { Go(CatState.Cover, 0); bubble = null; } }
                else if (State == CatState.Cover) Go(CatState.Sit, 30);
                else if (mgr.IdleNap)
                {
                    if (State != CatState.Sleep) { Go(CatState.Sleep, int.MaxValue / 2); idleNap = true; }
                }
                else if (idleNap && State == CatState.Sleep) { idleNap = false; Go(CatState.Sit, 60); Say("*yawn*", 40); }
                else if (mgr.Typing && State != CatState.Run) { if (State != CatState.Type) Go(CatState.Type, 0); }
                else if (State == CatState.Type) Go(CatState.Sit, 45);
            }

            double mx = mouse.X - CenterX;
            // follow the pointer anywhere on the cat's screen (it runs along the bottom to the pointer's x)
            bool mouseNear = mouse.X >= wa.Left && mouse.X <= wa.Right && mouse.Y >= wa.Top && mouse.Y < wa.Bottom + 60 * s;
            bool chaseNow = mgr.Settings.Chase && mouseActive && mouseNear && mouse.X >= wa.Left && mouse.X <= wa.Right
                            && State != CatState.Type && State != CatState.Cover && State != CatState.Alert && !OnChase
                            && State != CatState.Eat && !idleNap && want == Want.None;

            switch (State)
            {
                case CatState.Fall:
                    vy += 0.35 * s;
                    x += vx; y += vy; vx *= 0.98;
                    if (x < wa.Left) { x = wa.Left; vx = -vx * 0.5; }
                    if (x > wa.Right - Width) { x = wa.Right - Width; vx = -vx * 0.5; }
                    if (y >= Ground)
                    {
                        y = Ground; vx = vy = 0;
                        if (afterFallAlert != null) { var t = afterFallAlert; afterFallAlert = null; Go(CatState.Alert, 30 * 4); Say(t, 30 * 5); }
                        else { Go(CatState.Sit, 60 + rng.Next(60)); Say("Mrrp!", 30); }
                    }
                    frame = Fr.Fall;
                    break;

                case CatState.Held:
                    Go(CatState.Fall, 0);
                    break;

                case CatState.Eat:
                    y = Ground;
                    frame = (animTick / 6) % 2 == 0 ? Fr.Blink : Fr.Meow;
                    if (--stateTicks <= 0) { Go(CatState.Sit, 60); Say("purr~", 40); if (mgr.Settings.Sound) Sprites.Play("purr"); }
                    break;

                case CatState.Groom:
                    y = Ground;
                    frame = (animTick / 7) % 2 == 0 ? Fr.Cover : Fr.Blink;
                    if (--stateTicks <= 0) Go(CatState.Sit, 60 + rng.Next(60));
                    break;

                case CatState.Hunt:
                    y = wa.Bottom - Height;
                    if (prey == null) { Go(CatState.Sit, 60); break; }
                    {
                        double before = x;
                        bool off = Hunt.Step(ref x, Width, prey, wa.Left, wa.Right, s, out bool close);
                        if (close && prey.Sniffing && bubbleTicks == 0) Say(rng.Next(2) == 0 ? "so close!" : "!!", 25);
                        if (x != before) facing = x > before ? 0 : 1;
                        if (off || --stateTicks <= 0)
                        {
                            awayEdge = prey.ExitEdge; prey = null; bubble = null;
                            Hide();
                            Go(CatState.Away, leaving ? 30 : 30 * (3 + rng.Next(4)));
                        }
                    }
                    frame = (Fr)((int)Fr.Run0 + (animTick / 3) % 4);
                    break;

                case CatState.Away:   // off-stage after the chase
                    if (--stateTicks > 0) break;
                    if (leaving) { mgr.CatLeft(this); return; }
                    x = awayEdge < 0 ? wa.Left - Width : wa.Right;
                    y = wa.Bottom - Height;
                    targetX = HomeTarget(wa);
                    Place(); Show();
                    Go(CatState.Return, 30 * 30);
                    Say(rng.Next(3) == 0 ? "Got it! :3" : rng.Next(2) == 0 ? "next time!" : "it got away", 50);
                    if (rng.Next(3) == 0 && mgr.Settings.Sound && !mgr.Quiet) Sprites.Play("chirp");
                    break;

                case CatState.Return:  // trots back in from the edge it left by
                    y = wa.Bottom - Height;
                    {
                        double d = targetX - CenterX;
                        facing = d >= 0 ? 0 : 1;
                        double sp = 1.1 * s;
                        if (Math.Abs(d) <= sp || --stateTicks <= 0) { x = Math.Max(wa.Left, Math.Min(wa.Right - Width, x)); Go(CatState.Sit, 60 + rng.Next(90)); }
                        else x += Math.Sign(d) * sp;
                    }
                    frame = (Fr)((int)Fr.Walk0 + (animTick / 4) % 4);
                    break;

                case CatState.Sleep:
                    y = Ground;
                    frame = (animTick / 35) % 2 == 0 ? Fr.Sleep0 : Fr.Sleep1;
                    if (!idleNap && --stateTicks <= 0) { Go(CatState.Sit, 90); Say("*yawn*", 40); }
                    break;

                case CatState.Meow:
                    y = Ground;
                    frame = Fr.Meow;
                    if (--stateTicks <= 0) Go(CatState.Sit, 60 + rng.Next(90));
                    break;

                case CatState.Type:
                    y = Ground;
                    frame = (animTick / 4) % 2 == 0 ? Fr.Type0 : Fr.Type1;
                    break;

                case CatState.Cover:
                    y = Ground;
                    frame = Fr.Cover;
                    break;

                case CatState.Alert:
                    y = Ground;
                    frame = (animTick / 8) % 2 == 0 ? Fr.Alert0 : Fr.Alert1;
                    if (--stateTicks <= 0) Go(CatState.Sit, 60);
                    break;

                case CatState.Run:
                    y = Ground;
                    if (chaseNow && pendingAlert == null) { targetX = mouse.X; stateTicks = Math.Max(stateTicks, 30 * 2); }
                    {
                        double d = targetX - CenterX;
                        facing = d >= 0 ? 0 : 1;
                        double sp = 2.0 * s;
                        if (Math.Abs(d) <= sp + 4 * s || --stateTicks <= 0)
                        {
                            if (pendingAlert != null) StartAlert(pendingAlert, false);
                            else
                            {
                                Go(CatState.Sit, 60 + rng.Next(120));
                                if (Math.Abs(d) <= sp + 4 * s && chaseNow) Say("<3", 25);
                            }
                        }
                        else x += Math.Sign(d) * sp;
                    }
                    frame = (Fr)((int)Fr.Run0 + (animTick / 3) % 4);
                    break;

                case CatState.Walk:
                    y = Ground;
                    if (chaseNow) { StartChase(mouse.X); break; }
                    {
                        double d = targetX - CenterX;
                        facing = d >= 0 ? 0 : 1;
                        double sp = 0.45 * s;
                        if (Math.Abs(d) <= sp || --stateTicks <= 0) Go(CatState.Sit, 60 + rng.Next(150));
                        else x += Math.Sign(d) * sp;
                    }
                    frame = (Fr)((int)Fr.Walk0 + (animTick / 6) % 4);
                    break;

                default: // Sit
                    y = Ground;
                    if (chaseNow && Math.Abs(mx) > 10 * s) { StartChase(mouse.X); break; }
                    if (mouseActive && mouseNear) facing = mx >= 0 ? 0 : 1;
                    if (blinkTicks > 0) blinkTicks--;
                    else if (--nextBlink <= 0) { blinkTicks = 5; nextBlink = 60 + rng.Next(120); }
                    frame = blinkTicks > 0 ? Fr.Blink : Fr.Sit;
                    if (--stateTicks <= 0) PickNext(wa);
                    break;
            }

            if (State == CatState.Away) return;
            if (!OnChase) x = Math.Max(wa.Left, Math.Min(wa.Right - Width, x));
            Render();
        }

        void StartChase(int mouseX)
        {
            if (State != CatState.Run) Say("!", 18);
            targetX = mouseX;
            Go(CatState.Run, 30 * 8);
        }

        void PickNext(Rectangle wa)
        {
            double r = rng.NextDouble();
            if (!AtHome) { targetX = HomeTarget(wa); Go(CatState.Walk, 30 * 20); return; }
            if (want != Want.None) { Go(CatState.Sit, 30 * 4); if (rng.Next(3) == 0) Say(want == Want.Food ? "Food? :3" : "Play? :3", 60); return; }
            if (r < 0.45)
            {
                targetX = HomeTarget(wa);
                Go(CatState.Walk, 30 * (6 + rng.Next(10)));
            }
            else if (r < 0.62 || lastWasSleep) Go(CatState.Sit, 30 * (3 + rng.Next(6)));
            else if (r < 0.74) { Go(CatState.Groom, 30 * (3 + rng.Next(4))); }
            else if (r < 0.92) Go(CatState.Sleep, 30 * (20 + rng.Next(40)));
            else
            {
                targetX = HomeTarget(wa);
                Go(CatState.Run, 30 * 4);
            }
        }

        public void ForceState(CatState st)
        {
            var wa = Area;
            switch (st)
            {
                case CatState.Walk: targetX = HomeTarget(wa); Go(st, 150); break;
                case CatState.Run: targetX = HomeTarget(wa); Go(st, 120); break;
                case CatState.Sleep: Go(st, 30 * 30); break;
                case CatState.Meow: DoMeow(); break;
                case CatState.Fall: y = Ground - 100 * s; vy = 0; vx = 2 * s; Go(st, 0); break;
                default: Go(st, 90); break;
            }
        }

        void DoMeow()
        {
            Go(CatState.Meow, 36);
            string[] words = { "Meow!", "Mew!", "Meow~", "Mrrow!" };
            Say(words[rng.Next(words.Length)], 36);
            if (mgr.Settings.Sound) Sprites.PlayMeow();
        }

        // ---------- mouse ----------
        protected override void OnMouseDown(MouseEventArgs e)
        {
            base.OnMouseDown(e);
            if (leaving) return;
            if (e.Button == MouseButtons.Left)
            {
                pressed = true; dragging = false;
                pressCursor = Cursor.Position;
                pressOffset = new Point(pressCursor.X - Location.X, pressCursor.Y - Location.Y);
                recent.Clear();
            }
        }

        protected override void OnMouseMove(MouseEventArgs e)
        {
            base.OnMouseMove(e);
            if (!pressed) { Stroke(e.Location); return; }
            var c = Cursor.Position;
            if (!dragging && (Math.Abs(c.X - pressCursor.X) > 4 || Math.Abs(c.Y - pressCursor.Y) > 4))
            {
                dragging = true; idleNap = false;
                Go(CatState.Held, 0);
                bubble = null;
            }
            if (dragging)
            {
                x = c.X - pressOffset.X; y = c.Y - pressOffset.Y;
                Place();
                recent.Enqueue(c);
                while (recent.Count > 5) recent.Dequeue();
            }
        }

        protected override void OnMouseUp(MouseEventArgs e)
        {
            base.OnMouseUp(e);
            if (e.Button == MouseButtons.Right) { mgr.ShowCatMenu(this, Cursor.Position); return; }
            if (e.Button != MouseButtons.Left || !pressed) return;
            pressed = false;
            if (dragging)
            {
                dragging = false;
                var pts = recent.ToArray();
                vx = vy = 0;
                if (pts.Length >= 2)
                {
                    vx = Math.Max(-12 * s, Math.Min(12 * s, (pts[pts.Length - 1].X - pts[0].X) / (double)(pts.Length - 1)));
                    vy = Math.Max(-8 * s, Math.Min(4 * s, (pts[pts.Length - 1].Y - pts[0].Y) / (double)(pts.Length - 1)));
                }
                Go(CatState.Fall, 0);
            }
            else Tap(e.Location);
        }

        /// Tap: feed when it asks for food, offer games when it wants to play,
        /// otherwise the cat looks up and meows back (a real recorded meow). A sleeping cat wakes up and meows.
        void Tap(Point at)
        {
            if (want == Want.Food) { Feed(); return; }
            if (want == Want.Play) { want = Want.None; mgr.Needs.Played(); Say("yay!", 30); mgr.OpenGames(); return; }
            idleNap = false;
            DoMeow();
        }

        // v3: stroking (moving the pointer over the cat without clicking) makes it purr
        // resting the pointer on the cat (no click) also makes it purr
        protected override void OnMouseHover(EventArgs e) { base.OnMouseHover(e); if (!pressed) Purr(); ResetMouseEventArgs(); }
        int lastPurr = -100000;
        void Purr()
        {
            if (unchecked(Environment.TickCount - lastPurr) < 4000 || !Grounded || State == CatState.Hunt) return;
            lastPurr = Environment.TickCount;
            Say("purr <3", 45);
            if (State != CatState.Sleep) { Go(CatState.Sit, 90); blinkTicks = 40; }
            if (mgr.Settings.Sound && !mgr.Quiet) Sprites.Play("purr");
        }
        void Stroke(Point c)
        {
            if (pressed) return;
            if (unchecked(Environment.TickCount - strokeTick) > 1500) strokeDist = 0;
            strokeTick = Environment.TickCount;
            strokeDist += 1;
            if (strokeDist > 12) { strokeDist = 0; Purr(); }
        }

        // ---------- drawing ----------
        void Render()
        {
            Place();
            string key = $"{frame}|{facing}|{bubble}|{(State == CatState.Sleep ? animTick / 15 : 0)}|{want}|{mgr.Accessory}|{State == CatState.Eat}";
            if (key != lastRenderKey) { lastRenderKey = key; Invalidate(); }
        }

        static int HeadX(Fr f)
        {
            switch (f)
            {
                case Fr.Sit: case Fr.Blink: case Fr.Meow: case Fr.Type0: case Fr.Type1: case Fr.Cover: case Fr.Alert0: case Fr.Alert1: return 22;
                case Fr.Sleep0: case Fr.Sleep1: return 29;
                case Fr.Held: case Fr.Fall: return 20;
                case Fr.Run0: case Fr.Run1: case Fr.Run2: case Fr.Run3: return 30;
                default: return 29;
            }
        }

        static int HeadTop(Fr f)
        {
            switch (f)
            {
                case Fr.Sit: case Fr.Blink: case Fr.Meow: case Fr.Type0: case Fr.Type1: case Fr.Cover: case Fr.Alert0: case Fr.Alert1: return 3;
                case Fr.Sleep0: case Fr.Sleep1: return 18;
                case Fr.Held: case Fr.Fall: return 0;
                default: return 6;
            }
        }

        /// Draws one cat picture the same way the window does (used by --preview for docs/site images).
        public static Bitmap Preview(string breed, int s, Fr frame, int facing, Accessory acc, Want want, bool eating = false, string bubble = null)
        {
            var frames = Sprites.Get(Sprites.Normalize(breed), s);
            var bmp = new Bitmap(Sprites.W * s, (Sprites.H + HeadRoom) * s);
            using (var g = Graphics.FromImage(bmp))
            {
                g.Clear(Color.Transparent);
                g.InterpolationMode = InterpolationMode.NearestNeighbor; g.PixelOffsetMode = PixelOffsetMode.Half;
                g.DrawImageUnscaled(frames[facing, (int)frame], 0, HeadRoom * s);
                int hx = HeadX(frame); if (facing == 1) hx = Sprites.W - hx;
                int top = (HeadRoom + HeadTop(frame)) * s;
                Overlays.Accessory(g, acc, hx * s, top, s, facing);
                int propX = facing == 0 ? bmp.Width - 10 * s : s;
                if (want == Want.Food || eating) Overlays.Bowl(g, propX, bmp.Height, s, want == Want.Food);
                else if (want == Want.Play) Overlays.Yarn(g, propX + 4 * s, bmp.Height - 4 * s, 3 * s, 0.5);
                else Overlays.GroundProp(g, acc, propX, bmp.Height, s);
                if (bubble != null)
                    using (var f = new Font(FontFamily.GenericSansSerif, 5 * s, FontStyle.Bold, GraphicsUnit.Pixel))
                    using (var white = new SolidBrush(Color.White)) using (var ink = new SolidBrush(Ink))
                    {
                        var sz = g.MeasureString(bubble, f); int bw = (int)sz.Width + 2 * s, bh = (int)sz.Height + s;
                        int bx = Math.Max(0, Math.Min(bmp.Width - bw - 1, hx * s - bw / 2)), by = Math.Max(0, top - bh - 3 * s);
                        g.FillRectangle(ink, bx, by, bw, bh); g.FillRectangle(white, bx + s, by + s, bw - 2 * s, bh - 2 * s);
                        g.DrawString(bubble, f, ink, bx + s, by + s / 2);
                    }
            }
            return bmp;
        }

        protected override void OnPaintBackground(PaintEventArgs e) => e.Graphics.Clear(Key);

        protected override void OnPaint(PaintEventArgs e)
        {
            var g = e.Graphics;
            g.InterpolationMode = InterpolationMode.NearestNeighbor;
            g.PixelOffsetMode = PixelOffsetMode.Half;
            g.SmoothingMode = SmoothingMode.None;
            g.TextRenderingHint = TextRenderingHint.SingleBitPerPixelGridFit;
            g.DrawImageUnscaled(frames[facing, (int)frame], 0, HeadRoom * s);

            int hx = HeadX(frame); if (facing == 1) hx = Sprites.W - hx;
            int headTopPx = (HeadRoom + HeadTop(frame)) * s;

            // v3 props: occasion accessory, food bowl, yarn ball
            Overlays.Accessory(g, mgr.Accessory, hx * s, headTopPx, s, facing);
            int groundY = Height;
            int propX = facing == 0 ? Width - 10 * s : s;
            if (want == Want.Food || State == CatState.Eat) Overlays.Bowl(g, propX, groundY, s, want == Want.Food);
            else if (want == Want.Play) Overlays.Yarn(g, propX + 4 * s, groundY - 4 * s, 3 * s, animTick / 10.0);
            else Overlays.GroundProp(g, mgr.Accessory, propX, groundY, s);

            if (State == CatState.Sleep && !dragging)
            {
                int ph = (animTick / 15) % 3;
                using (var br = new SolidBrush(Color.FromArgb(70, 90, 140)))
                    for (int i = 0; i <= ph; i++)
                        using (var f = new Font(FontFamily.GenericSansSerif, (3 + i) * s, FontStyle.Bold, GraphicsUnit.Pixel))
                        {
                            int zx = hx * s + (facing == 0 ? 1 : -1) * (2 + i * 3) * s - (facing == 1 ? 3 * s : 0);
                            int zy = headTopPx - (3 + i * 4) * s;
                            g.DrawString("z", f, br, zx, zy);
                        }
            }

            if (!string.IsNullOrEmpty(bubble))
            {
                using (var f = new Font(FontFamily.GenericSansSerif, 5 * s, FontStyle.Bold, GraphicsUnit.Pixel))
                {
                    var sz = g.MeasureString(bubble, f);
                    int bw = Math.Min(Width - 1, (int)sz.Width + 2 * s), bh = (int)sz.Height + s;
                    int bx = hx * s - bw / 2;
                    bx = Math.Max(0, Math.Min(Width - bw - 1, bx));
                    int by = Math.Max(0, headTopPx - bh - 3 * s);
                    using (var white = new SolidBrush(Color.White))
                    using (var ink = new SolidBrush(Ink))
                    {
                        g.FillRectangle(ink, bx + s, by, bw - 2 * s, bh);
                        g.FillRectangle(ink, bx, by + s, bw, bh - 2 * s);
                        g.FillRectangle(white, bx + s, by + s, bw - 2 * s, bh - 2 * s);
                        int tx = Math.Max(bx + s, Math.Min(bx + bw - 3 * s, hx * s - s));
                        g.FillRectangle(ink, tx, by + bh - s, 2 * s, 2 * s);
                        g.FillRectangle(white, tx + s / 2, by + bh - s, s, s);
                        g.DrawString(bubble, f, ink, new RectangleF(bx + s, by + s / 2, bw - 2 * s, bh), new StringFormat { Trimming = StringTrimming.EllipsisCharacter, FormatFlags = StringFormatFlags.NoWrap });
                    }
                }
            }
        }
    }
}
