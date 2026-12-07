package com.example.voiceassistant.features.flight;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * One line of the flight recorder. Four kinds:
 * <ul>
 *   <li>{@code cmd}: one command: when, which handler claimed it and in which pass, latency to the first reply, outcomes,
 *       lock state, word count and a salted hash of the words (the words themselves only while the 24 h debug switch is on);</li>
 *   <li>{@code mark}: a later outcome for an earlier command ({@code ref} = that command's id), e.g. "wrong" or "dym_yes";</li>
 *   <li>{@code note}: the user's own one-line log ("log: it didn't hear me at market open") with the last 20 events;</li>
 *   <li>{@code crash}: an uncaught exception (class, scrubbed message, frames) with the last 20 events.</li>
 * </ul>
 * Stored as one tab-separated line: {@code kind<TAB>key=value<TAB>...}. Pure.
 */
public final class FlightRecord {
    public static final String CMD = "cmd", MARK = "mark", NOTE = "note", CRASH = "crash";

    // Passes: which part of the router claimed the command.
    public static final String GUARD = "guard", EARLY = "early", NORMAL = "normal", BUILTIN = "builtin", WEB = "web",
            ANSWER = "answer", FALLBACK = "fallback";

    // Outcomes. A command keeps every outcome it collected, the first one being the main one.
    public static final String OK = "ok", ERROR = "error", WEB_FALLBACK = "web", WEB_NONE = "web_none", OFFLINE = "offline",
            DYM_ASKED = "dym_asked", DYM_YES = "dym_yes", DYM_NO = "dym_no", REPEAT = "repeat", CORRECTION = "correction",
            WRONG = "wrong", ANNOYING = "annoying", UNLOCK = "unlock";

    public String kind;
    /** Unique id: the time in ms when it started (bumped by one on a clash). Marks point at it with {@link #ref}. */
    public long at;
    public long ref;
    public String handler = BUILTIN;
    public String pass = BUILTIN;
    /** Milliseconds from hearing the command to the first spoken reply; -1 when no reply was spoken. */
    public long latencyMs = -1;
    public final Set<String> outcomes = new LinkedHashSet<>();
    public boolean locked;
    public int words;
    public String hash;
    /** The scrubbed words; only while the debug-text switch is on, and dropped after 24 h. */
    public String text;
    /** "handler:outcome" pairs of the last events (notes and crashes). */
    public String context;
    /** Frames of a crash. */
    public String stack;

    public static FlightRecord command(long at, boolean locked, int words, String hash, String text) {
        FlightRecord r = new FlightRecord();
        r.kind = CMD;
        r.at = at;
        r.locked = locked;
        r.words = words;
        r.hash = hash;
        r.text = text;
        return r;
    }

    public static FlightRecord mark(long at, long ref, String outcome) {
        FlightRecord r = new FlightRecord();
        r.kind = MARK;
        r.at = at;
        r.ref = ref;
        r.outcomes.add(outcome);
        return r;
    }

    public static FlightRecord note(long at, String text, String context) {
        FlightRecord r = new FlightRecord();
        r.kind = NOTE;
        r.at = at;
        r.text = text;
        r.context = context;
        return r;
    }

    public static FlightRecord crash(long at, String error, String stack, String context) {
        FlightRecord r = new FlightRecord();
        r.kind = CRASH;
        r.at = at;
        r.text = error;
        r.stack = stack;
        r.context = context;
        return r;
    }

    public boolean isCommand() {
        return CMD.equals(kind);
    }

    /** The main outcome ("ok" when none was recorded). */
    public String outcome() {
        return outcomes.isEmpty() ? OK : outcomes.iterator().next();
    }

    /** Whether something went wrong with this command, as far as the recorder can tell. */
    public boolean problem() {
        for (String o : outcomes) {
            if (FlightRules.isProblem(o)) return true;
        }
        return false;
    }

    /** Adds an outcome; "ok" is never added next to a real one. */
    public void add(String outcome) {
        if (outcome == null || outcome.isEmpty() || OK.equals(outcome)) return;
        outcomes.add(outcome);
    }

    /** "handler:outcome", as the last-events context shows it. */
    public String brief() {
        switch (kind == null ? CMD : kind) {
            case NOTE:
                return "note";
            case CRASH:
                return "crash";
            case MARK:
                return "mark:" + outcome();
            default:
                return handler + ":" + String.join("+", outcomes.isEmpty() ? java.util.Collections.singleton(OK) : outcomes)
                        + (latencyMs >= 0 ? "/" + latencyMs + "ms" : "");
        }
    }

    // ------------------------------------------------------------------ line format

    public String encode() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("at", Long.toString(at));
        switch (kind) {
            case CMD:
                m.put("h", handler);
                m.put("p", pass);
                m.put("ms", Long.toString(latencyMs));
                m.put("o", String.join(",", outcomes.isEmpty() ? java.util.Collections.singleton(OK) : outcomes));
                m.put("lock", locked ? "1" : "0");
                m.put("len", Integer.toString(words));
                if (hash != null) m.put("hash", hash);
                if (text != null) m.put("txt", text);
                break;
            case MARK:
                m.put("ref", Long.toString(ref));
                m.put("o", outcome());
                break;
            default:
                if (text != null) m.put("txt", text);
                if (stack != null) m.put("stack", stack);
                if (context != null) m.put("ctx", context);
        }
        StringBuilder sb = new StringBuilder(kind);
        for (Map.Entry<String, String> e : m.entrySet()) {
            sb.append('\t').append(e.getKey()).append('=').append(escape(e.getValue()));
        }
        return sb.toString();
    }

    /** The record on a line, or null when the line is not one (a header, a torn write). */
    public static FlightRecord decode(String line) {
        if (line == null || line.isEmpty()) return null;
        String[] parts = line.split("\t");
        String kind = parts[0];
        if (!CMD.equals(kind) && !MARK.equals(kind) && !NOTE.equals(kind) && !CRASH.equals(kind)) return null;
        FlightRecord r = new FlightRecord();
        r.kind = kind;
        boolean hasAt = false;
        try {
            for (int i = 1; i < parts.length; i++) {
                int eq = parts[i].indexOf('=');
                if (eq <= 0) continue;
                String k = parts[i].substring(0, eq);
                String v = unescape(parts[i].substring(eq + 1));
                switch (k) {
                    case "at": r.at = Long.parseLong(v); hasAt = true; break;
                    case "ref": r.ref = Long.parseLong(v); break;
                    case "h": r.handler = v; break;
                    case "p": r.pass = v; break;
                    case "ms": r.latencyMs = Long.parseLong(v); break;
                    case "o":
                        for (String o : v.split(",")) r.add(o.trim());
                        break;
                    case "lock": r.locked = "1".equals(v); break;
                    case "len": r.words = Integer.parseInt(v); break;
                    case "hash": r.hash = v; break;
                    case "txt": r.text = v; break;
                    case "ctx": r.context = v; break;
                    case "stack": r.stack = v; break;
                    default: break;
                }
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return hasAt ? r : null;
    }

    static String escape(String v) {
        if (v == null) return "";
        return v.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "");
    }

    static String unescape(String v) {
        StringBuilder sb = new StringBuilder(v.length());
        for (int i = 0; i < v.length(); i++) {
            char ch = v.charAt(i);
            if (ch == '\\' && i + 1 < v.length()) {
                char n = v.charAt(++i);
                sb.append(n == 't' ? '\t' : n == 'n' ? '\n' : n);
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
