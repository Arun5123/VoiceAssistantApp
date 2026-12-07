package com.example.voiceassistant.features.wishes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Writes short, warm, personal wishes: the person's name or kin nickname ("Amma"), a tone that fits
 * the relation (a mother, a wife, a brother, a friend, a boss) and the years when they're known
 * ("Happy 25th anniversary"). Two or three variants per occasion, English or Tamil. Pure Java.
 */
public final class WishWriter {
    private WishWriter() {}

    /** Who the wish is for. */
    public static final class Recipient {
        /** What to call them: "Amma", "Ravi". */
        public final String address;
        public final Relation.Tone tone;
        /** Age they turn / years married, or -1. */
        public final int years;

        public Recipient(String address, Relation.Tone tone, int years) {
            this.address = address == null ? "" : address.trim();
            this.tone = tone == null ? Relation.Tone.FRIEND : tone;
            this.years = years;
        }
    }

    /** Variants, best first. Never empty. */
    public static List<String> drafts(Occasion occasion, Recipient r, boolean tamil) {
        Occasion o = occasion == null ? Occasion.BIRTHDAY : occasion;
        return tamil ? tamil(o, r) : english(o, r);
    }

    /** "1st", "2nd", "23rd", "11th". */
    public static String ordinal(int n) {
        int mod100 = n % 100;
        if (mod100 >= 11 && mod100 <= 13) return n + "th";
        switch (n % 10) {
            case 1: return n + "st";
            case 2: return n + "nd";
            case 3: return n + "rd";
            default: return n + "th";
        }
    }

    // ------------------------------------------------------------------ English

    private static List<String> english(Occasion o, Recipient r) {
        String n = r.address.isEmpty() ? "" : ", " + r.address;
        String name = r.address.isEmpty() ? "you" : r.address;
        List<String> out = new ArrayList<>();
        switch (o) {
            case BIRTHDAY: {
                // Ages only for the young and for friends; nobody wants their mother's age announced.
                boolean sayAge = r.years > 0 && (r.tone == Relation.Tone.CHILD || (r.tone == Relation.Tone.FRIEND && r.years <= 30));
                String happy = sayAge ? "Happy " + ordinal(r.years) + " birthday" : "Happy birthday";
                switch (r.tone) {
                    case ELDER:
                        out.add(happy + n + "! Thank you for all the love and care you've given me. Wishing you good health and lots of happiness today and always.");
                        out.add(happy + n + "! You mean the world to me. Have a lovely, relaxed day, and take care of yourself.");
                        break;
                    case SPOUSE:
                        out.add(happy + n + "! Every year with you is my favourite one. Can't wait to celebrate you today. Love you.");
                        out.add(happy + n + "! Thank you for making every day better. Here's to many more together.");
                        break;
                    case SIBLING:
                        out.add(happy + n + "! Lucky to have you in my corner, always. Have a fantastic day and a brilliant year ahead!");
                        out.add(happy + n + "! Hope today is full of fun, cake and everything you love. Let's celebrate soon!");
                        break;
                    case CHILD:
                        out.add(happy + n + "! I'm so proud of you. Have the best day ever!");
                        out.add(happy + n + "! Wishing you lots of fun, laughter and a wonderful year ahead. Love you!");
                        break;
                    case FORMAL:
                        out.add("Wishing you a very happy birthday" + n + ". Hope you have a wonderful day and a great year ahead.");
                        out.add("Many happy returns of the day" + n + ". Wishing you good health and success.");
                        break;
                    default:
                        out.add(happy + n + "! Hope this year brings you loads of happiness and plenty of reasons to smile. Let's catch up soon!");
                        out.add("Many happy returns of the day" + n + "! Have a great one, and enjoy every bit of it.");
                        out.add(happy + n + "! Wishing you a brilliant year ahead. Have a blast today!");
                }
                break;
            }
            case ANNIVERSARY: {
                String happy = r.years > 0 ? "Happy " + ordinal(r.years) + " anniversary" : "Happy anniversary";
                switch (r.tone) {
                    case SPOUSE:
                        out.add(happy + n + "! Thank you for every single day together. I love you more than ever.");
                        out.add(happy + n + "! Best decision of my life. Here's to many more years together.");
                        break;
                    case ELDER:
                        out.add(happy + n + "! Your love for each other inspires all of us. Wishing you both good health and many more happy years together.");
                        out.add(happy + n + "! Have a lovely day together, you both deserve it.");
                        break;
                    case FORMAL:
                        out.add("Wishing you both a very happy anniversary" + n + ". Many more happy years together.");
                        break;
                    default:
                        out.add(happy + n + "! Wishing you both lots of love and many more happy years together.");
                        out.add(happy + n + "! You two are the best. Have a wonderful day together!");
                }
                break;
            }
            case GOOD_NIGHT:
                switch (r.tone) {
                    case ELDER:
                        out.add("Good night" + n + ". Sleep well and rest properly, okay? Talk to you tomorrow. Take care.");
                        out.add("Good night" + n + ". Don't stay up late. Love you, take care.");
                        break;
                    case SPOUSE:
                        out.add("Good night" + n + ". Sleep tight and sweet dreams. Love you.");
                        out.add("Good night" + n + ". Can't wait to see you tomorrow. Sleep well.");
                        break;
                    case FORMAL:
                        out.add("Good night" + n + ". Have a restful evening.");
                        break;
                    default:
                        out.add("Good night" + n + "! Sleep well, and have a great day tomorrow.");
                        out.add("Good night" + n + ". Rest well, talk tomorrow!");
                }
                break;
            case GOOD_MORNING:
                switch (r.tone) {
                    case ELDER:
                        out.add("Good morning" + n + "! Hope you slept well. Have a lovely day, and don't forget to eat on time.");
                        break;
                    case SPOUSE:
                        out.add("Good morning" + n + "! Have a beautiful day. Thinking of you.");
                        break;
                    case FORMAL:
                        out.add("Good morning" + n + ". Wishing you a productive day.");
                        break;
                    default:
                        out.add("Good morning" + n + "! Hope you have a great day ahead.");
                }
                out.add("Good morning" + n + "! Wishing you a happy, easy day.");
                break;
            case CONGRATS:
                if (r.tone == Relation.Tone.FORMAL) {
                    out.add("Congratulations" + n + "! Very well deserved. Wishing you continued success.");
                } else {
                    out.add("Congratulations" + n + "! So happy for you, you really deserve this. Let's celebrate soon!");
                    out.add("Congrats" + n + "! Proud of you. This is just the beginning.");
                }
                break;
            case GET_WELL:
                if (r.tone == Relation.Tone.ELDER) {
                    out.add("Hi" + n + ", please take proper rest and take your medicines on time. Get well soon. I'm here if you need anything.");
                } else {
                    out.add("Hi" + n + ", heard you're not well. Take good rest and get well soon. Let me know if you need anything.");
                    out.add("Get well soon" + n + "! Rest up, drink plenty of water, and feel better.");
                }
                break;
            case THANKS:
                out.add("Thank you so much" + n + ". It really means a lot to me.");
                out.add("Thanks a lot" + n + "! Really appreciate it.");
                break;
            case MISS_YOU:
                out.add("Hey" + n + ", just wanted to say I miss you. Let's talk soon. Take care.");
                out.add("Missing you" + n + ". Hope you're doing well. Will call you soon.");
                break;
            case LOVE:
            default:
                out.add("Hey" + n + ", just wanted to say I love you. Take care.");
                out.add("Love you" + n + "! Thinking of you.");
        }
        if (out.isEmpty()) out.add("Thinking of " + name + ".");
        return out;
    }

