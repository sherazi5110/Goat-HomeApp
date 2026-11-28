package com.goat.home;

import android.content.Context;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Remembers the last crash of each of Goat Home's processes (the app and its Home-button helper), so
 * Settings can say why something stopped: Android switches an accessibility helper off when it crashes.
 */
public final class Crashes {
    private Crashes() {}

    /** Catches crashes of this process, writes them down, then lets Android handle them as usual. */
    public static void install(final Context c, final String process) {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, t) -> {
            try { write(c, process, thread.getName(), t); } catch (Throwable ignored) {}
            if (previous != null) previous.uncaughtException(thread, t);
        });
    }

    /** A problem that was caught (the helper keeps running). */
    static void save(Context c, Throwable t) {
        try { write(c, "helper", Thread.currentThread().getName() + " (caught)", t); } catch (Throwable ignored) {}
    }

    private static File file(Context c, String process) {
        return new File(c.getFilesDir(), "crash-" + process + ".txt");
    }

    private static void write(Context c, String process, String thread, Throwable t) throws Exception {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        String text = new SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(new Date()) + " · " + thread + "\n" + sw;
        if (text.length() > 6000) text = text.substring(0, 6000);
        try (FileWriter w = new FileWriter(file(c, process))) { w.write(text); }
    }

    /** The last crash of [process] ("app" or "helper"), or null. */
    static String last(Context c, String process) {
        File f = file(c, process);
        if (!f.isFile()) return null;
        try { return new String(java.nio.file.Files.readAllBytes(f.toPath())); } catch (Throwable t) { return null; }
    }
}
