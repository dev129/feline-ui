package io.github.dev129.felineui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/** Shows the Cat Cover and redraws it slowly (fast only while snow is falling). */
final class CoverView extends View {
    private final CoverRenderer renderer;
    private final boolean tappable;
    private long last;
    private boolean live;
    private final Runnable tick = new Runnable() { @Override public void run() { invalidate(); } };

    CoverRenderer renderer() { return renderer; }

    CoverView(Context c, boolean tappable) {
        super(c);
        this.tappable = tappable;
        renderer = new CoverRenderer(c);
        setKeepScreenOn(true);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { renderer.resize(w, h, SystemClock.uptimeMillis()); }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); live = true; last = SystemClock.uptimeMillis(); }

    @Override protected void onDetachedFromWindow() { live = false; removeCallbacks(tick); super.onDetachedFromWindow(); }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        renderer.draw(c, now, Math.min(500, now - last));
        last = now;
        if (live) postDelayed(tick, renderer.animated() ? renderer.frameMs() : 650);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!tappable) return false;
        if (e.getActionMasked() == MotionEvent.ACTION_UP) { renderer.tap(e.getX(), e.getY(), SystemClock.uptimeMillis()); invalidate(); }
        return true;
    }
}
