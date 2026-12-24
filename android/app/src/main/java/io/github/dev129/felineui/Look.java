package io.github.dev129.felineui;

import android.content.Context;
import android.content.res.Configuration;

/** Light or dark: follows the phone (Android 10+) unless the user picked one in the app. */
final class Look {
    static final int AUTO = 0, LIGHT = 1, DARK = 2;

    static int choice(Context c) { return new CatState(c).prefs().getInt("look", AUTO); }

    static void setChoice(Context c, int v) { new CatState(c).prefs().edit().putInt("look", v).apply(); }

    static boolean phoneDark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    static boolean dark(Context c) { return dark(c, new CatState(c)); }

    static boolean dark(Context c, CatState s) {
        int ch = s.look();
        return ch == DARK || (ch == AUTO && phoneDark(c));
    }

    /** Colours for the app screen. Warm cream by day, cosy plum night in dark mode. */
    static final class Pal {
        final boolean dark;
        int accent;
        final int bg, card, text, sub, accentText, soft, softText, bubble, bubbleText, heroTop, heroBottom, paw, chip;
        Pal(boolean d) {
            dark = d;
            bg = d ? 0xFF1B1726 : 0xFFFFF4E6;
            card = d ? 0xFF2A2338 : 0xFFFFFFFF;
            text = d ? 0xFFFFF1E4 : 0xFF2A1F26;
            sub = d ? 0xFFCDBFD6 : 0xFF7A6470;
            accent = 0xFFF28C38;   // replaced by the Studio colour in pal(Context)
            accentText = 0xFFFFFFFF;
            soft = d ? 0xFF3B3150 : 0xFFFFE3CC;
            softText = d ? 0xFFFFE3CC : 0xFF6B3E1E;
            bubble = d ? 0xFF3B3150 : 0xFFFFFFFF;
            bubbleText = d ? 0xFFFFF1E4 : 0xFF2A1F26;
            heroTop = d ? 0xFF3B2F63 : 0xFFFFD2AE;
            heroBottom = d ? 0xFF1E1B3A : 0xFFFFEBD8;
            paw = d ? 0x14FFFFFF : 0x14C9651E;
            chip = d ? 0xFF4A3D63 : 0xFFFFF4E6;
        }
    }

    static Pal pal(Context c) { Pal p = new Pal(dark(c)); p.accent = new CatState(c).accent(); return p; }

    private Look() {}
}
