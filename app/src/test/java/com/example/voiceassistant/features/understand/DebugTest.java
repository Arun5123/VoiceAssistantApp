package com.example.voiceassistant.features.understand;

import org.junit.Test;

public class DebugTest {
    @Test
    public void debug() {
        String q = System.getenv("UNDERSTAND_DEBUG");
        if (q == null) return;
        for (String p : q.split(";")) {
            boolean raw = p.trim().startsWith("!");
            String s = raw ? Understand.asRouted(p.trim().substring(1)) : Understand.asRouted(Normaliser.normalise(Probe.prepare(p.trim())));
            System.out.println("DEBUG '" + s + "' owner=" + Probe.firstMatch(s) + " decision=" + Understand.decide(s).kind + " " + Understand.decide(s).command);
            int k = 0;
            for (IntentMatcher.Match m : IntentMatcher.match(s, null, x -> true)) {
                if (k++ >= 4) break;
                System.out.println("   " + String.format("%.2f", m.score) + " " + m.command + "  usable=" + com.example.voiceassistant.features.FeatureRegistry.matchesAny(Understand.asRouted(m.command)));
            }
        }
    }
}
