package io.github.dev129.felineui;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Feline Studio for Android, like the Windows one: change things on a draft, watch the live preview,
 * then Apply (everything updates: floating cat, wallpaper, widget, cover) or Undo the last Apply.
 */
public class StudioActivity extends Activity {
    private CatState draft;
    private Look.Pal pal;
    private float dp;
    private Preview preview;
    private TextView applyBtn, undoBtn;
    private LinearLayout body;
    private final List<Runnable> repaint = new ArrayList<>();

    /** One-click looks: name, breed, accent, scene, voice, speed. */
    private static final Object[][] LOOKS = {
            {"🧡 Cosy Orange", 0, 0, 0, 0, 1},
            {"🖤 Midnight Panther", 1, 3, 3, 3, 0},
            {"🤍 Snowball", 2, 4, 1, 1, 1},
            {"🐾 Street Smart", 7, 2, 2, 0, 2},
            {"💙 Royal Siamese", 5, 3, 2, 1, 0},
            {"🎩 Tuxedo Party", 6, 1, 1, 2, 2},
    };

    @Override protected void onCreate(Bundle b) {
        int look = Look.choice(this);
        if (look == Look.LIGHT) setTheme(R.style.Feline_Light);
        else if (look == Look.DARK) setTheme(R.style.Feline_Dark);
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        Sfx.init(this);
        if (b == null) CatState.copyLook(this, CatState.MAIN, CatState.DRAFT);   // start from what is applied now
        draft = new CatState(this, CatState.DRAFT);
        build();
    }

    private int px(float v) { return (int) (v * dp); }

