package io.github.dev129.felineui;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;

/** Everything the cat remembers, shared by the floating cat, wallpaper, cover, widget and game. Stays on the phone. */
final class CatState {
    static final long HUNGRY_AFTER_MS = 4L * 60 * 60 * 1000;   // asks for food after 4 hours
    static final long BORED_AFTER_MS = 6L * 60 * 60 * 1000;    // wants to play after 6 hours

    private final SharedPreferences p;

    static final String MAIN = "feline", DRAFT = "feline_draft", UNDO = "feline_undo";

    /** The look settings Feline Studio edits (not the cat's needs or scores). */
    static final String[] LOOK_KEYS = {"breed", "size", "sounds", "haptics", "christmas", "newyear", "look", "scene", "accent", "voice", "speed", "roam", "catstyle"};

    CatState(Context c) { this(c, MAIN); }

    CatState(Context c, String file) {
        p = c.getApplicationContext().getSharedPreferences(file, Context.MODE_PRIVATE);
        if (!p.contains("lastFed")) {
            long now = System.currentTimeMillis();
            p.edit().putLong("lastFed", now).putLong("lastPlayed", now).apply();
        }
    }

    SharedPreferences prefs() { return p; }

    /** Copy the Studio settings from one store to another (draft, apply, undo). */
    static void copyLook(Context c, String from, String to) {
        SharedPreferences a = c.getApplicationContext().getSharedPreferences(from, Context.MODE_PRIVATE);
        SharedPreferences.Editor e = c.getApplicationContext().getSharedPreferences(to, Context.MODE_PRIVATE).edit();
        for (String k : LOOK_KEYS) {
            Object v = a.getAll().get(k);
            if (v instanceof Integer) e.putInt(k, (Integer) v);
            else if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
            else e.remove(k);
        }
        e.commit();
    }

    static boolean hasUndo(Context c) {
        return c.getApplicationContext().getSharedPreferences(UNDO, Context.MODE_PRIVATE).getBoolean("has", false);
    }

    /** Wallpaper scene: 0 like light/dark mode, 1 day, 2 sunset, 3 night. */
    int scene() { return p.getInt("scene", 0); }
    void setScene(int v) { p.edit().putInt("scene", v).apply(); }

