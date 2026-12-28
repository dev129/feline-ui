package io.github.dev129.felineui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * "Smooth 2D cat": the same cat as the pixel one (same breeds, colours and moods), drawn with soft
 * anti-aliased shapes and continuous motion: breathing, a swaying tail, blinking, bobbing while eating.
 * Draws into the actor's box (CatArt.W x CatArt.H art units), so it fits everywhere the pixel cat does.
 * Cheap: a handful of ovals and paths per frame, no bitmaps.
 */
final class SmoothCat {
    private final int fur, light, mark, eye, point, patch, outline;
    private final int pattern;
    private final int hat;
    private final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), s = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path p = new Path();
    private final RectF r = new RectF();
    private boolean pass0;   // true while drawing the outline pass

    SmoothCat(int breed, boolean hat, boolean glow) { this(breed, hat ? CatState.HAT_SANTA : CatState.HAT_NONE, glow); }

    /** hat: CatState.HAT_NONE, HAT_SANTA or HAT_PARTY. */
    SmoothCat(int breed, int hat, boolean glow) {
        CatArt.Breed b = CatArt.BREEDS[Math.max(0, Math.min(CatArt.BREEDS.length - 1, breed))];
        fur = 0xFF000000 | b.rgb[0]; light = 0xFF000000 | b.rgb[1]; mark = 0xFF000000 | b.rgb[2];
        eye = 0xFF000000 | b.rgb[3]; point = 0xFF000000 | b.rgb[4]; patch = 0xFF000000 | b.rgb[5];
        pattern = b.pattern;
        this.hat = hat;
        outline = 0xFF000000 | (glow ? CatArt.GLOW_RGB : CatArt.INK_RGB);
        s.setStyle(Paint.Style.STROKE);
        s.setStrokeCap(Paint.Cap.ROUND);
        s.setStrokeJoin(Paint.Join.ROUND);
    }

    static SmoothCat pick(CatState st, boolean glow) {
        return st.smooth() ? new SmoothCat(st.breed(), st.hat(), glow) : null;
    }

    void draw(Canvas c, CatActor a, long now, float left, float top) {
        c.save();
        c.translate(left, top);
        c.scale(a.pxPerArt, a.pxPerArt);
        if (a.mirrored()) { c.scale(-1, 1, CatArt.W / 2f, 0); }
        int st = a.state;
        // two passes: a soft outline under everything (keeps the cat visible on any background), then the fills
        for (int pass = 0; pass < 2; pass++) {
            pass0 = pass == 0;
            if (st == CatActor.WALK || st == CatActor.RUN) side(c, a, now, st == CatActor.RUN);
            else if (st == CatActor.SLEEP) sleep(c, now);
            else front(c, a, now, st);
        }
        c.restore();
    }

    // ---- primitives: in pass 0 every shape is stroked wide in the outline colour, in pass 1 filled

    private void oval(Canvas c, float cx, float cy, float rx, float ry, int color) {
        r.set(cx - rx, cy - ry, cx + rx, cy + ry);
        if (pass0) { s.setColor(outline); s.setStrokeWidth(1.5f); c.drawOval(r, s); }
        else { f.setColor(color); c.drawOval(r, f); }
    }

    private void detailOval(Canvas c, float cx, float cy, float rx, float ry, int color) {
        if (pass0) return;
        r.set(cx - rx, cy - ry, cx + rx, cy + ry);
        f.setColor(color);
        c.drawOval(r, f);
    }

    private void limb(Canvas c, float x0, float y0, float x1, float y1, float w, int color) {
        if (pass0) { s.setColor(outline); s.setStrokeWidth(w + 1.5f); }
        else { s.setColor(color); s.setStrokeWidth(w); }
        c.drawLine(x0, y0, x1, y1, s);
    }

    private void tail(Canvas c, float x0, float y0, float cx, float cy, float x1, float y1, int color) {
        p.reset();
        p.moveTo(x0, y0);
        p.quadTo(cx, cy, x1, y1);
        if (pass0) { s.setColor(outline); s.setStrokeWidth(3.9f); }
        else { s.setColor(color); s.setStrokeWidth(2.4f); }
        c.drawPath(p, s);
        if (!pass0 && (pattern == CatArt.SIAMESE || pattern == CatArt.TABBY)) {
            s.setColor(pattern == CatArt.SIAMESE ? point : mark);
            s.setStrokeWidth(2.4f);
            c.drawPoint(x1, y1, s);
        }
    }

    private void ear(Canvas c, float bx0, float by0, float tx, float ty, float bx1, float by1, int color, int inner) {
        p.reset();
        p.moveTo(bx0, by0);
        p.quadTo((bx0 + tx) / 2f - 0.4f, (by0 + ty) / 2f, tx, ty);
        p.quadTo((tx + bx1) / 2f + 0.4f, (ty + by1) / 2f, bx1, by1);
        p.close();
        if (pass0) { s.setColor(outline); s.setStrokeWidth(1.5f); c.drawPath(p, s); return; }
        f.setColor(color);
        c.drawPath(p, f);
        p.reset();
        float mx = (bx0 + bx1) / 2f, my = (by0 + by1) / 2f;
        p.moveTo(mx + (bx0 - mx) * 0.5f, my + (by0 - my) * 0.5f);
        p.lineTo(mx + (tx - mx) * 0.65f, my + (ty - my) * 0.65f);
        p.lineTo(mx + (bx1 - mx) * 0.5f, my + (by1 - my) * 0.5f);
        p.close();
        f.setColor(inner);
        c.drawPath(p, f);
    }

    private int earColor() { return pattern == CatArt.SIAMESE ? point : fur; }

    /** Face for the front view; mode 0 open, 1 closed (happy arcs), 2 wide, 3 meow. */
    private void face(Canvas c, float cx, float cy, int mode, long now, float lookX) {
        if (pass0) return;
        // muzzle
        detailOval(c, cx, cy + 2.2f, 2.9f, 1.8f, light);
        if (pattern == CatArt.SIAMESE) detailOval(c, cx, cy + 1.2f, 3.6f, 2.6f, point);
        // tabby forehead stripes
        if (pattern == CatArt.TABBY) {
            s.setColor(mark); s.setStrokeWidth(0.7f);
            c.drawLine(cx, cy - 5.6f, cx, cy - 3.6f, s);
            c.drawLine(cx - 1.6f, cy - 5.2f, cx - 1.2f, cy - 3.8f, s);
            c.drawLine(cx + 1.6f, cy - 5.2f, cx + 1.2f, cy - 3.8f, s);
        }
        float ex = 2.5f, ey = cy - 0.6f;
        s.setColor(0xFF2A1F26);
        s.setStrokeWidth(0.6f);
        if (mode == 1 || mode == 3) {
            // closed, smiling eyes
            r.set(cx - ex - 1.1f, ey - 0.6f, cx - ex + 1.1f, ey + 1.2f);
            c.drawArc(r, 200, 140, false, s);
            r.set(cx + ex - 1.1f, ey - 0.6f, cx + ex + 1.1f, ey + 1.2f);
            c.drawArc(r, 200, 140, false, s);
        } else {
            float ry = mode == 2 ? 1.5f : 1.25f;
            detailOval(c, cx - ex, ey, 1.15f, ry, eye);
            detailOval(c, cx + ex, ey, 1.15f, ry, eye);
            float pw = mode == 2 ? 0.75f : 0.38f;
            detailOval(c, cx - ex + lookX, ey, pw, ry * 0.9f, 0xFF2A1F26);
            detailOval(c, cx + ex + lookX, ey, pw, ry * 0.9f, 0xFF2A1F26);
            detailOval(c, cx - ex - 0.4f, ey - 0.5f, 0.32f, 0.32f, 0xFFFFFFFF);
            detailOval(c, cx + ex - 0.4f, ey - 0.5f, 0.32f, 0.32f, 0xFFFFFFFF);
        }
        // nose + mouth
        p.reset();
        p.moveTo(cx - 0.6f, cy + 1.2f); p.lineTo(cx + 0.6f, cy + 1.2f); p.lineTo(cx, cy + 1.9f); p.close();
        f.setColor(0xFFFF8FAB);
        c.drawPath(p, f);
        if (mode == 3) detailOval(c, cx, cy + 3.0f, 0.9f, 0.9f, 0xFFE0607E);
        else {
            s.setStrokeWidth(0.45f);
            r.set(cx - 1.2f, cy + 1.6f, cx, cy + 2.8f); c.drawArc(r, 0, 150, false, s);
            r.set(cx, cy + 1.6f, cx + 1.2f, cy + 2.8f); c.drawArc(r, 30, 150, false, s);
        }
        // cheeks
        f.setColor(0x33FF6F91);
        c.drawCircle(cx - 3.8f, cy + 1.6f, 0.9f, f);
        c.drawCircle(cx + 3.8f, cy + 1.6f, 0.9f, f);
        // whiskers
        int lum = ((fur >> 16) & 0xFF) * 3 + ((fur >> 8) & 0xFF) * 6 + (fur & 0xFF);
        s.setColor(lum < 900 ? 0xB3FFFFFF : 0x80554450);
        s.setStrokeWidth(0.25f);
        c.drawLine(cx - 2.6f, cy + 2.0f, cx - 6.2f, cy + 1.4f, s);
        c.drawLine(cx - 2.6f, cy + 2.6f, cx - 6.0f, cy + 3.0f, s);
        c.drawLine(cx + 2.6f, cy + 2.0f, cx + 6.2f, cy + 1.4f, s);
        c.drawLine(cx + 2.6f, cy + 2.6f, cx + 6.0f, cy + 3.0f, s);
    }

    private void santa(Canvas c, float cx, float topY, boolean flop) {
        if (hat == CatState.HAT_NONE) return;
        if (hat == CatState.HAT_PARTY) { party(c, cx, topY, flop); return; }
        float tipX = flop ? cx - 6.5f : cx + 5f, tipY = topY - 6f;
        p.reset();
        p.moveTo(cx - 4.4f, topY + 0.4f);
        p.quadTo(cx - 1f, topY - 5f, tipX, tipY);
        p.quadTo(cx + 2.5f, topY - 2.5f, cx + 4.4f, topY + 0.4f);
        p.close();
        if (pass0) { s.setColor(outline); s.setStrokeWidth(1.5f); c.drawPath(p, s); }
        else { f.setColor(0xFFD62839); c.drawPath(p, f); }
        r.set(cx - 5.2f, topY - 0.6f, cx + 5.2f, topY + 1.4f);
        if (pass0) c.drawRoundRect(r, 1f, 1f, s);
        else { f.setColor(0xFFFFFFFF); c.drawRoundRect(r, 1f, 1f, f); }
        oval(c, tipX, tipY, 1.2f, 1.2f, 0xFFFFFFFF);
    }

    /** New Year party hat: purple cone with gold stripes and a gold pompom, upright (tilted while napping). */
    private void party(Canvas c, float cx, float topY, boolean flop) {
        float tipX = flop ? cx - 4.5f : cx + 0.8f, tipY = topY - 7.2f;
        p.reset();
        p.moveTo(cx - 3.6f, topY + 0.4f);
        p.lineTo(tipX, tipY);
        p.lineTo(cx + 3.6f, topY + 0.4f);
        p.close();
        if (pass0) { s.setColor(outline); s.setStrokeWidth(1.5f); c.drawPath(p, s); }
        else {
            f.setColor(0xFF8B5CF6); c.drawPath(p, f);
            // two gold stripes across the cone
            c.save(); c.clipPath(p);
            s.setColor(0xFFFFD447); s.setStrokeWidth(0.9f);
            for (int i = 1; i <= 2; i++) {
                float k = i / 3f, y = topY + 0.4f + (tipY - topY - 0.4f) * k, x = cx + (tipX - cx) * k;
                c.drawLine(x - 4f, y + 0.8f, x + 4f, y - 0.8f, s);
            }
            c.restore();
        }
        r.set(cx - 4.4f, topY - 0.4f, cx + 4.4f, topY + 1.1f);
        if (pass0) c.drawRoundRect(r, 0.7f, 0.7f, s);
        else { f.setColor(0xFFFFD447); c.drawRoundRect(r, 0.7f, 0.7f, f); }
        oval(c, tipX, tipY, 1.3f, 1.3f, 0xFFFFD447);
    }

    // ---- poses

    /** Sitting, facing you: sit, blink, meow, ask (paw wave), eat (head in the bowl), held, fall. */
    private void front(Canvas c, CatActor a, long now, int st) {
        float breathe = (float) Math.sin(now / 700.0) * 0.25f;
        float sway = (float) Math.sin(now / 520.0);
        boolean eating = st == CatActor.EAT;
        // tail curling up behind
        tail(c, 14f, 34.5f, 4.5f, 33f, 5.5f + sway * 1.6f, 25.5f - Math.abs(sway) * 0.8f, pattern == CatArt.SIAMESE ? point : fur);
        // body (pear)
        oval(c, 18.5f, 32f, 7.5f, 4.6f, fur);
        oval(c, 20f, 28.5f + breathe * 0.3f, 6.6f, 7.4f + breathe, fur);
        detailOval(c, 21f, 29.5f, 3.4f, 5f + breathe, light);
        if (!pass0 && pattern == CatArt.CALICO) { detailOval(c, 16.4f, 27f, 3f, 3.4f, mark); detailOval(c, 14.2f, 32.5f, 2.6f, 1.8f, patch); }
        if (!pass0 && pattern == CatArt.TABBY) {
            s.setColor(mark); s.setStrokeWidth(0.8f);
            c.drawLine(14.6f, 27f, 16.4f, 26.4f, s); c.drawLine(14.2f, 29.6f, 16.2f, 29.2f, s); c.drawLine(14.6f, 32.2f, 16.6f, 32f, s);
        }
        int paw = pattern == CatArt.SIAMESE ? point : light;
        // front legs; when asking, the right paw waves
        limb(c, 18.2f, 30f, 18.2f, 36.2f, 2.2f, fur);
        if (st == CatActor.ASK) {
            float wave = (float) Math.sin(now / 140.0) * 1.5f;
            limb(c, 23f, 28f, 27.5f + wave * 0.4f, 20f + wave, 2.2f, fur);
            oval(c, 27.5f + wave * 0.4f, 19.6f + wave, 1.3f, 1.2f, paw);
        } else limb(c, 22.4f, 30f, 22.4f, 36.2f, 2.2f, fur);
        oval(c, 18.2f, 36.4f, 1.5f, 0.9f, paw);
        if (st != CatActor.ASK) oval(c, 22.4f, 36.4f, 1.5f, 0.9f, paw);
        oval(c, 13.4f, 36.4f, 1.6f, 0.9f, paw);
        // head
        float hx = 21f, hy = eating ? 21f + (float) Math.sin(now / 210.0) * 0.9f : 16.2f + breathe * 0.4f;
        if (st == CatActor.MEOW) hy -= 0.6f;
        float tilt = eating ? 0f : (float) Math.sin(now / 2300.0) * 3f;
        c.save();
        c.rotate(tilt, hx, hy);
        int inner = 0xFFFF9FB5;
        ear(c, hx - 6.2f, hy - 2.2f, hx - 5.2f, hy - 9.2f, hx - 1.6f, hy - 5.4f, earColor(), inner);
        ear(c, hx + 6.2f, hy - 2.2f, hx + 5.2f, hy - 9.2f, hx + 1.6f, hy - 5.4f, earColor(), inner);
        oval(c, hx, hy, 6.6f, 5.8f, fur);
        if (!pass0 && pattern == CatArt.CALICO) detailOval(c, hx - 3.2f, hy - 2.6f, 2.6f, 2.2f, patch);
        int mode;
        if (eating || st == CatActor.MEOW) mode = st == CatActor.MEOW ? 3 : 1;
        else if (st == CatActor.FALL || st == CatActor.ASK) mode = 2;
        else mode = a.blinking ? 1 : 0;
        // a slow blink now and then (a cat "I love you")
        if (mode == 0 && (now / 100) % 60 < 2) mode = 1;
        float look = (float) Math.sin(now / 3100.0) * 0.35f;
        face(c, hx, hy, mode, now, look);
        if (eating && !pass0) {
            // tongue lapping
            if ((now / 210) % 2 == 0) detailOval(c, hx, hy + 4.3f, 0.8f, 0.9f, 0xFFFF7F9C);
        }
        santa(c, hx, hy - 5.4f, false);
        c.restore();
    }

    /** Walking or running, side view facing right. */
    private void side(Canvas c, CatActor a, long now, boolean run) {
        double t = now / (run ? 75.0 : 140.0);
        float bob = (float) Math.abs(Math.sin(t)) * (run ? 1.2f : 0.5f);
        float by = 27.5f - bob;
        float sw = (float) Math.sin(t) * (run ? 3.2f : 2f);
        int tailC = pattern == CatArt.SIAMESE ? point : fur;
        tail(c, 9.5f, by - 1f, 3.5f, by - 3f, 3.5f + sw * 0.5f, by - 9f, tailC);
        // far legs
        limb(c, 12.5f, by + 2f, 12.5f - sw, 36.2f, 1.9f, mark);
        limb(c, 25f, by + 2f, 25f + sw, 36.2f, 1.9f, mark);
        oval(c, 19f, by, 11f, 5.4f, fur);
        detailOval(c, 20f, by + 2.6f, 7.5f, 2f, light);
        if (!pass0 && pattern == CatArt.TABBY) {
            s.setColor(mark); s.setStrokeWidth(0.9f);
            for (int i = 0; i < 4; i++) c.drawLine(13f + i * 3.2f, by - 5f, 14f + i * 3.2f, by - 2.2f, s);
        }
        if (!pass0 && pattern == CatArt.CALICO) { detailOval(c, 15f, by - 1.5f, 3.4f, 2.6f, mark); detailOval(c, 23f, by - 1f, 2.6f, 2.2f, patch); }
        // near legs
        int paw = pattern == CatArt.SIAMESE ? point : light;
        limb(c, 14f, by + 2.5f, 14f + sw, 36.2f, 2.1f, fur);
        limb(c, 26.5f, by + 2.5f, 26.5f - sw, 36.2f, 2.1f, fur);
        oval(c, 14f + sw, 36.4f, 1.4f, 0.8f, paw);
        oval(c, 26.5f - sw, 36.4f, 1.4f, 0.8f, paw);
        // head
        float hx = 31.5f, hy = by - 5.5f;
        ear(c, hx - 4.2f, hy - 2.6f, hx - 3.2f, hy - 8.4f, hx - 0.6f, hy - 4.6f, earColor(), 0xFFFF9FB5);
        ear(c, hx - 0.8f, hy - 4.4f, hx + 1.6f, hy - 9f, hx + 3.4f, hy - 3.2f, earColor(), 0xFFFF9FB5);
        oval(c, hx, hy, 5.4f, 4.8f, fur);
        if (pass0) { santa(c, hx - 0.5f, hy - 4.4f, false); return; }
        detailOval(c, hx + 3.4f, hy + 1.6f, 2.4f, 1.7f, pattern == CatArt.SIAMESE ? point : light);
        f.setColor(0xFFFF8FAB);
        c.drawCircle(hx + 5.3f, hy + 0.8f, 0.55f, f);
        boolean blink = a.blinking || (now / 100) % 50 < 1;
        if (blink) { s.setColor(0xFF2A1F26); s.setStrokeWidth(0.5f); c.drawLine(hx + 0.8f, hy - 0.6f, hx + 2.6f, hy - 0.6f, s); }
        else { detailOval(c, hx + 1.8f, hy - 0.8f, 1f, 1.15f, eye); detailOval(c, hx + 2.1f, hy - 0.8f, 0.36f, 1f, 0xFF2A1F26); }
        santa(c, hx - 0.5f, hy - 4.4f, false);
    }

    /** Curled up asleep, slow breathing. */
    private void sleep(Canvas c, long now) {
        float br = (float) Math.sin(now / 1100.0) * 0.45f;
        int tailC = pattern == CatArt.SIAMESE ? point : fur;
        oval(c, 19.5f, 32f - br * 0.4f, 12.5f, 4.8f + br, fur);
        if (!pass0 && pattern == CatArt.CALICO) { detailOval(c, 15f, 31f, 3.6f, 2.4f, mark); detailOval(c, 22f, 30.6f, 3f, 2f, patch); }
        if (!pass0 && pattern == CatArt.TABBY) {
            s.setColor(mark); s.setStrokeWidth(0.9f);
            for (int i = 0; i < 4; i++) c.drawLine(12f + i * 3.6f, 27.8f - br, 12.6f + i * 3.6f, 30.4f, s);
        }
        tail(c, 8f, 34.4f, 16f, 38.4f, 27f, 35.6f, tailC);
        float hx = 29.5f, hy = 30.4f - br * 0.3f;
        ear(c, hx - 4.6f, hy - 2f, hx - 4.4f, hy - 7.2f, hx - 1.2f, hy - 4.4f, earColor(), 0xFFFF9FB5);
        ear(c, hx + 4.4f, hy - 2.2f, hx + 4.8f, hy - 7f, hx + 1.4f, hy - 4.4f, earColor(), 0xFFFF9FB5);
        oval(c, hx, hy, 5.4f, 4.6f, fur);
        oval(c, hx - 3.5f, 35.6f, 1.6f, 0.9f, pattern == CatArt.SIAMESE ? point : light);
        if (!pass0) {
            detailOval(c, hx, hy + 1.9f, 2.4f, 1.5f, pattern == CatArt.SIAMESE ? point : light);
            s.setColor(0xFF2A1F26); s.setStrokeWidth(0.5f);
            r.set(hx - 3.4f, hy - 1.6f, hx - 1.2f, hy + 0.2f); c.drawArc(r, 20, 140, false, s);
            r.set(hx + 1.2f, hy - 1.6f, hx + 3.4f, hy + 0.2f); c.drawArc(r, 20, 140, false, s);
            f.setColor(0xFFFF8FAB); c.drawCircle(hx, hy + 1.2f, 0.5f, f);
        }
        santa(c, hx, hy - 4f, true);
    }
}
