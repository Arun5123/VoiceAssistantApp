package com.example.voiceassistant.features.callanswer;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Everything Jarvis says to the caller or writes down about the call. Pure; English and Tamil. No placeholder tokens. */
public final class AnswerText {
    private AnswerText() {}

    /** Said instead of a name when the caller is not a saved contact, or the owner set no name (S4 / D2, batch 15). */
    static final String FALLBACK_EN = "the person you called";
    static final String FALLBACK_TA = "நீங்கள் அழைத்தவர்";
    static final int SAID_MAX = 300;

    /**
     * The name a caller may hear or read: the owner's name only for a saved contact, otherwise "" (every line then says
     * "the person you called"). Unknown callers never hear or read the owner's name (rule R7).
     */
    public static String nameForCaller(String ownerName, boolean savedContact) {
        if (!savedContact || ownerName == null) return "";
        return ownerName.trim();
    }

    /** The owner's name for speech, or the fallback. */
    static String owner(String name, boolean ta) {
        String n = name == null ? "" : name.trim();
        if (!n.isEmpty()) return n;
        return ta ? FALLBACK_TA : FALLBACK_EN;
    }

    static boolean hasName(String name) {
        return name != null && !name.trim().isEmpty();
    }

    private static String possessive(String o) {
        return o.endsWith("s") ? o + "'" : o + "'s";
    }

    /**
     * Says an automated assistant is speaking and that it is taking a message (rules R7, R8). {@code ownerName} must already
     * be filtered by {@link #nameForCaller}: "" for an unknown caller.
     * "Hi, this is Arun's automated assistant. Arun can't take your call right now, so I'm taking a short message. How may I help you?"
     */
    public static String greeting(String ownerName, boolean ta) {
        boolean named = hasName(ownerName);
        String o = owner(ownerName, ta);
        if (ta) {
            String who = named ? "இது " + o + " அவர்களின் தானியங்கி உதவியாளர். " : "இது ஒரு தானியங்கி உதவியாளர். ";
            return "வணக்கம், " + who + o + " இப்போது அழைப்பை எடுக்க முடியாது, அதனால் நான் ஒரு சிறு செய்தியைக் குறித்துக்கொள்கிறேன். நான் எப்படி உதவலாம்?";
        }
        String who = named ? "Hi, this is " + possessive(o) + " automated assistant. " + o : "Hi, this is an automated assistant. The person you called";
        return who + " can't take your call right now, so I'm taking a short message. How may I help you?";
    }

    /** The closing line after the caller spoke. */
    public static String closingHeard(String ownerName, boolean ta) {
        String o = owner(ownerName, ta);
        if (ta && !hasName(ownerName)) return "சரி, புரிந்துகொண்டேன். உங்கள் செய்தியைத் தெரிவிக்கிறேன். நன்றி, வணக்கம்.";
        if (ta) return "சரி, புரிந்துகொண்டேன். " + o + " வந்ததும் இதைச் சொல்கிறேன். நன்றி, வணக்கம்.";
        if (!hasName(ownerName)) return "Okay, I've understood. I'll pass your message on. Thank you, goodbye.";
        return "Okay, I've understood. I'll pass this to " + o + " when he's available. Thank you, goodbye.";
    }

    /** The closing line when nothing could be picked up from the caller. */
    public static String closingNothing(String ownerName, boolean ta) {
        String o = owner(ownerName, ta);
        if (ta && !hasName(ownerName)) return "மன்னிக்கவும், எனக்குப் புரியவில்லை. நீங்கள் அழைத்ததைத் தெரிவிக்கிறேன். நன்றி, வணக்கம்.";
        if (ta) return "மன்னிக்கவும், எனக்குப் புரியவில்லை. நீங்கள் அழைத்ததை " + o + "-இடம் சொல்கிறேன். நன்றி, வணக்கம்.";
        if (!hasName(ownerName)) return "Sorry, I couldn't catch that. I'll let them know you called. Thank you, goodbye.";
        return "Sorry, I couldn't catch that. I'll tell " + o + " that you called. Thank you, goodbye.";
    }

