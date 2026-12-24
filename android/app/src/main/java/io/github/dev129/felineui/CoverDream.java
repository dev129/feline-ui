package io.github.dev129.felineui;

import android.service.dreams.DreamService;

/** Android screen saver (Settings > Display > Screen saver > Feline Cat Cover). Any touch ends it, as usual. */
public class CoverDream extends DreamService {
    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        setContentView(new CoverView(this, false));
    }
}