    static final int[] ACCENTS = {0xFFF28C38, 0xFFFF7FA3, 0xFF2FB394, 0xFF9B7BE0, 0xFF3E9BE0};
    static final String[] ACCENT_NAMES = {"Orange", "Pink", "Mint", "Lavender", "Sky"};
    int accent() { return ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, p.getInt("accent", 0)))]; }
    int accentIndex() { return p.getInt("accent", 0); }
    void setAccent(int i) { p.edit().putInt("accent", i).apply(); }

    /** Meow voice: 0 mix, 1 Siamese, 2 British Shorthair, 3 little mrrp. */
    int voice() { return p.getInt("voice", 0); }
    void setVoice(int v) { p.edit().putInt("voice", v).apply(); }

    /** Animation: 0 calm, 1 normal, 2 playful. */
    int speed() { return p.getInt("speed", 1); }
    void setSpeed(int v) { p.edit().putInt("speed", v).apply(); }
    float speedMul() { return new float[]{0.6f, 1f, 1.6f}[Math.max(0, Math.min(2, speed()))]; }

    /** false = the floating cat stays where you put it. */
    boolean roam() { return p.getBoolean("roam", true); }
    void setRoam(boolean b) { p.edit().putBoolean("roam", b).apply(); }

    /** 0 = pixel cat, 1 = smooth 2D cat. */
    int catStyle() { return p.getInt("catstyle", 0); }
    void setCatStyle(int v) { p.edit().putInt("catstyle", v).apply(); }
    boolean smooth() { return catStyle() == 1; }

    /** Cat Cover opens by itself when the charger goes in. */
    boolean chargeCover() { return p.getBoolean("chargeCover", false); }
    void setChargeCover(boolean b) { p.edit().putBoolean("chargeCover", b).apply(); }

    int look() { return p.getInt("look", 0); }
    void setLook(int v) { p.edit().putInt("look", v).apply(); }

    int breed() { return p.getInt("breed", 0); }
    void setBreed(int b) { p.edit().putInt("breed", b).apply(); }

    /** pixel scale in dp per art pixel: 2 small, 3 medium, 4 large */
    int size() { return p.getInt("size", 3); }
    void setSize(int s) { p.edit().putInt("size", s).apply(); }

    boolean sounds() { return p.getBoolean("sounds", true); }
    void setSounds(boolean b) { p.edit().putBoolean("sounds", b).apply(); }

    boolean haptics() { return p.getBoolean("haptics", true); }
    void setHaptics(boolean b) { p.edit().putBoolean("haptics", b).apply(); }

    boolean christmasOn() { return p.getBoolean("christmas", true); }
    void setChristmasOn(boolean b) { p.edit().putBoolean("christmas", b).apply(); }

    boolean newYearOn() { return p.getBoolean("newyear", true); }
    void setNewYearOn(boolean b) { p.edit().putBoolean("newyear", b).apply(); }

    /** CI self test only: pretend today is this day (null = the real clock). */
    static Calendar fakeToday;
    static Calendar today() { return fakeToday != null ? (Calendar) fakeToday.clone() : Calendar.getInstance(); }

    /** Santa hat and snow: 18 to 25 Dec (same dates as Feline UI on Windows), unless turned off. */
    boolean christmas() { return christmasOn() && isChristmasSeason(today()); }

    /** Party hat, fireworks and confetti: 26 Dec to 5 Jan (same as Windows), unless turned off. */
    boolean newYear() { return newYearOn() && isNewYearSeason(today()); }

    static boolean isChristmasSeason(Calendar c) {
        int m = c.get(Calendar.MONTH), d = c.get(Calendar.DAY_OF_MONTH);
        return m == Calendar.DECEMBER && d >= 18 && d <= 25;
    }

    static boolean isNewYearSeason(Calendar c) {
        int m = c.get(Calendar.MONTH), d = c.get(Calendar.DAY_OF_MONTH);
        return (m == Calendar.DECEMBER && d >= 26) || (m == Calendar.JANUARY && d <= 5);
    }

    static final int HAT_NONE = 0, HAT_SANTA = 1, HAT_PARTY = 2;

    /** Which hat the cat wears today. */
    int hat() { return christmas() ? HAT_SANTA : newYear() ? HAT_PARTY : HAT_NONE; }

    /** True when the season animates the scene (snow or fireworks). */
    boolean festive() { return hat() != HAT_NONE; }

    /** The year that starts on the coming (or just passed) 1 January. */
    static int newYearNumber(Calendar c) { return c.get(Calendar.MONTH) == Calendar.DECEMBER ? c.get(Calendar.YEAR) + 1 : c.get(Calendar.YEAR); }

    /** Cover line in the New Year season: days left, then a live countdown on 31 Dec, then the greeting. */
    static String newYearLine(Calendar c) {
        int y = newYearNumber(c);
        if (c.get(Calendar.MONTH) == Calendar.JANUARY) return "Happy New Year " + y + " 🎆";
        int d = c.get(Calendar.DAY_OF_MONTH);
        if (d < 31) { int left = 31 - d + 1; return left + " days to " + y + " 🎉"; }
        int secs = (23 - c.get(Calendar.HOUR_OF_DAY)) * 3600 + (59 - c.get(Calendar.MINUTE)) * 60 + (60 - c.get(Calendar.SECOND));
        if (secs >= 3600) return y + " in " + secs / 3600 + "h " + (secs % 3600) / 60 + "m 🎉";
        if (secs >= 60) return y + " in " + secs / 60 + "m " + secs % 60 + "s 🎉";
        return y + " in " + secs + "… 🎆";
    }

    /** Battery bar colour: 0-20 red, 21-80 yellow, 81-100 green. */
    static int batteryColor(int pct) { return pct <= 20 ? 0xFFFF5A5F : pct <= 80 ? 0xFFFFC83D : 0xFF4CD37A; }

    boolean hungry() { return System.currentTimeMillis() - p.getLong("lastFed", 0) > HUNGRY_AFTER_MS; }
    boolean bored() { return System.currentTimeMillis() - p.getLong("lastPlayed", 0) > BORED_AFTER_MS; }
    void feed() { p.edit().putLong("lastFed", System.currentTimeMillis()).apply(); }
    void played() { p.edit().putLong("lastPlayed", System.currentTimeMillis()).apply(); }

    int bestScore() { return p.getInt("best", 0); }
    void setBestScore(int s) { p.edit().putInt("best", s).apply(); }

    boolean floatingWanted() { return p.getBoolean("floating", false); }
    void setFloatingWanted(boolean b) { p.edit().putBoolean("floating", b).apply(); }

    /** Night = 11 PM to 6 AM: the cat naps unless you wake it. */
    static boolean isNight() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h >= 23 || h < 6;
    }

    String mood() {
        if (hungry()) return "Hungry 🐟";
        if (bored()) return "Wants to play 🧶";
        if (isNight()) return "Sleepy 💤";
        return "Happy 😺";
    }
}
