package io.github.dev129.felineui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import java.util.Random;

/**
 * One cat's behaviour: sit, blink, wander, nap, meow when tapped, wave when hungry.
 * Used by the floating cat, the live wallpaper, the cover and the game, so the cat acts the same everywhere.
 * Positions are in screen pixels; x is the left edge of the sprite.
 */
final class CatActor {
    static final int SIT = 0, WALK = 1, RUN = 2, SLEEP = 3, MEOW = 4, HELD = 5, FALL = 6, ASK = 7, EAT = 8;

    final float pxPerArt;       // screen px per art pixel
    final float w, h;           // sprite size on screen
    float x, y;                 // top-left on screen
    float targetX;
    int state = SIT, dir = 1;
    long stateAt, lastTouch, nextBlink, nextAsk;
    boolean blinking;
    float vy;                   // falling speed
    float speedMul = 1f;        // Studio animation speed (calm 0.6, playful 1.6)
    boolean roam = true;        // false = no wandering by itself
    /** Smooth 2D look (Studio "Smooth 2D cat"); null = pixel cat. Set by whoever draws the cat. */
    SmoothCat smooth;
    private final Random rnd = new Random();
    private final Paint paint = new Paint();
    private final Rect src = new Rect(0, 0, CatArt.W, CatArt.H);
    private final RectF dst = new RectF();

    CatActor(float pxPerArt, long now) {
        this.pxPerArt = pxPerArt;
        w = CatArt.W * pxPerArt;
        h = CatArt.H * pxPerArt;
        paint.setFilterBitmap(false);   // crisp pixels
        paint.setAntiAlias(false);
        stateAt = lastTouch = now;
        nextBlink = now + 2500;
        nextAsk = now + 15000;
    }

    void set(int s, long now) { state = s; stateAt = now; }

    void touched(long now) { lastTouch = now; }

    /** Tap: always a meow (wakes the cat if it was asleep). */
    void meow(long now) { lastTouch = now; set(MEOW, now); }

    void walkTo(float tx, boolean run, long now) {
        targetX = tx;
        dir = tx >= x ? 1 : -1;
        set(run ? RUN : WALK, now);
    }

    boolean moving() { return state == WALK || state == RUN || state == FALL; }

    boolean asleep() { return state == SLEEP; }

    /**
     * Advance by dtMs. minX/maxX bound the left edge; floorY is where the sprite's top sits when on the ground.
     * hungry: wave for food now and then. sleepy: nap sooner (night / idle).
     */
    void tick(long now, long dtMs, float minX, float maxX, float floorY, boolean hungry, boolean sleepy, float dpPx) {
        float dt = dtMs / 1000f;
        switch (state) {
            case SIT:
                if (!blinking && now >= nextBlink) { blinking = true; nextBlink = now + 160; }
                else if (blinking && now >= nextBlink) { blinking = false; nextBlink = now + 2000 + rnd.nextInt(4000); }
                long idle = now - lastTouch;
                if (sleepy && idle > 20000 || idle > 120000) { set(SLEEP, now); break; }
                if (hungry && now >= nextAsk) { set(ASK, now); nextAsk = now + 25000; break; }
                if (roam && now - stateAt > (3000 + rnd.nextInt(5000)) / speedMul && rnd.nextInt(3) > 0)
                    walkTo(minX + rnd.nextFloat() * Math.max(1, maxX - minX), false, now);
                break;
            case WALK:
            case RUN: {
                float speed = (state == RUN ? 220 : 55) * dpPx * speedMul;
                float step = speed * dt;
                if (Math.abs(targetX - x) <= step) { x = targetX; set(SIT, now); }
                else x += Math.signum(targetX - x) * step;
                x = clamp(x, minX, maxX);
                if (x == minX || x == maxX) { if (state != SIT) set(SIT, now); }
                break;
            }
            case MEOW:
                if (now - stateAt > 900) set(SIT, now);
                break;
            case ASK:
                if (now - stateAt > 2400) set(SIT, now);
                break;
            case FALL:
                vy += 2600 * dpPx * dt;
                y += vy * dt;
                if (y >= floorY) { y = floorY; vy = 0; set(MEOW, now); }
                break;
            case EAT:
            case SLEEP:
            case HELD:
            default:
                break;
        }
        if (state != FALL && state != HELD) y = floorY;
    }

    int frame(long now) {
        switch (state) {
            case WALK: return CatArt.WALK0 + (int) ((now / 140) % 4);
            case RUN: return CatArt.RUN0 + (int) ((now / 90) % 4);
            case SLEEP: return (now / 1300) % 2 == 0 ? CatArt.SLEEP0 : CatArt.SLEEP1;
            case MEOW: return CatArt.MEOW;
            case HELD: return CatArt.HELD;
            case FALL: return CatArt.FALL;
            case ASK: return (now / 300) % 2 == 0 ? CatArt.ALERT0 : CatArt.ALERT1;
            case EAT: return (now / 420) % 2 == 0 ? CatArt.EAT0 : CatArt.EAT1;
            default: return blinking ? CatArt.BLINK : CatArt.SIT;
        }
    }

    /** Side-view frames face right; mirror them when walking left. */
    boolean mirrored() { return dir < 0 && (state == WALK || state == RUN); }

    void draw(Canvas c, Bitmap[] frames, long now) {
        drawAt(c, frames, now, x, y);
    }

    void drawAt(Canvas c, Bitmap[] frames, long now, float left, float top) {
        if (smooth != null) { smooth.draw(c, this, now, left, top); return; }
        Bitmap b = frames[frame(now) * 2 + (mirrored() ? 1 : 0)];
        dst.set(left, top, left + w, top + h);
        c.drawBitmap(b, src, dst, paint);
    }

    boolean hit(float px, float py) {
        float pad = 8 * pxPerArt / 3f;
        return px >= x - pad && px <= x + w + pad && py >= y - pad && py <= y + h + pad;
    }

    /** Next frame delay: smooth while moving, slow while napping (saves battery). */
    long frameDelay() {
        if (smooth != null) return state == SLEEP ? 120 : 50;   // smooth cat: ~20 fps, slower while napping
        if (moving()) return 80;
        if (state == SLEEP) return 650;
        if (state == MEOW || state == ASK || state == EAT) return 120;
        return 160;
    }

    static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
}
