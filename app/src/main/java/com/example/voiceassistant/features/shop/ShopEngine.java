package com.example.voiceassistant.features.shop;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.example.voiceassistant.features.MainThread;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.function.Consumer;

/**
 * Visits shopping, grocery and food apps one after another: opens the app's own search, waits for the results to settle,
 * reads them through the accessibility service, scrolls once if there are few, goes back and moves on. Also opens one item,
 * presses Add to cart (only that, after the user's yes) and reads an item's offer lines. It never presses Buy, Place order
 * or Pay ({@link ShopScreen#tapSafe}) and never types anywhere but a search box. Main thread; every step checks that the
 * right app is in front and gives up after a timeout, and {@link #cancel} stops it at the next step.
 */
public final class ShopEngine {
    private ShopEngine() {}

    private static final long POLL_MS = 900;
    private static final long RESULT_TIMEOUT_MS = 16_000;
    private static volatile boolean scanning;
    private static volatile boolean cancelled;

    public static boolean isBusy() {
        return scanning;
    }

    /** Stops the current scan at its next step (the user said stop). */
    public static void cancel() {
        cancelled = true;
    }

    public static boolean phoneLocked(Context c) {
        KeyguardManager k = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        return k != null && k.isKeyguardLocked();
    }

    public static boolean installed(Context c, Platform p) {
        try {
            return c.getPackageManager().getLaunchIntentForPackage(p.pkg) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static List<Platform> installed(Context c, List<Platform> wanted) {
        List<Platform> out = new ArrayList<>();
        for (Platform p : wanted) if (installed(c, p)) out.add(p);
        return out;
    }

    /** Opens the app's search for {@code query} (or just the app when it has no search link). */
    public static boolean open(Context c, Platform p, String query) {
        try {
            String link = p.searchLink(query);
            Intent i;
            if (link != null) {
                i = new Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(p.pkg);
                if (i.resolveActivity(c.getPackageManager()) == null) i = c.getPackageManager().getLaunchIntentForPackage(p.pkg);
            } else {
                i = c.getPackageManager().getLaunchIntentForPackage(p.pkg);
            }
            if (i == null) return false;
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Opens the cart of apps that have a cart link; otherwise just brings the app up. */
    public static boolean openCart(Context c, Platform p) {
        try {
            String link = p == Platform.FLIPKART ? "https://www.flipkart.com/viewcart" : p == Platform.SHOPSY ? "https://www.shopsy.in/viewcart" : null;
            Intent i = link != null ? new Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(p.pkg) : c.getPackageManager().getLaunchIntentForPackage(p.pkg);
            if (i == null) return false;
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ the scan

    public interface Listener {
        /**
         * Before each app: {@code done} is the app just read (null before the first) with the rows read from it, {@code next}
         * the app about to open ({@code index} of {@code total}, from 1). Call {@code go} to continue, e.g. after speaking.
         */
        void between(Platform done, int rows, Platform next, int index, int total, Runnable go);

        /**
         * Finished or stopped: every row read, the apps read, the apps that opened but gave nothing, why it stopped early
         * ({@link ScanBudget.Stop#NONE} when it did not) and the apps it never reached.
         */
        void done(List<Offer> rows, List<Platform> read, List<Platform> unreadable, ScanBudget.Stop stop, List<Platform> notReached);
    }

    /** The phone's own low-memory flag (true when Android is about to kill background apps). */
    static boolean systemLowOnMemory(Context c) {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return false;
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            return mi.lowMemory;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Jarvis's own heap headroom in bytes. */
    static long heapFree() {
        Runtime r = Runtime.getRuntime();
        return r.maxMemory() - (r.totalMemory() - r.freeMemory());
    }

    /** The installed versionCode of the app, 0 when unknown. */
    @SuppressWarnings("deprecation")
    public static long installedVersion(Context c, Platform p) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(p.pkg, 0);
            return android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Reads the apps one at a time: opens one, reads it within its own time cap ({@link ScanBudget#PER_APP_MS}), backs out,
     * then the next. Before each app it checks the stop word, the total time and memory; a stop keeps what was read (a
     * partial answer). {@code track}: record each read's success in the app health (skip after repeated failures); off for
     * the grocery list, where an item that is not sold is not a read failure.
     */
    public static void scan(Context ctx, String query, List<Platform> platforms, boolean track, Listener l) {
        final Context c = ctx.getApplicationContext();
        scanning = true;
        cancelled = false;
        final long startedAt = System.currentTimeMillis();
        final int total = platforms.size();
        final List<Offer> rows = new ArrayList<>();
        final List<Platform> read = new ArrayList<>();
        final List<Platform> unreadable = new ArrayList<>();
        final List<Platform> todo = new ArrayList<>(platforms);
        final Platform[] last = new Platform[1];
        final int[] lastRows = new int[1];
        Runnable[] next = new Runnable[1];
        next[0] = () -> {
            ScanBudget.Stop stop = todo.isEmpty() ? ScanBudget.Stop.NONE
                    : ScanBudget.beforeNextApp(cancelled, startedAt, System.currentTimeMillis(), systemLowOnMemory(c), heapFree());
            if (todo.isEmpty() || stop != ScanBudget.Stop.NONE) {
                scanning = false;
                cancelled = false;
                l.done(rows, read, unreadable, stop, new ArrayList<>(todo));
                return;
            }
            Platform p = todo.remove(0);
            int index = total - todo.size();
            l.between(last[0], lastRows[0], p, index, total, () -> {
                last[0] = p;
                lastRows[0] = 0;
                if (cancelled) {
                    todo.add(0, p);
                    next[0].run();
                    return;
                }
                if (!p.canRead() || !ShopScreen.available() || !open(c, p, query)) {
                    unreadable.add(p);
                    next[0].run();
                    return;
                }
                boolean deep = ScrollRead.deep(p) && p.linkTakesQuery();
                long deadline = ScanBudget.appDeadline(startedAt, System.currentTimeMillis(), deep);
                Consumer<List<Offer>> got = found -> {
                    boolean ok = found != null && !found.isEmpty();
                    if (!ok) unreadable.add(p);
                    else {
                        read.add(p);
                        rows.addAll(found);
                        lastRows[0] = found.size();
                    }
                    if (track) ShopSession.recordRead(c, p, ok);
                    leave(p, () -> next[0].run());
                };
                if (deep) readDeep(c, p, deadline, new Deep(), got);
                else readResults(c, p, query, deadline, null, 0, "", 0, got);
            });
        };
        MainThread.get().post(next[0]);
    }

    /** Waits for the app's results to settle, reads them, scrolls once when few, and reports the rows (null when unreadable). */
    private static void readResults(Context c, Platform p, String query, long deadline, List<Offer> first, int scrolls, String lastSig, int same, Consumer<List<Offer>> done) {
        MainThread.get().postDelayed(() -> {
            if (cancelled) {
                done.accept(first);
                return;
            }
            Node root = ShopScreen.read(p.pkg);
            long now = System.currentTimeMillis();
            boolean typed = false;
            if (root != null && !p.linkTakesQuery() && same == 0 && scrolls == 0 && first == null && !hasRows(p, root, now)) {
                typed = ShopScreen.typeInto(root, query);
                if (typed) {
                    readResults(c, p, query, deadline, null, 0, "typed", 0, done);
                    return;
                }
            }
            String sig = ShopScreen.signature(root);
            int equal = sig.equals(lastSig) && root != null ? same + 1 : 0;
            boolean timedOut = now >= deadline;
            if (root != null && (equal >= 2 || timedOut)) {
                List<Offer> rows = Parsers.parse(p, root, now, TimeZone.getDefault());
                List<Offer> all = merge(first, rows);
                if (all.size() < 4 && scrolls == 0 && !all.isEmpty() && deadline - now > ScanBudget.SCROLL_NEEDS_MS && ShopScreen.scrollDown(root)) {
                    readResults(c, p, query, Math.min(deadline, now + 5000), all, 1, "", 0, done);
                    return;
                }
                done.accept(all);
                return;
            }
            if (timedOut) {
                done.accept(first);
                return;
            }
            readResults(c, p, query, deadline, first, scrolls, sig, equal, done);
        }, POLL_MS);
    }

    /** What {@link #readDeep} remembers between polls. */
    private static final class Deep {
        final List<Offer> all = new ArrayList<>();
        int screens;
        String lastSig = "";
        String beforeScroll = null;
        int same;
    }

    /**
     * Reads a results list screen by screen: waits for the screen to settle, parses it, merges it into one list, scrolls and
     * repeats ({@link ScrollRead#more}) until the list ends (the screen no longer changes), nothing new appears, about 30 items
     * are read, or the app's time runs out. Reports null when nothing could be read.
     */
    private static void readDeep(Context c, Platform p, long deadline, Deep d, Consumer<List<Offer>> done) {
        MainThread.get().postDelayed(() -> {
            if (cancelled) {
                done.accept(d.all.isEmpty() ? null : d.all);
                return;
            }
            Node root = ShopScreen.read(p.pkg);
            long now = System.currentTimeMillis();
            String sig = ShopScreen.signature(root);
            int equal = root != null && sig.equals(d.lastSig) ? d.same + 1 : 0;
            boolean timedOut = now >= deadline;
            boolean settled = equal >= (d.beforeScroll == null ? 2 : 1);
            if (root != null && (settled || timedOut)) {
                if (d.beforeScroll != null && sig.equals(d.beforeScroll)) {
                    done.accept(d.all.isEmpty() ? null : d.all); // the scroll changed nothing: the end of the list
                    return;
                }
                int added = ScrollRead.merge(d.all, Parsers.parse(p, root, now, TimeZone.getDefault()));
                d.screens++;
                if (!timedOut && ScrollRead.more(d.screens, d.all.size(), added) && deadline - now > ScanBudget.SCROLL_NEEDS_MS && ShopScreen.scrollDown(root)) {
                    d.beforeScroll = sig;
                    d.lastSig = "";
                    d.same = 0;
                    readDeep(c, p, deadline, d, done);
                    return;
                }
                done.accept(d.all.isEmpty() ? null : d.all);
                return;
            }
            if (timedOut) {
                done.accept(d.all.isEmpty() ? null : d.all);
                return;
            }
            d.lastSig = sig;
            d.same = equal;
            readDeep(c, p, deadline, d, done);
        }, POLL_MS);
    }

    private static boolean hasRows(Platform p, Node root, long now) {
        return !Parsers.parse(p, root, now, TimeZone.getDefault()).isEmpty();
    }

    private static List<Offer> merge(List<Offer> a, List<Offer> b) {
        List<Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (a != null) for (Offer o : a) if (seen.add(o.title + "|" + o.price)) out.add(o);
        for (Offer o : b) if (seen.add(o.title + "|" + o.price)) out.add(o);
        return out;
    }

    /** Backs out of the app (never when something else is in front), so the user is not left inside it. */
    private static void leave(Platform p, Runnable then) {
        leave(p, 0, then);
    }

    private static void leave(Platform p, int tries, Runnable then) {
        if (tries >= 6 || !ShopScreen.available() || !p.pkg.equals(ShopScreen.foreground())) {
            then.run();
            return;
        }
        ShopScreen.back();
        MainThread.get().postDelayed(() -> leave(p, tries + 1, then), 700);
    }

    /** Leaves the app and returns to the launcher when it is still in front. */
    public static void backOut(Platform p, Runnable then) {
        leave(p, then);
    }

    // ------------------------------------------------------------------ one item

    /** Opens the app's search and taps the row that matches {@code o}. {@code done} gets whether the item page opened. */
    public static void openItem(Context ctx, Offer o, Consumer<Boolean> done) {
        final Context c = ctx.getApplicationContext();
        if (!ShopScreen.available() || !open(c, o.platform, o.title.isEmpty() ? "" : Ranker.shortTitle(o.title))) {
            done.accept(false);
            return;
        }
        readResults(c, o.platform, Ranker.shortTitle(o.title), System.currentTimeMillis() + RESULT_TIMEOUT_MS, null, 0, "", 0, rows -> {
            Offer hit = null;
            if (rows != null) {
                for (Offer r : rows) if (r.title.equals(o.title) && (Double.isNaN(o.price) || r.price == o.price)) hit = r;
                if (hit == null) for (Offer r : rows) if (r.title.equals(o.title)) hit = r;
            }
            if (hit == null || hit.node == null || !ShopScreen.tap(hit.node)) {
                done.accept(false);
                return;
            }
            MainThread.get().postDelayed(() -> done.accept(true), 2000);
        });
    }

    /**
     * After the user's yes: opens the item and presses Add to cart (Blinkit: the ADD button on the row). True when the press went
     * through (confirmed or not): {@link #addToCartChecked} says which. Never presses Buy now or anything that pays.
     */
    public static void addToCart(Context ctx, Offer o, Consumer<Boolean> done) {
        addToCartChecked(ctx, o, r -> done.accept(r == CartCheck.Result.ADDED || r == CartCheck.Result.PRESSED));
    }

    /**
     * Opens the item in its own app and presses ONLY "Add to cart", then reads the screen again to see whether the cart changed
     * (the cart count went up, or the page now offers "Go to cart"). Reports what happened, honestly: ADDED only when the screen
     * shows it, PRESSED when the press went through without proof, UNAVAILABLE when the page says it cannot be bought (nothing is
     * pressed), NEEDS_CHOICE when the app asks for a size or colour. Never Buy now, Place order or Pay ({@link ShopScreen#tapSafe}).
     */
    public static void addToCartChecked(Context ctx, Offer o, Consumer<CartCheck.Result> done) {
        final Context c = ctx.getApplicationContext();
        if (o.platform == Platform.BLINKIT) {
            if (!ShopScreen.available() || !open(c, o.platform, Ranker.shortTitle(o.title))) {
                done.accept(CartCheck.Result.NOT_OPENED);
                return;
            }
            readResults(c, o.platform, o.title, System.currentTimeMillis() + RESULT_TIMEOUT_MS, null, 0, "", 0, rows -> {
                Node add = null;
                if (rows != null) {
                    for (Offer r : rows) {
                        if (r.title.equals(o.title) && r.price == o.price) {
                            add = Parsers.blinkitAddButton(r);
                            break;
                        }
                    }
                }
                final Node btn = add;
                if (btn == null) {
                    done.accept(CartCheck.Result.NO_BUTTON);
                    return;
                }
                final Node before = ShopScreen.read(o.platform.pkg);
                if (!ShopScreen.tapSafe(btn)) {
                    done.accept(CartCheck.Result.NO_BUTTON);
                    return;
                }
                verifyAdd(o.platform, before, 0, done);
            });
            return;
        }
        openItem(c, o, opened -> {
            if (!opened) {
                done.accept(CartCheck.Result.NOT_OPENED);
                return;
            }
            pressAdd(o.platform, 0, done);
        });
    }

    private static void pressAdd(Platform p, int tries, Consumer<CartCheck.Result> done) {
        MainThread.get().postDelayed(() -> {
            Node root = ShopScreen.read(p.pkg);
            Node btn = CartCheck.findAdd(root);
            if (btn != null) {
                if (CartCheck.cannotBuy(root)) {
                    done.accept(CartCheck.Result.UNAVAILABLE);
                    return;
                }
                if (!ShopScreen.tapSafe(btn)) {
                    done.accept(CartCheck.Result.NO_BUTTON);
                    return;
                }
                verifyAdd(p, root, 0, done);
                return;
            }
            if (tries >= 6) {
                done.accept(CartCheck.cannotBuy(root) ? CartCheck.Result.UNAVAILABLE : CartCheck.needsChoice(root) ? CartCheck.Result.NEEDS_CHOICE : CartCheck.Result.NO_BUTTON);
                return;
            }
            if (tries == 2 && root != null) ShopScreen.scrollDown(root);
            pressAdd(p, tries + 1, done);
        }, tries == 0 ? 1500 : 1000);
    }

    /** After the press: looks at the screen up to three times for the cart to show the change. */
    private static void verifyAdd(Platform p, Node before, int tries, Consumer<CartCheck.Result> done) {
        MainThread.get().postDelayed(() -> {
            Node after = ShopScreen.read(p.pkg);
            CartCheck.Result r = after == null ? CartCheck.Result.PRESSED : CartCheck.verify(p, before, after);
            if (r != CartCheck.Result.PRESSED || tries >= 2) {
                done.accept(r);
                return;
            }
            verifyAdd(p, before, tries + 1, done);
        }, 1300);
    }

    /** Opens the item and reads the bank / card offer lines on its page (scrolling a little), then reports them. */
    public static void readOfferLines(Context ctx, Offer o, Consumer<List<String>> done) {
        openItem(ctx, o, opened -> {
            if (!opened) {
                done.accept(null);
                return;
            }
            collectLines(o.platform, 0, new ArrayList<>(), done);
        });
    }

    private static void collectLines(Platform p, int round, List<String> acc, Consumer<List<String>> done) {
        MainThread.get().postDelayed(() -> {
            Node root = ShopScreen.read(p.pkg);
            if (root != null) {
                for (String s : OfferTiles.lines(root)) if (!acc.contains(s)) acc.add(s);
                for (String s : ShopScreen.lines(root)) if (!acc.contains(s)) acc.add(s);
            }
            if (round >= 3 || root == null) {
                done.accept(acc);
                return;
            }
            ShopScreen.scrollDown(root);
            collectLines(p, round + 1, acc, done);
        }, round == 0 ? 1500 : 1000);
    }

    /** Screen lines of whatever app is in front (for "offers on Swiggy": read the app's home). */
    public static void readHome(Context ctx, Platform p, Consumer<List<String>> done) {
        if (!ShopScreen.available() || !open(ctx.getApplicationContext(), p, "")) {
            done.accept(null);
            return;
        }
        collectLines(p, 0, new ArrayList<>(), done);
    }
}
