package com.example.voiceassistant.features.profile;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.lists.MemoryBook;
import com.example.voiceassistant.features.lists.MemoryStore;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The owner's own details, remembered on the phone. Things the user can say:
 * <ul>
 *   <li>"my mobile number is 98765 43210", "98765 43210 is my number", "change my number to ..."</li>
 *   <li>"my email is arun at gmail dot com", "my address is 12 Gandhi Street, Anna Nagar"</li>
 *   <li>"my birthday is 5 March", "my date of birth is 5/3/1990", "my blood group is O positive"</li>
 *   <li>"set my email signature to best regards new line Arun Kumar", "my name is Arun"</li>
 *   <li>"what's my number / email / address / blood group / signature", "when is my birthday", "where do I live"</li>
 *   <li>"what do you know about me" (profile plus the "remember that" facts), "forget my address"</li>
 * </ul>
 * Every save and every forget is read back and confirmed first; numbers are read in natural groups.
 * "Who am I" lives in {@code assist.SmallTalk} and uses this profile.
 */
public class ProfileFeature implements Feature {
    private static final int MAX_FACTS = 5;

    @Override
    public String id() {
        return "profile";
    }

    /** Before the built-ins and personal memory, which would file "my blood group is O+" as a note. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        ProfileParser.Parsed p = ProfileParser.parse(command);
        if (p == null) return false;
        if (p.kind != ProfileParser.Kind.SET) return true;
        // R4: "my blood group is unknown" is a statement about the profile, so it gets an honest answer. Only the
        // explicit not-known words are claimed: any other short value is still NOT taken here.
        if (OwnerProfile.BLOOD_GROUP.equals(p.field) && ProfileValues.unknownBloodGroup(p.value)) return true;
        return plausible(p.field, p.value);
    }

    /** Whether a SET is really about the profile ("my mobile is ringing" isn't). */
    static boolean plausible(String key, String value) {
        switch (key) {
            case OwnerProfile.MOBILE:
                return ProfileValues.digits(value).length() >= 4;
            case OwnerProfile.EMAIL:
                return value.contains("@") || value.matches(".*\\bat\\b.*");
            case OwnerProfile.BLOOD_GROUP:
                return ProfileValues.bloodGroup(value) != null;
            case OwnerProfile.BIRTHDAY:
                return relativeDay(value) != null || value.matches(".*\\d.*")
                        || value.matches(".*\\b(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\b.*");
            default:
                return true;
        }
    }

    @Override
    public void handle(Conversation c, String command) {
        ProfileParser.Parsed p = ProfileParser.parse(command);
        if (p == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (p.kind) {
            case SET:
                if (OwnerProfile.BLOOD_GROUP.equals(p.field) && ProfileValues.unknownBloodGroup(p.value)) {
                    c.reply(c.t("உங்கள் ரத்த வகை இன்னும் எனக்குத் தெரியாது. தெரிந்ததும் \"என் ரத்த வகை O positive\" என்று சொல்லுங்கள்.",
                            "I don't have your blood group saved yet. When you find out, say: my blood group is O positive."));
                    break;
                }
                offerSave(c, p.field, p.value);
                break;
            case SET_ASK:
                askFor(c, p.field, null);
                break;
            case GET:
                tell(c, p.field);
                break;
            case FORGET:
                forget(c, p.field);
                break;
            case ABOUT_ME:
            default:
                aboutMe(c);
                break;
        }
    }

    // ------------------------------------------------------------------ saving

    /** Cleans and checks a spoken value, then asks before saving it; asks again when it's not valid. */
    private static void offerSave(Conversation c, String key, String spoken) {
        String value = clean(c, key, spoken);
        if (value == null) {
            askFor(c, key, problem(c, key, spoken));
            return;
        }
        if (OwnerProfile.BLOOD_GROUP.equals(key) && value.endsWith(ProfileValues.SIGN_MISSING)) {
            String type = value.substring(0, value.length() - 1);
            c.ask(c.t(type + " பாசிட்டிவா, நெகட்டிவா?", "Is that " + type + " positive or " + type + " negative?"), reply -> {
                String full = ProfileValues.bloodGroup(type + " " + reply.trim());
                if (full == null || full.endsWith(ProfileValues.SIGN_MISSING)) full = ProfileValues.bloodGroup(reply);
                if (full == null || full.endsWith(ProfileValues.SIGN_MISSING)) {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, சேமிக்கவில்லை.", "Okay, I've left it."));
                        return true;
                    }
                    return false;
                }
                confirm(c, key, full);
                return true;
            });
            return;
        }
        confirm(c, key, value);
    }

