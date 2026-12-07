package com.example.voiceassistant.features.mailsweep;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.function.Consumer;

/**
 * Walks the mail apps one after the other: open the app, find the signed-in accounts, show each account, read its inbox list,
 * memorise it, then return to Jarvis. Every step that can fail ends in an honest status instead of a silent skip.
 */
final class Sweeper {
    static final int MAX_ROWS = 25;
    static final long OPEN_WAIT_MS = 2500;
    static final long BACK_WAIT_MS = 1200;

    private final Driver driver;
    private final MailCache cache;

    Sweeper(Driver driver, MailCache cache) {
        this.driver = driver;
        this.cache = cache;
    }

    void run(List<MailApp> apps, Consumer<SweepResult> done) {
        SweepResult result = new SweepResult();
        runApp(apps, 0, result, done);
    }

    private void runApp(List<MailApp> apps, int i, SweepResult result, Consumer<SweepResult> done) {
        if (i >= apps.size()) {
            try {
                driver.returnToJarvis();
            } catch (RuntimeException ignored) {
                // nothing more to do: the answer is spoken either way
            }
            done.accept(result);
            return;
        }
        MailApp app = apps.get(i);
        SweepResult.AppResult ar = new SweepResult.AppResult(app);
        result.apps.add(ar);
        Runnable next = () -> runApp(apps, i + 1, result, done);
        try {
            if (!driver.installed(app.pkg)) {
                ar.status = SweepResult.Status.NOT_INSTALLED;
                next.run();
                return;
            }
            if (!driver.launch(app.pkg)) {
                ar.status = SweepResult.Status.NOT_SHOWN;
                next.run();
                return;
            }
            driver.later(() -> afterOpen(app, ar, next), OPEN_WAIT_MS);
        } catch (RuntimeException e) {
            ar.status = SweepResult.Status.UNREADABLE;
            next.run();
        }
    }

    private void afterOpen(MailApp app, SweepResult.AppResult ar, Runnable next) {
        try {
            if (!driver.inForeground(app.pkg)) {
                ar.status = SweepResult.Status.NOT_SHOWN; // locked phone, or another app on top
                next.run();
                return;
            }
            if (driver.showsOpenEmail(app.pkg)) {
                driver.back();
                driver.later(() -> listAccounts(app, ar, next), BACK_WAIT_MS);
                return;
            }
            listAccounts(app, ar, next);
        } catch (RuntimeException e) {
            ar.status = SweepResult.Status.UNREADABLE;
            next.run();
        }
    }

    private void listAccounts(MailApp app, SweepResult.AppResult ar, Runnable next) {
        try {
            driver.listAccounts(app.pkg, found -> {
                List<String> accounts = new ArrayList<>();
                if (found != null) for (String a : found) if (a != null && !a.trim().isEmpty() && !accounts.contains(a)) accounts.add(a);
                ar.signedIn = accounts.size();
                if (accounts.isEmpty()) {
                    ar.accountsUnknown = true;
                    accounts.add("");
                }
                readAccount(app, ar, accounts, 0, next);
            });
        } catch (RuntimeException e) {
            ar.status = SweepResult.Status.UNREADABLE;
            next.run();
        }
    }

    private void readAccount(MailApp app, SweepResult.AppResult ar, List<String> accounts, int i, Runnable next) {
        if (i >= accounts.size()) {
            boolean any = false;
            for (SweepResult.Account a : ar.accounts) any |= a.read;
            if (!any) ar.status = SweepResult.Status.UNREADABLE;
            next.run();
            return;
        }
        String name = accounts.get(i);
        SweepResult.Account account = new SweepResult.Account(name);
        ar.accounts.add(account);
        Runnable skip = () -> readAccount(app, ar, accounts, i + 1, next);
        try {
            if (i == 0 || name.isEmpty()) {
                read(app, ar, account, accounts.size() == 1, skip); // the first one is the account on screen
                return;
            }
            driver.switchAccount(app.pkg, name, ok -> {
                if (!Boolean.TRUE.equals(ok)) {
                    skip.run();
                    return;
                }
                driver.later(() -> read(app, ar, account, false, skip), BACK_WAIT_MS);
            });
        } catch (RuntimeException e) {
            skip.run();
        }
    }

    private void read(MailApp app, SweepResult.AppResult ar, SweepResult.Account account, boolean single, Runnable next) {
        try {
            driver.readRows(app.pkg, MAX_ROWS, rows -> {
                if (rows == null) {
                    next.run();
                    return;
                }
                account.read = true;
                List<MailRow> usable = new ArrayList<>();
                for (MailRow r : rows) if (r != null) usable.add(r);
                for (MailRow r : usable) if (!r.fromMe && !Boolean.FALSE.equals(r.unread)) account.waiting.add(r);
                driver.io(() -> {
                    try {
                        MailCache.Applied applied = cache.apply(app, account.name, usable, MAX_ROWS, single);
                        account.added.addAll(applied.added);
                        account.removed = applied.removed;
                    } catch (RuntimeException e) {
                        // the list is still spoken; only the memory failed
                    }
                    driver.later(next, 0);
                });
            });
        } catch (RuntimeException e) {
            next.run();
        }
    }

    /** The calendar the rows' date labels are read against. */
    static Calendar today() {
        return Calendar.getInstance();
    }
}