    private GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r * dp);
        return g;
    }

    private TextView text(ViewGroup p, String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        p.addView(t);
        return t;
    }

    private LinearLayout section(String title, String hint) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(pal.card, 24));
        c.setElevation(pal.dark ? 0 : px(2));
        c.setPadding(px(16), px(14), px(16), px(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(14);
        body.addView(c, lp);
        text(c, title, 18, pal.text, true);
        if (hint != null) { TextView t = text(c, hint, 13, pal.sub, false); t.setPadding(0, px(2), 0, px(4)); }
        return c;
    }

    private HorizontalScrollView row(LinearLayout parent, LinearLayout[] out) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, px(8), 0, px(2));
        hs.addView(r);
        parent.addView(hs);
        out[0] = r;
        return hs;
    }

    /** A rounded chip; selected chips are filled with the Studio colour. */
    private TextView chip(LinearLayout r, String label, final Selected sel, View.OnClickListener l) {
        final TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(14), px(9), px(14), px(9));
        t.setOnClickListener(v -> { l.onClick(v); changed(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = px(8);
        r.addView(t, lp);
        Runnable paint = () -> {
            boolean on = sel.is();
            t.setBackground(round(on ? draft.accent() : pal.soft, 999));
            t.setTextColor(on ? 0xFFFFFFFF : pal.softText);
        };
        repaint.add(paint);
        paint.run();
        return t;
    }

    interface Selected { boolean is(); }

    private void toggle(LinearLayout parent, String label, boolean on, Switch.OnCheckedChangeListener l) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextColor(pal.text);
        s.setTextSize(15);
        s.setChecked(on);
        s.setPadding(0, px(10), 0, px(2));
        s.setOnCheckedChangeListener((b, v) -> { l.onCheckedChanged(b, v); changed(); });
        repaint.add(() -> {
            int a = draft.accent();
            s.setThumbTintList(ColorStateList.valueOf(s.isChecked() ? a : 0xFFBDB3BA));
            s.setTrackTintList(ColorStateList.valueOf(s.isChecked() ? (a & 0x00FFFFFF) | 0x66000000 : 0x33888888));
        });
        parent.addView(s);
    }

    @SuppressWarnings("deprecation")
    private void build() {
        boolean dark = Look.dark(this);
        pal = new Look.Pal(dark);
        getWindow().setStatusBarColor(pal.bg);
        if (dark || Build.VERSION.SDK_INT >= 27) getWindow().setNavigationBarColor(pal.bg);
        if (!dark) {
            int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 27) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            getWindow().getDecorView().setSystemUiVisibility(f);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new MainActivity.PawBackground(pal.bg, pal.paw, dp));
        root.setFitsSystemWindows(true);

        TextView title = text(root, "✨ Feline Studio", 22, pal.text, true);
        title.setPadding(px(18), px(12), px(18), px(6));

        // live preview (a tiny home screen with the draft cat)
        preview = new Preview(this, draft);
        FrameLayout pf = new FrameLayout(this);
        pf.setBackground(round(pal.card, 24));
        pf.setClipToOutline(true);
        pf.setPadding(px(6), px(6), px(6), px(6));
        pf.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(190));
        pl.leftMargin = pl.rightMargin = px(16);
        root.addView(pf, pl);
        TextView hint = text(root, "Live preview: tap the cat, or tap where it should run", 12, pal.sub, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, px(4), 0, 0);

        ScrollView sv = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(px(16), 0, px(16), px(16));
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout[] r = new LinearLayout[1];

        // 1. one-click looks
        LinearLayout looks = section("🪄 One-click looks", "A whole new cat in one tap. You can still change each part below.");
        row(looks, r);
        for (Object[] lk : LOOKS) {
            chip(r[0], (String) lk[0], () -> draft.breed() == (int) lk[1] && draft.accentIndex() == (int) lk[2] && draft.scene() == (int) lk[3], v -> {
                draft.setBreed((int) lk[1]); draft.setAccent((int) lk[2]); draft.setScene((int) lk[3]);
                draft.setVoice((int) lk[4]); draft.setSpeed((int) lk[5]);
            });
        }

        // 2. breed with little cat pictures
        LinearLayout breed = section("🐱 Breed", null);
        row(breed, r);
        for (int i = 0; i < CatArt.BREEDS.length; i++) {
            final int bi = i;
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(px(8), px(8), px(8), px(8));
            ImageView iv = new ImageView(this);
            Bitmap f = CatArt.frames(i, false, dark)[CatArt.SIT * 2];
            iv.setImageBitmap(Bitmap.createScaledBitmap(f, CatArt.W * 2, CatArt.H * 2, false));
            tile.addView(iv, new LinearLayout.LayoutParams(px(72), px(68)));
            TextView name = text(tile, CatArt.BREEDS[i].name, 12, pal.text, false);
            name.setGravity(Gravity.CENTER);
            name.setMaxWidth(px(84));
            tile.setOnClickListener(v -> { draft.setBreed(bi); changed(); });
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.rightMargin = px(8);
            r[0].addView(tile, tl);
            repaint.add(() -> {
                GradientDrawable g = round(pal.soft, 18);
                if (draft.breed() == bi) g.setStroke(px(3), draft.accent());
                tile.setBackground(g);
            });
        }
        text(breed, "Size", 13, pal.sub, true).setPadding(0, px(10), 0, 0);
        row(breed, r);
        String[] sizes = {"Small", "Medium", "Large"};
        for (int i = 0; i < 3; i++) { final int s = i + 2; chip(r[0], sizes[i], () -> draft.size() == s, v -> draft.setSize(s)); }

        // 3. colours + light/dark
        LinearLayout colours = section("🎨 Colours", "The colour of buttons and highlights in the app.");
        row(colours, r);
        for (int i = 0; i < CatState.ACCENTS.length; i++) {
            final int ci = i;
            TextView sw = chip(r[0], "● " + CatState.ACCENT_NAMES[i], () -> draft.accentIndex() == ci, v -> draft.setAccent(ci));
            repaint.add(() -> { if (draft.accentIndex() != ci) sw.setTextColor(CatState.ACCENTS[ci]); });
        }
        text(colours, "Light or dark", 13, pal.sub, true).setPadding(0, px(10), 0, 0);
        row(colours, r);
        String[] looksL = {"📱 Like my phone", "☀️ Light", "🌙 Dark"};
        for (int i = 0; i < 3; i++) { final int li = i; chip(r[0], looksL[i], () -> draft.look() == li, v -> draft.setLook(li)); }

        // 4. wallpaper scene
        LinearLayout scene = section("🏡 Wallpaper scene", "For the cat live wallpaper and this preview.");
        row(scene, r);
        String[] scenes = {"🌗 Match light/dark", "🌤️ Day", "🌇 Sunset", "🌙 Night"};
        for (int i = 0; i < 4; i++) { final int si = i; chip(r[0], scenes[i], () -> draft.scene() == si, v -> draft.setScene(si)); }
        toggle(scene, "🎄 Christmas hat and snow (18 Dec – 1 Jan)", draft.christmasOn(), (b2, v) -> draft.setChristmasOn(v));

        // 5. sounds
        LinearLayout sounds = section("🔊 Sounds", "Real cat recordings. Tap a voice to hear it.");
        row(sounds, r);
        String[] voices = {"🎲 Mix", "😺 Siamese", "🐈 British", "🐾 Little mrrp"};
        for (int i = 0; i < 4; i++) {
            final int vi = i;
            chip(r[0], voices[i], () -> draft.voice() == vi, v -> { draft.setVoice(vi); if (draft.sounds()) Sfx.preview(this, vi); });
        }
        toggle(sounds, "Meow sounds (quiet when your phone is on silent)", draft.sounds(), (b2, v) -> draft.setSounds(v));
        toggle(sounds, "Purr vibration", draft.haptics(), (b2, v) -> draft.setHaptics(v));

        // 6. animation
        LinearLayout anim = section("🏃 How lively I am", null);
        row(anim, r);
        String[] speeds = {"😴 Calm", "🙂 Normal", "⚡ Playful"};
        for (int i = 0; i < 3; i++) { final int sp = i; chip(r[0], speeds[i], () -> draft.speed() == sp, v -> draft.setSpeed(sp)); }
        toggle(anim, "Walk around by myself (off = I stay where you put me)", draft.roam(), (b2, v) -> draft.setRoam(v));

        TextView reset = text(body, "↺  Back to the original look", 14, pal.sub, false);
        reset.setGravity(Gravity.CENTER);
        reset.setPadding(0, px(16), 0, px(6));
        reset.setOnClickListener(v -> {
            draft.prefs().edit().clear().putBoolean("sounds", true).commit();
            Toast.makeText(this, "Original look in the preview. Tap Apply to keep it.", Toast.LENGTH_SHORT).show();
            recreateUi();
        });

        // Apply / Undo bar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(px(16), px(10), px(16), px(12));
        bar.setBackgroundColor(pal.bg);
        undoBtn = barButton(bar, "↩  Undo", false);
        undoBtn.setOnClickListener(v -> undo());
        applyBtn = barButton(bar, "✓  Apply", true);
        applyBtn.setOnClickListener(v -> apply());
        root.addView(bar);

        setContentView(root);
        changed();
    }

    private TextView barButton(LinearLayout bar, String s, boolean main) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setPadding(0, px(13), 0, px(13));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, main ? 1.4f : 1f);
        if (!main) lp.rightMargin = px(10);
        bar.addView(t, lp);
        repaint.add(() -> {
            t.setBackground(round(main ? draft.accent() : pal.soft, 999));
            t.setTextColor(main ? 0xFFFFFFFF : pal.softText);
        });
        return t;
    }

    private void changed() {
        for (Runnable r : repaint) r.run();
        undoBtn.setAlpha(CatState.hasUndo(this) ? 1f : 0.45f);
        preview.refresh();
    }

    private void recreateUi() { repaint.clear(); build(); }

    private void apply() {
        CatState.copyLook(this, CatState.MAIN, CatState.UNDO);
        getSharedPreferences(CatState.UNDO, MODE_PRIVATE).edit().putBoolean("has", true).commit();
        CatState.copyLook(this, CatState.DRAFT, CatState.MAIN);
        CatWidget.updateAll(this);
        Sfx.purr(this);
        Toast.makeText(this, "Purr-fect! Your new look is on 🐾", Toast.LENGTH_SHORT).show();
        if (Look.dark(this) != pal.dark) recreate(); else changed();
    }

    private void undo() {
        if (!CatState.hasUndo(this)) { Toast.makeText(this, "Nothing to undo yet.", Toast.LENGTH_SHORT).show(); return; }
        CatState.copyLook(this, CatState.UNDO, CatState.MAIN);
        CatState.copyLook(this, CatState.UNDO, CatState.DRAFT);
        getSharedPreferences(CatState.UNDO, MODE_PRIVATE).edit().putBoolean("has", false).commit();
        CatWidget.updateAll(this);
        Toast.makeText(this, "Back to how I looked before 🐾", Toast.LENGTH_SHORT).show();
        if (Look.dark(this) != pal.dark) recreate(); else recreateUi();
    }

    /** Small live wallpaper scene drawn with the draft settings. */
    static final class Preview extends View {
        private final WallpaperRenderer r;
        private long last;
        private boolean sized;

        private final CatState draft;

        Preview(Context c, CatState draft) { super(c); this.draft = draft; r = new WallpaperRenderer(c, draft); r.scale = 0.5f; }

        void refresh() { if (sized) r.refresh(); invalidate(); }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { r.resize(w, h, SystemClock.uptimeMillis()); sized = true; }

        @Override protected void onDraw(Canvas c) {
            long now = SystemClock.uptimeMillis();
            long next = r.draw(c, now, Math.min(250, now - last));
            last = now;
            postInvalidateDelayed(Math.max(33, next));
        }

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
}
