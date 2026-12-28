package io.github.dev129.felineui;

import android.graphics.Bitmap;

import java.util.HashMap;
import java.util.Map;

/**
 * Original procedural pixel cats, ported from catpet/src/SpriteGrid.cs so the phone cat
 * looks exactly like the Windows cat. Each frame is a 40x38 indexed grid (6 spare rows on top
 * for the Santa hat or the New Year party hat), painted to a small ARGB bitmap and scaled up without smoothing.
 */
final class CatArt {
    static final int W = 40, H0 = 32, TOP = 6, H = H0 + TOP;

    // frames
    static final int SIT = 0, BLINK = 1, MEOW = 2, WALK0 = 3, RUN0 = 7, SLEEP0 = 11, SLEEP1 = 12, HELD = 13, FALL = 14, ALERT0 = 15, ALERT1 = 16, EAT0 = 17, EAT1 = 18;
    static final int FRAMES = 19;

    // palette indexes
    static final byte T = 0, INK = 1, FUR = 2, LIGHT = 3, MARK = 4, EYE = 5, PINK = 6, SHINE = 7, POINT = 8, PATCH = 9, RED = 10, SNOW = 11, OUTLINE = 12, GOLD = 13, PARTY = 14;

    static final int PLAIN = 0, TABBY = 1, CALICO = 2, SIAMESE = 3;

    static final class Breed {
        final String name; final int pattern; final int[] rgb;
        Breed(String n, int p, int... rgb) { name = n; pattern = p; this.rgb = rgb; }
    }

    static final Breed[] BREEDS = {
        new Breed("Orange Tabby", TABBY, 0xF28C38, 0xFFE3C4, 0xC9651E, 0x7BC96F, 0xF28C38, 0xC9651E),
        new Breed("Black", PLAIN, 0x35303B, 0x413B47, 0x2A2630, 0xF2C14E, 0x35303B, 0x35303B),
        new Breed("White", PLAIN, 0xF7F3EE, 0xFFFFFF, 0xE6E0D8, 0x6FB7E8, 0xF7F3EE, 0xF7F3EE),
        new Breed("Grey Tabby", TABBY, 0x9C96A6, 0xD9D4DE, 0x6C6676, 0x8BC34A, 0x9C96A6, 0x6C6676),
        new Breed("Calico", CALICO, 0xFBF6EF, 0xFFFFFF, 0xE8913A, 0x5B8C5A, 0xFBF6EF, 0x3A3036),
        new Breed("Siamese", SIAMESE, 0xF3E6D3, 0xF7EEE2, 0xD9C3A5, 0x5DA9E9, 0x5A4036, 0x5A4036),
        new Breed("Tuxedo", PLAIN, 0x35303B, 0xFFFFFF, 0x2A2630, 0x9ED36A, 0x35303B, 0x35303B),
        new Breed("Indian Street Cat", TABBY, 0xC8A27A, 0xF1E3CF, 0x9A7652, 0xC9A227, 0xC8A27A, 0x8A6A4C),
    };

    static final int INK_RGB = 0x2A1F26, GLOW_RGB = 0xFFF1E4;

    /** glow = light outline so the cat stays visible on dark backgrounds (dark mode, night, cover). */
    static int[] palette(Breed b, boolean glow) {
        return new int[]{0, INK_RGB, b.rgb[0], b.rgb[1], b.rgb[2], b.rgb[3], 0xFF8FAB, 0xFFFFFF, b.rgb[4], b.rgb[5], 0xD62839, 0xFFFFFF, glow ? GLOW_RGB : INK_RGB, 0xFFD447, 0x8B5CF6};
    }

    static int[] palette(Breed b) { return palette(b, false); }

    private static final Map<String, Bitmap[]> CACHE = new HashMap<>();

    /** Frames for one breed, index [frame*2 + (mirror?1:0)]. 1 px per grid cell; scale when drawing. */
    static Bitmap[] frames(int breed, boolean hat) { return frames(breed, hat ? CatState.HAT_SANTA : CatState.HAT_NONE, false); }
    static Bitmap[] frames(int breed, boolean hat, boolean glow) { return frames(breed, hat ? CatState.HAT_SANTA : CatState.HAT_NONE, glow); }
    static Bitmap[] frames(int breed, int hat) { return frames(breed, hat, false); }

    /** hat: CatState.HAT_NONE, HAT_SANTA or HAT_PARTY. */
    static synchronized Bitmap[] frames(int breed, int hat, boolean glow) {
        String key = breed + "|" + hat + "|" + glow;
        Bitmap[] hit = CACHE.get(key);
        if (hit != null) return hit;
        Breed b = BREEDS[Math.max(0, Math.min(BREEDS.length - 1, breed))];
        int[] pal = palette(b, glow);
        Bitmap[] out = new Bitmap[FRAMES * 2];
        for (int f = 0; f < FRAMES; f++) {
            byte[][] g = frame(f, b.pattern, hat);
            out[f * 2] = paint(g, pal, false);
            out[f * 2 + 1] = paint(g, pal, true);
        }
        CACHE.put(key, out);
        return out;
    }

