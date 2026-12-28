package io.github.dev129.felineui;

import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * New Year sky: fireworks that rise and burst, plus confetti drifting down.
 * Everything comes from the clock and a small hash, so there is nothing to allocate per frame.
 */
final class Fireworks {
    private static final int[] COLS = {0xFFFFD447, 0xFFFF6B9E, 0xFF7BE0A0, 0xFF6FB7E8, 0xFFB28DFF, 0xFFFF8C42};
    private static final int SLOTS = 3, SPARKS = 24, CONFETTI = 36;
    private static final long PERIOD = 2600;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] cx = new float[CONFETTI], cy = new float[CONFETTI], cv = new float[CONFETTI], cs = new float[CONFETTI];
    private int w, h;
    private float u;

    /** w, h: the area to draw in; dp: screen density. */
    void resize(int width, int height, float dp) {
        w = width; h = height; u = dp;
        for (int i = 0; i < CONFETTI; i++) {
            cx[i] = frac(i * 12.9898f) * w; cy[i] = frac(i * 78.233f) * h;
            cv[i] = (14 + frac(i * 3.71f) * 26) * dp; cs[i] = (2.2f + frac(i * 9.1f) * 2.2f) * dp;
        }
    }

    private static float frac(float x) { double s = Math.sin(x) * 43758.5453; return (float) (s - Math.floor(s)); }

    /** Rockets and bursts, kept above skyH. */
    void bursts(Canvas c, long now, float skyH) {
        if (w <= 0) return;
        for (int s = 0; s < SLOTS; s++) {
            long t = now + s * (PERIOD / SLOTS);
            long cycle = t / PERIOD;
            float ph = (t % PERIOD) / (float) PERIOD;
            float seed = cycle * 7.13f + s * 1.91f;
            float bx = (0.15f + frac(seed) * 0.7f) * w, by = (0.12f + frac(seed + 3.3f) * 0.55f) * skyH;
            int col = COLS[(int) (frac(seed + 5.7f) * COLS.length) % COLS.length];
            if (ph < 0.3f) {   // rocket rising
                float k = ph / 0.3f;
                float y = skyH + (by - skyH) * (1 - (1 - k) * (1 - k));
                p.setColor(0xFFFFF1D6);
                c.drawCircle(bx, y, 2.2f * u, p);
                p.setColor(0x66FFF1D6);
                c.drawCircle(bx, y + 6 * u, 1.4f * u, p);
            } else {           // burst: sparks fly out, fall a little and fade
                float k = (ph - 0.3f) / 0.7f;
                float rad = (1 - (1 - k) * (1 - k)) * Math.min(w, skyH) * 0.26f;
                int a = (int) (255 * (1 - k * k));
                int a2 = a / 3;
                for (int i = 0; i < SPARKS; i++) {
                    double ang = i * Math.PI * 2 / SPARKS + seed;
                    float dx = (float) Math.cos(ang), dy = (float) Math.sin(ang), drop = k * k * 30 * u;
                    float x = bx + dx * rad, y = by + dy * rad + drop;
                    p.setColor((a2 << 24) | (col & 0x00FFFFFF));   // short fading trail
                    c.drawCircle(bx + dx * rad * 0.82f, by + dy * rad * 0.82f + drop * 0.8f, (2.2f - k) * u, p);
                    p.setColor((a << 24) | (col & 0x00FFFFFF));
                    c.drawCircle(x, y, (3.2f - k * 1.6f) * u, p);
                }
                if (k < 0.15f) { p.setColor(0xCCFFFFFF); c.drawCircle(bx, by, 5 * u * (1 - k / 0.15f), p); }
            }
        }
    }

    /** Confetti drifting down to y = fall. */
    void confetti(Canvas c, long now, long dtMs, float fall) {
        if (w <= 0) return;
        float dt = Math.min(0.1f, dtMs / 1000f);
        for (int i = 0; i < CONFETTI; i++) {
            cy[i] += cv[i] * dt;
            cx[i] += (float) Math.sin(now / 700.0 + i) * 10 * u * dt;
            if (cy[i] > fall) { cy[i] = -8 * u; cx[i] = frac(i + now * 0.001f) * w; }
            float flip = Math.abs((float) Math.cos(now / 260.0 + i * 1.7));   // pieces turn over as they fall
            p.setColor(COLS[i % COLS.length]);
            float hw = cs[i] * (0.25f + 0.75f * flip), hh = cs[i] * 0.55f;
            c.drawRect(cx[i] - hw, cy[i] - hh, cx[i] + hw, cy[i] + hh, p);
        }
    }
}
