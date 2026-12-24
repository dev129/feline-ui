using System;
using System.Collections.Generic;

namespace CatPet
{
    /// Pip's run across the screen, as plain numbers (no windows), so the self-test can play it.
    /// Pip enters at one edge, darts across, stops to sniff, doubles back, then dashes off an edge.
    class PipRun
    {
        public double X;                 // left edge of Pip, screen px
        public readonly double W;        // Pip width
        public bool Left { get; private set; }
        public bool Gone { get; private set; }
        public bool Sniffing => pause > 0;
        public int ExitEdge { get; }     // -1 = leaves by the left edge, +1 = right edge
        public int Turns { get; private set; }
        public double CenterX => X + W / 2;

        readonly double lo, hi, s;
        readonly List<double> legs = new List<double>();
        int leg, pause, boost, tick;
        readonly Random rng;

        /// Normal run: enters from one edge, roams, leaves by the far edge.
        public static PipRun Roam(double areaLeft, double areaRight, int scale, bool fromRight, Random rng)
        {
            double w = 12 * Math.Max(2, scale), width = areaRight - areaLeft;
            double start = fromRight ? areaRight : areaLeft - w;
            var r = new PipRun(areaLeft, areaRight, scale, start, fromRight ? -1 : 1, rng);
            double F(double f) => fromRight ? areaRight - width * f : areaLeft + width * f;
            r.legs.Add(F(0.62 + 0.14 * rng.NextDouble()));          // dart most of the way across
            r.legs.Add(F(0.30 + 0.12 * rng.NextDouble()));          // double back
            r.legs.Add(F(0.55 + 0.10 * rng.NextDouble()));          // and again
            r.legs.Add(fromRight ? areaLeft - w * 2 : areaRight + w);  // dash off the far edge
            return r;
        }

        /// "Send the cat away": Pip pops out next to the cat, feints, then runs off the nearest edge.
        public static PipRun Lure(double areaLeft, double areaRight, int scale, double catCenterX, Random rng)
        {
            double w = 12 * Math.Max(2, scale), s = Math.Max(2, scale);
            int edge = catCenterX - areaLeft < areaRight - catCenterX ? -1 : 1;
            double start = Math.Max(areaLeft, Math.Min(areaRight - w, catCenterX - edge * 30 * s));
            var r = new PipRun(areaLeft, areaRight, scale, start, edge, rng);
            r.legs.Add(Math.Max(areaLeft, Math.Min(areaRight - w, start - edge * 14 * s)));   // tiny feint the other way
            r.legs.Add(edge < 0 ? areaLeft - w * 2 : areaRight + w);
            r.pause = 15;   // freezes for half a second when it sees the cat
            return r;
        }

        PipRun(double areaLeft, double areaRight, int scale, double startX, int exitEdge, Random rng)
        {
            lo = areaLeft; hi = areaRight; s = Math.Max(2, scale); W = 12 * s; X = startX; ExitEdge = exitEdge; this.rng = rng;
            Left = exitEdge < 0;
        }

        public void Startle() { if (pause > 0) pause = 0; boost = 24; }

        /// one 33 ms tick; returns false once Pip has left the screen
        public bool Step()
        {
            if (Gone) return false;
            tick++;
            if (pause > 0) { pause--; return true; }
            double target = legs[leg];
            bool last = leg == legs.Count - 1;
            double sp = (last ? 3.6 : 3.0) * s * (boost > 0 ? 1.4 : 1.0);
            if (boost > 0) boost--;
            double d = target - X;
            bool wasLeft = Left;
            Left = d < 0;
            if (Left != wasLeft && tick > 1) Turns++;
            if (Math.Abs(d) <= sp)
            {
                X = target;
                if (last) { Gone = true; return false; }
                leg++;
                pause = 18 + rng.Next(22);   // stop and sniff
            }
            else X += Math.Sign(d) * sp;
            return true;
        }
    }

    /// How a cat moves while hunting Pip. Plain numbers too.
    static class Hunt
    {
        public const double CatSpeed = 2.7;   // times scale; Pip runs 3.0, dashes 3.6

        /// Moves the cat one tick. Returns true once the cat itself has run off Pip's exit edge.
        public static bool Step(ref double catX, double catW, PipRun pip, double areaLeft, double areaRight, double s, out bool close)
        {
            close = false;
            double cx = catX + catW / 2, sp = CatSpeed * s;
            if (!pip.Gone)
            {
                double d = pip.CenterX - cx;
                if (Math.Abs(d) < 10 * s) { close = true; if (pip.Sniffing) pip.Startle(); }
                if (Math.Abs(d) > 4 * s) catX += Math.Sign(d) * Math.Min(sp, Math.Abs(d) - 4 * s);
                return false;
            }
            // Pip is gone: follow it out of the same edge
            catX += pip.ExitEdge * sp * 1.15;
            return pip.ExitEdge < 0 ? catX + catW < areaLeft : catX > areaRight;
        }
    }
}