    /** The closing line when the muted mic could not hear the caller: ask for an SMS instead. */
    public static String closingSms(String ownerName, boolean ta) {
        if (ta) {
            return hasName(ownerName) ? "தயவுசெய்து உங்கள் செய்தியை " + owner(ownerName, true) + "-க்கு SMS-இல் அனுப்புங்கள், நான் தெரிவிக்கிறேன். நன்றி, வணக்கம்."
                    : "தயவுசெய்து உங்கள் செய்தியை இந்த எண்ணுக்கு SMS-இல் அனுப்புங்கள், நான் தெரிவிக்கிறேன். நன்றி, வணக்கம்.";
        }
        if (!hasName(ownerName)) return "Please send your message to this number by SMS, and I'll pass it on. Thank you, goodbye.";
        return "Please send your message to " + owner(ownerName, false) + " by SMS, and I'll pass it on. Thank you, goodbye.";
    }

    /**
     * The text sent to a caller Jarvis declined. {@code ownerName} filtered by {@link #nameForCaller}.
     * "Hi, this is Arun's automated assistant. Arun can't take your call right now. Please reply with your message and I'll pass it on."
     */
    public static String textBack(String ownerName, boolean ta) {
        boolean named = hasName(ownerName);
        String o = owner(ownerName, ta);
        if (ta) {
            String who = named ? "இது " + o + " அவர்களின் தானியங்கி உதவியாளர். " : "இது ஒரு தானியங்கி உதவியாளர். ";
            return "வணக்கம், " + who + o + " இப்போது உங்கள் அழைப்பை எடுக்க முடியாது. உங்கள் செய்தியை பதிலாக அனுப்புங்கள், நான் தெரிவிக்கிறேன்.";
        }
        String who = named ? "Hi, this is " + possessive(o) + " automated assistant. " + o : "Hi, this is an automated assistant. The person you called";
        return who + " can't take your call right now. Please reply with your message and I'll pass it on.";
    }

    /** Added to the call note when Jarvis asked the caller to send an SMS instead. */
    public static String smsAsked(String smsResult, boolean ta) {
        boolean sent = "sent".equals(smsResult);
        if (ta) return sent ? " SMS அனுப்பும்படி கேட்டு, எனக்கு SMS அனுப்பினேன்." : " SMS அனுப்பும்படி கேட்டேன்.";
        return sent ? " I asked them to send an SMS and texted them my number." : " I asked them to send an SMS.";
    }

    /** Call-note text for a call Jarvis declined and texted. */
    public static String textNote(String why, boolean texted, boolean ta) {
        String w = reasonWords(why, ta);
        if (ta) return "Jarvis அழைப்பை நிராகரித்தது (" + w + ")" + (texted ? " மற்றும் SMS அனுப்பியது." : "; SMS அனுப்ப முடியவில்லை.");
        return "Jarvis declined the call (" + w + ")" + (texted ? " and texted them." : "; the text could not be sent.");
    }

    /** The route reason in plain words. */
    public static String reasonWords(String why, boolean ta) {
        if (why == null) why = "";
        switch (why) {
            case "alwaysText": return ta ? "எப்போதும் SMS என்று அமைத்திருக்கிறீர்கள்" : "you set it to always text";
            case "silentMode": return ta ? "போன் சைலன்ட் அல்லது அதிர்வில் இருந்தது" : "the phone was on silent or vibrate";
            case "dnd": return ta ? "தொந்தரவு செய்யாதே இயங்கியது" : "Do Not Disturb was on";
            case "ownerSilenced": return ta ? "நீங்களே ஒலியை அடக்கினீர்கள்" : "you silenced it yourself";
            case "ownerNear": return ta ? "நீங்கள் போன் அருகில் இருந்தீர்கள்" : "you were using or near the phone";
            case "noise": return ta ? "சுற்றிலும் சத்தம் அதிகமாக இருந்தது" : "it was too noisy around the phone";
            case "headset": return ta ? "ஹெட்செட் இணைந்திருந்தது" : "a headset was connected";
            case "speakerUnconfirmed": return ta ? "ஸ்பீக்கரை உறுதிசெய்ய முடியவில்லை" : "I couldn't confirm the speaker";
            case "voiceHeldUntilTested": return ta ? "குரல் பதில் சோதிக்கப்படும் வரை தெரியாத எண்களுக்கு SMS மட்டும்"
                    : "unknown numbers get a text until voice answering is phone-tested";
            default: return ta ? "பாதுகாப்பான வழி" : "the safe route";
        }
    }

