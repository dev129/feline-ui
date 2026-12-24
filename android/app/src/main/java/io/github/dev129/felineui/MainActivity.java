package io.github.dev129.felineui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** One cosy screen: the cat says hi, then rounded cards for everything it can do. */
public class MainActivity extends Activity {
    static final String EXTRA_START = "start_cat";
    private CatState state;
    private Look.Pal pal;
    private ImageView preview;
    private TextView bubble, mood;
    private TextView floatBtn;
    private boolean wantStart, uiDark;
    private float dp;

    @Override protected void onCreate(Bundle b) {
        int look = Look.choice(this);
        if (look == Look.LIGHT) setTheme(R.style.Feline_Light);
        else if (look == Look.DARK) setTheme(R.style.Feline_Dark);
        super.onCreate(b);
        state = new CatState(this);
        dp = getResources().getDisplayMetrics().density;
        Sfx.init(this);
        buildUi();
        handle(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); handle(i); }

    private void handle(Intent i) {
        if (i != null && i.getBooleanExtra(EXTRA_START, false)) { i.removeExtra(EXTRA_START); startFloating(true); }
    }

    @Override protected void onResume() {
        super.onResume();
        if (uiDark != Look.dark(this)) { recreate(); return; }
        if (wantStart && Settings.canDrawOverlays(this)) { wantStart = false; startFloating(false); }
        refresh();
        CatWidget.updateAll(this);
    }

    private int px(float v) { return (int) (v * dp); }

