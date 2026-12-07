package com.example.voiceassistant.features.profile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Everything Jarvis says about the owner's profile, in Tamil or English. Pure Java (unit-tested):
 * the feature passes in what it knows, this builds the sentence.
 */
public final class ProfileText {
    private ProfileText() {}

    /** Field keys in the order they are listed. */
    public static final String[] FIELDS = {OwnerProfile.MOBILE, OwnerProfile.EMAIL, OwnerProfile.ADDRESS,
            OwnerProfile.BIRTHDAY, OwnerProfile.BLOOD_GROUP};

    /** "mobile number", "email address", ... */
    public static String label(String key, boolean tamil) {
        switch (key) {
            case OwnerProfile.MOBILE: return tamil ? "மொபைல் எண்" : "mobile number";
            case OwnerProfile.EMAIL: return tamil ? "மின்னஞ்சல் முகவரி" : "email address";
            case OwnerProfile.ADDRESS: return tamil ? "வீட்டு முகவரி" : "home address";
            case OwnerProfile.BIRTHDAY: return tamil ? "பிறந்தநாள்" : "birthday";
            case OwnerProfile.BLOOD_GROUP: return tamil ? "ரத்த வகை" : "blood group";
            case OwnerProfile.SIGNATURE: return tamil ? "மின்னஞ்சல் கையொப்பம்" : "email signature";
            default: return key.replace('_', ' ');
        }
    }

    /** A stored value as it should be read aloud. */
    public static String spoken(String key, String value) {
        if (value == null) return "";
        switch (key) {
            case OwnerProfile.EMAIL: return ProfileValues.spokenEmail(value);
            case OwnerProfile.BLOOD_GROUP: return ProfileValues.spokenBloodGroup(value);
            case OwnerProfile.SIGNATURE: return ProfileValues.spokenSignature(value);
            default: return value;
        }
    }

    /** How to add a field by voice: "say: my email is, followed by the address". */
    public static String howToAdd(String key, boolean tamil) {
        switch (key) {
            case OwnerProfile.MOBILE:
                return tamil ? "\"என் மொபைல் எண் 98765 43210\" என்று சொல்லுங்கள்"
                        : "just say: my mobile number is, followed by the number";
            case OwnerProfile.EMAIL:
                return tamil ? "\"என் ஈமெயில் ...\" என்று முகவரியைச் சொல்லுங்கள்"
                        : "just say: my email is, followed by the address";
            case OwnerProfile.ADDRESS:
                return tamil ? "\"என் முகவரி ...\" என்று சொல்லுங்கள்" : "just say: my address is, followed by the address";
            case OwnerProfile.BIRTHDAY:
                return tamil ? "\"என் பிறந்தநாள் மார்ச் 5\" என்று சொல்லுங்கள்" : "just say something like: my birthday is 5 March";
            case OwnerProfile.BLOOD_GROUP:
                return tamil ? "\"என் ரத்த வகை O பாசிட்டிவ்\" என்று சொல்லுங்கள்"
                        : "just say something like: my blood group is O positive";
            case OwnerProfile.SIGNATURE:
            default:
                return tamil ? "\"என் ஈமெயில் கையொப்பம் Best regards அருண்\" என்று சொல்லுங்கள்"
                        : "just say: set my email signature to, followed by the sign-off";
        }
    }

    /** "Shall I save 98765 43210 as your mobile number?" (mentions the value it replaces). */
    public static String confirmSave(String key, String value, String old, boolean tamil) {
        String v = spoken(key, value);
        String label = label(key, tamil);
        if (old != null && !old.isEmpty() && !old.equals(value)) {
            String o = spoken(key, old);
            return tamil ? "இப்போது உங்கள் " + label + " " + o + " என்று உள்ளது. அதை " + v + " என்று மாற்றட்டுமா?"
                    : "I have your " + label + " as " + o + ". Shall I change it to " + v + "?";
        }
        return tamil ? v + " என்பதை உங்கள் " + label + " ஆகச் சேமிக்கட்டுமா?"
                : "Shall I save " + v + " as your " + label + "?";
    }

