package com.example.voiceassistant.features.profile;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Profile phrasings (pure Java). Input is the normalised English command (lower-case, punctuation
 * mostly stripped). Only the owner's own details match, so "what's my locker number" stays with
 * personal memory and "read my email" stays with the inbox.
 */
public final class ProfileParser {
    public enum Kind {
        /** Save {@code value} as {@code field}. */
        SET,
        /** "update my email": ask for the value. */
        SET_ASK,
        /** Read a field back. */
        GET,
        /** "what do you know about me". */
        ABOUT_ME,
        /** "forget my address". */
        FORGET
    }

    public static final class Parsed {
        public final Kind kind;
        /** One of the {@link OwnerProfile} keys; null for ABOUT_ME. */
        public final String field;
        /** The spoken value for SET (normalised text), else "". */
        public final String value;

        Parsed(Kind kind, String field, String value) {
            this.kind = kind;
            this.field = field;
            this.value = value == null ? "" : value.trim();
        }

        @Override
        public String toString() {
            return kind + ":" + field + (value.isEmpty() ? "" : "=" + value);
        }
    }

    private static final String MOBILE = "(?:own |personal |primary )?(?:mobile phone number|mobile number|mobile no|mobile"
            + "|phone number|phone no|cell phone number|cell number|cellphone number|contact number|whatsapp number|number)";
    private static final String EMAIL = "(?:own |personal )?(?:email address|email id|email|e mail address|e mail id|e mail"
            + "|mail id|mail address|gmail address|gmail id)";
    private static final String ADDRESS = "(?:home address|residential address|house address|postal address|current address"
            + "|permanent address|address)";
    private static final String BIRTHDAY = "(?:birthday|birth day|date of birth|birth date|dob)";
    private static final String BLOOD = "(?:blood group|blood type)";
    private static final String SIGNATURE = "(?:email signature|e mail signature|mail signature|signature|email sign off|sign off)";
    private static final String FIELD = "(" + SIGNATURE + "|" + MOBILE + "|" + EMAIL + "|" + ADDRESS + "|" + BIRTHDAY + "|"
            + BLOOD + ")";

    private static final String LEAD = "^(?:(?:hey |ok |okay )?jarvis )?(?:please |can you |could you |kindly )?";
    private static final String TAIL = "(?: please| sir| jarvis| for me)*$";

    private static final Pattern SET = Pattern.compile(LEAD
            + "(?:(?:remember|note|save|store|update|change|set|make)(?: that)? )?my " + FIELD + " (?:is|is now|are|=|to|as|should be) (.+?)" + TAIL);
    private static final Pattern SET_VERB = Pattern.compile(LEAD
            + "(?:save|store|update|change|set|add|make) my " + FIELD + " (?:to|as) (.+?)" + TAIL);
    /** "98765 43210 is my mobile number": the value first. */
    private static final Pattern VALUE_FIRST = Pattern.compile(LEAD + "(.+?) is my " + FIELD + TAIL);
    private static final Pattern SET_ASK = Pattern.compile(LEAD
            + "(?:save|store|update|change|set|add|set up|setup)(?: up)? my " + FIELD + TAIL);
    private static final Pattern GET = Pattern.compile(LEAD
            + "(?:what is|what's|whats|what are|tell me|say|spell|do you know|do you remember|remind me|can you tell me)"
            + " my " + FIELD + TAIL);
    private static final Pattern WHEN_BIRTHDAY = Pattern.compile(LEAD + "when is my (?:birthday|birth day)" + TAIL);
    private static final Pattern WHERE_LIVE = Pattern.compile(LEAD + "(?:where do i live|where is my home|where's my home)" + TAIL);
    private static final Pattern ABOUT_ME = Pattern.compile(LEAD
            + "(?:what (?:all |else |things |details |information |info )?do you know about (?:me|myself)"
            + "|what (?:details|information|info) do you have (?:about|on|of) me"
            + "|tell me (?:about myself|what you know about me|everything you know about me)"
            + "|(?:show|read|tell me|open) my profile|my profile)" + TAIL);
    /** "my name is Arun Kumar", "change my name to Arun": the owner's name (kept in Settings). */
    private static final Pattern NAME = Pattern.compile(LEAD
            + "(?:my name is|my name's|change my name to|set my name to|update my name to|save my name as|set my name as) "
            + "([\\p{L}][\\p{L}' .]*?)" + TAIL);
    private static final Pattern FORGET = Pattern.compile(LEAD
            + "(?:forget|delete|remove|clear|erase|reset) my (?:saved )?" + FIELD + TAIL);

    private ProfileParser() {}

    public static Parsed parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ").replaceAll("[?!]+$", "");
        if (c.isEmpty()) return null;
        Matcher m;
        if (ABOUT_ME.matcher(c).matches()) return new Parsed(Kind.ABOUT_ME, null, "");
        if ((m = FORGET.matcher(c)).matches()) return new Parsed(Kind.FORGET, field(m.group(1)), "");
        if ((m = GET.matcher(c)).matches()) return new Parsed(Kind.GET, field(m.group(1)), "");
        if (WHEN_BIRTHDAY.matcher(c).matches()) return new Parsed(Kind.GET, OwnerProfile.BIRTHDAY, "");
        if (WHERE_LIVE.matcher(c).matches()) return new Parsed(Kind.GET, OwnerProfile.ADDRESS, "");
        if ((m = NAME.matcher(c)).matches() && m.group(1).trim().split("\\s+").length <= 3) {
            return new Parsed(Kind.SET, OwnerProfile.NAME, m.group(1));
        }
        if ((m = SET_VERB.matcher(c)).matches()) return set(m.group(1), m.group(2));
        if ((m = SET.matcher(c)).matches()) return set(m.group(1), m.group(2));
        if ((m = SET_ASK.matcher(c)).matches()) return new Parsed(Kind.SET_ASK, field(m.group(1)), "");
        if ((m = VALUE_FIRST.matcher(c)).matches()) {
            String key = field(m.group(2));
            // Only clear values: "98765 43210 is my number", "arun@gmail.com is my email".
            if (OwnerProfile.MOBILE.equals(key) && ProfileValues.mobile(m.group(1)) != null
                    || OwnerProfile.EMAIL.equals(key) && ProfileValues.email(m.group(1)) != null
                    || OwnerProfile.BLOOD_GROUP.equals(key) && ProfileValues.bloodGroup(m.group(1)) != null) {
                return new Parsed(Kind.SET, key, m.group(1));
            }
        }
        return null;
    }

    private static Parsed set(String fieldWords, String value) {
        String key = field(fieldWords);
        String v = value.trim();
        // "my number is" with nothing useful after it: ask for it.
        if (v.isEmpty()) return new Parsed(Kind.SET_ASK, key, "");
        // "my email is arun@gmail.com" — the recogniser may leave a trailing "dot".
        return new Parsed(Kind.SET, key, v);
    }

    /** The {@link OwnerProfile} key for the words the user used. */
    static String field(String words) {
        String w = words.trim();
        if (w.matches(SIGNATURE)) return OwnerProfile.SIGNATURE;
        if (w.matches(BLOOD)) return OwnerProfile.BLOOD_GROUP;
        if (w.matches(BIRTHDAY)) return OwnerProfile.BIRTHDAY;
        if (w.matches(ADDRESS)) return OwnerProfile.ADDRESS;
        if (w.matches(EMAIL)) return OwnerProfile.EMAIL;
        return OwnerProfile.MOBILE;
    }
}
