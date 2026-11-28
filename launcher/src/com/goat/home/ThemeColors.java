package com.goat.home;

import android.content.Context;

/** The launcher's theme (Settings → Theme), for the CloudStream screens. */
public final class ThemeColors {
    private ThemeColors() {}

    public static int background(Context c) { V.loadTheme(c); return V.BG; }

    public static int accent(Context c) { V.loadTheme(c); return V.themeAccent; }
}
