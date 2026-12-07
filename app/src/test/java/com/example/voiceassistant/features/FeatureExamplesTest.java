package com.example.voiceassistant.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import com.example.voiceassistant.features.guard.SafetySet;
import com.example.voiceassistant.features.persona.Catalogue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The routing regression gate (batch 12, decision 8). Every phrase in {@link FeatureExamples} goes through the whole router
 * ({@link RouteProbe}: safety band, small talk, early pass, the built-in keywords, normal pass, open-app / help / greeting, web)
 * and must reach its declared owner; every must-not-trigger phrase must stay away from the feature it names (and reach the
 * owner its bug fix gave it); every registered feature needs {@link FeatureExamples#MIN_EXAMPLES} working examples; the help
 * catalogue is exactly the table's help lines. The conflict report (phrases two or more features claim) is printed, not failed:
 * registry order settles those on purpose, and the report shows where a reorder would move a phrase.
 *
 * Fixing a routing bug: add the failing phrase with {@code bug(...)} and its counterpart with {@code no(...)} in
 * FeatureExamples in the same change (decision 8, item 5).
 */
public class FeatureExamplesTest {
    /** Features whose registry line is still waiting for integration (their examples are seeded, not yet checked). */
    private static final Set<String> PENDING = new HashSet<>(Arrays.<String>asList()) /* batch 12 wave BC: flight and datareview registered and pinned (routing N3) */;

    private static Set<String> registered() {
        Set<String> ids = new LinkedHashSet<>();
        for (Feature f : FeatureRegistry.all()) ids.add(f.id());
        return ids;
    }

    @Test
    public void everyRegisteredFeatureHasAtLeastThreeExamples() {
        List<String> problems = new ArrayList<>();
        for (String id : registered()) {
            int n = FeatureExamples.examples(id).size();
            if (n < FeatureExamples.MIN_EXAMPLES) {
                problems.add(id + ": " + n + " example(s); add at least " + FeatureExamples.MIN_EXAMPLES
                        + " phrases that reach it to features/FeatureExamples.java");
            }
        }
        if (!problems.isEmpty()) fail(problems.size() + " feature(s) without enough examples:\n" + String.join("\n", problems));
    }

    @Test
    public void everyOwnerInTheTableExists() {
        Set<String> ids = registered();
        List<String> problems = new ArrayList<>();
        Set<String> owners = new LinkedHashSet<>(FeatureExamples.owners());
        for (FeatureExamples.MustNot m : FeatureExamples.allMustNot()) {
            owners.add(m.owner);
            if (m.goesTo != null) owners.add(m.goesTo);
        }
        for (FeatureExamples.KnownBug k : FeatureExamples.knownBugs()) {
            owners.add(k.meant);
            owners.add(k.actual);
        }
        for (String o : owners) {
            if (ids.contains(o) || FeatureExamples.isRouterOwner(o)) continue;
            if (PENDING.contains(o)) {
                System.out.println("ROUTING-GATE pending (not registered yet, not checked): " + o);
                continue;
            }
            problems.add("'" + o + "' is neither a registered feature id nor a router owner (typo, or a feature was removed)");
        }
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }

    @Test
    public void everyExampleReachesItsOwner() {
        Set<String> ids = registered();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (String owner : FeatureExamples.owners()) {
            if (!ids.contains(owner) && !FeatureExamples.isRouterOwner(owner)) continue; // pending, reported above
            for (String p : FeatureExamples.examples(owner)) {
                String got = RouteProbe.owner(p);
                checked++;
                if (!got.equals(owner)) problems.add("'" + p + "': declared " + owner + " but the router gives it to " + got);
            }
        }
        System.out.println("ROUTING-GATE examples checked: " + checked);
        if (!problems.isEmpty()) fail(problems.size() + " example(s) no longer reach their owner:\n" + String.join("\n", problems));
    }

    @Test
    public void mustNotTriggerPhrasesStayAway() {
        List<String> problems = new ArrayList<>();
        for (FeatureExamples.MustNot m : FeatureExamples.allMustNot()) {
            String got = RouteProbe.owner(m.phrase);
            if (got.equals(m.owner)) problems.add("'" + m.phrase + "' must not reach " + m.owner + " (" + m.why + ")");
            else if (m.goesTo != null && !got.equals(m.goesTo)) {
                problems.add("'" + m.phrase + "' (" + m.why + ") must reach " + m.goesTo + " but reaches " + got);
            }
        }
        System.out.println("ROUTING-GATE must-not phrases checked: " + FeatureExamples.allMustNot().size());
        if (!problems.isEmpty()) fail(problems.size() + " must-not-trigger problem(s):\n" + String.join("\n", problems));
    }

    @Test
    public void knownRoutingBugsAreStillOpen() {
        List<String> problems = new ArrayList<>();
        for (FeatureExamples.KnownBug k : FeatureExamples.knownBugs()) {
            String got = RouteProbe.owner(k.phrase);
            System.out.println("ROUTING-GATE open bug: '" + k.phrase + "' meant for " + k.meant + ", reaches " + got + " (" + k.note + ")");
            if (!got.equals(k.actual)) {
                problems.add("'" + k.phrase + "' now reaches " + got + " (was " + k.actual + "): if that is the fix, move it from known(...)"
                        + " to the examples of " + k.meant + " with a bug(...) line");
            }
        }
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }

    @Test
    public void theHelpCatalogueIsTheTable() {
        List<FeatureExamples.Help> help = FeatureExamples.help();
        assertEquals("catalogue size", help.size(), Catalogue.ALL.size());
        for (int i = 0; i < help.size(); i++) {
            Catalogue.Entry e = Catalogue.ALL.get(i);
            assertEquals(help.get(i).phrase, e.phrase);
            assertEquals(help.get(i).tags, e.tags);
            assertEquals(e.phrase, help.get(i).area, e.area.name());
        }
        // A help line whose owner is an open bug still has to route the way the bug says (checked above); every other
        // help line is an example of its owner, so everyExampleReachesItsOwner covers the whole help screen.
    }

    @Test
    public void mustNotPhrasesAreNotAlsoExamplesOfTheSameOwner() {
        List<String> problems = new ArrayList<>();
        for (FeatureExamples.MustNot m : FeatureExamples.allMustNot()) {
            for (String p : FeatureExamples.examples(m.owner)) {
                if (p.equalsIgnoreCase(m.phrase)) problems.add("'" + p + "' is both an example and a must-not of " + m.owner);
            }
        }
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }

    /** Every table phrase that two or more registry features claim (matches() true), with the router's winner. Printed only. */
    @Test
    public void conflictReport() {
        Map<String, String> byKey = new LinkedHashMap<>();
        for (String o : FeatureExamples.owners()) for (String p : FeatureExamples.examples(o)) byKey.putIfAbsent(p.toLowerCase(), p);
        for (FeatureExamples.MustNot m : FeatureExamples.allMustNot()) byKey.putIfAbsent(m.phrase.toLowerCase(), m.phrase);
        for (FeatureExamples.KnownBug k : FeatureExamples.knownBugs()) byKey.putIfAbsent(k.phrase.toLowerCase(), k.phrase);
        java.util.Collection<String> phrases = byKey.values();
        Map<String, List<String>> conflicts = new LinkedHashMap<>();
        for (String p : phrases) {
            List<String> claim = RouteProbe.claimants(p);
            if (claim.size() >= 2) conflicts.put(p, claim);
        }
        System.out.println("ROUTING-GATE conflict report: " + conflicts.size() + " of " + phrases.size()
                + " phrases are claimed by 2+ features (registry order decides; * = protected safety set, may pre-empt by design)");
        for (Map.Entry<String, List<String>> e : conflicts.entrySet()) {
            StringBuilder sb = new StringBuilder();
            for (String id : e.getValue()) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(id).append(SafetySet.isProtectedFeature(id) ? "*" : "");
            }
            System.out.println("CONFLICT\t" + e.getKey() + "\twinner=" + RouteProbe.owner(e.getKey()) + "\tclaimed by: " + sb);
        }
    }
}
