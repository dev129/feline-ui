package io.github.dev129.felineui;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;

/** Everything the cat remembers, shared by the floating cat, wallpaper, cover, widget and game. Stays on the phone. */
final class CatState {
    static final long HUNGRY_AFTER_MS = 4L * 60 * 60 * 1000;   // asks for food after 4 hours
    static final long BORED_AFTER_MS = 6L * 60 * 60 * 1000;    // wants to play after 6 hours

    private final SharedPreferences p;

    CatState(Context c) {
        p = c.getApplicationContext().getSharedPreferences("feline", Context.MODE_PRIVATE);
        if (!p.contains("lastFed")) {
            long now = System.currentTimeMillis();
            p.edit().putLong("lastFed", now).putLong("lastPlayed", now).apply();
        }
    }

    SharedPreferences prefs() { return p; }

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

    /** Santa hat and snow: 18 Dec to 1 Jan (same dates as Feline UI on Windows), unless turned off. */
    boolean christmas() { return christmasOn() && isChristmasSeason(Calendar.getInstance()); }

    static boolean isChristmasSeason(Calendar c) {
        int m = c.get(Calendar.MONTH), d = c.get(Calendar.DAY_OF_MONTH);
        return (m == Calendar.DECEMBER && d >= 18) || (m == Calendar.JANUARY && d <= 1);
    }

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
