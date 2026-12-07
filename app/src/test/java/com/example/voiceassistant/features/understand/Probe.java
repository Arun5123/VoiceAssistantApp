package com.example.voiceassistant.features.understand;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.SpeechProcessor;
import com.example.voiceassistant.utils.TextMatcher;

import java.lang.reflect.Field;
import java.util.regex.Pattern;

/** Test helper: who answers a sentence through the real registry (and the router's own built-in keyword patterns). */
final class Probe {
    private Probe() {}

    static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    static String firstMatch(String command) {
        for (boolean early : new boolean[] {true, false}) {
            for (Feature f : FeatureRegistry.all()) {
                if (f.overridesBuiltIns() != early) continue;
                boolean m;
                try {
                    m = f.matches(command);
                } catch (RuntimeException e) {
                    m = false;
                }
                if (m) return f.getClass().getSimpleName();
            }
        }
        return "-";
    }

    /** The router's own private keyword pattern for a built-in, by field name. */
    static Pattern builtin(String field) {
        try {
            Field f = SpeechProcessor.class.getDeclaredField(field);
            f.setAccessible(true);
            return (Pattern) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Built-in kinds by catalogue phrase (the router's keyword fields). */
    static String builtinKind(String canonical) {
        switch (canonical) {
            case "Call Ravi": return "CALL";
            case "Send a message to Ravi saying I'll be late": return "MESSAGE";
            case "Set an alarm for 6 am": return "ALARM";
            case "Set a timer for 10 minutes": return "TIMER";
            case "Remind me to call Amma at 6": return "REMINDER";
            case "Turn on the flashlight": return "TORCH";
            default: return null;
        }
    }

    private static Object router;

    /** True when the router's own built-in commands take this sentence (the inverse of its private routesToWeb, called on an instance made without a constructor). */
    static boolean builtInHandles(String command) {
        try {
            if (router == null) {
                Field u = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
                u.setAccessible(true);
                Object unsafe = u.get(null);
                router = unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, SpeechProcessor.class);
            }
            java.lang.reflect.Method m = SpeechProcessor.class.getDeclaredMethod("routesToWeb", String.class);
            m.setAccessible(true);
            return !(Boolean) m.invoke(router, command);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** True when the sentence is answered by the right owner: a feature, or the router's built-in for that kind. */
    static boolean answeredBy(String sentence, String wantOwner, String builtinKind) {
        String got = firstMatch(sentence);
        if (!"-".equals(wantOwner)) return got.equals(wantOwner);
        if (!got.equals("-") || builtinKind == null) return false;
        if (TextMatcher.contains(sentence, builtin(builtinKind))) return true;
        // "text priya that i'll be late" is taken by the router's dictated-message path, not by a keyword.
        return builtinKind.equals("MESSAGE") && builtInHandles(sentence);
    }
}