    private static void confirm(Conversation c, String key, String value) {
        String old = current(c.context(), key);
        if (value.equals(old)) {
            c.reply(c.t("அது ஏற்கனவே சேமிக்கப்பட்டுள்ளது.", "That's already saved as your " + ProfileText.label(key, false) + "."));
            return;
        }
        String question = OwnerProfile.NAME.equals(key)
                ? (old.isEmpty() ? c.t(value + " என்று உங்கள் பெயரைச் சேமிக்கட்டுமா?", "Shall I call you " + value + "?")
                        : c.t("இப்போது உங்கள் பெயர் " + old + ". " + value + " என்று மாற்றட்டுமா?",
                        "I know you as " + old + ". Shall I call you " + value + " from now on?"))
                : ProfileText.confirmSave(key, value, old, c.tamil());
        c.ask(question, reply -> {
            if (c.isYes(reply)) {
                save(c.context(), key, value);
                c.reply(OwnerProfile.NAME.equals(key)
                        ? c.t("சரி, இனி உங்களை " + value + " என்று அழைப்பேன்.", "Lovely. I'll call you " + value + " from now on.")
                        : ProfileText.saved(key, value, c.tamil()));
                return true;
            }
            // "no, it's 98765 43211": a correction, not a cancel.
            String corrected = correction(c, key, reply);
            if (corrected != null && !corrected.equals(value)) {
                confirm(c, key, corrected);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, சேமிக்கவில்லை.", "Okay, I haven't saved it."));
                return true;
            }
            return false;
        });
    }

    /** Asks for the value ({@code lead} explains what was wrong with the last one). */
    private static void askFor(Conversation c, String key, String lead) {
        String label = OwnerProfile.NAME.equals(key) ? c.t("பெயர்", "name") : ProfileText.label(key, c.tamil());
        String q = OwnerProfile.SIGNATURE.equals(key)
                ? c.t("உங்கள் மின்னஞ்சல்களின் கீழே என்ன போடட்டும்? உதாரணமாக: Best regards, அருண்.",
                "How would you like me to sign your emails? For example: best regards, Arun Kumar.")
                : c.t("உங்கள் " + label + " என்ன?", "What's your " + label + "?");
        c.ask(lead == null ? q : lead + " " + q, reply -> {
            if (c.isNo(reply) || reply.trim().matches("(?i)(?:never mind|nevermind|leave it|forget it|later)")) {
                c.reply(c.t("சரி, பிறகு சொல்லுங்கள்.", "No problem. Tell me whenever you like."));
                return true;
            }
            String v = stripLead(reply, key);
            if (!plausible(key, v)) return false;
            offerSave(c, key, v);
            return true;
        });
    }

    /** A new valid value in a reply to "Shall I save ...?", or null. */
    private static String correction(Conversation c, String key, String reply) {
        String v = stripLead(reply.replaceFirst("(?i)^(?:no|nope|wait|actually|sorry)\\b[,]?\\s*", ""), key);
        if (v.isEmpty() || !plausible(key, v)) return null;
        // Only clear values count as corrections: a stray word must not become an address or a name.
        switch (key) {
            case OwnerProfile.MOBILE:
            case OwnerProfile.EMAIL:
            case OwnerProfile.BIRTHDAY:
                return clean(c, key, v);
            case OwnerProfile.BLOOD_GROUP: {
                String g = clean(c, key, v);
                return g == null || g.endsWith(ProfileValues.SIGN_MISSING) ? null : g;
            }
            default:
                return null;
        }
    }

    /** "it's 98765 43210" / "my email is x" -> the value. */
    static String stripLead(String reply, String key) {
        String r = reply.trim().replaceAll("[.!?]+$", "");
        r = r.replaceFirst("(?i)^(?:it's|its|it is|that's|thats|that is|this is|i'm|i am|call me|my name is)\\s+", "");
        ProfileParser.Parsed p = ProfileParser.parse(r);
        if (p != null && p.kind == ProfileParser.Kind.SET && key.equals(p.field)) return p.value;
        return r.trim();
    }