    /** "Done. Your email signature is now: Best regards, Arun." */
    public static String saved(String key, String value, boolean tamil) {
        String v = spoken(key, value);
        if (OwnerProfile.SIGNATURE.equals(key)) {
            return tamil ? "சரி. இனி என் மின்னஞ்சல்களின் கீழே \"" + v + "\" என்று வரும்."
                    : "Done. I'll sign your emails with: " + v + ".";
        }
        return tamil ? "சேமித்துவிட்டேன். உங்கள் " + label(key, true) + " " + v + "."
                : "Saved. Your " + label(key, false) + " is " + v + ".";
    }

    /** The answer to "what's my email". {@code today} is used for the birthday countdown. */
    public static String answer(String key, String value, LocalDate today, boolean tamil) {
        String label = label(key, tamil);
        if (value == null || value.isEmpty()) {
            return tamil ? "உங்கள் " + label + " இன்னும் என்னிடம் இல்லை. சேர்க்க, " + howToAdd(key, true) + "."
                    : "I don't have your " + label + " yet. To add it, " + howToAdd(key, false) + ".";
        }
        String v = spoken(key, value);
        if (OwnerProfile.BIRTHDAY.equals(key)) {
            int days = ProfileValues.daysToBirthday(value, today);
            int turning = ProfileValues.turning(value, today);
            String day = value.replaceAll(" \\d{4}$", "");
            if (days == 0) {
                return tamil ? "இன்றுதான் உங்கள் பிறந்தநாள்! இனிய பிறந்தநாள் வாழ்த்துக்கள்!"
                        : "It's today! Happy birthday!" + (turning > 0 ? " You turn " + turning + " today." : "");
            }
            String when = days == 1 ? (tamil ? "நாளை" : "that's tomorrow")
                    : (tamil ? "இன்னும் " + days + " நாட்களில்" : "that's " + days + " days away");
            if (tamil) return "உங்கள் பிறந்தநாள் " + day + ", " + when + ".";
            return "Your birthday is on " + day + ", " + when + (turning > 0 ? ", and you'll turn " + turning : "") + ".";
        }
        if (OwnerProfile.SIGNATURE.equals(key)) {
            return tamil ? "உங்கள் மின்னஞ்சல்களின் கீழே: " + v + "." : "I sign your emails with: " + v + ".";
        }
        return tamil ? "உங்கள் " + label + " " + v + "." : "Your " + label + " is " + v + ".";
    }

