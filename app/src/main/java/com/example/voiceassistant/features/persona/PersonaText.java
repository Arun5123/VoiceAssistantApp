package com.example.voiceassistant.features.persona;

import java.util.ArrayList;
import java.util.List;

/** What the help, tip and persona answers say (pure Java, English and Tamil; example phrases stay in English, the user can say them in Tamil too). */
public final class PersonaText {
    private PersonaText() {}

    private static String t(boolean ta, String tamil, String english) {
        return ta ? tamil : english;
    }

    private static String q(String phrase) {
        return "\"" + phrase + "\"";
    }

    public static String join(List<String> items, boolean ta) {
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        return String.join(", ", items.subList(0, items.size() - 1)) + (ta ? " மற்றும் " : " and ") + items.get(items.size() - 1);
    }

    /** "What can you do". */
    public static String overview(int mask, boolean firstTime, boolean ta) {
        List<String> names = new ArrayList<>();
        List<Catalogue.Area> areas = Catalogue.areas(mask);
        for (int i = 0; i < Math.min(8, areas.size()); i++) names.add(areas.get(i).title(ta));
        Catalogue.Area lead = areas.get(0);
        String en = "I can help with " + join(names, false) + ", and more. For examples, ask: what can you do for " + topicWord(lead) + ". "
                + "Or say show me something new, or tip of the day.";
        String tamil = "நான் " + join(names, true) + " ஆகியவற்றில் உதவ முடியும், இன்னும் பல உள்ளன. உதாரணங்களுக்கு \"what can you do for " + topicWord(lead) + "\" என்று கேளுங்கள். "
                + "அல்லது \"show me something new\", \"tip of the day\" என்று சொல்லுங்கள்.";
        if (firstTime) {
            en += " If you like, say give me a tour.";
            tamil += " விருப்பம் இருந்தால் \"give me a tour\" என்று சொல்லுங்கள்.";
        }
        return t(ta, tamil, en);
    }

    private static String topicWord(Catalogue.Area a) {
        switch (a) {
            case TRADE: return "trading";
            case DEV: return "developers";
            case EASY: return "simple mode";
            case DAY: return "my day";
            case TIME: return "reminders";
            case CALLS: return "messages";
            case HEALTH: return "health";
            case MEMORY: return "notes";
            case ANSWERS: return "learning";
            case TAMIL: return "the Tamil calendar";
            case PHONE: return "my phone";
            case PLACES: return "travel";
            case SAFETY: return "safety";
            case MEDIA: return "music";
            case FRIEND: return "friendship";
            default: return "money";
        }
    }

    public static final int PAGE = 4;

    /** One page (four examples) of an area; the last page says so. */
    public static String topic(Catalogue.Area area, int page, boolean ta) {
        List<Catalogue.Entry> es = Catalogue.in(area);
        int from = page * PAGE;
        if (from >= es.size()) from = 0;
        int to = Math.min(es.size(), from + PAGE);
        List<String> phrases = new ArrayList<>();
        for (int i = from; i < to; i++) phrases.add(q(es.get(i).phrase));
        String lead = from == 0 ? t(ta, area.ta + " பற்றி, இப்படிச் சொல்லுங்கள்: ", "For " + area.en + ", you can say: ")
                : t(ta, "மேலும்: ", "More: ");
        String more = to < es.size() ? t(ta, " இன்னும் வேண்டுமா?", " Want more?") : "";
        return lead + join(phrases, ta) + "." + more;
    }

    public static boolean hasMore(Catalogue.Area area, int page) {
        return (page + 1) * PAGE < Catalogue.in(area).size();
    }

    public static String unknownTopic(String topic, int mask, boolean ta) {
        List<String> names = new ArrayList<>();
        List<Catalogue.Area> areas = Catalogue.areas(mask);
        for (int i = 0; i < Math.min(6, areas.size()); i++) names.add(areas.get(i).title(ta));
        // The whole phrase, never a stray word: "my boss" stays "my boss"; nothing usable means no name at all.
        String name = topic == null ? "" : topic.trim().replaceAll("^(?:my|the|a|an|our|your|some)$", "").trim();
        if (name.isEmpty()) {
            return t(ta, "அதற்கான பட்டியல் என்னிடம் இல்லை. இவற்றைக் கேட்கலாம்: " + join(names, true) + ".",
                    "I don't have a list for that. You can ask about " + join(names, false) + ".");
        }
        return t(ta, "\"" + name + "\" பற்றிய பட்டியல் என்னிடம் இல்லை. இவற்றைக் கேட்கலாம்: " + join(names, true) + ".",
                "I don't have a list for " + name + ". You can ask about " + join(names, false) + ".");
    }

