package io.github.dev129.felineui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/** The app's hero cat: sits, blinks, naps at night, waves when hungry, eats after "Feed me", meows on tap. */
final class CatStageView extends View {
    interface OnPet { void pet(); }

    private final CatState state;
    private CatActor cat;
    private Bitmap[] frames;
    private SmoothCat smooth;
    private long last, eatUntil;
    private boolean dark;
    OnPet onPet;

    CatStageView(Context c) { super(c); state = new CatState(c); setContentDescription("Your cat. Tap to pet."); }

    void reload(boolean darkUi) {
        dark = darkUi;
        frames = CatArt.frames(state.breed(), state.christmas(), dark);
        smooth = SmoothCat.pick(state, dark);
        if (getWidth() > 0) make();
        invalidate();
    }

    void eat(long ms) { if (cat != null) { eatUntil = SystemClock.uptimeMillis() + ms; cat.set(CatActor.EAT, SystemClock.uptimeMillis()); invalidate(); } }

    private void make() {
        long now = SystemClock.uptimeMillis();
        float px = Math.min(getWidth() / (float) CatArt.W, getHeight() / (float) CatArt.H) * 0.95f;
        cat = new CatActor(px, now);
        cat.roam = false;
        cat.x = (getWidth() - cat.w) / 2f;
        cat.y = (getHeight() - cat.h) / 2f;
        if (CatState.isNight()) cat.set(CatActor.SLEEP, now);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { if (frames == null) reload(dark); make(); }

    @Override protected void onDraw(Canvas c) {
        if (cat == null || frames == null) return;
        long now = SystemClock.uptimeMillis();
        long dt = Math.min(250, now - last);
        last = now;
        if (cat.state == CatActor.EAT && now > eatUntil) cat.set(CatActor.SIT, now);
        float y = cat.y;
        if (cat.state != CatActor.EAT) cat.tick(now, dt, cat.x, cat.x, y, state.hungry(), CatState.isNight(), getResources().getDisplayMetrics().density);
        cat.y = y;
        cat.smooth = smooth;
        cat.draw(c, frames, now);
        postInvalidateDelayed(cat.frameDelay());
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP && cat != null) {
            cat.meow(SystemClock.uptimeMillis());
            Sfx.meow(getContext());
            if (onPet != null) onPet.pet();
            invalidate();
            performClick();
        }
        return true;
    }

    @Override public boolean performClick() { return super.performClick(); }
}
