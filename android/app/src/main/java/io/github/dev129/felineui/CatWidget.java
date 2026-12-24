package io.github.dev129.felineui;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.widget.RemoteViews;

/** Home screen widget: the cat, its mood, Feed and Play. Tap the cat for a meow. */
public class CatWidget extends AppWidgetProvider {
    static final String FEED = "io.github.dev129.felineui.WIDGET_FEED";
    static final String MEOW = "io.github.dev129.felineui.WIDGET_MEOW";

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { push(c, m, ids, false); }

    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (FEED.equals(a)) {
            new CatState(c).feed();
            Sfx.meowOnce(c);
            updateAll(c);
        } else if (MEOW.equals(a)) {
            Sfx.meowOnce(c);
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            push(c, m, m.getAppWidgetIds(new ComponentName(c, CatWidget.class)), true);
        }
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, CatWidget.class));
        if (ids.length > 0) push(c, m, ids, false);
    }

    static Bitmap picture(Context c, boolean meowing) {
        CatState s = new CatState(c);
        Bitmap[] f = CatArt.frames(s.breed(), s.christmas());
        int fr = meowing ? CatArt.MEOW : s.hungry() ? CatArt.ALERT0 : CatState.isNight() ? CatArt.SLEEP0 : CatArt.SIT;
        return Bitmap.createScaledBitmap(f[fr * 2], CatArt.W * 4, CatArt.H * 4, false);
    }

    private static void push(Context c, AppWidgetManager m, int[] ids, boolean meowing) {
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setImageViewBitmap(R.id.w_cat, picture(c, meowing));
        v.setTextViewText(R.id.w_mood, new CatState(c).mood());
        v.setOnClickPendingIntent(R.id.w_feed, PendingIntent.getBroadcast(c, 10, new Intent(c, CatWidget.class).setAction(FEED), fl));
        v.setOnClickPendingIntent(R.id.w_cat, PendingIntent.getBroadcast(c, 11, new Intent(c, CatWidget.class).setAction(MEOW), fl));
        v.setOnClickPendingIntent(R.id.w_play, PendingIntent.getActivity(c, 12, new Intent(c, GameActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), fl));
        m.updateAppWidget(ids, v);
    }
}
