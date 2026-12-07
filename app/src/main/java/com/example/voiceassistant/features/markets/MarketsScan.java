package com.example.voiceassistant.features.markets;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One breakout scan over a list of shares: gently (a short pause between requests, a longer one between batches), stopping when
 * the source keeps failing. The source of candles and the pause are seams, so the loop is tested without a network.
 */
public final class MarketsScan {
    private MarketsScan() {}

    public interface CandleSource {
        /** Candles of one symbol; null when they could not be read. */
        Candles get(String symbol);
    }

    public interface Pause {
        void sleep(long ms);
    }

    public static final long GAP_MS = 120, BATCH_PAUSE_MS = 1500, REST_MS = 35_000;
    public static final int BATCH = 25, ABORT_AFTER = 6, MAX_RESTS = 2;

    public static final class Result {
        public final List<Breakout> top;
        public final int tried, failed;
        public final boolean aborted;
        /** The day most shares' last candle belongs to (the session scanned); null when nothing was read. */
        public final LocalDate sessionDay;
        /** "close" when the market's session was over at scan time, else "intraday". */
        public final String kind;

        Result(List<Breakout> top, int tried, int failed, boolean aborted, LocalDate sessionDay, String kind) {
            this.top = top;
            this.tried = tried;
            this.failed = failed;
            this.aborted = aborted;
            this.sessionDay = sessionDay;
            this.kind = kind;
        }

        /** Enough shares were read for the list to be trusted (at least 60 percent, and not aborted). */
        public boolean usable() {
            return !aborted && tried > 0 && sessionDay != null && (tried - failed) * 10 >= tried * 6;
        }
    }

    /** {@code universe} rows are {symbol, fallbackName}. */
    public static Result run(String market, List<String[]> universe, CandleSource source, long nowMs, Pause pause) {
        ZoneId zone = "US".equals(market) ? MarketsSchedule.NEW_YORK : com.example.voiceassistant.features.trader.NseCalendar.IST;
        double fraction = MarketsSchedule.sessionFraction(market, nowMs);
        List<Breakout> hits = new ArrayList<>();
        List<LocalDate> hitDays = new ArrayList<>();
        Map<LocalDate, Integer> days = new HashMap<>();
        int tried = 0, failed = 0, streak = 0, rests = 0;
        boolean aborted = false;
        for (String[] row : universe) {
            if (tried > 0) pause.sleep(tried % BATCH == 0 ? BATCH_PAUSE_MS : GAP_MS);
            tried++;
            Candles c = source.get(row[0]);
            if (c == null || c.size() < 2) {
                failed++;
                streak++;
                if (streak == 2 && rests < MAX_RESTS) {
                    rests++;
                    pause.sleep(REST_MS); // the shared source rests after two failures in a row: let it
                } else if (streak >= ABORT_AFTER) {
                    aborted = true;
                    break;
                }
                continue;
            }
            streak = 0;
            LocalDate d = Instant.ofEpochSecond(c.time[c.size() - 1]).atZone(zone).toLocalDate();
            days.merge(d, 1, Integer::sum);
            Breakout b = BreakoutRules.evaluate(market, row[0], row[1], c, fraction);
            if (b != null) {
                hits.add(b);
                hitDays.add(d);
            }
        }
        LocalDate session = null;
        int most = 0;
        for (Map.Entry<LocalDate, Integer> e : days.entrySet()) {
            if (e.getValue() > most || (e.getValue() == most && session != null && e.getKey().isAfter(session))) {
                most = e.getValue();
                session = e.getKey();
            }
        }
        // Only shares whose last candle is the session's day count (a stale or suspended share is not "today's breakout").
        List<Breakout> kept = new ArrayList<>();
        for (int i = 0; i < hits.size(); i++) if (hitDays.get(i).equals(session)) kept.add(hits.get(i));
        String kind = fraction >= 1.0 ? "close" : "intraday";
        return new Result(BreakoutRules.rank(kept, BreakoutRules.TOP), tried, failed, aborted, session, kind);
    }

    /** Whether a finished scan should replace the stored list: a newer session always does; the same session unless that would put an intraday list over a close list. */
    public static boolean shouldReplace(String oldKind, String oldDay, String newKind, LocalDate newDay) {
        if (newDay == null) return false;
        if (oldDay == null || oldDay.isEmpty()) return true;
        int cmp = newDay.toString().compareTo(oldDay);
        if (cmp > 0) return true;
        if (cmp < 0) return false;
        return !("close".equals(oldKind) && "intraday".equals(newKind));
    }
}
