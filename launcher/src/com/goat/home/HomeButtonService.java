package com.goat.home;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Makes the remote's Home button open Goat Home App (after Veil's HomeButtonService). It only looks at
 * the Home key and at which app's window comes to the front; it never reads screen content. It runs in its own
 * process (":helper"), so every press of the remote is answered at once even while the app is busy.
 */
public class HomeButtonService extends AccessibilityService {
    @Override protected void onServiceConnected() {
        android.util.Log.i("GoatHomeKey", "connected");
    }

    // Android switches a helper off when it crashes, so nothing in here may throw.
    @Override public boolean onKeyEvent(KeyEvent e) {
        try {
            return handleKey(e);
        } catch (Throwable t) {
            Crashes.save(this, t);
            return false;
        }
    }

    private boolean handleKey(KeyEvent e) {
        // A button given a job in Settings → Remote buttons: opens its extension or app (on release).
        if (e.getKeyCode() != KeyEvent.KEYCODE_HOME) {
            if (RemoteButtons.reserved(e.getKeyCode())) return false;
            String action = RemoteButtons.get(this, e.getKeyCode());
            if (action == null) return false;
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) RemoteButtons.open(this, action);
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) goHome();
        return true;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        try { handleWindow(e); } catch (Throwable t) { Crashes.save(this, t); }
    }

    private void handleWindow(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence p = e.getPackageName(), c = e.getClassName();
        if (p == null || c == null) return;
        String pkg = p.toString(), cls = c.toString();
        // Only the stock home *screen* itself, not its other screens.
        if ((pkg.equals("com.google.android.tvlauncher") && cls.endsWith("MainActivity"))
                || (pkg.equals("com.google.android.apps.tv.launcherx") && cls.endsWith("HomeActivity"))) {
            goHome();
        }
    }

    @Override public void onInterrupt() {}

    private void goHome() {
        try {
            startActivity(new Intent(this, HomeActivity.class).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } catch (Throwable ignored) {
            // never crash; the stock home stays as a fallback
        }
    }
}
