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

/** Cat Cover: black (OLED friendly) scene with a sleeping cat, the time, and the battery as a milk bowl. */
final class CoverRenderer {
    private final Context ctx;
    private final CatState state;
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG),
            fill = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private CatActor cat;
    private Bitmap[] frames;
    private int w, h, battery = -1;
    private boolean charging;
    private long batteryAt;
    private float[] snowX, snowY, snowV;
    private final float[] starX = new float[40], starY = new float[40];
    private final Random rnd = new Random(7);
    private boolean xmas;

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
    }

    void reload() { xmas = state.christmas(); frames = CatArt.frames(state.breed(), xmas, true); }

    boolean animated() { return xmas; }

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
        charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
    }

    void draw(Canvas c, long now, long dtMs) {
        if (cat == null) return;
        if (now - batteryAt > 30000 || battery < 0) { readBattery(); batteryAt = now; }
        c.drawColor(Color.BLACK);
        // move the whole scene a little every minute so nothing burns into the screen
        long minute = System.currentTimeMillis() / 60000;
        float ox = (float) Math.sin(minute * 1.7) * w * 0.03f, oy = (float) Math.cos(minute * 1.3) * h * 0.02f;

        dot.setColor(0x55FFFFFF);
        for (int i = 0; i < starX.length; i++) c.drawCircle(starX[i] * w + ox, starY[i] * h + oy, 1.6f, dot);

        Date d = new Date();
        String time = DateFormat.getTimeFormat(ctx).format(d);
        String date = DateFormat.format("EEEE, d MMMM", d).toString();
        float cx = w / 2f + ox;
        c.drawText(time, cx, h * 0.25f + oy, text);
        c.drawText(date, cx, h * 0.25f + oy + small.getTextSize() * 1.6f, small);

        // cat napping above the bowl; after a meow it goes back to sleep
        if (cat.state == CatActor.SIT) cat.set(CatActor.SLEEP, now);
        cat.tick(now, dtMs, 0, w, 0, false, true, 1);
        cat.x = cx - cat.w / 2f;
        cat.y = h * 0.52f + oy - cat.h / 2f;
        cat.draw(c, frames, now);

        // milk bowl = battery
        float bw = Math.min(w, h) * 0.34f, bh = bw * 0.32f, bx = cx - bw / 2f, by = h * 0.76f + oy;
        int pct = Math.max(0, battery);
        fill.setColor(0xFFF4F1EA);
        r.set(bx + bw * 0.08f, by + bh * (1 - pct / 100f) * 0.7f, bx + bw * 0.92f, by + bh * 0.75f);
        c.drawRoundRect(r, bh * 0.3f, bh * 0.3f, fill);
        fill.setColor(0xFF5B8DEF);
        r.set(bx, by + bh * 0.45f, bx + bw, by + bh);
        c.drawRoundRect(r, bh * 0.35f, bh * 0.35f, fill);
        String batt = battery < 0 ? "" : ("Milk bowl " + battery + "%" + (charging ? " · charging" : ""));
        c.drawText(batt, cx, by + bh + small.getTextSize() * 1.8f, small);

        if (xmas) {
            Calendar cal = Calendar.getInstance();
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
}
