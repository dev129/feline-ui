package io.github.dev129.felineui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

import java.util.Calendar;
import java.util.Random;

/** Home screen scene: sky that follows the time of day, a floor, and the cat living on it. */
final class WallpaperRenderer {
    private final CatState state;
    private final Context ctx;
    private boolean night, lastDark;
    private final Paint sky = new Paint(), floor = new Paint(), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    CatActor cat;
    private Bitmap[] frames;
    private SmoothCat smooth;
    private int w, h, skyHour = -1;
    private float floorY, dp;
    private boolean xmas, ny;
    private final Fireworks fireworks = new Fireworks();
    private final Random rnd = new Random(3);
    private float[] sx, sy, sv;

    WallpaperRenderer(Context c) { this(c, new CatState(c)); }

    /** Studio preview passes its draft settings here. */
    WallpaperRenderer(Context c, CatState s) { ctx = c; state = s; dp = c.getResources().getDisplayMetrics().density; }

    private int lastKey = -1;

    /** Studio changed something: rebuild sky and cat. */
    void refresh() { if (w > 0) resize(w, h, android.os.SystemClock.uptimeMillis()); }

    /** Studio preview draws a smaller cat. */
    float scale = 1f;

    void resize(int width, int height, long now) {
        w = width; h = height;
        cat = new CatActor(Math.max(2, state.size()) * dp * 1.2f * scale, now);
        floorY = h * 0.80f - cat.h;
        cat.x = w * 0.5f - cat.w / 2f;
        cat.y = floorY;
        sx = new float[50]; sy = new float[50]; sv = new float[50];
        for (int i = 0; i < 50; i++) { sx[i] = rnd.nextFloat() * w; sy[i] = rnd.nextFloat() * h; sv[i] = 18 + rnd.nextFloat() * 40; }
        fireworks.resize(w, h, dp);
        skyHour = -1;
        reload();
    }

    void reload() { xmas = state.christmas(); ny = state.newYear(); skyHour = -1; makeSky(); }

    /**
     * Dark mode on = night scene, light mode = day scene (like the Windows Christmas wallpaper).
     * Android 8/9 have no dark mode, so there (with "Like my phone") the sky follows the clock.
     */
    private boolean wantNight(int hr) {
        int sc = state.scene();
        if (sc != 0) return sc == 3;
        if (state.look() != Look.AUTO || android.os.Build.VERSION.SDK_INT >= 29) return Look.dark(ctx, state);
        return hr >= 19 || hr < 6;
    }

    boolean animated() { return xmas || ny || cat.moving(); }

    void touch(float x, float y, long now) {
        if (cat == null) return;
        if (cat.hit(x, y)) { cat.meow(now); return; }
        cat.touched(now);
        cat.walkTo(CatActor.clamp(x - cat.w / 2f, 0, w - cat.w), true, now);
    }

    private void makeSky() {
        int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        skyHour = hr;
        night = wantNight(hr);
        boolean sunset = state.scene() == 2 || (state.scene() == 0 && !night && state.look() == Look.AUTO && android.os.Build.VERSION.SDK_INT < 29 && hr >= 17);
        int top, bottom;
        if (night) { top = 0xFF0E1230; bottom = 0xFF2D2350; }
        else if (sunset) { top = 0xFF5B3C88; bottom = 0xFFF28C38; }
        else { top = 0xFF7EC8F2; bottom = 0xFFFDE7C8; }
        sky.setShader(new LinearGradient(0, 0, 0, Math.max(1, h), top, bottom, Shader.TileMode.CLAMP));
        floor.setColor(xmas ? (night ? 0xFFB9C3DA : 0xFFF1F4FA) : (night ? 0xFF2A3A2E : 0xFF9BC47A));
        frames = CatArt.frames(state.breed(), state.hat(), night);
        smooth = SmoothCat.pick(state, night);
    }

    long draw(Canvas c, long now, long dtMs) {
        if (cat == null) return 1000;
        boolean d = Look.dark(ctx, state);
        int key = state.scene() * 31 + state.breed() * 7 + (state.christmasOn() ? 1 : 0) + (state.newYearOn() ? 2 : 0) + state.catStyle() * 1000;
        if (d != lastDark || key != lastKey) { lastDark = d; lastKey = key; skyHour = -1; xmas = state.christmas(); ny = state.newYear(); }
        cat.speedMul = state.speedMul();
        if (skyHour != Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) makeSky();
        c.drawRect(0, 0, w, h, sky);
        c.drawRect(0, h * 0.80f, w, h, floor);
        cat.tick(now, dtMs, 0, w - cat.w, floorY, state.hungry(), CatState.isNight(), dp);
        cat.smooth = smooth;
        if (ny) fireworks.bursts(c, now, h * 0.6f);   // bursts behind the cat
        cat.draw(c, frames, now);
        if (ny) fireworks.confetti(c, now, dtMs, h * 0.8f);   // confetti in front
        if (xmas) {
            dot.setColor(0xE6FFFFFF);
            float dt = dtMs / 1000f;
            for (int i = 0; i < sx.length; i++) {
                sy[i] += sv[i] * dt;
                if (sy[i] > h * 0.8f) { sy[i] = -4; sx[i] = rnd.nextFloat() * w; }
                c.drawCircle(sx[i], sy[i], 2 + (i % 3), dot);
            }
        }
        if (ny) return 50;
        if (smooth != null) return Math.min(xmas ? 66 : 1000, cat.frameDelay());
        if (cat.moving()) return 66;
        return xmas ? 120 : cat.frameDelay();
    }
}