    /**
     * "Here's what I know about you, Arun. Your mobile number is ... I don't have your address or
     * birthday yet. You've also asked me to remember: your car is on level 2."
     *
     * @param fields saved profile fields (key -> stored value)
     * @param facts  the user's "remember that" facts, already in second person ("Your car is on level 2")
     */
    public static String aboutMe(String name, Map<String, String> fields, List<String> facts, int maxFacts, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        List<String> known = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String key : FIELDS) {
            String v = fields.get(key);
            if (v == null || v.isEmpty()) {
                missing.add(label(key, tamil));
            } else if (OwnerProfile.BIRTHDAY.equals(key)) {
                known.add(tamil ? "உங்கள் பிறந்தநாள் " + v : "your birthday is on " + v);
            } else {
                String s = spoken(key, v);
                known.add(tamil ? "உங்கள் " + label(key, true) + " " + s : "your " + label(key, false) + " is " + s);
            }
        }
        boolean hasName = name != null && !name.isEmpty();
        if (!hasName && known.isEmpty() && facts.isEmpty()) {
            return tamil ? "உங்களைப் பற்றி இன்னும் எனக்கு அதிகம் தெரியாது. உங்கள் பெயர், மொபைல் எண், ஈமெயில், ரத்த வகை போன்றவற்றைச் சொல்லுங்கள், நான் நினைவில் வைத்துக்கொள்கிறேன்."
                    : "I don't know much about you yet. Tell me things like your name, mobile number, email or blood group, and I'll remember them.";
        }
        if (tamil) {
            sb.append(hasName ? "நீங்கள் " + name + ". " : "");
        } else {
            sb.append(hasName ? "Here's what I know about you, " + name + ". " : "Here's what I know about you. ");
        }
        if (!known.isEmpty()) sb.append(capitalize(join(known, tamil))).append(". ");
        if (!facts.isEmpty()) {
            sb.append(tamil ? "நீங்கள் நினைவில் வைக்கச் சொன்னவை: " : "You've also asked me to remember: ");
            int n = Math.min(maxFacts, facts.size());
            List<String> shown = new ArrayList<>();
            for (int i = 0; i < n; i++) shown.add(i == 0 ? facts.get(i) : lowerFirst(facts.get(i)));
            sb.append(String.join("; ", shown)).append(". ");
            if (facts.size() > n) {
                int more = facts.size() - n;
                sb.append(tamil ? "இன்னும் " + more + " விஷயங்கள் உள்ளன. "
                        : "And " + more + (more == 1 ? " more thing. " : " more things. "));
            }
        }
        if (!missing.isEmpty()) {
            if (tamil) {
                sb.append("உங்கள் ").append(String.join(", ", missing)).append(" இன்னும் இல்லை; சொன்னால் சேமிக்கிறேன்.");
            } else {
                sb.append("I don't have your ").append(join(missing, false)).append(" yet; just tell me and I'll save ")
                        .append(missing.size() == 1 ? "it." : "them.");
            }
        }
        return sb.toString().trim();
    }

    // ------------------------------------------------------------------ who am I

    /** Where the owner is, as far as Jarvis can tell, for "who am I". */
    public static final class Whereabouts {
        public enum State {
            /** {@code area} known; {@code timeMs} says how recent. */
            AREA,
            /** A fix, but no area name (no network). */
            NO_AREA_NAME,
            /** Location switched off and nothing seen before. */
            LOCATION_OFF,
            /** Location permission not granted and nothing seen before. */
            NO_PERMISSION,
            /** Location on but no fix came in time and nothing seen before. */
            NO_FIX
        }

        public final State state;
        public final String area;
        public final long timeMs;

        public Whereabouts(State state, String area, long timeMs) {
            this.state = state;
            this.area = area;
            this.timeMs = timeMs;
        }
    }

    /** A reading younger than this is "right now". */
    static final long CURRENT_MS = 15 * 60_000L;

    /**
     * "You're Arun! Your mobile number is 98765 43210, and right now you're near Anna Nagar, Chennai."
     * Missing details are named with how to add them. {@code now}/{@code zone} format "10:40 AM".
     */
    public static String whoAmI(String name, String mobile, Whereabouts where, long now, ZoneId zone, boolean tamil) {
        return whoAmI(name, mobile, where, now, zone, tamil, true);
    }

    /** As above; {@code mobileHint} false leaves out "I don't have your mobile number yet ...". */
    public static String whoAmI(String name, String mobile, Whereabouts where, long now, ZoneId zone, boolean tamil,
                                boolean mobileHint) {
        StringBuilder sb = new StringBuilder();
        boolean hasName = name != null && !name.isEmpty();
        boolean hasMobile = mobile != null && !mobile.isEmpty();
        String place = place(where, now, zone, tamil);
        if (tamil) {
            sb.append(hasName ? "நீங்கள் " + name + "! " : "");
            if (hasMobile) sb.append("உங்கள் மொபைல் எண் ").append(mobile).append(". ");
            if (place != null) sb.append(place).append(". ");
            else sb.append(noPlace(where, true)).append(' ');
            if (!hasMobile && mobileHint) sb.append("உங்கள் மொபைல் எண் என்னிடம் இல்லை; ").append(howToAdd(OwnerProfile.MOBILE, true)).append(".");
            return sb.toString().trim();
        }
        sb.append(hasName ? "You're " + name + "!" : "");
        if (hasMobile && place != null) {
            sb.append(" Your mobile number is ").append(mobile).append(", and ").append(place).append('.');
        } else {
            if (hasMobile) sb.append(" Your mobile number is ").append(mobile).append('.');
            if (place != null) sb.append(' ').append(capitalize(place)).append('.');
            else sb.append(' ').append(noPlace(where, false));
            if (!hasMobile && mobileHint) {
                sb.append(" I don't have your mobile number yet; ").append(howToAdd(OwnerProfile.MOBILE, false)).append('.');
            }
        }
        return sb.toString().trim();
    }

    /** "right now you're near X" / "you were last seen near X at 10:40 AM"; null without an area. */
    static String place(Whereabouts where, long now, ZoneId zone, boolean tamil) {
        if (where == null || where.state != Whereabouts.State.AREA || where.area == null || where.area.isEmpty()) return null;
        long age = now - where.timeMs;
        if (age <= CURRENT_MS) {
            return tamil ? "இப்போது நீங்கள் " + where.area + " அருகில் இருக்கிறீர்கள்" : "right now you're near " + where.area;
        }
        String when = when(where.timeMs, now, zone, tamil);
        return tamil ? "கடைசியாக " + when + " " + where.area + " அருகில் இருந்தீர்கள்"
                : "you were last seen near " + where.area + " " + when;
    }

    /** Why there's no place, as one or two sentences. */
    static String noPlace(Whereabouts where, boolean tamil) {
        Whereabouts.State s = where == null ? Whereabouts.State.NO_FIX : where.state;
        switch (s) {
            case NO_AREA_NAME:
                return tamil ? "உங்கள் இருப்பிடம் கிடைத்தது, ஆனால் இணையம் இல்லாததால் பகுதியின் பெயரைப் பார்க்க முடியவில்லை."
                        : "I have your position, but I couldn't look up the area name without the internet.";
            case LOCATION_OFF:
                return tamil ? "இருப்பிடம் (Location) அணைக்கப்பட்டுள்ளது, நீங்கள் எங்கே இருக்கிறீர்கள் என்று இதுவரை நான் பார்க்கவில்லை."
                        : "Location is switched off, and I haven't seen where you are before.";
            case NO_PERMISSION:
                return tamil ? "இருப்பிட அனுமதி இல்லாததால் நீங்கள் எங்கே இருக்கிறீர்கள் என்று பார்க்க முடியவில்லை."
                        : "I can't tell where you are because Jarvis doesn't have location permission yet.";
            case NO_FIX:
            default:
                return tamil ? "இப்போது உங்கள் இருப்பிடத்தைப் பெற முடியவில்லை."
                        : "I couldn't get your location just now.";
        }
    }

    /** "at 10:40 AM", "yesterday at 9:15 PM", "on 3 Nov at 6:05 PM". */
    static String when(long timeMs, long now, ZoneId zone, boolean tamil) {
        LocalDateTime t = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(timeMs), zone);
        LocalDate today = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone).toLocalDate();
        String clock = t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH));
        LocalDate d = t.toLocalDate();
        if (d.equals(today)) return tamil ? "இன்று " + clock + " மணிக்கு" : "at " + clock;
        if (d.equals(today.minusDays(1))) return tamil ? "நேற்று " + clock + " மணிக்கு" : "yesterday at " + clock;
        String date = t.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH));
        return tamil ? date + " அன்று " + clock + " மணிக்கு" : "on " + date + " at " + clock;
    }

    // ------------------------------------------------------------------ helpers

    /** "a, b and c". */
    static String join(List<String> parts, boolean tamil) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        String and = tamil ? ", " : " and ";
        return String.join(", ", parts.subList(0, parts.size() - 1)) + and + parts.get(parts.size() - 1);
    }

    static String capitalize(String s) {
        return s == null || s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String lowerFirst(String s) {
        if (s == null || s.length() < 2 || Character.isUpperCase(s.charAt(1))) return s;
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