    public static String tip(Catalogue.Entry e, boolean ta) {
        return t(ta, "இன்றைய குறிப்பு, " + e.area.ta + ": \"" + e.phrase + "\" என்று சொல்லிப் பாருங்கள்.",
                "Tip for today, from " + e.area.en + ": try saying " + q(e.phrase) + ".");
    }

    public static String something(Catalogue.Entry e, boolean ta) {
        return t(ta, "புதிதாக ஒன்று, " + e.area.ta + ": \"" + e.phrase + "\" என்று சொல்லிப் பாருங்கள்.",
                "Here's one you haven't heard from me, from " + e.area.en + ": " + q(e.phrase) + ".");
    }

    public static String allSeen(boolean ta) {
        return t(ta, "எல்லா உதாரணங்களையும் ஒருமுறை சொல்லிவிட்டேன். மீண்டும் முதலிலிருந்து தொடங்குகிறேன்.", "I've shown you everything once, so I'll start over from the top.");
    }

    public static String howTo(List<Catalogue.Entry> es, boolean ta) {
        if (es.isEmpty()) {
            return t(ta, "அதற்கான வழி என்னிடம் தெரியவில்லை. \"what can you do\" என்று கேட்டால் பகுதிகளைச் சொல்கிறேன்.",
                    "I couldn't find a way to ask that. Say what can you do and I'll go through the areas.");
        }
        List<String> phrases = new ArrayList<>();
        for (Catalogue.Entry e : es) phrases.add(q(e.phrase));
        return t(ta, "இப்படிச் சொல்லுங்கள்: " + join(phrases, true) + ".", "You can say: " + join(phrases, false) + ".");
    }

    // ------------------------------------------------------------------ personas

    public static String personaOn(int persona, boolean ta) {
        switch (persona) {
            case Persona.DEVELOPER:
                return t(ta, "சரி, உங்களை டெவலப்பராக வைத்துக்கொள்கிறேன். \"give me my stand-up\" அல்லது \"add task: review the PR\" என்று சொல்லிப் பாருங்கள். முழு பட்டியலுக்கு \"what can you do for developers\".",
                        "Got it, I'll treat you as a developer. Try " + q("give me my stand-up") + " or " + q("add task: review the PR") + ". For the full list ask what can you do for developers.");
            case Persona.TRADER:
                return t(ta, "சரி, உங்களை டிரேடராக வைத்துக்கொள்கிறேன். \"how is the market\" அல்லது \"tell me when Reliance crosses 3000\" என்று சொல்லிப் பாருங்கள். நான் ஆர்டர் போட மாட்டேன், தகவல் மட்டும் தருவேன். முழு பட்டியலுக்கு \"what can you do for trading\".",
                        "Got it, I'll treat you as a trader. Try " + q("how is the market") + " or " + q("tell me when Reliance crosses 3000") + ". I only give information, I never place orders. For the full list ask what can you do for trading.");
            default:
                return t(ta, "சரி, எளிமையாகப் பேசுகிறேன்: சின்ன வாக்கியங்கள், பழகிய வார்த்தைகள். பெரிய பொத்தான் திரையைக் காட்டட்டுமா?",
                        "Okay, I'll keep it simple: short sentences and everyday words. Shall I show the big-button screen?");
        }
    }

    public static String personaOff(int persona, boolean ta) {
        String n = Persona.name(persona, ta);
        if (persona == Persona.SIMPLE) return t(ta, "சரி, எளிய முறையை நிறுத்திவிட்டேன். வழக்கம்போல் பேசுகிறேன்.", "Okay, simple mode is off. I'll talk the normal way.");
        return t(ta, "சரி, இனி உங்களை " + n + " ஆக வைத்துக்கொள்ள மாட்டேன்.", "Okay, I won't treat you as a " + n + " any more.");
    }

    public static String simpleOffHint(boolean ta) {
        return t(ta, "எளிய முறையை நிறுத்த \"stop speaking simply\" என்று சொல்லுங்கள்.", "To stop simple mode, say stop speaking simply.");
    }

