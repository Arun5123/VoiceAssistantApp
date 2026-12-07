package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The paraphrase set through the real registry, three ways: as spoken (the baseline before this work), after the normaliser,
 * and after the matcher fallback (RUN = ran at once, ASK = "Did you mean" offered with the right command, which the user
 * confirms). Prints the table; fails when the hit rate falls under the floors below.
 */
public class MeasureTest {
    static String ownerOf(String canonical) {
        return Probe.firstMatch(Probe.prepare(canonical));
    }

    /** 0 = missed, 1 = hit as spoken, 2 = hit after normaliser, 3 = RUN to the right owner, 4 = ASK offering the right command. */
    static int outcome(ParaphraseSet.Row r) {
        String want = ownerOf(r.canonical);
        String kind = Probe.builtinKind(r.canonical);
        String spoken = Probe.prepare(r.phrase);
        if (Probe.answeredBy(spoken, want, kind)) return 1;
        boolean understoodAsSpoken = !Probe.firstMatch(spoken).equals("-") || Probe.builtInHandles(spoken);
        String normal = understoodAsSpoken ? spoken : Understand.asRouted(Normaliser.normalise(spoken));
        if (!normal.equals(spoken) && Probe.answeredBy(normal, want, kind)) return 2;
        String guarded = understoodAsSpoken ? spoken : Understand.asRouted(Normaliser.expandContractions(spoken));
        if (!guarded.equals(spoken) && Probe.answeredBy(guarded, want, kind)) return 2;
        Understand.Decision d = Understand.decide(normal);
        if (d.kind != Understand.Kind.NONE && Probe.answeredBy(Understand.asRouted(d.command), want, kind)) {
            return d.kind == Understand.Kind.RUN ? 3 : 4;
        }
        return 0;
    }

    private static void report(boolean held, boolean verbose, int[] totals) {
        Map<String, int[]> byArea = new LinkedHashMap<>();
        for (ParaphraseSet.Row r : ParaphraseSet.ALL) {
            if (r.heldOut != held) continue;
            int o = outcome(r);
            int[] c = byArea.computeIfAbsent(r.area, k -> new int[6]);
            c[0]++;
            c[o == 0 ? 1 : 1 + (o == 1 ? 1 : 0)] += 0;
            if (o == 1) c[2]++;
            if (o == 2) c[3]++;
            if (o == 3) c[4]++;
            if (o == 4) c[5]++;
            if (o == 0 && verbose) System.out.println("MISS\t" + r.area + "\t" + r.phrase);
        }
        StringBuilder sb = new StringBuilder(held ? "HELD-OUT" : "TUNED").append("\n");
        int[] all = new int[6];
        for (Map.Entry<String, int[]> e : byArea.entrySet()) {
            int[] c = e.getValue();
            sb.append(String.format("  %-8s n=%2d  spoken=%2d  +normalised=%2d  +run=%2d  +ask=%2d  => auto %d/%d, with Did-you-mean %d/%d%n", e.getKey(), c[0], c[2], c[3], c[4], c[5],
                    c[2] + c[3] + c[4], c[0], c[2] + c[3] + c[4] + c[5], c[0]));
            for (int i = 0; i < 6; i++) all[i] += c[i];
        }
        sb.append(String.format("  TOTAL    n=%d spoken=%d (%.1f%%)  auto=%d (%.1f%%)  with Did-you-mean=%d (%.1f%%)%n", all[0], all[2], 100.0 * all[2] / all[0],
                all[2] + all[3] + all[4], 100.0 * (all[2] + all[3] + all[4]) / all[0], all[2] + all[3] + all[4] + all[5], 100.0 * (all[2] + all[3] + all[4] + all[5]) / all[0]));
        System.out.print(sb);
        totals[0] = all[0];
        totals[1] = all[2];
        totals[2] = all[2] + all[3] + all[4];
        totals[3] = all[2] + all[3] + all[4] + all[5];
    }

    @Test
    public void measure() {
        boolean verbose = System.getenv("UNDERSTAND_VERBOSE") != null;
        int[] tuned = new int[4];
        int[] held = new int[4];
        report(false, verbose, tuned);
        report(true, false, held);
        // Floors (the baseline was 68.4% tuned / 63.9% held-out as spoken): the matcher and normaliser must keep clearing these.
        assertTrue("tuned hit rate fell: " + tuned[3] + "/" + tuned[0], tuned[3] >= (int) (tuned[0] * 0.88));
        assertTrue("held-out hit rate fell: " + held[3] + "/" + held[0], held[3] >= (int) (held[0] * 0.78));
        assertTrue("auto (no question asked) hit rate fell: " + held[2] + "/" + held[0], held[2] >= (int) (held[0] * 0.70));
    }
}
