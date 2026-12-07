package com.example.voiceassistant.features;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.assist.CalendarFlow;
import com.example.voiceassistant.assist.SmallTalk;
import com.example.voiceassistant.features.guard.SafetySet;
import com.example.voiceassistant.utils.CallTarget;
import com.example.voiceassistant.utils.Secrets;
import com.example.voiceassistant.utils.SpeechProcessor;
import com.example.voiceassistant.utils.Tanglish;
import com.example.voiceassistant.utils.TextMatcher;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Test helper for the routing gate: who answers a sentence said out of the blue (nothing pending, phone unlocked, no saved
 * shortcuts, no follow-up frame), in the order SpeechProcessor.processCommand / route() use. It calls the real code for every
 * decision (registry features, Understand.prepare, CallTarget.rewrite, SmallTalk, SafetySet, CalendarFlow) and reads the
 * router's own private keyword patterns and static helpers by reflection, so the built-in steps cannot drift from the app's.
 * Only the ORDER of the steps is copied from route(); when route() is reordered, update {@link #owner}.
 *
 * Owners: a {@link Feature#id()}; "secret" (BUG-33 refusal); "guard:CRISIS" / "guard:SCAM" / "guard:EMERGENCY_NUMBER" /
 * "guard:REPORT" (the safety band before everything, Batch 12); "builtin:&lt;kind&gt;" (the router's own commands: call,
 * message, alarm, timer, reminder, notes, notifications, torch, wifi, bluetooth, data, volume, battery, time, date, email,
 * website, openapp, help, greeting, smalltalk, joke, voice, stop, thanks, ...); "web" (web answer / search).
 */
public final class RouteProbe {
    private RouteProbe() {}

    private static final Map<String, Pattern> PATTERNS = new HashMap<>();

    static {
        // No pop-up is open in a test (CardWindow needs the main looper): "close it" is not the pop-up's.
        try {
            Field f = com.example.voiceassistant.features.cards.CardsFeature.class.getDeclaredField("showingForTest");
            f.setAccessible(true);
            f.set(null, Boolean.FALSE);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Pattern p(String field) {
        return PATTERNS.computeIfAbsent(field, k -> {
            try {
                Field f = SpeechProcessor.class.getDeclaredField(k);
                f.setAccessible(true);
                return (Pattern) f.get(null);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("SpeechProcessor." + k + " is gone: update RouteProbe", e);
            }
        });
    }

    private static boolean has(String c, String field) {
        return TextMatcher.contains(c, p(field));
    }

    private static Object call(String method, Class<?>[] types, Object... args) {
        try {
            Method m = SpeechProcessor.class.getDeclaredMethod(method, types);
            m.setAccessible(true);
            return m.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("SpeechProcessor." + method + " is gone or no longer static: update RouteProbe", e);
        }
    }

    private static boolean isQuestion(String c) {
        return (Boolean) call("isQuestion", new Class<?>[] {String.class}, c);
    }

    private static boolean isCallRequest(String c) {
        return (Boolean) call("isCallRequest", new Class<?>[] {String.class}, c);
    }

    private static int targetWords(String c, String keyword, String fillers) {
        try {
            Field f = SpeechProcessor.class.getDeclaredField(fillers);
            f.setAccessible(true);
            String t = (String) call("extractTarget", new Class<?>[] {String.class, Pattern.class, String[].class}, c, p(keyword), f.get(null));
            return TextMatcher.wordCount(t);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean isTranslationRequest(String c) {
        return (Boolean) call("isTranslationRequest", new Class<?>[] {String.class}, c);
    }

    private static boolean dictated(String c) {
        return (Boolean) call("isDictatedMessage", new Class<?>[] {String.class}, c);
    }

    private static boolean checksTexts(String c) {
        return (Boolean) call("checksTexts", new Class<?>[] {String.class}, c);
    }

    private static boolean resetSpeed(String c) {
        return (Boolean) call("isResetSpeed", new Class<?>[] {String.class}, c);
    }

    /** Copy of SpeechProcessor.isSpecificCommand (instance method there, but it only reads statics). */
    private static boolean isSpecificCommand(String c) {
        boolean question = isQuestion(c);
        boolean chatSend = has(c, "SEND") && has(c, "CHAT_APPS");
        return has(c, "LANG_TAMIL") || has(c, "LANG_ENGLISH") || has(c, "SLOWER") || has(c, "FASTER") || has(c, "HIGHER")
                || has(c, "LOWER") || has(c, "RESET_VOICE") || has(c, "CHANGE_VOICE") || has(c, "RESET_SPEED")
                || FeatureRegistry.matchesAny(c)
                || (has(c, "NOTIFICATIONS") && !has(c, "SEND"))
                || has(c, "NOTE_CLEAR") || has(c, "NOTE_READ") || has(c, "NOTE_ADD")
                || has(c, "REMINDER") || has(c, "TIMER") || has(c, "ALARM")
                || (!question && (has(c, "MESSAGE") || chatSend) && !has(c, "EMAIL"))
                || (!question && isCallRequest(c))
                || CalendarFlow.matches(c)
                || (has(c, "TORCH") && (has(c, "ON") || has(c, "OFF")))
                || has(c, "VOLUME_UP") || has(c, "VOLUME_DOWN") || has(c, "MUTE")
                || has(c, "EMAIL")
                || (!question && has(c, "OPEN") && targetWords(c, "OPEN", "APP_FILLERS") <= 4);
    }

    /** Copy of SpeechProcessor.routesToWeb (same reason). */
    public static boolean routesToWeb(String c) {
        int words = TextMatcher.wordCount(c);
        if (isSpecificCommand(c)) return false;
        if (SmallTalk.isSmallTalk(c) || (words <= 6 && has(c, "JOKE"))) return false;
        return !(has(c, "REPEAT_THAT") || (words <= 4 && has(c, "GOOD_NIGHT"))
                || (words <= 3 && has(c, "STOP")) || (words <= 4 && has(c, "THANKS"))
                || p("DONE").matcher(c).matches() || p("ACKNOWLEDGE").matcher(c).matches() || QueryRewriter.isOnlyFiller(c)
                || has(c, "WIFI") || has(c, "BLUETOOTH") || has(c, "MOBILE_DATA")
                || has(c, "BATTERY") || has(c, "TIME") || has(c, "DATE")
                || (has(c, "HELP") && words <= 6) || (has(c, "GREETING") && words <= 3)
                || (words <= 3 && has(c, "HEAR_ME")));
    }

    private static String feature(String c, boolean early) {
        for (Feature f : FeatureRegistry.all()) {
            if (f.overridesBuiltIns() != early) continue;
            boolean m;
            try {
                m = f.matches(c);
            } catch (RuntimeException e) {
                m = false;
            }
            if (m) return f.id();
        }
        return null;
    }

    /** The words route() matches on: normalised, fillers cleaned (what the old Probe/Batch9 helpers call prepare). */
    public static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    private static String safety(String spoken) {
        String e = spoken.toLowerCase(java.util.Locale.ROOT).replace('’', '\'').replaceAll("[.!?,]+$", "").trim();
        try {
            Field f = com.example.voiceassistant.features.guard.SafetyRouter.class.getDeclaredField("WHAT_LEFT");
            f.setAccessible(true);
            if (((Pattern) f.get(null)).matcher(e).find()) return "guard:REPORT";
        } catch (ReflectiveOperationException ignored) {
            // no report phrase table: nothing to check
        }
        SafetySet.Kind kind = SafetySet.classify(e, spoken);
        if (kind == null) return null;
        switch (kind) {
            case CRISIS:
            case CRISIS_CHECK_IN:
                return "guard:CRISIS";
            case SCAM:
                return "guard:SCAM";
            case EMERGENCY_NUMBER:
                return "guard:EMERGENCY_NUMBER";
            case SOS:
                for (Feature f : FeatureRegistry.all()) if ("safety_sos".equals(f.id()) && f.matches(e)) return f.id();
                return null;
            default:
                return null;
        }
    }

    /** The words the registry features are asked about for {@code spoken} (after the router's cleaning and rewrites). */
    public static String routed(String spoken) {
        String raw = spoken.trim();
        if (Tanglish.looksTanglish(raw)) raw = Tanglish.toEnglish(raw);
        String c = prepare(raw);
        String n = com.example.voiceassistant.features.understand.Understand.prepare(null, c, x -> !routesToWeb(x));
        if (n != null) c = n;
        return CallTarget.rewrite(c);
    }

    /** Every registry feature whose matches() is true for the routed words, in registry order. */
    public static java.util.List<String> claimants(String spoken) {
        String c = routed(spoken);
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Feature f : FeatureRegistry.all()) {
            try {
                if (f.matches(c)) out.add(f.id());
            } catch (RuntimeException e) {
                // a broken matcher claims nothing, as in dispatch()
            }
        }
        return out;
    }

    /** Who answers {@code spoken} (English words as heard; Tanglish is converted first, as the router does). */
    public static String owner(String spoken) {
        String raw = spoken.trim();
        if (Secrets.isSecret(raw)) return "secret";
        String s = safety(raw);
        if (s != null) return s;
        if (Tanglish.looksTanglish(raw)) raw = Tanglish.toEnglish(raw);
        return route(raw);
    }

    private static String route(String original) {
        String s = safety(original);
        if (s != null) return s;
        String normalized = TextMatcher.normalize(original.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        if (QueryRewriter.isOnlyFiller(normalized)) return "builtin:filler";
        String c = QueryRewriter.clean(normalized);
        // Batch 12 C4: a capability question keeps its "can you" (SpeechProcessor.route does the same)
        if (com.example.voiceassistant.features.datareview.Capabilities.asked(normalized) != null) c = normalized;
        String prepared = com.example.voiceassistant.features.understand.Understand.prepare(null, c, x -> !routesToWeb(x));
        if (prepared != null && !prepared.equals(c)) { c = prepared; normalized = prepared; }
        String callForm = CallTarget.rewrite(c);
        if (!callForm.equals(c)) { c = callForm; normalized = callForm; }

        int words = TextMatcher.wordCount(c);
        if (isTranslationRequest(c)) {
            String f = feature(c, true);
            if (f != null) return f;
        }
        // Batch 12 (C2 tamil): "install Tamil voice" opens the voice-data screen
        if (com.example.voiceassistant.features.understand.TamilVoiceCheck.isInstallCommand(c)) return "builtin:tamilvoice";
        // Batch 12 C5 (decision 22): "say that again slowly" repeats the last reply once, slower (before small talk and voice)
        if (com.example.voiceassistant.utils.ReplyPost.isSlowRepeat(c) || com.example.voiceassistant.utils.ReplyPost.isSlowRepeat(original)) return "builtin:repeat";
        // handleSmallTalk
        if (SmallTalk.isSmallTalk(c)) return "builtin:smalltalk";
        if (words <= 6 && has(c, "JOKE")) return "builtin:joke";
        // R2: a survival phrase ("are you listening") is answered by the survival feature, not the hear-me small talk.
        if (words <= 3 && has(c, "HEAR_ME")
                && com.example.voiceassistant.features.survival.SurvivalCommand.parse(c) == null) return "builtin:hearme";
        if (words <= 4 && has(c, "GOOD_NIGHT")) return "builtin:goodnight";
        // handleLanguageAndVoice
        if (has(c, "LANG_TAMIL") || has(c, "LANG_ENGLISH") || resetSpeed(c) || has(c, "SLOWER") || has(c, "FASTER")
                || has(c, "HIGHER") || has(c, "LOWER") || has(c, "RESET_VOICE") || has(c, "CHANGE_VOICE")) return "builtin:voice";
        if (has(c, "REPEAT_THAT") && words <= 5) return "builtin:repeat";
        String early = feature(c, true);
        if (early != null) return early;
        if (dictated(c)) return "builtin:message";
        if ((has(c, "NOTIFICATIONS") || checksTexts(c)) && !has(c, "SEND")) return "builtin:notifications";
        if (has(c, "BACKUP")) return "builtin:backup";
        if (has(c, "NOTE_CLEAR") || has(c, "NOTE_READ") || has(c, "NOTE_ADD")) return "builtin:notes";
        if (has(c, "REMINDER")) return "builtin:reminder";
        if (has(c, "TIMER")) return "builtin:timer";
        // asksTimeLeft only while a timer runs: never in a test.
        if (has(c, "ALARM")) return "builtin:alarm";
        boolean question = isQuestion(c);
        boolean chatSend = has(c, "SEND") && has(c, "CHAT_APPS");
        if (!question && (has(c, "MESSAGE") || chatSend) && !has(c, "EMAIL")) return "builtin:message";
        if (!question && isCallRequest(c)) return "builtin:call";
        if (CalendarFlow.matches(c) && !has(c, "REMINDER")) return "builtin:calendar";
        if (has(c, "TORCH") && (has(c, "OFF") || has(c, "ON"))) return "builtin:torch";
        if (words <= 3 && has(c, "STOP")) return "builtin:stop";
        if (p("DONE").matcher(c).matches() || p("DONE").matcher(normalized).matches()) return "builtin:stop";
        if (p("ACKNOWLEDGE").matcher(c).matches() || p("ACKNOWLEDGE").matcher(normalized).matches()) return "builtin:ack";
        if (words <= 4 && has(c, "THANKS")) return "builtin:thanks";
        if (has(c, "WIFI")) return "builtin:wifi";
        if (has(c, "BLUETOOTH")) return "builtin:bluetooth";
        if (has(c, "MOBILE_DATA")) return "builtin:data";
        if (has(c, "VOLUME_UP") || has(c, "VOLUME_DOWN") || has(c, "MUTE")) return "builtin:volume";
        if (has(c, "BATTERY")) return "builtin:battery";
        if (has(c, "TIME") || c.matches("^(?:the )?time(?: now)?$")) return "builtin:time";
        if (has(c, "DATE") || c.matches("^(?:the |today's |todays )?date$")) return "builtin:date";
        if (has(c, "EMAIL")) return "builtin:email";
        java.util.regex.Matcher domain = p("DOMAIN").matcher(c);
        if (!question && domain.find() && (has(c, "WEBSITE") || has(c, "OPEN") || words <= 2)) return "builtin:website";
        String normal = feature(c, false);
        if (normal != null) return normal;
        if (!question && has(c, "OPEN") && targetWords(c, "OPEN", "APP_FILLERS") <= 4) return "builtin:openapp";
        if (has(c, "HELP") && words <= 6) return "builtin:help";
        if (has(c, "GREETING") && words <= 3) return "builtin:greeting";
        return "web";
    }
}
