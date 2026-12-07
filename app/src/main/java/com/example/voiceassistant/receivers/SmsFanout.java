package com.example.voiceassistant.receivers;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * The pure fan-out behind {@link SmsInbox}: hands one parsed SMS to every handler in a fixed order, each in its own try/catch,
 * and keeps the broadcast alive (goAsync) until every handler that asked for time has finished. No Android types, so it runs
 * on the JVM.
 *
 * <p>Holds: a handler that needs to work after it returns calls {@code hold.get()} and runs the returned Runnable when it is done
 * (extra runs are ignored). The first hold starts goAsync; the broadcast is finished once, after the last handler has returned and
 * every hold has been released. When a handler throws, the holds it took are released for it, so a failure can never keep the
 * broadcast open.
 */
final class SmsFanout {
    private SmsFanout() {}

    /** One handler: gets the same parsed message as all the others. */
    interface Handler<C, M> {
        void onSms(C context, M sms, Supplier<Runnable> hold);
    }

    /** A handler with a name for the log. */
    static final class Entry<C, M> {
        final String name;
        final Handler<C, M> handler;

        Entry(String name, Handler<C, M> handler) {
            this.name = name;
            this.handler = handler;
        }
    }

    /**
     * @param goAsync called at most once, at the first hold; returns the finisher (PendingResult::finish)
     * @param onError told about each handler that threw; the next handler still runs
     */
    static <C, M> void dispatch(C context, M sms, List<Entry<C, M>> handlers, Supplier<Runnable> goAsync,
                                BiConsumer<String, Throwable> onError) {
        Gate gate = new Gate(goAsync);
        for (Entry<C, M> e : handlers) {
            java.util.List<Runnable> taken = new java.util.ArrayList<>();
            Supplier<Runnable> hold = () -> {
                Runnable r = gate.hold();
                synchronized (taken) {
                    taken.add(r);
                }
                return r;
            };
            try {
                e.handler.onSms(context, sms, hold);
            } catch (RuntimeException | LinkageError ex) {
                try {
                    onError.accept(e.name, ex);
                } catch (RuntimeException ignored) {
                    // logging must not stop the others
                }
                synchronized (taken) {
                    for (Runnable r : taken) r.run();
                }
            }
        }
        gate.release(); // the dispatcher's own hold
    }

    /** Counts holds; the dispatcher holds one itself until every handler has returned. */
    static final class Gate {
        private final Supplier<Runnable> goAsync;
        private final AtomicInteger open = new AtomicInteger(1);
        private final AtomicBoolean finished = new AtomicBoolean();
        private volatile Runnable finisher;

        Gate(Supplier<Runnable> goAsync) {
            this.goAsync = goAsync;
        }

        synchronized Runnable hold() {
            if (finisher == null) {
                Runnable f = null;
                try {
                    f = goAsync.get();
                } catch (RuntimeException ignored) {
                    // no async allowed: the work still runs, the broadcast just isn't held
                }
                finisher = f == null ? () -> { } : f;
            }
            open.incrementAndGet();
            AtomicBoolean once = new AtomicBoolean();
            return () -> {
                if (once.compareAndSet(false, true)) release();
            };
        }

        void release() {
            if (open.decrementAndGet() != 0) return;
            Runnable f = finisher;
            if (f != null && finished.compareAndSet(false, true)) {
                try {
                    f.run();
                } catch (RuntimeException ignored) {
                    // already finished by the system
                }
            }
        }
    }
}
