package io.github.dev129.felineui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** One simple screen: show the cat, switch features on, pick the look. */
public class MainActivity extends Activity {
    static final String EXTRA_START = "start_cat";
    private CatState state;
    private ImageView preview;
    private TextView mood;
    private Button floatBtn;
    private boolean wantStart;
    private float dp;

    @Override protected void onCreate(Bundle b) {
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
        if (wantStart && Settings.canDrawOverlays(this)) { wantStart = false; startFloating(false); }
        refresh();
    }

    private int px(float v) { return (int) (v * dp); }

    private TextView label(LinearLayout root, String s, float size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(size);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(0, px(14), 0, px(4));
        root.addView(t);
        return t;
    }

    private Button button(LinearLayout root, String s, View.OnClickListener l) {
        Button btn = new Button(this);
        btn.setText(s);
        btn.setAllCaps(false);
        btn.setOnClickListener(l);
        root.addView(btn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return btn;
    }

    private void toggle(LinearLayout root, String s, boolean on, CompoundButton.OnCheckedChangeListener l) {
        Switch sw = new Switch(this);
        sw.setText(s);
        sw.setTextColor(Color.WHITE);
        sw.setChecked(on);
        sw.setOnCheckedChangeListener(l);
        sw.setPadding(0, px(8), 0, px(8));
        root.addView(sw);
    }

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(20), px(24), px(20), px(32));
        sv.addView(root);

        label(root, "Feline UI 🐾", 28, true);
        preview = new ImageView(this);
        preview.setOnClickListener(v -> { Sfx.meow(this); showFrame(CatArt.MEOW); preview.postDelayed(this::refresh, 900); });
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(px(200), px(190));
        pl.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(preview, pl);
        mood = label(root, "", 16, false);
        mood.setGravity(Gravity.CENTER_HORIZONTAL);

        label(root, "Your cat", 18, true);
        floatBtn = button(root, "Show floating cat", v -> {
            if (CatOverlayService.running) { CatOverlayService.stop(this); floatBtn.postDelayed(this::refresh, 300); }
            else startFloating(true);
        });
        button(root, "Feed the cat 🐟", v -> { state.feed(); Sfx.purr(this); CatWidget.updateAll(this); refresh(); });
        button(root, "Play Laser Dot 🔴", v -> startActivity(new Intent(this, GameActivity.class)));

        label(root, "Cat Cover", 18, true);
        button(root, "Cat Cover now", v -> startActivity(new Intent(this, CoverActivity.class)));
        button(root, "Use Cat Cover while charging (screen saver)", v -> {
            try { startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS)); toast("Pick \"Feline Cat Cover\", then turn on \"While charging\"."); }
            catch (ActivityNotFoundException e) { toast("This phone hides the screen saver setting. Use \"Cat Cover now\" instead."); }
        });

        label(root, "Home screen", 18, true);
        button(root, "Set cat live wallpaper", v -> setWallpaper());
        TextView tip = label(root, "Widget: long-press your home screen > Widgets > Feline UI.\nQuick Settings tile: pull down twice > edit (pencil) > drag \"Feline cat\" in.", 13, false);
        tip.setTextColor(0xB3FFFFFF);

        label(root, "Look", 18, true);
        Spinner breeds = new Spinner(this);
        String[] names = new String[CatArt.BREEDS.length];
        for (int i = 0; i < names.length; i++) names[i] = CatArt.BREEDS[i].name;
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names);
        breeds.setAdapter(ad);
        breeds.setSelection(state.breed());
        breeds.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos != state.breed()) { state.setBreed(pos); CatWidget.updateAll(MainActivity.this); refresh(); }
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        root.addView(breeds);

        RadioGroup size = new RadioGroup(this);
        size.setOrientation(RadioGroup.HORIZONTAL);
        String[] sizes = {"Small", "Medium", "Large"};
        for (int i = 0; i < 3; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(sizes[i]);
            rb.setTextColor(Color.WHITE);
            rb.setTag(i + 2);
            size.addView(rb);
            if (state.size() == i + 2) rb.setChecked(true);
        }
        size.setOnCheckedChangeListener((g, id) -> { View rb = g.findViewById(id); if (rb != null) state.setSize((Integer) rb.getTag()); });
        root.addView(size);

        toggle(root, "Meow sounds (quiet when the phone is on silent)", state.sounds(), (c, on) -> state.setSounds(on));
        toggle(root, "Purr vibration", state.haptics(), (c, on) -> state.setHaptics(on));
        toggle(root, "Christmas hat and snow (15 Dec – 6 Jan)", state.christmasOn(), (c, on) -> {
            state.setChristmasOn(on); CatWidget.updateAll(this); refresh();
        });

        button(root, "About and credits", v -> new AlertDialog.Builder(this).setTitle("Feline UI for Android " + version())
                .setMessage("Free and open source (AGPL-3.0): github.com/dev129/feline-ui\n\n"
                        + "Nothing leaves your phone: no internet permission, no tracking.\n\n"
                        + "Cat sounds: Siamese meow by freemaster2 (CC0); British Shorthair meows by PantheraLeo1359531 (CC BY 4.0); "
                        + "short meow by Tsester (CC0); purr of \"Whiskers\" by Adam Cuerden (public domain). All from Wikimedia Commons, trimmed and normalised.\n\n"
                        + "Pixel cats: original art made for Feline UI.")
                .setPositiveButton("OK", null).show());

        setContentView(sv);
    }

    private String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return ""; }
    }

    private void showFrame(int f) {
        Bitmap[] fr = CatArt.frames(state.breed(), state.christmas());
        preview.setImageBitmap(Bitmap.createScaledBitmap(fr[f * 2], CatArt.W * 5, CatArt.H * 5, false));
    }

    private void refresh() {
        showFrame(state.hungry() ? CatArt.ALERT0 : CatArt.SIT);
        mood.setText("Mood: " + state.mood());
        floatBtn.setText(CatOverlayService.running ? "Hide floating cat" : "Show floating cat");
    }

    private void startFloating(boolean ask) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        if (!Settings.canDrawOverlays(this)) {
            if (!ask) return;
            wantStart = true;
            toast("Allow \"Display over other apps\" for Feline UI, then come back.");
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
}
