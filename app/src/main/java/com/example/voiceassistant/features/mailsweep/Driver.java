package com.example.voiceassistant.features.mailsweep;

import java.util.List;
import java.util.function.Consumer;

/** What the sweep needs from the phone (the accessibility screen and the app launcher), so the walk can be tested on the JVM. */
interface Driver {
    boolean installed(String pkg);

    /** Brings the app to the front; false when it could not be started. */
    boolean launch(String pkg);

    boolean inForeground(String pkg);

    /** True when the app is showing an opened email instead of its list. */
    boolean showsOpenEmail(String pkg);

    void back();

    /** The addresses signed in to the app, the one on screen first; empty when unknown. */
    void listAccounts(String pkg, Consumer<List<String>> done);

    void switchAccount(String pkg, String account, Consumer<Boolean> done);

    /** The inbox rows (newest first, at most {@code max}); null when the screen could not be read. */
    void readRows(String pkg, int max, Consumer<List<MailRow>> done);

    /** Runs {@code r} on the main thread after a delay. */
    void later(Runnable r, long ms);

    /** Runs {@code r} on a background thread. */
    void io(Runnable r);

    void returnToJarvis();
}