    /** The stored form of a spoken value, or null when it isn't valid. */
    static String clean(Conversation c, String key, String spoken) {
        String original = c.original();
        // The utterance as spoken keeps the user's capitals and commas (only when it wasn't translated).
        boolean useOriginal = original != null && isAscii(original);
        switch (key) {
            case OwnerProfile.NAME: {
                String n = useOriginal ? ProfileValues.fromOriginal(original, spoken) : spoken;
                n = n.trim().replaceAll("[.!?,]+$", "");
                if (n.isEmpty() || n.split("\\s+").length > 3) return null;
                return ProfileValues.isAllLower(n) ? ProfileValues.titleCase(n) : n;
            }
            case OwnerProfile.MOBILE:
                return ProfileValues.mobile(spoken);
            case OwnerProfile.EMAIL:
                return ProfileValues.email(spoken);
            case OwnerProfile.BLOOD_GROUP:
                return ProfileValues.bloodGroup(spoken);
            case OwnerProfile.BIRTHDAY: {
                String rel = relativeDay(spoken);
                return ProfileValues.birthday(rel != null ? rel : spoken, LocalDate.now().getYear());
            }
            case OwnerProfile.ADDRESS:
                return ProfileValues.address(useOriginal ? ProfileValues.fromOriginal(original, spoken) : spoken);
            case OwnerProfile.SIGNATURE:
            default:
                return ProfileValues.signature(useOriginal ? ProfileValues.fromOriginal(original, spoken) : spoken);
        }
    }

