package io.github.dev129.felineui;

import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.view.MotionEvent;
import android.view.SurfaceHolder;

/** Live wallpaper: draws only while the home screen is visible. */
public class CatWallpaperService extends WallpaperService {
    @Override public Engine onCreateEngine() { return new CatEngine(); }

    private final class CatEngine extends Engine {
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final WallpaperRenderer r = new WallpaperRenderer(CatWallpaperService.this);
        private boolean visible;
        private long last;
        private final Runnable frame = new Runnable() { @Override public void run() { drawFrame(); } };

        @Override public void onCreate(SurfaceHolder s) { super.onCreate(s); setTouchEventsEnabled(true); }

        @Override public void onSurfaceChanged(SurfaceHolder s, int format, int w, int h) {
            super.onSurfaceChanged(s, format, w, h);
            r.resize(w, h, SystemClock.uptimeMillis());
            drawFrame();
        }

        @Override public void onVisibilityChanged(boolean v) {
            visible = v;
            if (v) { r.reload(); last = SystemClock.uptimeMillis(); drawFrame(); }
            else handler.removeCallbacks(frame);
        }

        @Override public void onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) { r.touch(e.getX(), e.getY(), SystemClock.uptimeMillis()); drawFrame(); }
        }

        @Override public void onSurfaceDestroyed(SurfaceHolder s) { visible = false; handler.removeCallbacks(frame); super.onSurfaceDestroyed(s); }

        @Override public void onDestroy() { handler.removeCallbacks(frame); super.onDestroy(); }

        private void drawFrame() {
            handler.removeCallbacks(frame);
            long now = SystemClock.uptimeMillis();
            long next = 1000;
            SurfaceHolder s = getSurfaceHolder();
            Canvas c = null;
            try {
                c = s.lockCanvas();
                if (c != null) next = r.draw(c, now, Math.min(250, now - last));
            } finally {
                if (c != null) try { s.unlockCanvasAndPost(c); } catch (IllegalStateException ignored) { }
            }
            last = now;
            if (visible) handler.postDelayed(frame, next);
        }
    }
}
