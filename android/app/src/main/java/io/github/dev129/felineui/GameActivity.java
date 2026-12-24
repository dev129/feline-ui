package io.github.dev129.felineui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/** Laser Dot: tap anywhere to move the red dot. Each time the cat catches it you score. 30 seconds. */
public class GameActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(new GameView(this));
    }

    static final class GameView extends View {
        static final long ROUND_MS = 30000;
        private final CatState state;
        private final Paint laser = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG),
                text = new Paint(Paint.ANTI_ALIAS_FLAG), floor = new Paint();
        private final Random rnd = new Random();
        private CatActor cat;
        private Bitmap[] frames;
        private SmoothCat smooth;
        private float dotX, floorY, dp;
        private long start, last, dotAt;
        private int score;
        private boolean over;

        GameView(Context c) {
            super(c);
            state = new CatState(c);
            dp = c.getResources().getDisplayMetrics().density;
            laser.setColor(0xFFFF2B2B);
            glow.setColor(0x55FF2B2B);
            text.setColor(Color.WHITE);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTextSize(22 * dp);
            floor.setColor(0xFF2A2430);
            frames = CatArt.frames(state.breed(), state.christmas(), true);
            smooth = SmoothCat.pick(state, true);
            Sfx.init(c);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { reset(); }

        private void reset() {
            long now = SystemClock.uptimeMillis();
            cat = new CatActor(3 * dp, now);
            floorY = getHeight() * 0.72f - cat.h;
            cat.x = getWidth() / 2f - cat.w / 2f;
            cat.y = floorY;
            score = 0; over = false; start = last = now;
            moveDot(now);
            invalidate();
        }

        private void moveDot(long now) { dotX = cat.w / 2f + rnd.nextFloat() * (getWidth() - cat.w); dotAt = now; }

        @Override protected void onDraw(Canvas c) {
            long now = SystemClock.uptimeMillis();
            long dt = Math.min(100, now - last);
            last = now;
            c.drawColor(0xFF14111A);
            c.drawRect(0, getHeight() * 0.72f, getWidth(), getHeight(), floor);
            float left = Math.max(0, (ROUND_MS - (now - start)) / 1000f);
            if (!over) {
                if (left <= 0) {
                    over = true;
                    state.played();
                    if (score > state.bestScore()) state.setBestScore(score);
                    cat.set(CatActor.SIT, now);
                    Sfx.purr(getContext());
                } else {
                    float target = CatActor.clamp(dotX - cat.w / 2f, 0, getWidth() - cat.w);
                    if (Math.abs(target - cat.x) > 4 * dp && cat.state != CatActor.MEOW) cat.walkTo(target, true, now);
                    if (Math.abs(dotX - (cat.x + cat.w / 2f)) < 14 * dp && cat.state != CatActor.MEOW) {
                        score++;
                        cat.meow(now);
                        if (score % 3 == 1) Sfx.meow(getContext());
                        moveDot(now);
                    }
                    if (now - dotAt > 1800) moveDot(now);
                }
            }
            cat.tick(now, dt, 0, getWidth() - cat.w, floorY, false, false, dp);
            cat.smooth = smooth;
            cat.draw(c, frames, now);
            if (!over) {
                float dy = getHeight() * 0.72f - 4 * dp;
                c.drawCircle(dotX, dy, 14 * dp, glow);
                c.drawCircle(dotX, dy, 6 * dp, laser);
                c.drawText("Laser Dot   " + score + "   " + (int) Math.ceil(left) + " s", getWidth() / 2f, 60 * dp, text);
                c.drawText("Tap to move the dot", getWidth() / 2f, getHeight() * 0.85f, text);
            } else {
                c.drawText("Score " + score + "   Best " + state.bestScore(), getWidth() / 2f, getHeight() * 0.3f, text);
                c.drawText("Your cat had fun 😺  Tap to play again", getWidth() / 2f, getHeight() * 0.3f + 36 * dp, text);
            }
            if (!over || cat.state != CatActor.SIT) postInvalidateDelayed(33);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN || e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                if (over) { if (e.getActionMasked() == MotionEvent.ACTION_DOWN) reset(); return true; }
                dotX = CatActor.clamp(e.getX(), 0, getWidth());
                dotAt = SystemClock.uptimeMillis();
                invalidate();
            }
            return true;
        }
    }
}