    static synchronized void clear() { CACHE.clear(); }

    private static Bitmap paint(byte[][] g, int[] pal, boolean mirror) {
        int[] px = new int[W * H];
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                byte v = g[y][mirror ? W - 1 - x : x];
                if (v != T) px[y * W + x] = 0xFF000000 | pal[v];
            }
        return Bitmap.createBitmap(px, W, H, Bitmap.Config.ARGB_8888);
    }

    // ---------------------------------------------------------------- grid
    private static byte[][] g;   // current grid while drawing (single-threaded, under the class lock)
    private static int oy;       // y offset (TOP rows reserved for the hat)

    static synchronized byte[][] frame(int f, int pattern, int hat) {
        g = new byte[H][W];
        oy = TOP;
        draw(f);
        applyPattern(f, pattern);
        if (hat == CatState.HAT_SANTA) hat(f, false);
        else if (hat == CatState.HAT_PARTY) hat(f, true);
        outline();
        byte[][] r = g; g = null;
        return r;
    }

    private static void px(int x, int y, byte v) { y += oy; if (x >= 0 && x < W && y >= 0 && y < H) g[y][x] = v; }
    private static byte get(int x, int y) { y += oy; return (x >= 0 && x < W && y >= 0 && y < H) ? g[y][x] : T; }

    private static void ell(double cx, double cy, double rx, double ry, byte v) {
        for (int y = (int) Math.floor(cy - ry); y <= (int) Math.ceil(cy + ry); y++)
            for (int x = (int) Math.floor(cx - rx); x <= (int) Math.ceil(cx + rx); x++) {
                double dx = (x - cx) / (rx + 0.3), dy = (y - cy) / (ry + 0.3);
                if (dx * dx + dy * dy <= 1.0) px(x, y, v);
            }
    }
    private static void rect(int x0, int y0, int x1, int y1, byte v) { for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) px(x, y, v); }
    private static void line(double x0, double y0, double x1, double y1, double r, byte v) {
        int steps = (int) (Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) * 2) + 1;
        for (int i = 0; i <= steps; i++) { double t = i / (double) steps; ell(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, r, r, v); }
    }
    private static void curve(double x0, double y0, double cx, double cy, double x1, double y1, double r, byte v, byte tip) {
        for (int i = 0; i <= 30; i++) {
            double t = i / 30.0, a = (1 - t) * (1 - t), b = 2 * (1 - t) * t, c = t * t;
            ell(a * x0 + b * cx + c * x1, a * y0 + b * cy + c * y1, r, r, t > 0.8 ? tip : v);
        }
    }
    private static void tri(double ax, double ay, double bx, double by, double cx, double cy, byte v) {
        for (int y = -oy; y < H - oy; y++) for (int x = 0; x < W; x++) {
            double d1 = (x - bx) * (ay - by) - (ax - bx) * (y - by), d2 = (x - cx) * (by - cy) - (bx - cx) * (y - cy), d3 = (x - ax) * (cy - ay) - (cx - ax) * (y - ay);
            boolean neg = d1 < 0 || d2 < 0 || d3 < 0, pos = d1 > 0 || d2 > 0 || d3 > 0;
            if (!(neg && pos)) px(x, y, v);
        }
    }

    private static void head(int cx, int cy, int r, String eyes) {
        tri(cx - r, cy - 1, cx - r + 1, cy - r - 3, cx - 1, cy - r + 1, FUR);
        tri(cx + r, cy - 1, cx + r - 1, cy - r - 3, cx + 1, cy - r + 1, FUR);
        px(cx - r + 1, cy - r - 1, POINT); px(cx + r - 1, cy - r - 1, POINT);
        px(cx - r + 1, cy - r, PINK); px(cx + r - 1, cy - r, PINK);
        ell(cx, cy, r, r - 1, FUR);
        ell(cx, cy + 2, 2.2, 1.3, LIGHT);
        px(cx, cy + 1, PINK);
        eyes(cx - 2, cy - 1, cx + 2, cy - 1, eyes);
    }
    private static void eyes(int lx, int ly, int rx, int ry, String mode) {
        int[][] pts = {{lx, ly}, {rx, ry}};
        for (int[] p : pts) {
            int x = p[0], y = p[1];
            if (mode.equals("closed")) { px(x - 1, y + 1, INK); px(x, y + 1, INK); }
            else if (mode.equals("wide")) { rect(x - 1, y - 1, x, y + 1, EYE); px(x, y, INK); px(x - 1, y - 1, SHINE); }
            else { rect(x - 1, y, x, y + 1, EYE); px(x, y + 1, INK); px(x - 1, y, SHINE); }
        }
    }
    private static void sideHead(int cx, int cy, int r) {
        tri(cx - 3, cy - r + 1, cx - 2, cy - r - 3, cx + 1, cy - r + 1, FUR);
        tri(cx, cy - r + 1, cx + 2, cy - r - 3, cx + 3, cy - r + 2, FUR);
        px(cx - 2, cy - r - 1, POINT); px(cx + 2, cy - r - 1, POINT);
        ell(cx, cy, r, r - 1, FUR);
        ell(cx + r - 1, cy + 1, 2, 1.5, LIGHT);
        px(cx + r + 1, cy, PINK);
        rect(cx + 1, cy - 2, cx + 2, cy - 1, EYE); px(cx + 2, cy - 1, INK); px(cx + 1, cy - 2, SHINE);
    }
    private static void paw(int x, int y) { rect(x, y, x + 1, y, LIGHT); }
    private static void leg(int x, int y, boolean lifted) { rect(x, y, x + 1, lifted ? 28 : 30, FUR); paw(x, lifted ? 28 : 30); }

    private static void sitBody(boolean frontLegs) {
        curve(12, 29, 4, 30, 5, 21, 1.2, FUR, POINT);
        ell(15, 26, 6, 4, FUR);
        ell(19, 22, 7, 7, FUR);
        ell(22, 22, 3.5, 5, LIGHT);
        if (frontLegs) { rect(19, 24, 20, 30, FUR); rect(22, 24, 23, 30, FUR); paw(19, 30); paw(22, 30); }
        rect(11, 29, 16, 30, FUR); paw(11, 30);
    }

    private static void draw(int f) {
        if (f == SIT) { sitBody(true); head(22, 10, 6, "open"); }
        else if (f == BLINK) { sitBody(true); head(22, 10, 6, "closed"); }
        else if (f == MEOW) { sitBody(true); head(22, 9, 6, "closed"); rect(21, 12, 23, 13, PINK); px(22, 13, INK); }
        else if (f >= WALK0 && f < WALK0 + 4) {
            int k = f - WALK0;
            int[] a = {1, 0, -1, 0}, b = {-1, 0, 1, 0};
            int sway = new int[]{0, 1, 0, -1}[k];
            curve(9, 20, 3, 18, 4 + sway, 11, 1.2, FUR, POINT);
            leg(11 + a[k], 25, k == 1); leg(14 + b[k], 25, k == 3);
            ell(18, 22, 10, 5, FUR); ell(19, 25, 7, 1.8, LIGHT);
            leg(22 + b[k], 25, k == 3); leg(25 + a[k], 25, k == 1);
            sideHead(29, 15, 5);
        } else if (f >= RUN0 && f < RUN0 + 4) {
            int k = f - RUN0; boolean open = k % 2 == 0; int up = open ? 0 : -1;
            line(8, 19 + up, 1, 15 + up, 1.2, FUR); px(1, 15 + up, POINT);
            if (open) {
                line(11, 22, k == 0 ? 4 : 5, 28, 1, FUR); line(13, 22, k == 0 ? 6 : 8, 29, 1, FUR);
                line(24, 22, k == 0 ? 32 : 31, 27, 1, FUR); line(26, 22, k == 0 ? 34 : 33, 29, 1, FUR);
            } else {
                line(13, 22, 17, 29, 1, FUR); line(15, 22, 19, 29, 1, FUR);
                line(22, 22, 20, 29, 1, FUR); line(24, 22, 22, 29, 1, FUR);
            }
            ell(18, 20 + up, 11, 4, FUR); ell(19, 23 + up, 7, 1.3, LIGHT);
            sideHead(30, 16 + up, 5);
        } else if (f == SLEEP0 || f == SLEEP1) {
            boolean inh = f == SLEEP1;
            ell(19, 26, 12, 5, FUR);
            ell(23, 25, 4, inh ? 3 : 2, FUR);
            curve(8, 29, 14, 32, 27, 30, 1.2, FUR, POINT);
            head(29, 24, 5, "closed");
        } else if (f == HELD || f == FALL) {
            boolean fall = f == FALL;
            line(21, 27, 25, 31, 1.2, FUR); px(25, 31, POINT);
            if (fall) {
                line(17, 18, 11, 15, 1, FUR); line(23, 18, 29, 15, 1, FUR); paw(10, 15); paw(28, 15);
                line(17, 25, 12, 29, 1, FUR); line(23, 25, 28, 29, 1, FUR); paw(11, 29); paw(28, 29);
            } else {
                rect(17, 22, 18, 27, FUR); rect(21, 22, 22, 27, FUR); paw(17, 27); paw(21, 27);
                rect(15, 25, 16, 30, FUR); rect(23, 25, 24, 30, FUR); paw(15, 30); paw(23, 30);
            }
            ell(20, 20, 5, 8, FUR); ell(20, 21, 3, 5, LIGHT);
            head(20, 9, 6, fall ? "wide" : "open");
        } else if (f == ALERT0 || f == ALERT1) {
            boolean up = f == ALERT0;
            sitBody(false); rect(19, 24, 20, 30, FUR); paw(19, 30);
            line(23, 21, up ? 29 : 30, up ? 12 : 15, 1, FUR); paw(up ? 29 : 30, up ? 11 : 14);
            head(22, 9, 6, "wide");
        } else if (f == EAT0 || f == EAT1) {
            // head down in the bowl, chewing (EAT1 a little higher, tongue out)
            boolean up = f == EAT1;
            sitBody(true);
            head(22, up ? 13 : 14, 6, "closed");
            if (up) { px(22, 18, PINK); px(23, 18, PINK); }
        }
    }

    private static void applyPattern(int f, int p) {
        if (p == TABBY) {
            for (int y = 0; y < H0 - 3; y++) for (int x = 0; x < W; x++)
                if (get(x, y) == FUR && (x + y / 2) % 4 == 0) px(x, y, MARK);
        } else if (p == CALICO) {
            boolean side = f >= WALK0 && f < RUN0 + 4;
            int[][] spots = side ? new int[][]{{14, 20, 4, MARK}, {22, 21, 3, PATCH}, {29, 12, 3, MARK}}
                                 : new int[][]{{17, 19, 4, MARK}, {14, 26, 3, PATCH}, {19, 6, 3, PATCH}};
            for (int[] s : spots) {
                int cx = s[0], cy = s[1], r = s[2];
                for (int y = cy - r; y <= cy + r; y++) for (int x = cx - r; x <= cx + r; x++)
                    if (get(x, y) == FUR && (x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r) px(x, y, (byte) s[3]);
            }
        } else if (p == SIAMESE) {
            for (int y = 0; y < H0; y++) for (int x = 0; x < W; x++)
                if (get(x, y) == LIGHT && y >= H0 - 4) px(x, y, POINT);
        }
    }

    /** Santa hat (or party hat) sitting between the ears. Head centre per frame comes from draw(). */
    private static void hat(int f, boolean party) {
        int cx, top;   // top = y of the top of the skull
        if (f == SIT || f == BLINK) { cx = 22; top = 5; }
        else if (f == MEOW) { cx = 22; top = 4; }
        else if (f >= WALK0 && f < WALK0 + 4) { cx = 29; top = 11; }
        else if (f >= RUN0 && f < RUN0 + 4) { cx = 30; top = (f - RUN0) % 2 == 0 ? 12 : 11; }
        else if (f == SLEEP0 || f == SLEEP1) { cx = 29; top = 20; }
        else if (f == HELD || f == FALL) { cx = 20; top = 4; }
        else if (f == EAT0 || f == EAT1) { cx = 22; top = f == EAT0 ? 9 : 8; }
        else { cx = 22; top = 4; }
        boolean sleeping = f == SLEEP0 || f == SLEEP1;
        if (party) {
            // purple cone with gold stripes, standing up (tilted while napping), gold pompom
            int tx = sleeping ? cx - 5 : cx + 1, ty = top - 7;
            tri(cx - 3, top, cx + 3, top, tx, ty, PARTY);
            for (int y = top - 6; y <= top; y++) {
                if (((y - top) & 3) != 2) continue;   // a gold stripe every 4 rows
                for (int x = cx - 5; x <= cx + 5; x++) if (get(x, y) == PARTY) px(x, y, GOLD);
            }
            rect(cx - 4, top, cx + 4, top, GOLD);
            ell(tx, ty, 1.2, 1.2, GOLD);
            return;
        }
        // red cone, tip flopping to the side
        int tipX = sleeping ? cx - 7 : cx + 5, tipY = top - 6;
        tri(cx - 4, top, cx + 4, top, tipX, tipY, RED);
        // white fur brim and pompom
        rect(cx - 5, top, cx + 5, top + 1, SNOW);
        ell(tipX, tipY, 1.2, 1.2, SNOW);
    }

    private static void outline() {
        boolean[][] add = new boolean[H][W];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            if (g[y][x] != T) continue;
            add[y][x] = (x > 0 && g[y][x - 1] > INK) || (x < W - 1 && g[y][x + 1] > INK) || (y > 0 && g[y - 1][x] > INK) || (y < H - 1 && g[y + 1][x] > INK);
        }
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) if (add[y][x]) g[y][x] = OUTLINE;
    }

    private CatArt() {}
}