    private GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * dp);
        return g;
    }

    private TextView text(ViewGroup parent, String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(size);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        parent.addView(t);
        return t;
    }

    /** Rounded pill button. main = orange, otherwise a soft peach / plum one. */
    private TextView pill(ViewGroup parent, String s, boolean main, View.OnClickListener l) {
        TextView btn = new TextView(this);
        btn.setText(s);
        btn.setTextSize(16);
        btn.setGravity(Gravity.CENTER);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setTextColor(main ? pal.accentText : pal.softText);
        btn.setBackground(round(main ? pal.accent : pal.soft, 999));
        btn.setPadding(px(18), px(13), px(18), px(13));
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(10);
        parent.addView(btn, lp);
        return btn;
    }

    private LinearLayout card(LinearLayout root, String title, String line) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(pal.card, 26));
        c.setElevation(pal.dark ? 0 : px(2));
        c.setPadding(px(18), px(16), px(18), px(18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(16);
        root.addView(c, lp);
        text(c, title, 19, pal.text, true);
        if (line != null) { TextView t = text(c, line, 14, pal.sub, false); t.setPadding(0, px(2), 0, 0); }
        return c;
    }

    private void toggle(ViewGroup parent, String s, boolean on, CompoundButton.OnCheckedChangeListener l) {
        Switch sw = new Switch(this);
        sw.setText(s);
        sw.setTextColor(pal.text);
        sw.setTextSize(15);
        sw.setChecked(on);
        sw.setOnCheckedChangeListener(l);
        sw.setPadding(0, px(10), 0, px(4));
        parent.addView(sw);
    }

    private void choices(ViewGroup parent, String[] labels, int selected, boolean vertical, RadioGroup.OnCheckedChangeListener l) {
        RadioGroup g = new RadioGroup(this);
        g.setOrientation(vertical ? RadioGroup.VERTICAL : RadioGroup.HORIZONTAL);
        ColorStateList tint = ColorStateList.valueOf(pal.accent);
        for (int i = 0; i < labels.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(labels[i]);
            rb.setTextColor(pal.text);
            rb.setButtonTintList(tint);
            rb.setTag(i);
            rb.setPadding(0, 0, px(10), 0);
            g.addView(rb);
            if (i == selected) rb.setChecked(true);
        }
        g.setOnCheckedChangeListener(l);
        g.setPadding(0, px(6), 0, px(2));
        parent.addView(g);
    }

    @SuppressWarnings("deprecation")
    private void buildUi() {
        uiDark = Look.dark(this);
        pal = new Look.Pal(uiDark);
        getWindow().setStatusBarColor(pal.bg);
        if (uiDark || Build.VERSION.SDK_INT >= 27) getWindow().setNavigationBarColor(pal.bg);
        if (!uiDark) getWindow().getDecorView().setSystemUiVisibility(lightBars());

        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(new PawBackground(pal.bg, pal.paw, dp));
        frame.setFitsSystemWindows(true);   // keep cards clear of the status bar (Android 15 draws edge to edge)
        ScrollView sv = new ScrollView(this);
        frame.addView(sv);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(18), px(18), px(18), px(36));
        sv.addView(root);

        // ---- hero: the cat says hi
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable hg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{pal.heroTop, pal.heroBottom});
        hg.setCornerRadius(30 * dp);
        hero.setBackground(hg);
        hero.setPadding(px(16), px(18), px(16), px(18));
        root.addView(hero);
        TextView title = text(hero, "Feline UI 🐾", 26, pal.text, true);
        title.setGravity(Gravity.CENTER);
        bubble = text(hero, "", 16, pal.bubbleText, false);
        bubble.setBackground(round(pal.bubble, 20));
        bubble.setPadding(px(16), px(10), px(16), px(10));
        bubble.setGravity(Gravity.CENTER);
        ((LinearLayout.LayoutParams) bubble.getLayoutParams()).topMargin = px(12);
        preview = new ImageView(this);
        preview.setContentDescription("Your cat. Tap to pet.");
        preview.setOnClickListener(v -> {
            Sfx.meow(this);
            showFrame(CatArt.MEOW);
            bubble.setText("Meow! 💕 Thank you for the pets");
            preview.postDelayed(this::refresh, 1400);
        });
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(px(180), px(150));
        pl.topMargin = px(6);
        hero.addView(preview, pl);
        mood = text(hero, "", 14, pal.softText, true);
        mood.setBackground(round(pal.chip, 999));
        mood.setPadding(px(14), px(6), px(14), px(6));

        // ---- your cat
        LinearLayout you = card(root, "🐾 Me and you", "I walk along the bottom of your screen, over any app. Tap me and I'll meow.");
        floatBtn = pill(you, "", true, v -> {
            if (CatOverlayService.running) { CatOverlayService.stop(this); floatBtn.postDelayed(this::refresh, 300); }
            else startFloating(true);
        });
        pill(you, "🐟  Feed me", false, v -> {
            state.feed(); Sfx.purr(this); CatWidget.updateAll(this);
            bubble.setText("Yum yum! Purrrr… 🐟"); showFrame(CatArt.MEOW); preview.postDelayed(this::refresh, 1600);
        });
        pill(you, "🔴  Play Laser Dot with me", false, v -> startActivity(new Intent(this, GameActivity.class)));

        // ---- cover
        LinearLayout cover = card(root, "🌙 Cat Cover", "I nap on your screen with the time, and your battery is my milk bowl.");
        pill(cover, "😴  Cat Cover now", true, v -> startActivity(new Intent(this, CoverActivity.class)));
        pill(cover, "🔌  Use it while charging", false, v -> {
            try { startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS)); toast("Pick \"Feline Cat Cover\", then turn on \"While charging\"."); }
            catch (ActivityNotFoundException e) { toast("This phone hides the screen saver setting. Use \"Cat Cover now\" instead."); }
        });

        // ---- home screen
        LinearLayout home = card(root, "🏡 Your home screen", "Let me live on your wallpaper, or keep me in a widget.");
        pill(home, "🖼️  Set me as live wallpaper", true, v -> setWallpaper());
        TextView tip = text(home, "Widget: long-press your home screen > Widgets > Feline UI.\nQuick tile: pull down twice > edit (pencil) > drag \"Feline cat\" in.", 13, pal.sub, false);
        tip.setPadding(0, px(10), 0, 0);

        // ---- look
        LinearLayout look = card(root, "🎨 How I look", null);
        text(look, "Breed", 14, pal.sub, true).setPadding(0, px(10), 0, 0);
        Spinner breeds = new Spinner(this);
        String[] names = new String[CatArt.BREEDS.length];
        for (int i = 0; i < names.length; i++) names[i] = CatArt.BREEDS[i].name;
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names) {
            @Override public View getView(int pos, View cv, ViewGroup parent) {
                View v = super.getView(pos, cv, parent);
                if (v instanceof TextView) { ((TextView) v).setTextColor(pal.text); ((TextView) v).setTextSize(16); }
                return v;
            }
        };
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        breeds.setAdapter(ad);
        breeds.setSelection(state.breed());
        breeds.setBackground(round(pal.soft, 16));
        breeds.setPadding(px(10), px(6), px(10), px(6));
        breeds.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos != state.breed()) { state.setBreed(pos); CatWidget.updateAll(MainActivity.this); refresh(); }
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = px(6);
        look.addView(breeds, sl);

        text(look, "Size", 14, pal.sub, true).setPadding(0, px(12), 0, 0);
        choices(look, new String[]{"Small", "Medium", "Large"}, state.size() - 2, false, (g, id) -> {
            View rb = g.findViewById(id);
            if (rb != null) state.setSize((Integer) rb.getTag() + 2);
        });
        text(look, "Light or dark", 14, pal.sub, true).setPadding(0, px(12), 0, 0);
        choices(look, new String[]{"📱  Like my phone", "☀️  Always light", "🌙  Always dark"}, Look.choice(this), true, (g, id) -> {
            View rb = g.findViewById(id);
            if (rb == null) return;
            Look.setChoice(this, (Integer) rb.getTag());
            CatWidget.updateAll(this);
            if (Look.dark(this) != uiDark) recreate();
        });
        toggle(look, "Meow sounds (quiet when your phone is on silent)", state.sounds(), (c, on) -> state.setSounds(on));
        toggle(look, "Purr vibration", state.haptics(), (c, on) -> state.setHaptics(on));
        toggle(look, "Christmas hat and snow (18 Dec – 1 Jan)", state.christmasOn(), (c, on) -> {
            state.setChristmasOn(on); CatWidget.updateAll(this); refresh();
        });

        TextView about = pill(root, "💛  About me and credits", false, v -> new AlertDialog.Builder(this).setTitle("Feline UI for Android " + version())
                .setMessage("Free and open source (AGPL-3.0): github.com/dev129/feline-ui\n\n"
                        + "Nothing leaves your phone: no internet permission, no tracking.\n\n"
                        + "Cat sounds: Siamese meow by freemaster2 (CC0); British Shorthair meows by PantheraLeo1359531 (CC BY 4.0); "
                        + "short meow by Tsester (CC0); purr of \"Whiskers\" by Adam Cuerden (public domain). All from Wikimedia Commons, trimmed and normalised.\n\n"
                        + "Pixel cats: original art made for Feline UI. Made with love for every cat person. 🐾")
                .setPositiveButton("Purr-fect", null).show());
        ((LinearLayout.LayoutParams) about.getLayoutParams()).topMargin = px(18);

        setContentView(frame);
    }

    @SuppressWarnings("deprecation")
    private static int lightBars() {
        int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 27) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        return f;
    }

    private String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return ""; }
    }

    private void showFrame(int f) {
        Bitmap[] fr = CatArt.frames(state.breed(), state.christmas(), uiDark);
        preview.setImageBitmap(Bitmap.createScaledBitmap(fr[f * 2], CatArt.W * 5, CatArt.H * 5, false));
    }

    private void refresh() {
        boolean hungry = state.hungry();
        showFrame(hungry ? CatArt.ALERT0 : CatState.isNight() ? CatArt.SLEEP0 : CatArt.SIT);
        if (hungry) bubble.setText("Meow… my tummy is rumbling. Feed me? 🐟");
        else if (state.bored()) bubble.setText("Play with me? I love the laser dot! 🔴");
        else if (CatState.isNight()) bubble.setText("Zzz… it's late and I'm cosy. Tap me to wake me 💤");
        else if (state.christmas()) bubble.setText("Meowy Christmas! Tap me for a purr 🎄");
        else bubble.setText("Hi! I'm so happy you're here. Tap me 🐾");
        mood.setText("Mood: " + state.mood());
        floatBtn.setText(CatOverlayService.running ? "🙈  Hide me for now" : "🐈  Let me roam your screen");
    }

    private void startFloating(boolean ask) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        if (!Settings.canDrawOverlays(this)) {
            if (!ask) return;
            wantStart = true;
            toast("Allow \"Display over other apps\" for Feline UI, then come back to me.");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        CatOverlayService.start(this);
        floatBtn.postDelayed(this::refresh, 400);
    }

    private void setWallpaper() {
        Intent i = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, new ComponentName(this, CatWallpaperService.class));
        try { startActivity(i); }
        catch (ActivityNotFoundException e) {
            try { startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); toast("Pick \"Feline cat wallpaper\"."); }
            catch (ActivityNotFoundException e2) { toast("This phone doesn't support live wallpapers."); }
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    /** Soft paw prints scattered over the background. Very cheap to draw. */
    static final class PawBackground extends Drawable {
        private final int bg;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float dp;

        PawBackground(int bg, int paw, float dp) { this.bg = bg; this.dp = dp; p.setColor(paw); }

        @Override public void draw(Canvas c) {
            c.drawColor(bg);
            int w = getBounds().width(), h = getBounds().height();
            float step = 120 * dp;
            int row = 0;
            for (float y = 40 * dp; y < h; y += step * 0.8f, row++)
                for (float x = (row % 2 == 0 ? 30 : 90) * dp; x < w; x += step) paw(c, x, y, row % 2 == 0 ? -20f : 18f);
        }

        private void paw(Canvas c, float x, float y, float deg) {
            c.save();
            c.rotate(deg, x, y);
            float s = 7 * dp;
            c.drawOval(x - s * 1.4f, y - s * 0.9f, x + s * 1.4f, y + s * 1.3f, p);
            c.drawCircle(x - s * 1.6f, y - s * 1.9f, s * 0.55f, p);
            c.drawCircle(x - s * 0.55f, y - s * 2.6f, s * 0.6f, p);
            c.drawCircle(x + s * 0.55f, y - s * 2.6f, s * 0.6f, p);
            c.drawCircle(x + s * 1.6f, y - s * 1.9f, s * 0.55f, p);
            c.restore();
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @SuppressWarnings("deprecation") @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
