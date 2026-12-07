package com.example.voiceassistant.features.flight;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * What the flight recorder says back: "what went wrong today", the weekly summary (used, unused, failing most) and the usage
 * counts the help screen may rank by. Usage never hides or retires anything: the protected safety set is always listed as kept.
 * Pure.
 */
public final class FlightStats {
    private FlightStats() {}

    /** Handlers that are not features (the router itself, the web, a question being answered). */
    private static final Set<String> NOT_FEATURES = new TreeSet<>(java.util.Arrays.asList(
            FlightRecord.BUILTIN, FlightRecord.WEB, FlightRecord.ANSWER, FlightRecord.FALLBACK, "safety", "secret", "heard_check",
            "dym", "flight"));

    /** Commands with every later mark folded in, oldest first. */
    public static List<FlightRecord> commands(List<FlightRecord> all) {
        Map<Long, FlightRecord> byId = new LinkedHashMap<>();
        List<FlightRecord> marks = new ArrayList<>();
        for (FlightRecord r : all) {
            if (r.isCommand()) byId.put(r.at, r);
            else if (FlightRecord.MARK.equals(r.kind)) marks.add(r);
        }
        for (FlightRecord m : marks) {
            FlightRecord c = byId.get(m.ref);
            if (c != null) c.add(m.outcome());
        }
        return new ArrayList<>(byId.values());
    }

    public static List<FlightRecord> since(List<FlightRecord> records, long from, long to) {
        List<FlightRecord> out = new ArrayList<>();
        for (FlightRecord r : records) if (r.at >= from && r.at <= to) out.add(r);
        return out;
    }

    public static List<FlightRecord> ofKind(List<FlightRecord> all, String kind, long from, long to) {
        List<FlightRecord> out = new ArrayList<>();
        for (FlightRecord r : all) if (kind.equals(r.kind) && r.at >= from && r.at <= to) out.add(r);
        return out;
    }

    /** How often each feature handled a command since {@code from}. For ranking the help screen only. */
    public static Map<String, Integer> usage(List<FlightRecord> all, long from, long to) {
        Map<String, Integer> counts = new HashMap<>();
        for (FlightRecord r : since(commands(all), from, to)) {
            if (NOT_FEATURES.contains(r.handler)) continue;
            counts.merge(r.handler, 1, Integer::sum);
        }
        return counts;
    }

    // ------------------------------------------------------------------ today

