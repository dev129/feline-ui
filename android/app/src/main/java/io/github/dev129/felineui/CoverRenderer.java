package io.github.dev129.felineui;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.BatteryManager;
import android.text.format.DateFormat;

import java.util.Calendar;
import java.util.Date;
import java.util.Random;

/**
 * Cat Cover: black (OLED friendly) scene with the time and the cat. Battery = the cat's energy.
 * While charging the cat eats from its bowl (kibble, then milk, switching every few minutes);
 * at 100% it has a full tummy and naps. Not charging: it naps.
 */
final class CoverRenderer {
    private final Context ctx;
    private final CatState state;
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG),
            fill = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private CatActor cat;
    private Bitmap[] frames;
    private SmoothCat smooth;
    private final Paint bowl = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path path = new android.graphics.Path();
    private int w, h, battery = -1;
    private boolean charging;
    private long batteryAt;
    private float[] snowX, snowY, snowV;
    private final float[] starX = new float[40], starY = new float[40];
    private final Random rnd = new Random(7);
    private boolean xmas, ny;
    private final Fireworks fireworks = new Fireworks();

    CoverRenderer(Context c) {
        ctx = c;
        state = new CatState(c);
        text.setColor(Color.WHITE);
        text.setTextAlign(Paint.Align.CENTER);
        small.setColor(0xB3FFFFFF);
        small.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < starX.length; i++) { starX[i] = rnd.nextFloat(); starY[i] = rnd.nextFloat() * 0.55f; }
    }

    void resize(int width, int height, long now) {
        w = width; h = height;
        float px = Math.min(w, h) * 0.55f / CatArt.W;
        cat = new CatActor(px, now);
        cat.set(CatActor.SLEEP, now);
        reload();
        text.setTextSize(Math.min(w, h) * 0.2f);
        small.setTextSize(Math.min(w, h) * 0.045f);
        snowX = new float[60]; snowY = new float[60]; snowV = new float[60];
        for (int i = 0; i < 60; i++) { snowX[i] = rnd.nextFloat() * w; snowY[i] = rnd.nextFloat() * h; snowV[i] = 20 + rnd.nextFloat() * 50; }
        fireworks.resize(w, h, ctx.getResources().getDisplayMetrics().density);
    }

    void reload() { xmas = state.christmas(); ny = state.newYear(); frames = CatArt.frames(state.breed(), state.hat(), true); smooth = SmoothCat.pick(state, true); }

    boolean animated() { return xmas || ny || charging || smooth != null; }

    boolean charging() { return charging; }

    long frameMs() { return smooth != null || ny ? 50 : 100; }

    int battery() { return battery; }

    /** Battery is read again now (charger plugged in or out). */
    void batteryChanged() { batteryAt = 0; }

    /** Self test only: pretend the battery is at pct and (not) charging. */
    void fakeBattery(int pct, boolean plugged) { battery = pct; charging = plugged; batteryAt = Long.MAX_VALUE / 2; }

    /** Tap on the cover: meow if the cat was hit. */
    boolean tap(float x, float y, long now) {
        if (cat == null || !cat.hit(x, y)) return false;
        cat.meow(now);
        Sfx.meow(ctx);
        return true;
    }

    private void readBattery() {
        Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) return;
        int lvl = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        battery = lvl < 0 ? -1 : Math.round(lvl * 100f / Math.max(1, sc));
        int st = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                || st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
    }

    void draw(Canvas c, long now, long dtMs) {
        if (cat == null) return;
        if (batteryAt < Long.MAX_VALUE / 4 && (now - batteryAt > (charging ? 10000 : 30000) || battery < 0 || batteryAt == 0)) { readBattery(); batteryAt = now; }
        c.drawColor(Color.BLACK);
        // move the whole scene a little every minute so nothing burns into the screen
        long minute = System.currentTimeMillis() / 60000;
        float ox = (float) Math.sin(minute * 1.7) * w * 0.03f, oy = (float) Math.cos(minute * 1.3) * h * 0.02f;

        dot.setColor(0x55FFFFFF);
        for (int i = 0; i < starX.length; i++) c.drawCircle(starX[i] * w + ox, starY[i] * h + oy, 1.6f, dot);
        if (ny) fireworks.bursts(c, now, h * 0.5f);   // behind the clock

        Date d = new Date();
        String time = DateFormat.getTimeFormat(ctx).format(d);
        String date = DateFormat.format("EEEE, d MMMM", d).toString();
        float cx = w / 2f + ox;
        c.drawText(time, cx, h * 0.25f + oy, text);
        c.drawText(date, cx, h * 0.25f + oy + small.getTextSize() * 1.6f, small);

        // the cat: eating while charging, napping when full or unplugged
        boolean full = battery >= 100;
        boolean eat = charging && !full;
        if (cat.state == CatActor.SIT || (eat && cat.state == CatActor.SLEEP) || (!eat && cat.state == CatActor.EAT))
            cat.set(eat ? CatActor.EAT : CatActor.SLEEP, now);
        cat.smooth = smooth;
        cat.tick(now, dtMs, 0, w, 0, false, true, 1);
        float bw = Math.min(w, h) * 0.24f, bh = bw * 0.36f;
        cat.x = cx - cat.w / 2f;
        cat.y = h * 0.52f + oy - cat.h / 2f;
        cat.draw(c, frames, now);
        boolean milk = (System.currentTimeMillis() / 180000) % 2 == 1;   // kibble, then milk, every 3 minutes
        if (eat) drawBowl(c, cx + cat.w * 0.02f, cat.y + cat.h * (smooth != null ? 0.70f : 0.76f), bw, bh, milk, now);

        // energy bar = battery
        float ew = Math.min(w, h) * 0.62f, eh = Math.max(10, Math.min(w, h) * 0.028f), ex = cx - ew / 2f, ey = h * 0.78f + oy;
        int pct = Math.max(0, battery);
        bar.setColor(0x33FFFFFF);
        r.set(ex, ey, ex + ew, ey + eh);
        c.drawRoundRect(r, eh / 2, eh / 2, bar);
        int col = CatState.batteryColor(pct);   // 0-20 red, 21-80 yellow, 81-100 green
        bar.setColor(col);
        float fw = Math.max(eh, ew * pct / 100f);
        if (charging && !full) {   // a soft shimmer moving along the bar while it fills
            float sh = (now % 1800) / 1800f;
            bar.setShader(new android.graphics.LinearGradient(ex + fw * (sh - 0.3f), 0, ex + fw * sh, 0,
                    col, 0xFFFFFFFF & (col | 0x00404040), android.graphics.Shader.TileMode.MIRROR));
        }
        r.set(ex, ey, ex + fw, ey + eh);
        c.drawRoundRect(r, eh / 2, eh / 2, bar);
        bar.setShader(null);
        String line;
        if (battery < 0) line = "";
        else if (charging && full) line = "Energy 100% · full tummy, nap time 💤";
        else if (charging) line = "⚡ Energy " + battery + "% · " + (milk ? "drinking milk 🥛" : "eating kibble 🐟");
        else line = "Energy " + battery + "%" + (battery <= 20 ? " · I'm hungry, plug me in 🔌" : "");
        c.drawText(line, cx, ey + eh + small.getTextSize() * 1.7f, small);

        if (ny) {
            fireworks.confetti(c, now, dtMs, h);
            c.drawText(CatState.newYearLine(CatState.today()), cx, h * 0.93f + oy, small);
        }
        if (xmas) {
            Calendar cal = CatState.today();
            int day = cal.get(Calendar.DAY_OF_MONTH);
            if (cal.get(Calendar.MONTH) == Calendar.DECEMBER && (day == 24 || day == 25))
                c.drawText("Merry Christmas 🎄", cx, h * 0.93f + oy, small);
            dot.setColor(0xDDFFFFFF);
            float dt = dtMs / 1000f;
            for (int i = 0; i < snowX.length; i++) {
                snowY[i] += snowV[i] * dt;
                snowX[i] += (float) Math.sin((now / 900.0) + i) * 8 * dt;
                if (snowY[i] > h) { snowY[i] = -4; snowX[i] = rnd.nextFloat() * w; }
                c.drawCircle(snowX[i], snowY[i], 2 + (i % 3), dot);
            }
        }
    }

    /** A blue bowl with kibble or milk; little crumbs / drops pop up while the cat eats. */
    private void drawBowl(Canvas c, float cx, float top, float bw, float bh, boolean milk, long now) {
        float x0 = cx - bw / 2f, x1 = cx + bw / 2f;
        // contents
        bowl.setColor(milk ? 0xFFF7F4EE : 0xFFB0703A);
        r.set(x0 + bw * 0.1f, top - bh * 0.12f, x1 - bw * 0.1f, top + bh * 0.4f);
        c.drawOval(r, bowl);
        if (!milk) {
            bowl.setColor(0xFF8A5228);
            for (int i = 0; i < 7; i++) c.drawCircle(x0 + bw * (0.22f + i * 0.09f), top + bh * (0.06f + (i % 2) * 0.12f), bh * 0.09f, bowl);
        }
        // bowl
        path.reset();
        path.moveTo(x0, top + bh * 0.12f);
        path.lineTo(x1, top + bh * 0.12f);
        path.lineTo(x1 - bw * 0.12f, top + bh);
        path.lineTo(x0 + bw * 0.12f, top + bh);
        path.close();
        bowl.setColor(0xFF5B8DEF);
        c.drawPath(path, bowl);
        bowl.setColor(0xFF84A9F5);
        r.set(x0, top, x1, top + bh * 0.26f);
        c.drawRoundRect(r, bh * 0.13f, bh * 0.13f, bowl);
        // paw print on the bowl
        bowl.setColor(0xFFFFFFFF);
        float px = cx, py = top + bh * 0.62f, u = bh * 0.09f;
        c.drawCircle(px, py, u * 1.3f, bowl);
        c.drawCircle(px - u * 1.6f, py - u * 1.4f, u * 0.6f, bowl);
        c.drawCircle(px, py - u * 2f, u * 0.6f, bowl);
        c.drawCircle(px + u * 1.6f, py - u * 1.4f, u * 0.6f, bowl);
        // crumbs or drops hopping
        float t = (now % 900) / 900f;
        bowl.setColor(milk ? 0xE6FFFFFF : 0xFFC9874A);
        for (int i = 0; i < 3; i++) {
            float k = (t + i / 3f) % 1f;
            float hx = cx + (i - 1) * bw * 0.16f, hy = top - bh * 0.2f - (float) Math.sin(k * Math.PI) * bh * 0.5f;
            c.drawCircle(hx, hy, bh * 0.06f * (1 - k * 0.5f), bowl);
        }
    }
}
