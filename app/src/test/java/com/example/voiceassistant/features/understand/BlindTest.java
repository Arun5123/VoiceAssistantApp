package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

public class BlindTest {
    @Test
    public void blindSet() {
        boolean verbose = System.getenv("UNDERSTAND_VERBOSE") != null;
        Map<String, int[]> byArea = new LinkedHashMap<>();
        int n = 0, spoken = 0, auto = 0, any = 0;
        for (String[] row : BlindSet.ROWS) {
            ParaphraseSet.Row r = new ParaphraseSet.Row(row[0], row[1], row[2], false);
            int o = MeasureTest.outcome(r);
            int[] c = byArea.computeIfAbsent(r.area, k -> new int[4]);
            c[0]++;
            n++;
            if (o == 1) { c[1]++; spoken++; }
            if (o >= 1 && o <= 3) { c[2]++; auto++; }
            if (o >= 1) { c[3]++; any++; }
            if (o == 0 && verbose) System.out.println("BLINDMISS\t" + r.area + "\t" + r.phrase);
        }
        StringBuilder sb = new StringBuilder("BLIND SET\n");
        for (Map.Entry<String, int[]> e : byArea.entrySet()) {
            int[] c = e.getValue();
            sb.append(String.format("  %-8s n=%2d spoken=%2d auto=%2d with-ask=%2d%n", e.getKey(), c[0], c[1], c[2], c[3]));
        }
        sb.append(String.format("  TOTAL n=%d spoken=%d (%.1f%%) auto=%d (%.1f%%) with Did-you-mean=%d (%.1f%%)%n", n, spoken, 100.0 * spoken / n, auto, 100.0 * auto / n, any, 100.0 * any / n));
        System.out.print(sb);
        assertTrue("blind-set hit rate fell: " + any + "/" + n, any >= (int) (n * 0.80));
    }
}