    /** The spoken answer to "what went wrong today". {@code all} = every record; the day is [{@code dayStart}, {@code now}]. */
    public static String today(List<FlightRecord> all, long dayStart, long now, ZoneId zone, boolean tamil) {
        List<FlightRecord> cmds = since(commands(all), dayStart, now);
        List<FlightRecord> notes = ofKind(all, FlightRecord.NOTE, dayStart, now);
        List<FlightRecord> crashes = ofKind(all, FlightRecord.CRASH, dayStart, now);
        int errors = 0, unanswered = 0, misheard = 0, flagged = 0, web = 0;
        FlightRecord latest = null;
        for (FlightRecord r : cmds) {
            if (r.outcomes.contains(FlightRecord.ERROR)) errors++;
            if (r.outcomes.contains(FlightRecord.WEB_NONE)) unanswered++;
            if (r.outcomes.contains(FlightRecord.REPEAT) || r.outcomes.contains(FlightRecord.CORRECTION)
                    || r.outcomes.contains(FlightRecord.DYM_NO)) misheard++;
            if (r.outcomes.contains(FlightRecord.WRONG) || r.outcomes.contains(FlightRecord.ANNOYING)) flagged++;
            if (FlightRecord.WEB.equals(r.pass)) web++;
            if (r.problem()) latest = r;
        }
        if (cmds.isEmpty() && notes.isEmpty() && crashes.isEmpty()) {
            return tamil ? "இன்று இதுவரை எதுவும் பதிவாகவில்லை." : "Nothing recorded today yet.";
        }
        int problems = errors + unanswered + misheard + flagged + crashes.size();
        StringBuilder sb = new StringBuilder();
        if (tamil) {
            sb.append("இன்று ").append(cmds.size()).append(" கட்டளைகள்");
            if (problems == 0) sb.append(", எதுவும் தவறாகப் போகவில்லை.");
            else {
                sb.append(". ");
                List<String> parts = new ArrayList<>();
                if (errors > 0) parts.add(errors + " பிழை");
                if (crashes.size() > 0) parts.add(crashes.size() + " செயலிழப்பு");
                if (misheard > 0) parts.add(misheard + " முறை சரியாகக் கேட்கவில்லை");
                if (unanswered > 0) parts.add(unanswered + " பதில் கிடைக்கவில்லை");
                if (flagged > 0) parts.add(flagged + " நீங்கள் குறித்தவை");
                sb.append(String.join(", ", parts)).append('.');
            }
            if (web > 0) sb.append(" ").append(web).append(" இணையத் தேடலுக்குப் போனது.");
            if (latest != null) sb.append(" கடைசி சிக்கல் ").append(clock(latest.at, zone)).append(" மணிக்கு, ")
                    .append(name(latest.handler)).append(": ").append(outcomeWords(latest, true)).append('.');
            if (!notes.isEmpty()) sb.append(" உங்கள் குறிப்பு: ").append(notes.get(notes.size() - 1).text).append('.');
        } else {
            sb.append(cmds.size()).append(cmds.size() == 1 ? " command today" : " commands today");
            if (problems == 0) sb.append(", and nothing went wrong.");
            else {
                sb.append(". ");
                List<String> parts = new ArrayList<>();
                if (errors > 0) parts.add(plural(errors, "error", "errors"));
                if (crashes.size() > 0) parts.add(plural(crashes.size(), "crash", "crashes"));
                if (misheard > 0) parts.add(misheard + (misheard == 1 ? " time I misheard you" : " times I misheard you"));
                if (unanswered > 0) parts.add(plural(unanswered, "question I couldn't answer", "questions I couldn't answer"));
                if (flagged > 0) parts.add(plural(flagged, "reply you flagged", "replies you flagged"));
                sb.append(capital(String.join(", ", parts))).append('.');
            }
            if (web > 0) sb.append(" ").append(plural(web, "went", "went")).append(" to a web search.");
            if (latest != null) sb.append(" The last problem was at ").append(clock(latest.at, zone)).append(", ")
                    .append(name(latest.handler)).append(": ").append(outcomeWords(latest, false)).append('.');
            if (!notes.isEmpty()) sb.append(" Your note: ").append(notes.get(notes.size() - 1).text).append('.');
        }
        return sb.toString().replaceAll("\\.\\.", ".").trim();
    }

    // ------------------------------------------------------------------ week

