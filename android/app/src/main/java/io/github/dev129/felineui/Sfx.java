package io.github.dev129.felineui;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.Vibrator;
import android.os.VibrationEffect;

import java.util.Random;

/** Real cat sounds (CC0 / CC BY / public domain, see SOUNDS-CREDITS.md) and a purr vibration. */
final class Sfx {
    private static SoundPool pool;
    private static int meow, mew, mrrp, purr, hungry;
    private static final Random RND = new Random();

    static synchronized void init(Context c) {
        if (pool != null) return;
        Context a = c.getApplicationContext();
        pool = new SoundPool.Builder().setMaxStreams(2).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        meow = pool.load(a, R.raw.meow, 1);
        mew = pool.load(a, R.raw.mew, 1);
        mrrp = pool.load(a, R.raw.mrrp, 1);
        purr = pool.load(a, R.raw.purr, 1);
        hungry = pool.load(a, R.raw.meow_hungry, 1);
    }

    /** Quiet when the phone is on silent or vibrate, or sounds are off in settings. */
    private static boolean canPlay(Context c) {
        if (!new CatState(c).sounds()) return false;
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        return am == null || am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL;
    }

    static void meow(Context c) {
        init(c);
        if (canPlay(c)) pool.play(pick(c, new int[]{meow, mew, mrrp}), 0.9f, 0.9f, 1, 0, 1f);
        purrBuzz(c, false);
    }

    /** For widget taps: the process may be cold, so play straight from the file instead of the pool. */
    static void meowOnce(Context c) {
        if (canPlay(c)) {
            android.media.MediaPlayer mp = android.media.MediaPlayer.create(c.getApplicationContext(), pick(c, new int[]{R.raw.meow, R.raw.mew, R.raw.mrrp}));
            if (mp != null) { mp.setOnCompletionListener(android.media.MediaPlayer::release); mp.start(); }
        }
        purrBuzz(c, false);
    }

    /** The Studio voice: mix picks one of the three at random. */
    private static int pick(Context c, int[] three) {
        int v = new CatState(c).voice();
        return v >= 1 && v <= 3 ? three[v - 1] : three[RND.nextInt(3)];
    }

    /** Studio "hear it": play one voice now (the user just tapped it). */
    static void preview(Context c, int voice) {
        init(c);
        int[] ids = {meow, mew, mrrp};
        pool.play(voice >= 1 && voice <= 3 ? ids[voice - 1] : ids[RND.nextInt(3)], 0.9f, 0.9f, 1, 0, 1f);
    }

    static void hungry(Context c) { init(c); if (canPlay(c)) pool.play(hungry, 0.9f, 0.9f, 1, 0, 1f); }

    static void purr(Context c) { init(c); if (canPlay(c)) pool.play(purr, 0.7f, 0.7f, 1, 0, 1f); purrBuzz(c, true); }

    /** A soft rumbling vibration that feels like a purr. */
    @SuppressWarnings("deprecation")
    static void purrBuzz(Context c, boolean longPurr) {
        if (!new CatState(c).haptics()) return;
        Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        int n = longPurr ? 8 : 3;
        long[] t = new long[n * 2];
        int[] amp = new int[n * 2];
        for (int i = 0; i < n; i++) { t[i * 2] = 40; amp[i * 2] = 60; t[i * 2 + 1] = 35; amp[i * 2 + 1] = 0; }
        try {
            if (v.hasAmplitudeControl()) v.vibrate(VibrationEffect.createWaveform(t, amp, -1));
            else v.vibrate(VibrationEffect.createWaveform(t, -1));
        } catch (RuntimeException ignored) { }
    }

    private Sfx() {}
}
