package com.goat.home;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Remote buttons that open something of your choice (Settings → Remote buttons): an extension, an app, Live TV or
 * Goat Home. The Home-button helper (an accessibility service) sees the button anywhere and opens it.
 * Stored as "btn_<keycode>" = "ext:<name>", "app:<package>", "live" or "home".
 */
final class RemoteButtons {
    private RemoteButtons() {}

    /** Buttons that can't be given another job (moving around, OK, Back, Home, power, volume). */
    static boolean reserved(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_HOME: case KeyEvent.KEYCODE_POWER: case KeyEvent.KEYCODE_SLEEP: case KeyEvent.KEYCODE_WAKEUP:
            case KeyEvent.KEYCODE_VOLUME_UP: case KeyEvent.KEYCODE_VOLUME_DOWN: case KeyEvent.KEYCODE_VOLUME_MUTE: case KeyEvent.KEYCODE_UNKNOWN:
                return true;
            default:
                return false;
        }
    }

    static String keyName(int code) {
        String n = KeyEvent.keyCodeToString(code).replace("KEYCODE_", "").replace("PROG_", "").replace('_', ' ').toLowerCase(Locale.ROOT);
        return n.isEmpty() ? "Button " + code : Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    /** Read fresh each time: the helper runs in another process, so a change made in Settings must show at once. */
    @SuppressWarnings("deprecation")
    static String get(Context c, int code) {
        return c.getSharedPreferences("home", Context.MODE_MULTI_PROCESS).getString("btn_" + code, null);
    }

    static void set(Context c, int code, String action) {
        SharedPreferences.Editor e = U.prefs(c).edit();
        if (action == null) e.remove("btn_" + code); else e.putString("btn_" + code, action);
        e.apply();
    }

    /** Key codes with an action, in order. */
    static List<Integer> mapped(Context c) {
        List<Integer> out = new ArrayList<>();
        for (String k : U.prefs(c).getAll().keySet()) {
            if (!k.startsWith("btn_")) continue;
            try { out.add(Integer.parseInt(k.substring(4))); } catch (NumberFormatException ignored) {}
        }
        java.util.Collections.sort(out);
        return out;
    }

    /** What an action opens, in words. */
    static String describe(Context c, String action) {
        if (action == null) return "Nothing";
        if (action.equals("home")) return "Goat Home";
        if (action.equals("live")) return "Live TV";
        if (action.startsWith("ext:")) return action.substring(4) + " (extension)";
        if (action.startsWith("app:")) {
            String pkg = action.substring(4);
            try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
            catch (Throwable t) { return pkg; }
        }
        return action;
    }

    /** Opens what [action] says, from anywhere (the accessibility service, too). */
    static boolean open(Context c, String action) {
        try {
            int f = Intent.FLAG_ACTIVITY_NEW_TASK;
            if (action.equals("home")) {
                c.startActivity(new Intent(c, HomeActivity.class).addFlags(f | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            } else if (action.equals("live")) {
                c.startActivity(new Intent(c, com.goat.home.cs.CsActivity.class).putExtra("screen", "live").addFlags(f));
            } else if (action.startsWith("ext:")) {
                c.startActivity(new Intent(c, com.goat.home.cs.CsActivity.class).putExtra("api", action.substring(4)).addFlags(f));
            } else if (action.startsWith("app:")) {
                Intent i = c.getPackageManager().getLeanbackLaunchIntentForPackage(action.substring(4));
                if (i == null) i = c.getPackageManager().getLaunchIntentForPackage(action.substring(4));
                if (i == null) return false;
                c.startActivity(i.addFlags(f));
            } else return false;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