    /** "today" / "tomorrow" as "6 November". */
    static String relativeDay(String spoken) {
        String s = spoken == null ? "" : spoken.trim().toLowerCase(Locale.ROOT);
        LocalDate d;
        if (s.matches("(?:it's |its )?today")) d = LocalDate.now();
        else if (s.matches("(?:it's |its )?tomorrow")) d = LocalDate.now().plusDays(1);
        else return null;
        String month = d.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH);
        return d.getDayOfMonth() + " " + month;
    }

    /** What was wrong with the value, said before asking again. */
    private static String problem(Conversation c, String key, String spoken) {
        switch (key) {
            case OwnerProfile.MOBILE: {
                String digits = ProfileValues.digits(spoken);
                return c.t("அது சரியான மொபைல் எண்ணாகத் தெரியவில்லை; இந்திய மொபைல் எண்ணில் 10 இலக்கங்கள் இருக்கும்.",
                        "Hmm, I heard " + (digits.isEmpty() ? "no number" : digits.replaceAll("(.{5})(?=.)", "$1 ")) + ", that's "
                                + ProfileValues.mobileProblem(spoken) + ". An Indian mobile number has 10 digits, starting with 6, 7, 8 or 9.");
            }
            case OwnerProfile.EMAIL:
                return c.t("அது மின்னஞ்சல் முகவரியாகத் தெரியவில்லை. உதாரணமாக \"arun at gmail dot com\" என்று சொல்லுங்கள்.",
                        "That doesn't sound like an email address. Try saying it like: arun at gmail dot com.");
            case OwnerProfile.BIRTHDAY:
                return c.t("அந்தத் தேதி புரியவில்லை. உதாரணமாக \"மார்ச் 5\" என்று சொல்லுங்கள்.",
                        "I couldn't make out the date. Say it like: 5 March, or 5 March 1990.");
            case OwnerProfile.BLOOD_GROUP:
                return c.t("அது ரத்த வகையாகத் தெரியவில்லை.", "That doesn't sound like a blood group.");
            default:
                return c.t("அது சரியாகக் கேட்கவில்லை.", "I didn't quite catch that.");
        }
    }

    private static String current(Context ctx, String key) {
        return OwnerProfile.NAME.equals(key) ? OwnerProfile.name(ctx) : OwnerProfile.get(ctx, key);
    }

    private static void save(Context ctx, String key, String value) {
        if (OwnerProfile.NAME.equals(key)) ConfigManager.setOwnerName(ctx, value);
        else OwnerProfile.set(ctx, key, value);
    }

    // ------------------------------------------------------------------ reading back

    private static void tell(Conversation c, String key) {
        Context ctx = c.context();
        String value = OwnerProfile.get(ctx, key);
        if (value.isEmpty() && OwnerProfile.MOBILE.equals(key)) {
            String sim = OwnerProfile.simNumber(ctx);
            if (sim != null) {
                c.ask(c.t("உங்கள் எண்ணை நீங்கள் இன்னும் சொல்லவில்லை, ஆனால் சிம் கார்டில் " + sim + " என்று உள்ளது. அதைச் சேமிக்கட்டுமா?",
                        "You haven't told me your number yet, but your SIM says it's " + sim + ". Shall I save it?"), reply -> {
                    if (c.isYes(reply)) {
                        OwnerProfile.set(ctx, OwnerProfile.MOBILE, sim);
                        c.reply(ProfileText.saved(OwnerProfile.MOBILE, sim, c.tamil()));
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி. உங்கள் எண்ணைச் சொன்னால் சேமிக்கிறேன்.", "Okay. Tell me your number whenever you like and I'll save it."));
                        return true;
                    }
                    return false;
                });
                return;
            }
        }
        if (value.isEmpty() && OwnerProfile.ADDRESS.equals(key)) {
            String home = navigationHome(ctx);
            if (!home.isEmpty()) {
                c.reply(c.t("உங்கள் முழு முகவரி என்னிடம் இல்லை, ஆனால் வழிகாட்டலுக்கான வீடு " + home + " என்று உள்ளது. முழு முகவரியைச் சேர்க்க, "
                                + ProfileText.howToAdd(key, true) + ".",
                        "I don't have your full address, but home for directions is saved as " + home + ". To add the full address, "
                                + ProfileText.howToAdd(key, false) + "."));
                return;
            }
        }
        if (value.isEmpty() && OwnerProfile.SIGNATURE.equals(key)) {
            String sig = ProfileValues.spokenSignature(OwnerProfile.signature(ctx));
            c.reply(c.t("இப்போது இயல்பான கையொப்பம்: " + sig + ". மாற்ற, " + ProfileText.howToAdd(key, true) + ".",
                    "Right now I sign your emails with the default: " + sig + ". To change it, " + ProfileText.howToAdd(key, false) + "."));
            return;
        }
        c.reply(ProfileText.answer(key, value, LocalDate.now(), c.tamil()));
    }

    /** "Take me home"'s saved home (features/places keeps it in its own prefs), read-only; "" when none. */
    private static String navigationHome(Context ctx) {
        try {
            String home = ctx.getSharedPreferences("feature_places", Context.MODE_PRIVATE).getString("home", "");
            return home == null ? "" : home.trim();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static void aboutMe(Conversation c) {
        Context ctx = c.context();
        Map<String, String> fields = OwnerProfile.fields(ctx);
        List<String> facts = new ArrayList<>();
        try {
            List<String> raw = MemoryStore.facts(ctx);
            // Newest first: the latest things the user told us matter most.
            for (int i = raw.size() - 1; i >= 0; i--) {
                String f = raw.get(i);
                if (f != null && !f.trim().isEmpty()) facts.add(MemoryBook.secondPerson(f));
            }
        } catch (RuntimeException ignored) {
            // Memory unreadable: the profile alone still answers.
        }
        c.reply(ProfileText.aboutMe(OwnerProfile.name(ctx), fields, facts, MAX_FACTS, c.tamil()));
    }

    // ------------------------------------------------------------------ forgetting

    private static void forget(Conversation c, String key) {
        Context ctx = c.context();
        String old = OwnerProfile.get(ctx, key);
        String label = ProfileText.label(key, c.tamil());
        if (old.isEmpty()) {
            c.reply(OwnerProfile.SIGNATURE.equals(key)
                    ? c.t("நீங்கள் தனிப்பட்ட கையொப்பம் எதுவும் வைக்கவில்லை; இயல்பான கையொப்பமே பயன்படுகிறது.",
                    "You haven't set a custom signature, so I'm already using the default one.")
                    : c.t("உங்கள் " + label + " என்னிடம் சேமிக்கப்படவில்லை, அதனால் மறக்க எதுவும் இல்லை.",
                    "I don't have your " + label + " saved, so there's nothing to forget."));
            return;
        }
        String spoken = ProfileText.spoken(key, old);
        c.ask(c.t("உங்கள் " + label + " (" + spoken + ") மறக்கட்டுமா?", "Shall I forget your " + label + ", " + spoken + "?"), reply -> {
            if (c.isYes(reply)) {
                OwnerProfile.set(ctx, key, "");
                if (OwnerProfile.SIGNATURE.equals(key)) {
                    String sig = ProfileValues.spokenSignature(OwnerProfile.signature(ctx));
                    c.reply(c.t("சரி, இனி இயல்பான கையொப்பம்: " + sig + ".", "Done. I'll go back to signing your emails with: " + sig + "."));
                } else {
                    c.reply(c.t("சரி, உங்கள் " + label + " மறந்துவிட்டேன்.", "Done. I've forgotten your " + label + "."));
                }
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                return true;
            }
            return false;
        });
    }

    private static boolean isAscii(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 127) return false;
        }
        return true;
    }
}
