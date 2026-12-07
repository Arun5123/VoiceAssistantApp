package com.example.voiceassistant.features.markets;

import com.example.voiceassistant.features.invest.MiniJson;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Daily candles of one share as Yahoo's chart endpoint gives them
 * ({@code /v8/finance/chart/SYMBOL?range=1y&interval=1d}). Days with a missing number are dropped. Pure Java.
 */
public final class Candles {
    public final String symbol;
    public final String name;
    public final long[] time;
    public final double[] open, high, low, close, volume;
    /** Yahoo's last traded time (epoch seconds), 0 when unknown. */
    public final long marketTime;

    Candles(String symbol, String name, long marketTime, List<double[]> rows, List<Long> times) {
        this.symbol = symbol;
        this.name = name;
        this.marketTime = marketTime;
        int n = rows.size();
        time = new long[n];
        open = new double[n];
        high = new double[n];
        low = new double[n];
        close = new double[n];
        volume = new double[n];
        for (int i = 0; i < n; i++) {
            double[] r = rows.get(i);
            time[i] = times.get(i);
            open[i] = r[0];
            high[i] = r[1];
            low[i] = r[2];
            close[i] = r[3];
            volume[i] = r[4];
        }
    }

    public int size() {
        return close.length;
    }

    /** Candles from a chart reply; null for an error page or a reply with no usable day. */
    public static Candles parse(String json) {
        try {
            Object root = MiniJson.parse(json);
            List<Object> results = MiniJson.arr(MiniJson.obj(root, "chart"), "result");
            if (results.isEmpty()) return null;
            Object r = results.get(0);
            Map<String, Object> meta = MiniJson.obj(r, "meta");
            List<Object> ts = MiniJson.arr(r, "timestamp");
            List<Object> quotes = MiniJson.arr(MiniJson.obj(r, "indicators"), "quote");
            if (ts.isEmpty() || quotes.isEmpty()) return null;
            Object q = quotes.get(0);
            List<Object> o = MiniJson.arr(q, "open"), h = MiniJson.arr(q, "high"), l = MiniJson.arr(q, "low"),
                    c = MiniJson.arr(q, "close"), v = MiniJson.arr(q, "volume");
            List<double[]> rows = new ArrayList<>();
            List<Long> times = new ArrayList<>();
            for (int i = 0; i < ts.size(); i++) {
                double[] row = {at(o, i), at(h, i), at(l, i), at(c, i), at(v, i)};
                boolean ok = true;
                for (double d : row) if (Double.isNaN(d)) ok = false;
                if (!ok || row[3] <= 0 || row[1] <= 0) continue;
                rows.add(row);
                times.add((long) MiniJson.num(ts.get(i)));
            }
            if (rows.isEmpty()) return null;
            String name = MiniJson.str(meta, "longName");
            if (name.isEmpty()) name = MiniJson.str(meta, "shortName");
            double mt = MiniJson.num(meta, "regularMarketTime");
            return new Candles(MiniJson.str(meta, "symbol"), name, Double.isNaN(mt) ? 0 : (long) mt, rows, times);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static double at(List<Object> list, int i) {
        return i < list.size() ? MiniJson.num(list.get(i)) : Double.NaN;
    }
}
