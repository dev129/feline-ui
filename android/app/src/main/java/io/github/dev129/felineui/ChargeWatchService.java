package io.github.dev129.felineui;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;

/**
 * Charging Cover. Since Android 8 an app is only told "charger connected" while it is running, so this
 * small foreground service (one quiet notification) waits for the charger. When it goes in, it opens the
 * Cat Cover over the lock screen, turning the screen on if it was off or showing Always On Display.
 * Two routes, because phones differ (Samsung included):
 *  1. start the cover directly (allowed because Feline UI may "display over other apps"), and
 *  2. a full-screen notification, which Android itself turns into the cover when the phone is locked.
 * Nothing else: no wake locks, no network, no polling.
 */
public class ChargeWatchService extends Service {
    static final String ACTION_STOP = "io.github.dev129.felineui.CHARGE_STOP";
    private static final String CHANNEL = "charge_watch", CHANNEL_COVER = "charge_cover";
    private static final int NOTE_ID = 7, COVER_ID = 8;
    static volatile boolean running;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_POWER_CONNECTED.equals(i.getAction())) {
                handler.removeCallbacksAndMessages(null);
                // a moment for the phone's own charging animation, then the cat
                handler.postDelayed(() -> openCover(ChargeWatchService.this), 1200);
            } else {
                handler.removeCallbacksAndMessages(null);
                getSystemService(NotificationManager.class).cancel(COVER_ID);
            }
        }
    };

    static void start(Context c) {
        try { c.startForegroundService(new Intent(c, ChargeWatchService.class)); }
        catch (RuntimeException e) { /* not allowed right now (e.g. from the background on Android 12+): next app open */ }
    }

    static void stop(Context c) { c.stopService(new Intent(c, ChargeWatchService.class)); }

    /** Turn the feature on or off and start/stop the watcher. */
    static void set(Context c, boolean on) {
        new CatState(c).setChargeCover(on);
        if (on) start(c); else stop(c);
    }

    static boolean pluggedIn(Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    /** The cover is on screen: the full-screen notification is no longer needed. */
    static void coverShown(Context c) { c.getSystemService(NotificationManager.class).cancel(COVER_ID); }

    static void openCover(Context c) {
        if (!pluggedIn(c)) return;
        Intent i = CoverActivity.charging(c);
        if (Settings.canDrawOverlays(c)) {
            try { c.startActivity(i); } catch (RuntimeException ignored) { }
        }
        // route 2: full-screen intent (shown as the cover when locked or screen off; a quiet banner otherwise)
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(c, 3, i, fl);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL_COVER) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_COVER, "Charging Cover", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Opens the Cat Cover when you plug in the charger");
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        boolean canFull = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent();
        Notification.Builder nb = new Notification.Builder(c, CHANNEL_COVER)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle("Snack time 🐟")
                .setContentText("Your cat is eating while the phone charges. Tap to watch.")
                .setCategory(Notification.CATEGORY_STATUS)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setTimeoutAfter(30000);
        if (canFull) nb.setFullScreenIntent(pi, true);
        try { nm.notify(COVER_ID, nb.build()); } catch (SecurityException ignored) { }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = note();
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(NOTE_ID, n);
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            new CatState(this).setChargeCover(false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!new CatState(this).chargeCover()) { stopSelf(); return START_NOT_STICKY; }
        if (!running) {
            IntentFilter f = new IntentFilter(Intent.ACTION_POWER_CONNECTED);
            f.addAction(Intent.ACTION_POWER_DISCONNECTED);
            // system broadcasts still arrive with NOT_EXPORTED
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(power, f, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(power, f);
            running = true;
        }
        return START_STICKY;
    }

    private Notification note() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Waiting for the charger", NotificationManager.IMPORTANCE_MIN);
            ch.setDescription("Lets the Cat Cover open when you plug in. You can hide this notification.");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open = PendingIntent.getActivity(this, 4, new Intent(this, MainActivity.class), fl);
        PendingIntent off = PendingIntent.getService(this, 5, new Intent(this, ChargeWatchService.class).setAction(ACTION_STOP), fl);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle("Charging Cover is on 🔌")
                .setContentText("Plug in and your cat comes to eat.")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Turn off", off).build())
                .build();
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (running) { try { unregisterReceiver(power); } catch (IllegalArgumentException ignored) { } }
        running = false;
        super.onDestroy();
    }
}