    /**
     * The weekly summary: how many commands, the most used features, how many features went unused (the safety set is
     * always kept, whatever its use), and the ones failing most.
     */
    public static String week(List<FlightRecord> all, long from, long to, Collection<String> featureIds,
                              Collection<String> protectedIds, boolean tamil) {
        List<FlightRecord> cmds = since(commands(all), from, to);
        if (cmds.isEmpty()) {
            return tamil ? "இந்த வாரம் எதுவும் பதிவாகவில்லை." : "Nothing recorded this week yet.";
        }
        Map<String, Integer> used = usage(all, from, to);
        Map<String, Integer> failing = new HashMap<>();
        int web = 0;
        for (FlightRecord r : cmds) {
            if (FlightRecord.WEB.equals(r.pass)) web++;
            if (r.problem()) failing.merge(r.handler, 1, Integer::sum);
        }
        List<String> top = topKeys(used, 3);
        List<String> worst = topKeys(failing, 3);
        List<String> unused = new ArrayList<>();
        for (String id : featureIds) {
            if (!used.containsKey(id) && (protectedIds == null || !protectedIds.contains(id))) unused.add(id);
        }
        StringBuilder sb = new StringBuilder();
        if (tamil) {
            sb.append("இந்த வாரம் ").append(cmds.size()).append(" கட்டளைகள்.");
            if (!top.isEmpty()) sb.append(" அதிகம் பயன்படுத்தியது: ").append(names(top, used)).append('.');
            if (web > 0) sb.append(" இணையத் தேடல்: ").append(web).append('.');
            if (!worst.isEmpty()) sb.append(" அதிகம் தவறியது: ").append(names(worst, failing)).append('.');
            else sb.append(" எதுவும் அடிக்கடி தவறவில்லை.");
            sb.append(" ").append(unused.size()).append(" அம்சங்கள் பயன்படுத்தப்படவில்லை");
            if (!unused.isEmpty()) sb.append(", உதாரணமாக ").append(namesOnly(unused.subList(0, Math.min(3, unused.size()))));
            sb.append(". பாதுகாப்பு அம்சங்கள் எப்போதும் இருக்கும்.");
        } else {
            sb.append(cmds.size()).append(cmds.size() == 1 ? " command this week." : " commands this week.");
            if (!top.isEmpty()) sb.append(" Most used: ").append(names(top, used)).append('.');
            if (web > 0) sb.append(" Web searches: ").append(web).append('.');
            if (!worst.isEmpty()) sb.append(" Failing most: ").append(names(worst, failing)).append('.');
            else sb.append(" Nothing failed more than once in a while.");
            sb.append(" ").append(unused.size()).append(unused.size() == 1 ? " feature went unused" : " features went unused");
            if (!unused.isEmpty()) sb.append(", for example ").append(namesOnly(unused.subList(0, Math.min(3, unused.size()))));
            sb.append(". The safety features always stay on, used or not.");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ helpers

    static List<String> topKeys(Map<String, Integer> counts, int n) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> b.getValue() != a.getValue().intValue() ? b.getValue() - a.getValue() : a.getKey().compareTo(b.getKey()));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < list.size() && i < n; i++) out.add(list.get(i).getKey());
        return out;
    }

    private static String names(List<String> keys, Map<String, Integer> counts) {
        List<String> parts = new ArrayList<>();
        for (String k : keys) parts.add(name(k) + " (" + counts.get(k) + ")");
        return String.join(", ", parts);
    }

    private static String namesOnly(List<String> keys) {
        List<String> parts = new ArrayList<>();
        for (String k : keys) parts.add(name(k));
        return String.join(", ", parts);
    }

    /** A handler id as it may be spoken: "safety_sos" -> "safety sos", "builtin" -> "built-in commands". */
    static String name(String handler) {
        if (handler == null) return "?";
        switch (handler) {
            case FlightRecord.BUILTIN: return "built-in commands";
            case FlightRecord.WEB: return "web answers";
            case FlightRecord.ANSWER: return "follow-up answers";
            case "heard_check": return "did-you-say check";
            case "dym": return "did-you-mean guess";
            default: return handler.replace('_', ' ');
        }
    }

    static String outcomeWords(FlightRecord r, boolean tamil) {
        List<String> parts = new ArrayList<>();
        for (String o : r.outcomes) {
            if (!FlightRules.isProblem(o)) continue;
            switch (o) {
                case FlightRecord.ERROR: parts.add(tamil ? "பிழை" : "an error"); break;
                case FlightRecord.WEB_NONE: parts.add(tamil ? "பதில் கிடைக்கவில்லை" : "no answer found"); break;
                case FlightRecord.DYM_NO: parts.add(tamil ? "தவறான ஊகம்" : "a wrong guess"); break;
                case FlightRecord.REPEAT: parts.add(tamil ? "மீண்டும் சொல்ல வேண்டியிருந்தது" : "you had to say it again"); break;
                case FlightRecord.CORRECTION: parts.add(tamil ? "நீங்கள் திருத்தினீர்கள்" : "you corrected me"); break;
                case FlightRecord.WRONG: parts.add(tamil ? "தவறு என்று குறித்தீர்கள்" : "you said it was wrong"); break;
                case FlightRecord.ANNOYING: parts.add(tamil ? "எரிச்சல் என்று குறித்தீர்கள்" : "you found it annoying"); break;
                default: break;
            }
        }
        return String.join(tamil ? ", " : " and ", parts);
    }

    static String clock(long at, ZoneId zone) {
        return DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).format(Instant.ofEpochMilli(at).atZone(zone));
    }

    private static String plural(int n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