    // ------------------------------------------------------------------ Tamil

    private static List<String> tamil(Occasion o, Recipient r) {
        String n = r.address.isEmpty() ? "" : " " + r.address;
        List<String> out = new ArrayList<>();
        switch (o) {
            case BIRTHDAY:
                switch (r.tone) {
                    case ELDER:
                        out.add("இனிய பிறந்தநாள் வாழ்த்துகள்" + n + "! எனக்காக நீங்கள் செய்யும் எல்லாவற்றுக்கும் நன்றி. எப்போதும் ஆரோக்கியமாகவும் சந்தோஷமாகவும் இருங்கள்.");
                        out.add("பிறந்தநாள் வாழ்த்துகள்" + n + "! நீங்கள் தான் எனக்கு எல்லாம். இன்று நிம்மதியாக சந்தோஷமாக கொண்டாடுங்கள்.");
                        break;
                    case SPOUSE:
                        out.add("இனிய பிறந்தநாள் வாழ்த்துகள்" + n + "! உன்னுடன் இருக்கும் ஒவ்வொரு வருடமும் எனக்கு ஸ்பெஷல். இன்று உன்னைக் கொண்டாடக் காத்திருக்கிறேன்.");
                        out.add("பிறந்தநாள் வாழ்த்துகள்" + n + "! என் வாழ்க்கையை அழகாக்குவதற்கு நன்றி. லவ் யூ.");
                        break;
                    case FORMAL:
                        out.add("இனிய பிறந்தநாள் வாழ்த்துகள்" + n + ". இந்த ஆண்டு உங்களுக்கு ஆரோக்கியமும் வெற்றியும் நிறைந்ததாக இருக்கட்டும்.");
                        break;
                    default:
                        out.add("இனிய பிறந்தநாள் வாழ்த்துகள்" + n + "! இந்த வருடம் முழுக்க சந்தோஷமும் நல்ல விஷயங்களும் நிறைய வரட்டும். சீக்கிரம் சந்தித்து கொண்டாடலாம்!");
                        out.add("பிறந்தநாள் வாழ்த்துகள்" + n + "! இன்றைய நாள் சூப்பரா இருக்கட்டும். என்ஜாய் பண்ணுங்க!");
                }
                break;
            case ANNIVERSARY: {
                String years = r.years > 0 ? r.years + "-வது " : "";
                if (r.tone == Relation.Tone.SPOUSE) {
                    out.add("இனிய " + years + "திருமண நாள் வாழ்த்துகள்" + n + "! உன்னுடன் இருக்கும் ஒவ்வொரு நாளுக்கும் நன்றி. லவ் யூ.");
                    out.add("திருமண நாள் வாழ்த்துகள்" + n + "! என் வாழ்க்கையின் சிறந்த முடிவு நீ தான்.");
                } else {
                    out.add("இனிய " + years + "திருமண நாள் வாழ்த்துகள்" + n + "! நீங்கள் இருவரும் இன்னும் பல ஆண்டுகள் சந்தோஷமாக வாழ வாழ்த்துகிறேன்.");
                    out.add("திருமண நாள் வாழ்த்துகள்" + n + "! இன்று இருவரும் சந்தோஷமாக கொண்டாடுங்கள்.");
                }
                break;
            }
            case GOOD_NIGHT:
                out.add(r.tone == Relation.Tone.ELDER
                        ? "இனிய இரவு வணக்கம்" + n + ". நன்றாகத் தூங்குங்கள், நாளை பேசலாம். உடம்பைப் பார்த்துக்கோங்க."
                        : "குட் நைட்" + n + "! நன்றாகத் தூங்கு, நாளை பேசலாம்.");
                out.add("இனிய இரவு" + n + ". நிம்மதியாகத் தூங்குங்கள்.");
                break;
            case GOOD_MORNING:
                out.add(r.tone == Relation.Tone.ELDER
                        ? "காலை வணக்கம்" + n + "! நன்றாகத் தூங்கினீர்களா? நேரத்துக்கு சாப்பிடுங்கள், இன்றைய நாள் நல்லபடியாக இருக்கட்டும்."
                        : "குட் மார்னிங்" + n + "! இன்றைய நாள் சூப்பரா இருக்கட்டும்.");
                out.add("காலை வணக்கம்" + n + "! இனிய நாளாக அமையட்டும்.");
                break;
            case CONGRATS:
                out.add("வாழ்த்துகள்" + n + "! ரொம்ப சந்தோஷமா இருக்கு, உங்களுக்கு இது தகுதியானது. சீக்கிரம் கொண்டாடலாம்!");
                out.add("மனமார்ந்த வாழ்த்துகள்" + n + "! உங்களை நினைத்து பெருமையாக இருக்கிறது.");
                break;
            case GET_WELL:
                out.add(n.isEmpty() ? "சீக்கிரம் குணமாகுங்கள். நன்றாக ஓய்வெடுங்கள், ஏதாவது வேண்டுமென்றால் சொல்லுங்கள்."
                        : r.address + ", சீக்கிரம் குணமாகுங்கள். நன்றாக ஓய்வெடுங்கள், ஏதாவது வேண்டுமென்றால் சொல்லுங்கள்.");
                out.add("உடம்பைப் பார்த்துக்கோங்க" + n + ". சீக்கிரம் சரியாகிவிடும்.");
                break;
            case THANKS:
                out.add("ரொம்ப நன்றி" + n + ". இது எனக்கு ரொம்ப முக்கியம்.");
                out.add("மனமார்ந்த நன்றி" + n + "!");
                break;
            case MISS_YOU:
                out.add(n.isEmpty() ? "உங்களை ரொம்ப மிஸ் பண்றேன். சீக்கிரம் பேசலாம்."
                        : r.address + ", உங்களை ரொம்ப மிஸ் பண்றேன். சீக்கிரம் பேசலாம், உடம்பைப் பார்த்துக்கோங்க.");
                break;
            case LOVE:
            default:
                out.add(n.isEmpty() ? "லவ் யூ! உங்களை நினைத்துக்கொண்டிருக்கிறேன்." : r.address + ", லவ் யூ! உங்களை நினைத்துக்கொண்டிருக்கிறேன்.");
        }
        return out;
    }

