package com.example.voiceassistant.features.phone;

import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * The multi-turn parts of the phone tasks, with no Android calls so they're tested with a scripted
 * conversation: confirm before a change, pick one of several apps, ask how long the screen should stay on.
 * Handlers return false for replies that aren't answers, so a new command runs as a command.
 */
final class PhoneFlows {
    private PhoneFlows() {}

    /** Asks {@code question} when {@code needed}; runs {@code yes} on a yes, says "left it" on a no. */
    static void confirm(Conversation c, boolean needed, String question, Runnable yes) {
        if (!needed) {
            yes.run();
            return;
        }
        c.ask(question, reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, அப்படியே விட்டுவிட்டேன்.", "Okay, I've left it as it is."));
                return true;
            }
            if (c.isYes(reply)) {
                yes.run();
                return true;
            }
            return false;
        });
    }

    /**
     * "Uber or Ola?": the reply naming one of {@code names} (case-insensitive, any word of it) picks it;
     * "the first one"/"second" pick by position; no cancels.
     */
    static void pick(Conversation c, String question, List<String> names, Consumer<String> chosen) {
        c.ask(question, reply -> {
            String r = reply == null ? "" : reply.toLowerCase(Locale.ROOT);
            String found = match(r, names);
            if (found != null) {
                chosen.accept(found);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, never mind."));
                return true;
            }
            return false;
        });
    }

    /** The name in {@code names} the reply refers to, or null. */
    static String match(String reply, List<String> names) {
        String r = " " + reply.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim() + " ";
        for (String n : names) {
            String key = n.toLowerCase(Locale.ROOT);
            if (r.contains(" " + key + " ")) return n;
        }
        for (String n : names) {
            for (String w : n.toLowerCase(Locale.ROOT).split("\\s+")) {
                if (w.length() >= 3 && r.contains(" " + w + " ")) return n;
            }
        }
        String[][] ordinals = {{"first", "1st", "one"}, {"second", "2nd", "two"}, {"third", "3rd", "three"}};
        for (int i = 0; i < ordinals.length && i < names.size(); i++) {
            for (String o : ordinals[i]) {
                if (r.contains(" " + o + " ")) return names.get(i);
            }
        }
        if (r.contains(" last ") && !names.isEmpty()) return names.get(names.size() - 1);
        return null;
    }

    /** "How long should the screen stay on?" -> seconds (clamped to 15 s .. 30 min). */
    static void askTimeout(Conversation c, IntConsumer seconds) {
        c.ask(c.t("திரை எவ்வளவு நேரம் எரிய வேண்டும்? 30 விநாடிகள், 1, 2, 5 அல்லது 10 நிமிடம்?",
                "How long should the screen stay on? 30 seconds, or 1, 2, 5 or 10 minutes?"), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, மாற்றவில்லை.", "Okay, I haven't changed it."));
                return true;
            }
            int s = PhoneCommand.seconds(reply);
            if (s <= 0) {
                // A bare number answer ("five") means minutes.
                s = PhoneCommand.seconds(reply + " minutes");
            }
            if (s <= 0) return false;
            seconds.accept(PhoneText.clampTimeout(s));
            return true;
        });
    }
}
