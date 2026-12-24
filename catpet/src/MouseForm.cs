using System;
using System.Drawing;
using System.Windows.Forms;

namespace CatPet
{
    /// Pip the mouse: roams along the bottom of the screen and the cat chases it off-stage. Original character.
    class MouseForm : Form
    {
        static readonly Color Key = Color.FromArgb(255, 0, 255);
        readonly int s; int tick;
        public PipRun Run { get; }
        public Rectangle Area { get; }
        public bool Gone => Run.Gone;
        public double CenterX => Run.CenterX;

        public MouseForm(Rectangle area, PipRun run, int scale)
        {
            s = Math.Max(2, scale); Run = run; Area = area;
            FormBorderStyle = FormBorderStyle.None; ShowInTaskbar = false; TopMost = true; StartPosition = FormStartPosition.Manual;
            BackColor = Key; TransparencyKey = Key; DoubleBuffered = true; Text = "Pip";
            ClientSize = new Size(12 * s, 8 * s);
            Location = new Point((int)run.X, area.Bottom - Height);
        }
        protected override bool ShowWithoutActivation => true;
        protected override CreateParams CreateParams { get { var cp = base.CreateParams; cp.ExStyle |= 0x80 | 0x08000000 | 0x20; return cp; } } // toolwindow, noactivate, click-through

        /// returns false when Pip has left the screen
        public bool Step()
        {
            tick++;
            bool alive = Run.Step();
            var p = new Point((int)Run.X, Area.Bottom - Height);
            if (Location != p) Location = p;
            if (tick % 4 == 0) Invalidate();
            return alive;
        }

        protected override void OnPaintBackground(PaintEventArgs e) => e.Graphics.Clear(Key);
        protected override void OnPaint(PaintEventArgs e) => Overlays.Mouse(e.Graphics, 0, 0, s, Run.Left, Run.Sniffing ? 0 : (tick / 4) % 2);
    }
}