    public static String show(int mask, boolean simple, boolean ta) {
        List<String> on = new ArrayList<>();
        if ((mask & Persona.DEVELOPER) != 0) on.add(Persona.name(Persona.DEVELOPER, ta));
        if ((mask & Persona.TRADER) != 0) on.add(Persona.name(Persona.TRADER, ta));
        if (simple) on.add(Persona.name(Persona.SIMPLE, ta));
        if (on.isEmpty()) {
            return t(ta, "இன்னும் எதுவும் தேர்வு செய்யவில்லை. \"I'm a developer\", \"I'm a trader\" அல்லது \"keep it simple\" என்று சொல்லுங்கள்.",
                    "Nothing is chosen yet. Say I'm a developer, I'm a trader, or keep it simple.");
        }
        return t(ta, "நீங்கள்: " + join(on, true) + ". உதவிப் பட்டியலும் குறிப்புகளும் இவற்றை முதலில் காட்டும்.",
                "You're set up as: " + join(on, false) + ". Help and tips show these first.");
    }

    // ------------------------------------------------------------------ the tour

    public static String tourStart(boolean ta) {
        return t(ta, "வணக்கம், நான் ஜார்விஸ். ஒரு நிமிடச் சுற்றுலா. முதலில், உங்களுக்கு எது பொருந்தும்? டெவலப்பர், டிரேடர், எளிமை, ஒன்றுக்கு மேல், அல்லது இல்லை என்று சொல்லுங்கள்.",
                "Hi, I'm Jarvis. A one-minute tour. First, what suits you? Say developer, trader, simple, more than one, or none.");
    }

    public static String tourEveryone(boolean ta) {
        return t(ta, "எல்லோருக்கும்: \"brief me\" காலை நிலவரம். \"remind me to call Amma at 6\" நினைவூட்டல். \"plan the rest of my day\" மீதி நாளின் திட்டம். \"anything I forgot\" விடுபட்டது. தொடரலாமா?",
                "For everyone: " + q("brief me") + " for your morning. " + q("remind me to call Amma at 6") + " for reminders. " + q("plan the rest of my day") + " for what's left. "
                        + q("anything I forgot") + " before bed. Shall I go on?");
    }

    public static String tourFriend(int mask, boolean ta) {
        String own;
        if ((mask & Persona.DEVELOPER) != 0) own = t(ta, "டெவலப்பருக்கு: \"log work: fixed the login bug\", \"what's on my plate\". ", "For developers: " + q("log work: fixed the login bug") + ", " + q("what's on my plate") + ". ");
        else if ((mask & Persona.TRADER) != 0) own = t(ta, "டிரேடருக்கு: \"top gainers and losers\", \"log trade\". ", "For traders: " + q("top gainers and losers") + ", " + q("log trade: bought 50 Tata Power at 410") + ". ");
        else if ((mask & Persona.SIMPLE) != 0) own = t(ta, "எளிய முறைக்கு: \"explain this letter\", \"is this message a scam\". ", "For simple mode: " + q("explain this letter") + ", " + q("is this message a scam") + ". ");
        else own = "";
        return own + t(ta, "நண்பராகவும் இருப்பேன்: \"talk to me\", \"I'm sad\", \"I have an interview tomorrow\". தொடரலாமா?",
                "I'm also a friend: " + q("talk to me") + ", " + q("I'm sad") + ", " + q("I have an interview tomorrow") + ". Shall I go on?");
    }

    public static String tourEnd(boolean ta) {
        // Batch 12 (decision 18): the tour says honestly what is still waiting for the user's own test (from the claim ledger).
        String honest = com.example.voiceassistant.features.datareview.Capabilities.tourLine(ta);
        return t(ta, "அவ்வளவுதான். " + honest + " எப்போது வேண்டுமானாலும் \"what can you do\", \"show me something new\", \"tip of the day\" அல்லது \"what do you remember about me\" என்று கேளுங்கள்.",
                "That's the tour. " + honest + " Any time, ask what can you do, show me something new, tip of the day, or what do you remember about me.");
    }

    public static String tourStopped(boolean ta) {
        return t(ta, "சரி, சுற்றுலாவை முடித்துக்கொள்கிறேன். \"give me a tour\" என்று சொன்னால் மீண்டும் தொடங்கும்.", "Okay, I'll stop the tour. Say give me a tour to start it again.");
    }

    public static String tourOffer(boolean ta) {
        return t(ta, "ஒரு நிமிடச் சுற்றுலா வேண்டுமா?", "Would you like a one-minute tour?");
    }
}
