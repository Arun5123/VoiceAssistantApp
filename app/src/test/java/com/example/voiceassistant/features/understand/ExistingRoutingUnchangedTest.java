package com.example.voiceassistant.features.understand;

import static org.junit.Assert.fail;

import com.example.voiceassistant.features.persona.Catalogue;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The normaliser is in the path of every sentence, so every phrase the existing routing tests pin (harvested from those tests'
 * tables by reflection, plus the whole help catalogue) must still reach exactly the same owner, and must come out of the
 * normaliser unchanged unless a rule meant to move it.
 */
public class ExistingRoutingUnchangedTest {
    private static final String[] TEST_CLASSES = {
            "com.example.voiceassistant.features.RoutingTest", "com.example.voiceassistant.features.Batch9CollisionTest",
            "com.example.voiceassistant.features.Batch10FinanceRoutingTest", "com.example.voiceassistant.features.Batch11LifeRoutingTest",
            "com.example.voiceassistant.features.Batch11EasyRoutingTest", "com.example.voiceassistant.features.Batch11TraderRoutingTest",
            "com.example.voiceassistant.features.FriendRoutingTest", "com.example.voiceassistant.features.Batch11FundRoutingTest",
            "com.example.voiceassistant.features.Batch11CardsRoutingTest",
    };

    static Set<String> harvest() throws ReflectiveOperationException {
        Set<String> out = new LinkedHashSet<>();
        for (String cn : TEST_CLASSES) {
            Class<?> k;
            try {
                k = Class.forName(cn);
            } catch (ClassNotFoundException e) {
                continue;
            }
            for (Field f : k.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                Object v = f.get(null);
                if (v instanceof String[]) for (String s : (String[]) v) add(out, s);
                else if (v instanceof String[][]) for (String[] row : (String[][]) v) { if (row.length > 0) add(out, row[0]); }
                else if (v instanceof Map) for (Object key : ((Map<?, ?>) v).keySet()) { if (key instanceof String) add(out, (String) key); }
                else if (v instanceof Collection) for (Object o : (Collection<?>) v) { if (o instanceof String) add(out, (String) o); }
            }
        }
        for (Catalogue.Entry e : Catalogue.ALL) add(out, e.phrase);
        return out;
    }

    private static void add(Set<String> out, String s) {
        if (s != null && s.trim().split("\\s+").length >= 2 && s.length() < 140) out.add(s);
    }

    /**
     * Pinned phrases that a bug fix deliberately moves, with where they must now go. Anything else that changes is a regression.
     * BUG-35: a bare "dollar rate" used to fall to the matcher, which offered "international gold price"; it is the live rupee rate.
     */
    private static final Map<String, String> INTENDED = Map.of("dollar rate", "dollar to rupee");

    @Test
    public void everyPinnedPhraseKeepsItsOwnerAndItsWords() throws Exception {
        Set<String> phrases = harvest();
        List<String> problems = new ArrayList<>();
        int changed = 0;
        for (String p : phrases) {
            String c = Probe.prepare(p);
            String n = Understand.prepare(null, c, Probe::builtInHandles);
            String pure = Normaliser.normalise(c);
            String intended = INTENDED.get(c);
            if (intended != null) {
                if (!n.equals(intended)) problems.add("'" + p + "' should be rewritten to '" + intended + "' but became '" + n + "'");
                continue;
            }
            if (!Probe.firstMatch(n).equals(Probe.firstMatch(c))) problems.add("'" + p + "': owner " + Probe.firstMatch(c) + " -> " + Probe.firstMatch(n) + " via '" + n + "'");
            if (!n.equals(c)) {
                changed++;
                problems.add("'" + p + "' was rewritten to '" + n + "'");
            }
            if (!pure.equals(c)) System.out.println("PURE-REWRITE '" + c + "' -> '" + pure + "' (the guard keeps the original when a feature already takes it: " + Probe.firstMatch(c) + ")");
        }
        System.out.println("phrases checked through the normaliser: " + phrases.size());
        if (phrases.size() < 400) problems.add("expected 400+ pinned phrases, harvested " + phrases.size());
        if (!problems.isEmpty()) fail(problems.size() + " problems:\n" + String.join("\n", problems));
    }
}
