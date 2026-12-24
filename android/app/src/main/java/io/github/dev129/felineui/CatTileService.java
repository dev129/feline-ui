package io.github.dev129.felineui;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: show or hide the floating cat. */
public class CatTileService extends TileService {
    @Override public void onStartListening() { paint(); }

    @Override public void onClick() {
        if (CatOverlayService.running) { CatOverlayService.stop(this); paint(); return; }
        if (Settings.canDrawOverlays(this) && Build.VERSION.SDK_INT < 35) {
            try { CatOverlayService.start(this); paint(); return; } catch (IllegalStateException ignored) { }
        }
        // Android 15 (or no permission yet): start it from the app screen
        Intent i = new Intent(this, MainActivity.class).putExtra(MainActivity.EXTRA_START, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 20, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapseCompat(i);
        }
    }

    /** Only used below Android 14, where the PendingIntent version does not exist. */
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @SuppressWarnings("deprecation")
    private void startActivityAndCollapseCompat(Intent i) { startActivityAndCollapse(i); }

    private void paint() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(CatOverlayService.running ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel(getString(R.string.tile_name));
        t.updateTile();
    }

    static void refresh(Context c) {
        try { requestListeningState(c, new ComponentName(c, CatTileService.class)); } catch (RuntimeException ignored) { }
    }
}
