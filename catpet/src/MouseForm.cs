using System;
using System.Drawing;
using System.Windows.Forms;

namespace CatPet
{
    /// Pip the mouse: runs along the ground strip; the cat chases it. Original character.
    class MouseForm : Form
    {
        static readonly Color Key = Color.FromArgb(255, 0, 255);
        readonly int s; readonly bool left; double x; readonly double speed; int tick;
        public bool Caught { get; private set; }
        public bool Gone { get; private set; }
        public double CenterX => x + Width / 2.0;

        public MouseForm(Rectangle area, double startX, bool runLeft, int scale)
        {
            s = Math.Max(2, scale); left = runLeft; x = startX; speed = (runLeft ? -1 : 1) * 2.6 * s;
            FormBorderStyle = FormBorderStyle.None; ShowInTaskbar = false; TopMost = true; StartPosition = FormStartPosition.Manual;
            BackColor = Key; TransparencyKey = Key; DoubleBuffered = true; Text = "Pip";
            ClientSize = new Size(12 * s, 8 * s);
            Location = new Point((int)x, area.Bottom - Height);
            Area = area;
        }
        Rectangle Area;
        protected override bool ShowWithoutActivation => true;
        protected override CreateParams CreateParams { get { var cp = base.CreateParams; cp.ExStyle |= 0x80 | 0x08000000 | 0x20; return cp; } } // toolwindow, noactivate, click-through

        /// returns false when the mouse has left the area
        public bool Step()
        {
            if (Gone) return false;
            tick++;
            x += speed * (tick % 40 < 30 ? 1 : 0.4);
            Location = new Point((int)x, Area.Bottom - Height);
            if (tick % 4 == 0) Invalidate();
            if (x < Area.Left - Width || x > Area.Right) { Gone = true; return false; }
            return true;
        }

        public void Catch() { Caught = true; Gone = true; }

        protected override void OnPaintBackground(PaintEventArgs e) => e.Graphics.Clear(Key);
        protected override void OnPaint(PaintEventArgs e) => Overlays.Mouse(e.Graphics, 0, 0, s, left, (tick / 4) % 2);
    }
}
