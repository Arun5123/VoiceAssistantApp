package com.example.voiceassistant.features.lists;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Contact nicknames: "my wife is Priya", "Amma is Lakshmi Kumar", "call Lakshmi Kumar as Amma",
 * "who is my wife", "forget the nickname Amma". Saved through {@link ContactAliases}, which the
 * built-in call and message flows already use ("call my wife").
 *
 * Overrides the built-ins because "call Lakshmi Kumar as Amma" would otherwise place a call.
 */
public class NicknameFeature implements Feature {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final int MAX_OPTIONS = 3;

    @Override
    public String id() {
        return "nicknames";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return NicknameParser.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        NicknameParser.Parsed p = NicknameParser.parse(command);
        if (p == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        switch (p.kind) {
            case SET: set(c, p.alias, p.name); break;
            case WHO: who(c, p.alias); break;
            case FORGET: forget(c, p.alias); break;
            case LIST: default: list(c); break;
        }
    }

    private void set(Conversation c, String alias, String spokenName) {
        Context ctx = c.context();
        if (!ContactHelper.hasPermission(ctx)) {
            c.reply(c.t("அதற்கு தொடர்புகளைப் படிக்க அனுமதி தேவை. ஜார்விஸ் அமைப்புகளில் Contacts அனுமதியை வழங்குங்கள்.",
                    "I need permission to read your contacts for that. Please allow Contacts from Jarvis settings."));
            return;
        }
        Handler main = new Handler(Looper.getMainLooper());
        // Reading the contacts can take a moment on a big address book: keep it off the main thread.
        EXECUTOR.execute(() -> {
            List<Contact> matches;
            boolean ambiguous;
            try {
                matches = ContactHelper.findMatches(ctx, spokenName, ConfigManager.getMinSimilarity(ctx));
                ambiguous = ContactHelper.isAmbiguous(ctx, spokenName, matches);
            } catch (RuntimeException e) {
                matches = new ArrayList<>();
                ambiguous = false;
            }
            List<Contact> found = matches;
            boolean ask = ambiguous;
            main.post(() -> afterLookup(c, alias, spokenName, found, ask));
        });
    }

    private void afterLookup(Conversation c, String alias, String spokenName, List<Contact> matches, boolean ambiguous) {
        if (matches.isEmpty()) {
            Say.reply(c, "I couldn't find " + NicknameParser.capitalize(spokenName) + " in your contacts. "
                    + "Please say the name as it is saved in your phone.");
            return;
        }
        if (!ambiguous) {
            confirm(c, alias, matches.get(0).getName());
            return;
        }
        List<String> names = new ArrayList<>();
        for (Contact m : matches) {
            if (m.getName() != null && !names.contains(m.getName())) names.add(m.getName());
            if (names.size() == MAX_OPTIONS) break;
        }
        if (names.size() == 1) {
            confirm(c, alias, names.get(0));
            return;
        }
        Say.ask(c, "I found more than one. Which one: " + ListsParser.joinSpoken(names, "or") + "?", reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, எதையும் சேமிக்கவில்லை.", "Okay, I didn't save anything."));
                return true;
            }
            int i = NicknameParser.pickOption(reply, names);
            if (i < 0) return false;
            confirm(c, alias, names.get(i));
            return true;
        });
    }

    private void confirm(Conversation c, String alias, String contactName) {
        Context ctx = c.context();
        String spoken = NicknameParser.spokenAlias(alias);
        String existing = ContactAliases.resolve(ctx, alias);
        if (existing != null && existing.equalsIgnoreCase(contactName)) {
            Say.reply(c, contactName + " is already saved as " + spoken + ".");
            return;
        }
        String question = "Shall I save " + contactName + " as " + spoken
                + (existing != null ? ", instead of " + existing : "") + "?";
        Say.ask(c, question, reply -> {
            if (c.isYes(reply)) {
                save(ctx, alias, contactName);
                String callAs = NicknameParser.RELATIONS.contains(alias) && !NicknameParser.isTamilKinship(alias)
                        ? "my " + alias : NicknameParser.capitalize(alias);
                Say.reply(c, "Done. Now you can say call " + callAs + " or message " + callAs + " to reach " + contactName + ".");
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, சேமிக்கவில்லை.", "Okay, I didn't save it."));
                return true;
            }
            return false;
        });
    }

    /** Saves the nickname plus words meaning the same ("amma" also answers to "mother"), unless taken. */
    private static void save(Context ctx, String alias, String contactName) {
        ContactAliases.set(ctx, alias, contactName);
        for (String synonym : NicknameParser.withSynonyms(alias)) {
            if (synonym.equals(alias)) continue;
            String current = ContactAliases.resolve(ctx, synonym);
            if (current == null) ContactAliases.set(ctx, synonym, contactName);
        }
    }

    private void who(Conversation c, String alias) {
        Context ctx = c.context();
        String name = resolveWithSynonyms(ctx, alias);
        String spoken = NicknameParser.spokenAlias(alias);
        if (name == null) {
            Say.reply(c, "You haven't told me who " + spoken + " is yet. You can say: my " + alias
                    + " is, followed by the name in your contacts.");
            return;
        }
        Say.reply(c, capitalFirst(spoken) + " is " + name + ".");
    }

    private void forget(Conversation c, String alias) {
        Context ctx = c.context();
        String name = ContactAliases.resolve(ctx, alias);
        String spoken = NicknameParser.spokenAlias(alias);
        if (name == null) {
            Say.reply(c, "I don't have a nickname " + NicknameParser.capitalize(alias) + " saved.");
            return;
        }
        Say.ask(c, "Shall I forget that " + spoken + " is " + name + "?", reply -> {
            if (c.isYes(reply)) {
                // Remove the synonyms we added alongside it too, but only those pointing to the same person.
                for (String synonym : NicknameParser.withSynonyms(alias)) {
                    String current = ContactAliases.resolve(ctx, synonym);
                    if (current != null && current.equalsIgnoreCase(name)) ContactAliases.remove(ctx, synonym);
                }
                ContactAliases.remove(ctx, alias);
                c.reply(c.t("சரி, அந்த புனைப்பெயரை நீக்கிவிட்டேன்.", "Done. I've removed that nickname."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                return true;
            }
            return false;
        });
    }

    private void list(Conversation c) {
        Map<String, String> all = ContactAliases.all(c.context());
        if (all.isEmpty()) {
            c.reply(c.t("இன்னும் எந்த புனைப்பெயரும் சேமிக்கப்படவில்லை. உதாரணமாக \"என் மனைவி பிரியா\" என்று சொல்லுங்கள்.",
                    "No nicknames are saved yet. For example, say: my wife is Priya."));
            return;
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, String> e : all.entrySet()) parts.add(NicknameParser.capitalize(e.getKey()) + " is " + e.getValue());
        Say.reply(c, "Here are your nicknames. " + ListsParser.joinSpoken(parts, "and") + ".");
    }

    private static String resolveWithSynonyms(Context ctx, String alias) {
        String name = ContactAliases.resolve(ctx, alias);
        if (name != null) return name;
        for (String synonym : NicknameParser.withSynonyms(alias)) {
            name = ContactAliases.resolve(ctx, synonym);
            if (name != null) return name;
        }
        return null;
    }

    private static String capitalFirst(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
