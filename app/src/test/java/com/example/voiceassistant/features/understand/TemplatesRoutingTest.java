package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Every canonical command the matcher can offer really reaches the owner of the help-catalogue phrase it stands for, and nothing risky is marked read-only. */
public class TemplatesRoutingTest {
    private static final Pattern RISKY_WORDS = Pattern.compile(
            "\\b(?:send|call|dial|pay|delete|remove|turn on|turn off|set|save|add|remind|log|start|enable|learn|block|silence|decline|speak|show big|be more|focus|free up|play|navigate|take me|tell the|split|bought|spent|plan my bills|best)\\b");
    private static final Pattern SAFE_EXCEPTIONS = Pattern.compile("^(?:remove gst from|split|plan my bills|best interest|start a pomodoro|when did i last call|what did \\{name\\} say on the call|did i pay|add \\{pct\\} percent gst|what did i pay|how do i send money)");

    @Test
    public void canonicalCommandsReachTheirOwners() {
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (Template t : Templates.ALL) {
            // Some patterns only make sense with the right kind of word ("electricity bill", "HTTP 502", "okhttp"): try a few samples.
            String command = null;
            String got = "-";
            String want = t.ref == null ? null : MeasureTest.ownerOf(t.ref);
            for (String thing : new String[] {"rice", "electricity", "okhttp"}) {
                for (String num : new String[] {"10", "502"}) {
                    java.util.Map<String, String> sample = Template.samples();
                    sample.put("thing", thing);
                    sample.put("num", num);
                    String candidate = t.fill(sample);
                    if (candidate == null) continue;
                    String owner = Probe.firstMatch(Understand.asRouted(candidate));
                    if (command == null || owner.equals(want)) {
                        command = candidate;
                        got = owner;
                    }
                }
            }
            if (command == null) {
                problems.add("cannot fill '" + t.canonical + "'");
                continue;
            }
            checked++;
            if (t.builtin) {
                if (!got.equals("-")) problems.add("built-in '" + command + "' is taken by " + got);
                continue;
            }
            if (t.ref != null) {
                if (!got.equals(want)) problems.add("'" + command + "' (stands for '" + t.ref + "') reaches " + got + " but the catalogue phrase reaches " + want);
            } else if (got.equals("-")) {
                System.out.println("NOTE no feature takes '" + command + "' yet: it is never offered until one does");
            }
        }
        System.out.println("templates: " + Templates.ALL.size() + ", canonical commands checked: " + checked);
        if (!problems.isEmpty()) fail(problems.size() + " problems:\n" + String.join("\n", problems));
    }

    @Test
    public void nothingThatActsIsReadOnly() {
        List<String> problems = new ArrayList<>();
        for (Template t : Templates.ALL) {
            if (!t.safe) continue;
            String c = t.canonical.toLowerCase();
            if (RISKY_WORDS.matcher(c).find() && !SAFE_EXCEPTIONS.matcher(c).find()) problems.add("marked read-only but reads like an action: " + t.canonical);
        }
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }

    @Test
    public void actingTemplatesAreNeverRunDirectly() {
        List<String> problems = new ArrayList<>();
        for (Template t : Templates.ALL) {
            if (t.safe) continue;
            for (Template.Variant v : t.variants) {
                String phrase = v.text;
                for (java.util.Map.Entry<String, String> e : Template.samples().entrySet()) phrase = phrase.replace("{" + e.getKey() + "}", e.getValue());
                phrase = Understand.asRouted(phrase);
                Understand.Decision d = Understand.decide(phrase);
                if (d.kind == Understand.Kind.RUN) problems.add("'" + phrase + "' would RUN " + d.command);
            }
        }
        if (!problems.isEmpty()) fail(problems.size() + " would run without asking:\n" + String.join("\n", problems));
    }

    @Test
    public void thereAreEnoughTemplates() {
        assertTrue(Templates.ALL.size() >= 100);
    }
}
