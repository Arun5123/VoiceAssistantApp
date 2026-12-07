package com.example.voiceassistant.features.understand;

import org.junit.Test;

/** Prints what the whole pipeline does with each sentence in UNDERSTAND_PIPE (separated by ';'); used to write the QA list. */
public class PipelineProbeTest {
    @Test
    public void pipeline() {
        String q = System.getenv("UNDERSTAND_PIPE");
        if (q == null) return;
        for (String p : q.split(";")) {
            String c = Probe.prepare(p.trim());
            String owner = Probe.firstMatch(c);
            String prepared = Understand.prepare(null, c, Probe::builtInHandles);
            String out;
            if (!prepared.equals(c)) {
                out = "NORMALISED -> '" + prepared + "' (" + Probe.firstMatch(Understand.asRouted(prepared)) + ")";
            } else if (!owner.equals("-") || Probe.builtInHandles(c)) {
                out = "ALREADY UNDERSTOOD (" + owner + (owner.equals("-") ? ", built-in" : "") + ")";
            } else {
                Understand.Decision d = Understand.decide(c);
                out = d.kind + (d.command == null ? "" : " '" + d.command + "' (" + String.format("%.2f", d.score) + ", " + Probe.firstMatch(Understand.asRouted(d.command)) + ")");
            }
            System.out.println("QA\t" + p.trim() + "\t=> " + out);
        }
    }
}
