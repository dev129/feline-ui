package io.github.dev129.felineui;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;

/** The floating cat: a small window over other apps, kept alive by a low-priority notification. */
public class CatOverlayService extends Service implements SharedPreferences.OnSharedPreferenceChangeListener {
    static final String ACTION_STOP = "io.github.dev129.felineui.STOP";
    static final String ACTION_FEED = "io.github.dev129.felineui.FEED";
    static final String CHANNEL = "floating_cat";
    static final int NOTE_ID = 7;

    static volatile boolean running;

    private WindowManager wm;
    private CatView view;
    private WindowManager.LayoutParams lp;
    private CatState state;
    private CatActor cat;
    private Bitmap[] frames;
    private SmoothCat smooth;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean screenOn = true;
    private long lastTick;
    private float floorY, maxX, dp;
    private String lastMood = "";
    private long lastHungrySound;

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            screenOn = Intent.ACTION_SCREEN_ON.equals(i.getAction());
            if (screenOn) { lastTick = SystemClock.uptimeMillis(); schedule(50); }
            else handler.removeCallbacks(loop);
        }
    };

    private final Runnable loop = new Runnable() { @Override public void run() { tick(); } };

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        state = new CatState(this);
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        dp = getResources().getDisplayMetrics().density;
        Sfx.init(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        startInForeground();
        if (ACTION_STOP.equals(a)) {
            state.setFloatingWanted(false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_FEED.equals(a)) {
            state.feed();
            if (cat != null) { cat.meow(SystemClock.uptimeMillis()); Sfx.purr(this); }
            CatWidget.updateAll(this);
        }
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY; }
        if (view == null) addCat();
        updateNote();
        return START_STICKY;
    }

    private void startInForeground() {
        Notification n = buildNote();
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(NOTE_ID, n);
    }

    private Notification buildNote() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), fl);
        PendingIntent feed = PendingIntent.getService(this, 1, new Intent(this, CatOverlayService.class).setAction(ACTION_FEED), fl);
        PendingIntent hide = PendingIntent.getService(this, 2, new Intent(this, CatOverlayService.class).setAction(ACTION_STOP), fl);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle("Your cat is on screen")
                .setContentText("Mood: " + state.mood() + ". Tap the cat to hear a meow.")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Feed", feed).build())
                .addAction(new Notification.Action.Builder(null, "Hide cat", hide).build())
                .build();
    }

    private void updateNote() {
        String mood = state.mood();
        if (mood.equals(lastMood)) return;
        lastMood = mood;
        getSystemService(NotificationManager.class).notify(NOTE_ID, buildNote());
    }

    private void loadArt() {
        frames = CatArt.frames(state.breed(), state.hat(), Look.dark(this));
        smooth = SmoothCat.pick(state, Look.dark(this));
    }

    @SuppressLint("ClickableViewAccessibility")
    private void addCat() {
        loadArt();
        long now = SystemClock.uptimeMillis();
        cat = new CatActor(state.size() * dp, now);
        measureScreen();
        cat.x = maxX * 0.8f;
        cat.y = floorY;
        view = new CatView(this);
        lp = new WindowManager.LayoutParams((int) cat.w, (int) cat.h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = (int) cat.x;
        lp.y = (int) cat.y;
        view.setOnTouchListener(new Drag());
        wm.addView(view, lp);
        running = true;
        state.setFloatingWanted(true);
        state.prefs().registerOnSharedPreferenceChangeListener(this);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screen, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screen, f);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        screenOn = pm == null || pm.isInteractive();
        lastTick = now;
        schedule(50);
        CatTileService.refresh(this);
    }

    @SuppressWarnings("deprecation")
    private void measureScreen() {
        Point size = new Point();
        wm.getDefaultDisplay().getSize(size);
        floorY = size.y - cat.h - 8 * dp;
        maxX = size.x - cat.w;
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (cat != null) { measureScreen(); cat.x = CatActor.clamp(cat.x, 0, maxX); cat.y = Math.min(cat.y, floorY); move(); loadArt(); view.invalidate(); }
        CatWidget.updateAll(this);   // dark mode switched: redraw the widget cat too
    }

    private void schedule(long ms) { handler.removeCallbacks(loop); handler.postDelayed(loop, ms); }

    private void tick() {
        if (view == null || !screenOn) return;
        long now = SystemClock.uptimeMillis();
        long dt = Math.min(250, now - lastTick);
        lastTick = now;
        boolean hungry = state.hungry();
        cat.speedMul = state.speedMul();
        cat.roam = state.roam();
        cat.smooth = smooth;
        cat.tick(now, dt, 0, maxX, floorY, hungry, CatState.isNight(), dp);
        if (hungry && cat.state == CatActor.ASK && (lastHungrySound == 0 || now - lastHungrySound > 30 * 60 * 1000L)) {
            lastHungrySound = now;
            Sfx.hungry(this);
        }
        int vis = CoverActivity.showing ? View.INVISIBLE : View.VISIBLE;
        if (view.getVisibility() != vis) view.setVisibility(vis);
        move();
        view.invalidate();
        if (now % 5000 < cat.frameDelay()) updateNote();
        schedule(cat.frameDelay());
    }

    private void move() {
        if (lp == null) return;
        int nx = (int) cat.x, ny = (int) cat.y;
        if (nx != lp.x || ny != lp.y) { lp.x = nx; lp.y = ny; wm.updateViewLayout(view, lp); }
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
        if (view == null || key == null) return;
        if (key.equals("breed") || key.equals("christmas") || key.equals("newyear") || key.equals("look") || key.equals("catstyle")) { loadArt(); view.invalidate(); }
        if (key.equals("size")) {
            float oldX = cat.x;
            cat = new CatActor(state.size() * dp, SystemClock.uptimeMillis());
            measureScreen();
            cat.x = CatActor.clamp(oldX, 0, maxX);
            cat.y = floorY;
            lp.width = (int) cat.w; lp.height = (int) cat.h;
            lp.x = (int) cat.x; lp.y = (int) cat.y;
            wm.updateViewLayout(view, lp);
        }
        if (key.equals("lastFed")) updateNote();
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(loop);
        if (view != null) {
            try { unregisterReceiver(screen); } catch (IllegalArgumentException ignored) { }
            state.prefs().unregisterOnSharedPreferenceChangeListener(this);
            wm.removeView(view);
            view = null;
        }
        running = false;
        CatTileService.refresh(this);
        super.onDestroy();
    }

    private final class CatView extends View {
        CatView(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) { if (cat != null) { cat.smooth = smooth; cat.drawAt(c, frames, SystemClock.uptimeMillis(), 0, 0); } }
    }

    /** Tap = meow. Drag = pick the cat up; let go and it falls back down. */
    private final class Drag implements View.OnTouchListener {
        float downX, downY, startX, startY;
        boolean dragging;
        final int slop = ViewConfiguration.get(CatOverlayService.this).getScaledTouchSlop();

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouch(View v, MotionEvent e) {
            long now = SystemClock.uptimeMillis();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY(); startX = cat.x; startY = cat.y; dragging = false;
                    cat.touched(now);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (!dragging && Math.hypot(dx, dy) > slop) { dragging = true; cat.set(CatActor.HELD, now); }
                    if (dragging) {
                        cat.x = CatActor.clamp(startX + dx, 0, maxX);
                        cat.y = CatActor.clamp(startY + dy, 0, floorY);
                        move(); view.invalidate();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) { cat.vy = 0; cat.set(cat.y < floorY - 2 ? CatActor.FALL : CatActor.MEOW, now); }
                    else { cat.meow(now); Sfx.meow(CatOverlayService.this); }
                    view.invalidate();
                    lastTick = now;
                    schedule(16);
                    return true;
                default:
                    return false;
            }
        }
    }

    static void start(Context c) {
        c.startForegroundService(new Intent(c, CatOverlayService.class));
    }

    static void stop(Context c) {
        new CatState(c).setFloatingWanted(false);
        c.stopService(new Intent(c, CatOverlayService.class));
    }
}