    // ------------------------------------------------------------------ on-device AI (optional)

    public static final String AI_SYSTEM = "You write one short, warm, personal message that a person sends to someone close. "
            + "Plain text only, one to three sentences, no hashtags, no quotes, no emojis, no signature.";

    public static String aiPrompt(Occasion o, Recipient r, Relation relation) {
        String who = relation == Relation.NONE ? "a friend" : "my " + relation.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        String years = r.years > 0 ? (o == Occasion.ANNIVERSARY ? " It's our/their " + ordinal(r.years) + " anniversary." : "") : "";
        return "Write a " + (o == null ? "birthday" : o.english) + " message to " + who + ", whom I call \"" + r.address + "\"."
                + years + " Start by addressing them as " + r.address + ". Warm and personal, not generic.";
    }

    /** The model's text if it's a usable message, else null. */
    public static String cleanAi(String text, String address) {
        if (text == null) return null;
        String t = text.trim().replaceAll("^(?:Sure|Here(?:'s| is))[^:\\n]*:\\s*", "").replaceAll("[\"“”]", "").trim();
        int nl = t.indexOf("\n\n");
        if (nl > 0) t = t.substring(0, nl).trim();
        if (t.length() < 15 || t.length() > 320) return null;
        if (!address.isEmpty() && !t.toLowerCase(Locale.ROOT).contains(address.toLowerCase(Locale.ROOT))) return null;
        return t;
    }
}
