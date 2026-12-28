package io.github.dev129.felineui;

import android.app.Activity;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Calendar;

/** CI check: draws every surface to PNG files and writes results.txt (PASS / FAIL lines). Opens no network. */
public class SelfTestActivity extends Activity {
    private final StringBuilder log = new StringBuilder();
    private boolean ok = true;

    private void check(String what, boolean pass) { ok &= pass; log.append(pass ? "PASS " : "FAIL ").append(what).append('\n'); }

    @android.annotation.SuppressLint("ThreadConstraint")   // CI only: writes test PNGs right away
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // CI hook: turn on Charging Cover (as the switch in the app does), then leave
        if (getIntent() != null && getIntent().hasExtra("charge_cover")) {
            ChargeWatchService.set(this, getIntent().getBooleanExtra("charge_cover", false));
            finish();
            return;
        }
        File dir = new File(getExternalFilesDir(null), "selftest");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        try {
            long now = SystemClock.uptimeMillis();
            // 1. every frame of every breed: no hat, Santa hat, New Year party hat
            int s = 4;
            Bitmap sheet = Bitmap.createBitmap(CatArt.W * s * CatArt.FRAMES, CatArt.H * s * CatArt.BREEDS.length * 3, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(sheet);
            c.drawColor(0xFF8899AA);
            int empty = 0;
            for (int br = 0; br < CatArt.BREEDS.length; br++)
                for (int hat = 0; hat < 3; hat++) {
                    Bitmap[] fr = CatArt.frames(br, hat);
                    for (int f = 0; f < CatArt.FRAMES; f++) {
                        if (opaque(fr[f * 2]) < 150) empty++;
                        c.drawBitmap(Bitmap.createScaledBitmap(fr[f * 2], CatArt.W * s, CatArt.H * s, false), f * CatArt.W * s, (br * 3 + hat) * CatArt.H * s, null);
                    }
                }
            check("all " + CatArt.BREEDS.length * 3 * CatArt.FRAMES + " frames drawn (empty: " + empty + ")", empty == 0);
            save(sheet, new File(dir, "sprites.png"));

            // 2. cover and wallpaper at a phone size
            int w = 1080, h = 2340;
            Bitmap cover = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            CoverRenderer cr = new CoverRenderer(this);
            cr.resize(w, h, now);
            cr.draw(new Canvas(cover), now, 16);
            check("cover drawn", opaque(cover) == w * h);
            save(cover, new File(dir, "cover.png"));

            Bitmap wall = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            WallpaperRenderer wr = new WallpaperRenderer(this);
            wr.resize(w, h, now);
            wr.draw(new Canvas(wall), now, 16);
            check("wallpaper drawn", opaque(wall) == w * h);
            save(wall, new File(dir, "wallpaper.png"));

            Bitmap widget = CatWidget.picture(this, false);
            check("widget picture drawn", opaque(widget) > 1000);
            save(widget, new File(dir, "widget.png"));

            // 2b. the real widget layout, as the home screen would show it in the current light/dark mode
            String mode = Look.phoneDark(this) ? "dark" : "light";
            android.widget.FrameLayout host = new android.widget.FrameLayout(this);
            android.view.View wv = CatWidget.views(this, false).apply(this, host);
            int ww = (int) (300 * getResources().getDisplayMetrics().density), wh = (int) (150 * getResources().getDisplayMetrics().density);
            wv.measure(android.view.View.MeasureSpec.makeMeasureSpec(ww, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(wh, android.view.View.MeasureSpec.EXACTLY));
            wv.layout(0, 0, ww, wh);
            Bitmap wb = Bitmap.createBitmap(ww, wh, Bitmap.Config.ARGB_8888);
            Canvas wc = new Canvas(wb);
            wc.drawColor(Look.phoneDark(this) ? 0xFF101018 : 0xFF6FA8DC);
            wv.draw(wc);
            check("widget layout drawn (" + mode + ")", opaque(wb) == ww * wh);
            save(wb, new File(dir, "widget-layout-" + mode + ".png"));

            // 2c. light outline only where it's needed
            int[] lightPal = CatArt.palette(CatArt.BREEDS[1], false), darkPal = CatArt.palette(CatArt.BREEDS[1], true);
            check("black cat gets a light outline on dark backgrounds", lightPal[CatArt.OUTLINE] == CatArt.INK_RGB && darkPal[CatArt.OUTLINE] == CatArt.GLOW_RGB);

            // 3. sounds packed and readable
            int[] raw = {R.raw.meow, R.raw.mew, R.raw.mrrp, R.raw.purr, R.raw.meow_hungry};
            for (int r : raw) {
                try (AssetFileDescriptor fd = getResources().openRawResourceFd(r)) { check("sound " + getResources().getResourceEntryName(r) + " " + fd.getLength() + " bytes", fd.getLength() > 10000); }
            }

            // 4. Christmas dates
            Calendar cal = Calendar.getInstance();
            cal.set(2026, Calendar.DECEMBER, 24); boolean d24 = CatState.isChristmasSeason(cal);
            cal.set(2026, Calendar.DECEMBER, 25); boolean d25 = CatState.isChristmasSeason(cal);
            cal.set(2026, Calendar.DECEMBER, 26); boolean d26 = CatState.isChristmasSeason(cal);
            cal.set(2027, Calendar.JANUARY, 1); boolean j1 = CatState.isChristmasSeason(cal);
            cal.set(2026, Calendar.OCTOBER, 20); boolean oct = CatState.isChristmasSeason(cal);
            cal.set(2026, Calendar.DECEMBER, 17); boolean d17 = CatState.isChristmasSeason(cal);
            check("Christmas only from 18 to 25 Dec", d24 && d25 && !d26 && !j1 && !oct && !d17);

            // 4a. New Year dates, countdown and battery colours
            cal.set(2026, Calendar.DECEMBER, 25); boolean n25 = CatState.isNewYearSeason(cal);
            cal.set(2026, Calendar.DECEMBER, 26); boolean n26 = CatState.isNewYearSeason(cal);
            cal.set(2027, Calendar.JANUARY, 5); boolean n5 = CatState.isNewYearSeason(cal);
            cal.set(2027, Calendar.JANUARY, 6); boolean n6 = CatState.isNewYearSeason(cal);
            cal.set(2026, Calendar.JULY, 1); boolean jul = CatState.isNewYearSeason(cal);
            check("New Year only from 26 Dec to 5 Jan", !n25 && n26 && n5 && !n6 && !jul);
            String l26, l31, l31b, lj1;
            cal.set(2026, Calendar.DECEMBER, 26, 10, 0, 0); l26 = CatState.newYearLine(cal);
            cal.set(2026, Calendar.DECEMBER, 31, 21, 30, 0); l31 = CatState.newYearLine(cal);
            cal.set(2026, Calendar.DECEMBER, 31, 23, 58, 30); l31b = CatState.newYearLine(cal);
            cal.set(2027, Calendar.JANUARY, 1, 0, 0, 5); lj1 = CatState.newYearLine(cal);
            log.append("     lines: ").append(l26).append(" | ").append(l31).append(" | ").append(l31b).append(" | ").append(lj1).append('\n');
            check("New Year countdown lines", l26.startsWith("6 days to 2027") && l31.startsWith("2027 in 2h 30m") && l31b.startsWith("2027 in 1m 30s") && lj1.startsWith("Happy New Year 2027"));
            int red = CatState.batteryColor(0), yellow = CatState.batteryColor(50), green = CatState.batteryColor(100);
            check("battery colours: 0-20 red, 21-80 yellow, 81-100 green",
                    CatState.batteryColor(20) == red && CatState.batteryColor(21) == yellow && CatState.batteryColor(80) == yellow
                    && CatState.batteryColor(81) == green && red != yellow && yellow != green);

            // 4b. Studio: draft -> apply -> undo keeps the right breed
            CatState main = new CatState(this), dr = new CatState(this, CatState.DRAFT);
            int before = main.breed();
            CatState.copyLook(this, CatState.MAIN, CatState.DRAFT);
            dr.setBreed((before + 3) % CatArt.BREEDS.length); dr.setAccent(2); dr.prefs().edit().commit();
            CatState.copyLook(this, CatState.MAIN, CatState.UNDO);
            CatState.copyLook(this, CatState.DRAFT, CatState.MAIN);
            boolean applied = new CatState(this).breed() == (before + 3) % CatArt.BREEDS.length && new CatState(this).accentIndex() == 2;
            CatState.copyLook(this, CatState.UNDO, CatState.MAIN);
            boolean undone = new CatState(this).breed() == before;
            check("Studio apply and undo", applied && undone);

            // 4c. Charging Cover scenes: eating (pixel + smooth), full tummy, unplugged; smooth cat in every pose
            CatState st = new CatState(this);
            int style = st.catStyle();
            String[] names = {"cover-eating-pixel", "cover-eating-smooth", "cover-full-smooth", "cover-unplugged-pixel"};
            int[][] cases = {{0, 64, 1}, {1, 64, 1}, {1, 100, 1}, {0, 12, 0}};
            for (int k = 0; k < cases.length; k++) {
                st.setCatStyle(cases[k][0]); st.prefs().edit().commit();
                Bitmap cb = Bitmap.createBitmap(1080 / 2, 2340 / 2, Bitmap.Config.ARGB_8888);
                CoverRenderer r2 = new CoverRenderer(this);
                r2.resize(cb.getWidth(), cb.getHeight(), now);
                r2.fakeBattery(cases[k][1], cases[k][2] == 1);
                r2.draw(new Canvas(cb), now, 16);
                r2.draw(new Canvas(cb), now + 400, 16);
                check(names[k] + " drawn", opaque(cb) == cb.getWidth() * cb.getHeight());
                save(cb, new File(dir, names[k] + ".png"));
            }
            // 4d. New Year cover + wallpaper (pretend dates), and the bar colour actually drawn
            boolean nyWas = st.newYearOn(); st.setNewYearOn(true); st.prefs().edit().commit();
            Calendar[] days = {null, null, null};
            days[0] = Calendar.getInstance(); days[0].set(2026, Calendar.DECEMBER, 31, 23, 50, 0);
            days[1] = Calendar.getInstance(); days[1].set(2027, Calendar.JANUARY, 1, 0, 10, 0);
            days[2] = Calendar.getInstance(); days[2].set(2026, Calendar.DECEMBER, 28, 9, 0, 0);
            String[] nyNames = {"cover-newyear-countdown", "cover-newyear-day", "cover-newyear-28dec"};
            int[][] nyCases = {{1, 15, 0}, {0, 50, 0}, {1, 95, 0}};
            for (int k = 0; k < days.length; k++) {
                CatState.fakeToday = days[k];
                st.setCatStyle(nyCases[k][0]); st.prefs().edit().commit();
                check("New Year on for " + nyNames[k], st.newYear() && st.hat() == CatState.HAT_PARTY);
                Bitmap cb = Bitmap.createBitmap(1080 / 2, 2340 / 2, Bitmap.Config.ARGB_8888);
                CoverRenderer r3 = new CoverRenderer(this);
                r3.resize(cb.getWidth(), cb.getHeight(), now);
                r3.fakeBattery(nyCases[k][1], nyCases[k][2] == 1);
                for (int f = 0; f < 6; f++) r3.draw(new Canvas(cb), now + 1200 + f * 300, 50);
                int want = CatState.batteryColor(nyCases[k][1]);
                check(nyNames[k] + " drawn, bar " + nyCases[k][1] + "% in its colour (" + count(cb, want) + " px)", opaque(cb) == cb.getWidth() * cb.getHeight() && count(cb, want) > 200);
                save(cb, new File(dir, nyNames[k] + ".png"));
            }
            CatState.fakeToday = days[1];
            Bitmap nyWall = Bitmap.createBitmap(w / 2, h / 2, Bitmap.Config.ARGB_8888);
            WallpaperRenderer wr2 = new WallpaperRenderer(this);
            wr2.resize(nyWall.getWidth(), nyWall.getHeight(), now);
            for (int f = 0; f < 6; f++) wr2.draw(new Canvas(nyWall), now + 1200 + f * 300, 50);
            check("New Year wallpaper drawn", opaque(nyWall) == nyWall.getWidth() * nyWall.getHeight() && wr2.animated());
            save(nyWall, new File(dir, "wallpaper-newyear.png"));
            Calendar off = Calendar.getInstance(); off.set(2027, Calendar.FEBRUARY, 10, 12, 0, 0);
            CatState.fakeToday = off;
            check("no hat after the New Year season", st.hat() == CatState.HAT_NONE);
            st.setNewYearOn(false); st.prefs().edit().commit();
            CatState.fakeToday = days[1];
            check("New Year switch off = no party hat", st.hat() == CatState.HAT_NONE);
            CatState.fakeToday = null;
            st.setNewYearOn(nyWas);
            st.setCatStyle(style); st.prefs().edit().commit();
            int[] poses = {CatActor.SIT, CatActor.MEOW, CatActor.ASK, CatActor.EAT, CatActor.WALK, CatActor.RUN, CatActor.SLEEP, CatActor.FALL};
            int sc = 5, cw = CatArt.W * sc, ch = CatArt.H * sc, emptySmooth = 0;
            Bitmap smoothSheet = Bitmap.createBitmap(cw * poses.length, ch * CatArt.BREEDS.length, Bitmap.Config.ARGB_8888);
            Canvas sc2 = new Canvas(smoothSheet);
            sc2.drawColor(0xFF8899AA);
            for (int br = 0; br < CatArt.BREEDS.length; br++) {
                SmoothCat sm = new SmoothCat(br, br % 3, false);   // no hat, Santa hat, party hat
                for (int i = 0; i < poses.length; i++) {
                    Bitmap one = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
                    CatActor ac = new CatActor(sc, now);
                    ac.set(poses[i], now);
                    ac.smooth = sm;
                    ac.drawAt(new Canvas(one), CatArt.frames(br, false), now + 300, 0, 0);
                    if (opaque(one) < cw * ch / 12) emptySmooth++;
                    sc2.drawBitmap(one, i * cw, br * ch, null);
                }
            }
            check("smooth 2D cat drawn in " + poses.length * CatArt.BREEDS.length + " poses (empty: " + emptySmooth + ")", emptySmooth == 0);
            save(smoothSheet, new File(dir, "smooth-cats.png"));

            // 5. tap means meow (never sleep)
            CatActor a = new CatActor(3, now);
            a.set(CatActor.SLEEP, now);
            a.meow(now);
            check("tap on a sleeping cat gives a meow", a.frame(now) == CatArt.MEOW);
        } catch (Throwable t) {
            check("crash: " + t, false);
        }
        log.append(ok ? "RESULT PASS\n" : "RESULT FAIL\n");
        try (FileOutputStream o = new FileOutputStream(new File(dir, "results.txt"))) { o.write(log.toString().getBytes("UTF-8")); }
        catch (IOException ignored) { }
        finish();
    }

    private static int opaque(Bitmap b) {
        int[] px = new int[b.getWidth() * b.getHeight()];
        b.getPixels(px, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        int n = 0;
        for (int p : px) if ((p >>> 24) != 0) n++;
        return n;
    }

    private static int count(Bitmap b, int argb) {
        int[] px = new int[b.getWidth() * b.getHeight()];
        b.getPixels(px, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        int n = 0;
        for (int p : px) if (p == argb) n++;
        return n;
    }

    private static void save(Bitmap b, File f) throws IOException {
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