    /** Trims, collapses spaces and caps the length. */
    static String clean(String said) {
        if (said == null) return "";
        String s = said.replaceAll("\\s+", " ").trim();
        if (s.length() > SAID_MAX) s = s.substring(0, SAID_MAX).trim() + "...";
        return s;
    }

    /** What went into the call note and what "what did the last caller say" reads. */
    public static String noteText(String said, boolean heardSound, boolean hungUp, boolean ta) {
        String s = clean(said);
        String tail = hungUp ? (ta ? " அழைப்பாளர் இடையில் துண்டித்தார்." : " The caller hung up before I finished.") : "";
        if (!s.isEmpty()) {
            return (ta ? "Jarvis எடுத்தது. அழைப்பாளர் சொன்னது: \"" : "Jarvis answered. The caller said: \"") + s + "\"." + tail;
        }
        if (heardSound) {
            return (ta ? "Jarvis எடுத்தது. அழைப்பாளர் பேசினார், ஆனால் வார்த்தைகள் புரியவில்லை." : "Jarvis answered. The caller spoke but I couldn't make out the words.") + tail;
        }
        return (ta ? "Jarvis எடுத்தது. அழைப்பாளரிடமிருந்து எதுவும் கேட்கவில்லை." : "Jarvis answered. I heard nothing from the caller.") + tail;
    }

    /** What the caller said, alone, for the notification and the spoken answer. "" when nothing was understood. */
    static String saidOrBlank(String said) {
        return clean(said);
    }

    /** Notification {title, text}. On a locked phone nothing about the caller or their words is shown. */
    public static String[] notification(String who, String said, boolean locked, boolean ta) {
        if (locked) {
            return new String[]{ta ? "Jarvis ஒரு அழைப்பை எடுத்தது" : "Jarvis answered a call",
                    ta ? "திறந்த பிறகு \"கடைசி அழைப்பாளர் என்ன சொன்னார்\" என்று கேளுங்கள்." : "Unlock your phone and ask \"what did the last caller say\"."};
        }
        String s = clean(said);
        String w = who == null || who.trim().isEmpty() ? (ta ? "ஒரு எண்" : "a caller") : who.trim();
        if (ta) {
            return new String[]{"Jarvis " + w + " அழைப்பை எடுத்தது", s.isEmpty() ? "அவர் சொன்னது புரியவில்லை." : "\"" + s + "\""};
        }
        return new String[]{"Jarvis answered " + w, s.isEmpty() ? "I couldn't make out what they said." : "\"" + s + "\""};
    }

    /** True when the recogniser only heard Jarvis's own greeting come back through the speaker. */
    static boolean looksLikeEcho(String heard, String spoken) {
        if (heard == null || spoken == null) return false;
        Set<String> said = words(spoken);
        String[] hs = heard.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").trim().split("\\s+");
        int n = 0;
        int hit = 0;
        for (String w : hs) {
            if (w.isEmpty()) continue;
            n++;
            if (said.contains(w)) hit++;
        }
        return n >= 3 && hit * 10 >= n * 7;
    }

    private static Set<String> words(String s) {
        Set<String> out = new HashSet<>();
        for (String w : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").trim().split("\\s+")) if (!w.isEmpty()) out.add(w);
        return out;
    }

    /** Which permission is missing, for the reply when call answering is turned on. Empty when all are there. */
    static String missingPermissions(boolean answerCalls, boolean phoneState, boolean mic, boolean ta) {
        StringBuilder sb = new StringBuilder();
        if (!answerCalls) sb.append(ta ? "\"தொலைபேசி அழைப்புகளுக்கு பதிலளி\" " : "\"Answer phone calls\" ");
        if (!phoneState) sb.append(ta ? "\"தொலைபேசி நிலை\" " : "\"Phone\" ");
        if (!mic) sb.append(ta ? "\"மைக்ரோஃபோன்\" " : "\"Microphone\" ");
        String m = sb.toString().trim().replace("\" \"", "\", \"");
        if (m.isEmpty()) return "";
        return ta ? "இந்த அனுமதிகள் இல்லை: " + m + ". Jarvis அமைப்புகளில் கொடுங்கள்."
                : "I'm missing these permissions: " + m + ". Please allow them in the phone's app settings for Jarvis.";
    }
}
