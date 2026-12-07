package com.example.voiceassistant.features.comms;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.TamilTransliterator;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Batch 13 / A11: one contact, or one question — never a guess. Two contacts called Ravi are a normal address book,
 * and calling or paying the wrong one cannot be undone, so a duplicate name (or two names that start the same way)
 * asks "Which Ravi?" once with a hint, and only the answer acts.
 *
 * <p>Pure ranking and wording, apart from {@link #lookupAsync} which reads the address book off the main thread.
 * The caller supplies the matches (already alias-resolved) and, when the user answered this name before, the number
 * they chose.
 */
public final class ContactPicker {
    private ContactPicker() {}

    /** One match, or the options to ask about (at most three). */
    public static final class Decision {
        public final Contact one;
        public final List<Contact> options;

        Decision(Contact one, List<Contact> options) {
            this.one = one;
            this.options = options;
        }

        public boolean asks() {
            return one == null && options.size() > 1;
        }
    }

    private static final int MAX_OPTIONS = 3;

    /**
     * The contact to act on, or the couple/trio to ask about. A unique exact full name never asks; a remembered
     * answer for this spoken name (the user already chose) is used without asking again.
     */
    public static Decision decide(String spoken, List<Contact> matches, String rememberedNumber) {
        if (matches == null || matches.isEmpty()) return new Decision(null, new ArrayList<>());
        if (rememberedNumber != null) {
            String wanted = PhoneDigits.key(rememberedNumber);
            for (Contact c : matches) {
                if (PhoneDigits.key(c.getPhoneNumber()).equals(wanted)) return new Decision(c, new ArrayList<>());
            }
        }
        String spokenKey = key(spoken);
        if (spokenKey.isEmpty()) return new Decision(matches.get(0), new ArrayList<>());

        // A unique exact full-name match ("Ravi Kumar") is never questioned, even if other Ravis exist.
        List<Contact> exact = new ArrayList<>();
        for (Contact c : matches) if (key(c.getName()).equals(spokenKey)) exact.add(c);
        if (exact.size() == 1) return new Decision(exact.get(0), new ArrayList<>());

        // Duplicate names (two "Ravi"), or a first name that several saved names start with ("Ravi Kumar", "Ravi S").
        List<Contact> candidates = new ArrayList<>();
        if (exact.size() >= 2) {
            candidates.addAll(exact);
        } else if (spokenKey.indexOf(' ') < 0) {
            for (Contact c : matches) {
                if (firstToken(key(c.getName())).equals(spokenKey)) candidates.add(c);
            }
        }
        if (candidates.size() >= 2) return new Decision(null, ordered(candidates, rememberedNumber));
        return new Decision(matches.get(0), new ArrayList<>());
    }

    public static Decision decide(String spoken, List<Contact> matches) {
        return decide(spoken, matches, null);
    }

    /** "Ravi Kumar (3 2 1 0)": the name plus its last four digits, so two Ravis can be told apart out loud. */
    public static String hint(Contact contact) {
        return contact.getName() + " (" + PhoneDigits.ending(contact.getPhoneNumber()) + ")";
    }

    /** "Which Ravi? Ravi Kumar (3 2 1 0) or Ravi S (9 8 7 6)?" */
    public static String question(String spoken, List<Contact> options, boolean tamil) {
        String label = ContactHelper.cleanContactName(spoken);
        StringBuilder out = new StringBuilder(tamil ? "எந்த " + label + "? " : "Which " + label + "? ");
        for (int i = 0; i < options.size(); i++) {
            if (i > 0) out.append(i == options.size() - 1 ? (tamil ? " அல்லது " : " or ") : ", ");
            out.append(hint(options.get(i)));
        }
        return out.append("?").toString();
    }

    private static final Pattern LAST_OPTION = TextMatcher.keywords("last", "last one", "the last", "கடைசி");
    private static final String[][] ORDINALS = {{"first", "1st", "முதல்", "முதலாவது"},
            {"second", "2nd", "இரண்டாவது", "ரெண்டாவது"}, {"third", "3rd", "மூன்றாவது", "மூணாவது"}};
    private static final Pattern BARE_NUMBER = Pattern.compile(
            "^(?:the )?(?:number |option )?(one|1|two|2|three|3|ஒன்று|இரண்டு|ரெண்டு|மூன்று)(?: please)?$");

    /** Which offered contact the answer names: "the second one", "Ravi Kumar", "the one ending 3210"; null if unclear. */
    public static Contact pick(String reply, List<Contact> options) {
        if (reply == null || options == null || options.isEmpty()) return null;
        String r = TextMatcher.normalize(reply);
        for (int i = 0; i < options.size() && i < ORDINALS.length; i++) {
            if (TextMatcher.contains(r, TextMatcher.keywords(ORDINALS[i]))) return options.get(i);
        }
        if (TextMatcher.contains(r, LAST_OPTION)) return options.get(options.size() - 1);
        Matcher n = BARE_NUMBER.matcher(r);
        if (n.matches()) {
            String w = n.group(1);
            int i = w.equals("one") || w.equals("1") || w.equals("ஒன்று") ? 0
                    : w.equals("two") || w.equals("2") || w.equals("இரண்டு") || w.equals("ரெண்டு") ? 1 : 2;
            return i < options.size() ? options.get(i) : null;
        }
        String key = key(reply);
        for (Contact c : options) {
            String nameKey = key(c.getName());
            if (nameKey.equals(key) || firstToken(nameKey).equals(key)) return c;
        }
        // "the one ending 3210" (or the four digits alone).
        String digits = PhoneDigits.digitsOnly(r);
        if (digits.length() >= 4) {
            String tail = digits.substring(digits.length() - 4);
            for (Contact c : options) {
                if (PhoneDigits.digitsOnly(c.getPhoneNumber()).endsWith(tail)) return c;
            }
        }
        return null;
    }

    private static final Pattern EITHER = TextMatcher.keywords("either", "either one", "any of them", "anyone",
            "anybody", "whatever", "whichever", "எதுவா இருந்தாலும்", "யாரா இருந்தாலும்");

    /** "Either is fine": Jarvis must not choose between two people, so it says it needs one and does nothing. */
    public static boolean either(String reply) {
        return reply != null && TextMatcher.contains(reply, EITHER);
    }

    /** The address book, alias-aware ("Amma" -> "Lakshmi Kumar"), read off the main thread. */
    public static void lookupAsync(Context ctx, String spoken, Consumer<List<Contact>> done) {
        Context app = ctx.getApplicationContext();
        ExecutorService io = IO;
        io.execute(() -> {
            List<Contact> found;
            try {
                String alias = ContactAliases.resolve(app, spoken);
                String query = alias != null ? alias : spoken.replaceAll("^(?i)my ", "");
                found = ContactHelper.findMatches(app, query, ConfigManager.getMinSimilarity(app));
            } catch (RuntimeException e) {
                found = new ArrayList<>();
            }
            List<Contact> result = found;
            main().post(() -> done.accept(result));
        });
    }

    /** A seam for tests: replace the address book read (and keep everything else the same). */
    public interface Lookup {
        void find(Context ctx, String spoken, Consumer<List<Contact>> done);
    }

    static volatile Lookup lookup = ContactPicker::lookupAsync;

    public static void lookupFor(Context ctx, String spoken, Consumer<List<Contact>> done) {
        lookup.find(ctx, spoken, done);
    }

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "contact-picker");
        t.setDaemon(true);
        return t;
    });

    private static Handler main() {
        return new Handler(Looper.getMainLooper());
    }

    private static List<Contact> ordered(List<Contact> candidates, String rememberedNumber) {
        List<Contact> out = new ArrayList<>(candidates);
        String wanted = rememberedNumber == null ? "" : PhoneDigits.key(rememberedNumber);
        out.sort(Comparator
                .comparing((Contact c) -> !PhoneDigits.key(c.getPhoneNumber()).equals(wanted))
                .thenComparing(c -> c.getName() == null ? "" : c.getName().toLowerCase(Locale.ROOT))
                .thenComparing(c -> PhoneDigits.key(c.getPhoneNumber())));
        return new ArrayList<>(out.subList(0, Math.min(MAX_OPTIONS, out.size())));
    }

    /** Names compare the way contact matching already compares them (Tamil and English spellings agree). */
    public static String key(String name) {
        if (name == null) return "";
        return TamilTransliterator.phoneticKey(ContactHelper.cleanContactName(name)).trim().toLowerCase(Locale.ROOT);
    }

    private static String firstToken(String key) {
        int space = key.indexOf(' ');
        return space < 0 ? key : key.substring(0, space);
    }
}
