package io.github.dev129.felineui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/** Small live wallpaper scene drawn with the draft settings. */
final class StudioPreview extends View {
    private final WallpaperRenderer r;
    private long last;
    private boolean sized;

    private final CatState draft;

    StudioPreview(Context c, CatState draft) { super(c); this.draft = draft; r = new WallpaperRenderer(c, draft); r.scale = 0.5f; }

    void refresh() { if (sized) r.refresh(); invalidate(); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { r.resize(w, h, SystemClock.uptimeMillis()); sized = true; }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        long next = r.draw(c, now, Math.min(250, now - last));
        last = now;
        postInvalidateDelayed(Math.max(33, next));
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            boolean hit = r.cat != null && r.cat.hit(e.getX(), e.getY());
            r.touch(e.getX(), e.getY(), SystemClock.uptimeMillis());
            if (hit && draft.sounds()) Sfx.preview(getContext(), draft.voice());
            invalidate();
        }
        return true;
    }
}

