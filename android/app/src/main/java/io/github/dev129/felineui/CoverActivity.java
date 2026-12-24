package io.github.dev129.felineui;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * Cat Cover, full screen. Two ways in:
 *  - "Cat Cover now" in the app: stays until Back.
 *  - Charging Cover (EXTRA_CHARGING): opened by ChargeWatchService when the charger goes in, also from the
 *    lock screen or with the screen off / Always On Display. It turns the screen on, shows over the lock screen
 *    without unlocking, keeps the screen on at low brightness while charging, and closes itself when unplugged.
 *    The power button still works as usual (the screen goes off and the phone's own AOD takes over).
 */
public class CoverActivity extends Activity {
    static final String EXTRA_CHARGING = "charging";
    /** The cover is on screen: the floating cat steps aside so it doesn't sit on top of it. */
    static volatile boolean showing;
    private boolean chargingMode;
    private CoverView view;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable dim = this::dimNow;

    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (view != null) view.renderer().batteryChanged();
            if (chargingMode && Intent.ACTION_POWER_DISCONNECTED.equals(i.getAction())) finishAndRemoveTask();
        }
    };

    static Intent charging(Context c) {
        return new Intent(c, CoverActivity.class).putExtra(EXTRA_CHARGING, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
    }

    @SuppressWarnings("deprecation")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        chargingMode = getIntent() != null && getIntent().getBooleanExtra(EXTRA_CHARGING, false);
        if (chargingMode) {
            if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
            else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view = new CoverView(this, true);
        setContentView(view);
        IntentFilter f = new IntentFilter(Intent.ACTION_POWER_DISCONNECTED);
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(power, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(power, f);
        ChargeWatchService.coverShown(this);
        if (!chargingMode) Toast.makeText(this, "Tap the cat. Press Back to leave the cover.", Toast.LENGTH_SHORT).show();
        else handler.postDelayed(dim, 12000);
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.getBooleanExtra(EXTRA_CHARGING, false)) { chargingMode = true; bright(); }
    }

    /** Charging Cover: soft brightness after a few seconds, like an always-on display. Touch brightens it again. */
    private void dimNow() {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = 0.08f;
        getWindow().setAttributes(lp);
    }

    private void bright() {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);
        handler.removeCallbacks(dim);
        if (chargingMode) handler.postDelayed(dim, 12000);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (chargingMode && e.getActionMasked() == MotionEvent.ACTION_DOWN) bright();
        return super.dispatchTouchEvent(e);
    }

    @Override public void onBackPressed() {
        if (chargingMode) {
            // leave the cover; on a locked phone this shows the normal lock screen (we never unlock it)
            finishAndRemoveTask();
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onResume() { super.onResume(); showing = true; }

    @Override protected void onPause() { showing = false; super.onPause(); }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(power); } catch (IllegalArgumentException ignored) { }
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
}
