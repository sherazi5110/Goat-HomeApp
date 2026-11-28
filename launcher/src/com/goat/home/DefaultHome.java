package com.goat.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Making Goat Home the home screen. Android TV has no "default home" picker, so this is done with shell
 * commands (through the device's own network-debugging port, see AdbLocal, or from a PC):
 *  1. set Goat Home as the home activity,
 *  2. turn on its Home-button helper (an accessibility service that only sees the Home key),
 *  3. switch the stock home screen off (it stays installed; undo switches it back on).
 * Without debugging, the Home-button helper alone can be turned on in Accessibility settings.
 */
final class DefaultHome {
    private DefaultHome() {}

    static final String[] STOCK = {"com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx"};
    static final String TVREC = "com.google.android.tvrecommendations";

    static boolean isDefault(Context c) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo r = c.getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && c.getPackageName().equals(r.activityInfo.packageName);
    }

    static String service(Context c) { return c.getPackageName() + "/" + HomeButtonService.class.getName(); }

    /** The Home-button helper is on (Settings → Accessibility). */
    static boolean homeButtonOn(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(c.getPackageName() + "/");
    }

    static boolean canWriteSecure(Context c) {
        return c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Switches the Home-button helper on by itself (other accessibility services stay on). Needs WRITE_SECURE_SETTINGS,
     * granted once through debugging. True when it's on afterwards.
     */
    static boolean forceHomeButton(Context c) {
        if (homeButtonOn(c)) return true;
        if (!canWriteSecure(c)) return false;
        try {
            String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String v = (s == null || s.isEmpty() || "null".equals(s)) ? service(c) : s + ":" + service(c);
            Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, v);
            Settings.Secure.putInt(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
        } catch (Throwable t) {
            return false;
        }
        return homeButtonOn(c);
    }

    /** Shell commands that grant the permission above and switch the helper on. */
    static String grantAndEnable(Context c) {
        String me = c.getPackageName();
        return "pm grant " + me + " android.permission.WRITE_SECURE_SETTINGS"
                + "; s=$(settings get secure enabled_accessibility_services); case \"$s\" in *" + me + "*) ;; null|'') settings put secure enabled_accessibility_services "
                + service(c) + " ;; *) settings put secure enabled_accessibility_services \"$s:" + service(c) + "\" ;; esac"
                + "; settings put secure accessibility_enabled 1";
    }

    /** Other home screens installed (the stock one first). */
    static List<String> otherHomes(Context c) {
        List<String> out = new ArrayList<>();
        for (String s : STOCK) if (installed(c, s)) out.add(s);
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(i, PackageManager.MATCH_ALL)) {
            String p = r.activityInfo.packageName;
            if (p.equals(c.getPackageName()) || p.equals("android") || p.contains("settings") || p.contains("fallbackhome") || out.contains(p)) continue;
            out.add(p);
        }
        return out;
    }

    private static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Throwable t) { return false; }
    }

    /** Shell commands that make Goat Home the home screen (other accessibility services stay on). */
    static String makeDefault(Context c) {
        String me = c.getPackageName();
        StringBuilder sb = new StringBuilder();
        sb.append("pm grant ").append(me).append(" android.permission.WRITE_SECURE_SETTINGS; ");
        sb.append("cmd package set-home-activity ").append(me).append("/.HomeActivity");
        sb.append("; s=$(settings get secure enabled_accessibility_services); case \"$s\" in *").append(me)
                .append("*) ;; null|'') settings put secure enabled_accessibility_services ").append(service(c))
                .append(" ;; *) settings put secure enabled_accessibility_services \"$s:").append(service(c)).append("\" ;; esac");
        sb.append("; settings put secure accessibility_enabled 1");
        for (String h : otherHomes(c)) sb.append("; pm disable-user --user 0 ").append(h);
        if (installed(c, TVREC)) sb.append("; pm disable-user --user 0 ").append(TVREC);
        sb.append("; am start -n ").append(me).append("/.HomeActivity");
        return sb.toString();
    }

    /** Shell commands that put the stock home screen back. */
    static String restore(Context c) {
        StringBuilder sb = new StringBuilder();
        String first = null;
        for (String h : STOCK) { sb.append("pm enable ").append(h).append("; "); if (first == null && installed(c, h)) first = h; }
        sb.append("pm enable ").append(TVREC);
        if (first != null) sb.append("; cmd package set-home-activity ").append(first).append(first.endsWith("launcherx") ? "/.MainActivity" : "/.MainActivity");
        sb.append("; s=$(settings get secure enabled_accessibility_services); settings put secure enabled_accessibility_services \"$(echo \"$s\" | tr ':' '\\n' | grep -v ")
                .append(c.getPackageName()).append(" | paste -sd: -)\"");
        sb.append("; am start -a android.intent.action.MAIN -c android.intent.category.HOME");
        return sb.toString();
    }

    /** The commands to type on a PC (for the guide). */
    static String pcCommands(Context c) {
        String me = c.getPackageName();
        return "adb connect <projector address>:5555\n"
                + "adb shell pm grant " + me + " android.permission.WRITE_SECURE_SETTINGS\n"
                + "adb shell cmd package set-home-activity " + me + "/.HomeActivity\n"
                + "adb shell settings put secure enabled_accessibility_services " + service(c) + "\n"
                + "adb shell settings put secure accessibility_enabled 1\n"
                + "adb shell pm disable-user --user 0 com.google.android.tvlauncher\n"
                + "adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx";
    }
}
