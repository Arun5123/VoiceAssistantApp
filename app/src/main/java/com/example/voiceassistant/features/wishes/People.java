package com.example.voiceassistant.features.wishes;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Finding the person to wish (nicknames first: "Amma", "my wife") and the nicknames they have. */
public final class People {
    private People() {}

    private static final String TAG = "WishPeople";

    /** Background work of the wishes and voice-note features (contacts, calendar, speech files). */
    public static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "wishes");
        t.setDaemon(true);
        return t;
    });

    /** Seam so the conversations can be tested on the JVM. */
    public interface Finder {
        /** Contacts for a spoken name, on the main thread: one, several when it's ambiguous, none. */
        void find(Context context, String spoken, Consumer<List<Contact>> done);

        /** Nicknames the user gave this contact ("amma", "mom"). Any thread. */
        List<String> aliases(Context context, String contactName);
    }

    public static Finder finder = new Finder() {
        @Override
        public void find(Context context, String spoken, Consumer<List<Contact>> done) {
            WORK.execute(() -> {
                List<Contact> out = new ArrayList<>();
                try {
                    out = lookup(context, spoken);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Contact lookup failed", e);
                }
                List<Contact> result = out;
                MainThread.get().post(() -> done.accept(result));
            });
        }

        @Override
        public List<String> aliases(Context context, String contactName) {
            return aliasesOf(context, contactName);
        }
    };

    /** "the second one": ordinal words first, bare numbers only when no ordinal was said. */
    private static final String[][] ORDINALS = {{"first", "1st"}, {"second", "2nd"}, {"third", "3rd"}, {"fourth", "4th"}, {"fifth", "5th"}};
    private static final String[] NUMBERS = {"one", "two", "three", "four", "five"};

    /**
     * Which of {@code names} the user picked: a full name first ("Ravi Shankar" among two Ravis),
     * then a word only one of them has ("Shankar"), then "the second one". -1 when unclear.
     */
    public static int pick(String reply, List<String> names) {
        if (reply == null || names == null) return -1;
        String r = " " + reply.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").trim() + " ";
        for (int i = 0; i < names.size(); i++) {
            String full = names.get(i).toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").trim();
            if (!full.isEmpty() && r.contains(" " + full + " ")) return i;
        }
        int found = -1;
        for (int i = 0; i < names.size(); i++) {
            boolean hit = false;
            for (String word : names.get(i).toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}\\p{M}\\p{N}]+")) {
                if (word.length() >= 2 && r.contains(" " + word + " ") && uniqueWord(word, names, i)) hit = true;
            }
            if (hit) {
                if (found >= 0) return -1;
                found = i;
            }
        }
        if (found >= 0) return found;
        for (int i = 0; i < Math.min(ORDINALS.length, names.size()); i++) {
            for (String o : ORDINALS[i]) if (r.contains(" " + o + " ")) return i;
        }
        for (int i = 0; i < Math.min(NUMBERS.length, names.size()); i++) {
            if (r.contains(" " + NUMBERS[i] + " ")) return i;
        }
        return -1;
    }

    private static boolean uniqueWord(String word, List<String> names, int except) {
        for (int j = 0; j < names.size(); j++) {
            if (j == except) continue;
            for (String w : names.get(j).toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}\\p{M}\\p{N}]+")) {
                if (w.equals(word)) return false;
            }
        }
        return true;
    }

    static List<Contact> lookup(Context context, String spoken) {
        if (spoken == null || spoken.trim().isEmpty() || !ContactHelper.hasPermission(context)) return Collections.emptyList();
        String alias = ContactAliases.resolve(context, spoken);
        String query = alias != null ? alias : spoken;
        List<Contact> matches = ContactHelper.findMatches(context, query, ConfigManager.getMinSimilarity(context));
        if (matches.isEmpty()) return matches;
        if (alias != null || !ContactHelper.isAmbiguous(context, query, matches)) return Collections.singletonList(matches.get(0));
        return new ArrayList<>(matches.subList(0, Math.min(3, matches.size())));
    }

    static List<String> aliasesOf(Context context, String contactName) {
        List<String> out = new ArrayList<>();
        if (contactName == null) return out;
        try {
            for (Map.Entry<String, String> e : ContactAliases.all(context).entrySet()) {
                if (contactName.trim().equalsIgnoreCase(e.getValue().trim())) out.add(e.getKey());
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Nicknames unavailable", e);
        }
        return out;
    }
}
