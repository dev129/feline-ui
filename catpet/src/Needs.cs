using System;

namespace CatPet
{
    enum Want { None, Food, Play }

    /// The living-cat part: hunger and play grow with ACTIVE minutes (time the user is actually at
    /// the PC, measured with GetLastInputInfo, never which key). The cat only asks when it is allowed
    /// to (not muted / do-not-disturb / full-screen or presentation).
    class NeedsEngine
    {
        readonly Settings s;
        public Want Wanting { get; private set; }
        public int AsksLeft { get; private set; }
        double sinceAsk;               // active minutes since the last ask
        double sulk;                   // minutes the play request has been ignored
        public event Action<Want> Ask; // cat should show the bubble now
        public event Action Sulk;      // play ignored: cat sulks and naps

        public NeedsEngine(Settings s) { this.s = s; }

        /// Call about once per second. activeSeconds = seconds of user activity since the last call.
        public void Tick(double activeSeconds, double elapsedSeconds, bool quiet)
        {
            if (!s.Needs) { Wanting = Want.None; return; }
            double am = activeSeconds / 60.0;
            s.ActiveSinceMeal += am; s.ActiveSincePlay += am;
            if (Wanting == Want.None)
            {
                if (quiet) return;
                if (s.ActiveSinceMeal >= s.HungerMinutes) Start(Want.Food);
                else if (s.ActiveSincePlay >= s.PlayMinutes) Start(Want.Play);
                return;
            }
            sinceAsk += am;
            if (Wanting == Want.Play)
            {
                sulk += elapsedSeconds / 60.0;
                if (sulk >= 5) { Wanting = Want.None; s.ActiveSincePlay = s.PlayMinutes * 0.5; Sulk?.Invoke(); return; }
            }
            if (!quiet && AsksLeft > 0 && sinceAsk >= 15) { sinceAsk = 0; AsksLeft--; Ask?.Invoke(Wanting); }
        }

        void Start(Want w) { Wanting = w; AsksLeft = 2; sinceAsk = 0; sulk = 0; Ask?.Invoke(w); }

        public void Feed() { s.ActiveSinceMeal = 0; s.ActiveSincePlay = Math.Max(s.ActiveSincePlay, s.PlayMinutes * 0.9); if (Wanting == Want.Food) Wanting = Want.None; }
        public void Played() { s.ActiveSincePlay = 0; if (Wanting == Want.Play) Wanting = Want.None; }
    }
}
