package com.example.voiceassistant.assist;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Rule-based replies for an incoming message. {@link #tamil} gives two or three short, natural
 * Tamil sentences for a Tamil message ("எங்கே இருக்கிறாய்?" -> "வந்துகொண்டிருக்கிறேன், சீக்கிரம்
 * வந்துவிடுவேன்."); English messages are answered by {@link ReplyWriter}. {@link #suggest} keeps the
 * old one-line quick replies.
 */
public final class ReplySuggester {
    private ReplySuggester() {}

    public static List<String> suggest(String message, boolean tamil) {
        String m = message == null ? "" : message.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (m.matches(".*\\b(where are you|where r u|enga irukka)\\b.*") || m.contains("எங்கே இருக்க") || m.contains("எங்க இருக்க")) {
            add(out, tamil, "வந்துகொண்டிருக்கிறேன், சீக்கிரம் வருவேன்.", "I'm on my way, will be there soon.");
            add(out, tamil, "வீட்டில் இருக்கிறேன்.", "I'm at home.");
            add(out, tamil, "வேலையில் இருக்கிறேன், பிறகு அழைக்கிறேன்.", "I'm at work, I'll call you later.");
        } else if (m.matches(".*\\b(call me|can you call|call back)\\b.*") || m.contains("கால் பண்ணு") || m.contains("அழை")) {
            add(out, tamil, "சரி, இப்போதே அழைக்கிறேன்.", "Sure, I'll call you now.");
            add(out, tamil, "ஒரு மணி நேரத்தில் அழைக்கிறேன்.", "I'll call you in an hour.");
            add(out, tamil, "இப்போது பேச முடியாது, மெசேஜ் பண்ணுங்க.", "Can't talk right now, please text me.");
        } else if (m.matches(".*\\b(thanks|thank you|thx)\\b.*") || m.contains("நன்றி")) {
            add(out, tamil, "பரவாயில்லை!", "You're welcome!");
            add(out, tamil, "மகிழ்ச்சி!", "Happy to help!");
            add(out, tamil, "எப்போதும் உதவுவேன்.", "Anytime!");
        } else if (m.matches(".*\\b(good morning|gm)\\b.*") || m.contains("காலை வணக்கம்")) {
            add(out, tamil, "காலை வணக்கம்!", "Good morning!");
            add(out, tamil, "இனிய நாளாக அமையட்டும்!", "Good morning, have a great day!");
        } else if (m.matches(".*\\b(good night|gn)\\b.*") || m.contains("இனிய இரவு")) {
            add(out, tamil, "இனிய இரவு!", "Good night!");
            add(out, tamil, "நன்றாக தூங்குங்கள்!", "Good night, sleep well!");
        } else if (m.matches(".*\\b(happy birthday|congrats|congratulations)\\b.*") || m.contains("வாழ்த்து")) {
            add(out, tamil, "மிக்க நன்றி!", "Thank you so much!");
            add(out, tamil, "உங்கள் வாழ்த்துக்கு நன்றி!", "Thanks a lot for your wishes!");
        } else if (m.matches(".*\\b(sorry|apologies)\\b.*") || m.contains("மன்னிக்கவும்")) {
            add(out, tamil, "பரவாயில்லை.", "No problem at all.");
            add(out, tamil, "கவலைப்பட வேண்டாம்.", "Don't worry about it.");
        } else if (m.matches(".*\\b(free|available|meet|come)\\b.*\\?.*") || m.contains("வர முடியுமா") || m.contains("ஃப்ரீயா")) {
            add(out, tamil, "சரி, வருகிறேன்.", "Yes, I'm available.");
            add(out, tamil, "இன்று முடியாது, நாளை பார்க்கலாமா?", "Not today, can we do tomorrow?");
            add(out, tamil, "எந்த நேரம்?", "What time works for you?");
        } else if (m.trim().endsWith("?") || m.matches("^(what|when|where|who|why|how|can|could|will|is|are|do|did)\\b.*")
                || m.contains("ா?") || m.contains("என்ன")) {
            add(out, tamil, "ஆம்.", "Yes.");
            add(out, tamil, "இல்லை.", "No.");
            add(out, tamil, "சரிபார்த்து சொல்கிறேன்.", "Let me check and get back to you.");
        } else {
            add(out, tamil, "சரி.", "Okay.");
            add(out, tamil, "நன்றி!", "Thanks!");
            add(out, tamil, "பிறகு பேசலாம்.", "Talk to you later.");
        }
        return out;
    }

    /**
     * Two or three full Tamil replies to a Tamil message, best first: they answer what was said
     * (accept / decline / ask) in plain, correct, polite Tamil.
     */
    public static List<String> tamil(String message) {
        String m = message == null ? "" : message.toLowerCase(Locale.ROOT).trim();
        boolean asks = m.endsWith("?") || has(m, "ா?", "ா ?", "என்ன", "எப்போ", "எப்ப", "எங்க", "எங்கே", "ஏன்", "யார்", "எத்தனை", "முடியுமா");
        List<String> out = new ArrayList<>();
        if (has(m, "இறந்து", "இறந்த", "காலமான", "மறைந்த", "இயற்கை எய்த", "அடக்கம்", "இறுதிச் சடங்கு", "இறுதி சடங்கு", "rip")) {
            out.add("ஆழ்ந்த இரங்கல்கள். உங்கள் குடும்பத்தினருக்கு என் அனுதாபங்கள்.");
            out.add("இந்தச் செய்தி மிகவும் வருத்தமாக இருக்கிறது. ஏதாவது உதவி வேண்டுமென்றால் சொல்லுங்கள்.");
            out.add("உங்களைக் கவனித்துக்கொள்ளுங்கள். எப்போது வேண்டுமானாலும் பேசலாம்.");
        } else if (has(m, "உடம்பு சரியில்ல", "உடல்நிலை சரியில்ல", "காய்ச்சல்", "ஜுரம்", "தலைவலி", "மருத்துவமனை", "ஆஸ்பத்திரி", "ஹாஸ்பிடல்", "விபத்து", "அடிபட்ட")) {
            out.add("அடடா, நன்றாக ஓய்வெடுங்கள். சீக்கிரம் குணமடைய வாழ்த்துகிறேன்.");
            out.add("ஏதாவது உதவி வேண்டுமா? தயங்காமல் சொல்லுங்கள்.");
            out.add("பெரிதாக ஒன்றும் இல்லையே? டாக்டரைப் பார்த்தீர்களா?");
        } else if (has(m, "பிறந்தநாள் வாழ்த்து", "பிறந்த நாள் வாழ்த்து", "திருமண நாள் வாழ்த்து", "happy birthday")) {
            out.add("மிக்க நன்றி! உங்கள் வாழ்த்து எனக்கு மிகவும் மகிழ்ச்சி தருகிறது.");
            out.add("நினைவு வைத்து வாழ்த்தியதற்கு நன்றி!");
            out.add("நன்றி! சீக்கிரம் சந்திக்கலாம்.");
        } else if (has(m, "பொங்கல்", "தீபாவளி", "புத்தாண்டு", "கிறிஸ்துமஸ்", "ரம்ஜான்", "பக்ரீத்", "ஓணம்", "விநாயகர் சதுர்த்தி", "நவராத்திரி")) {
            out.add("மிக்க நன்றி! உங்களுக்கும் உங்கள் குடும்பத்தினருக்கும் இனிய வாழ்த்துக்கள்.");
            out.add("நன்றி! உங்களுக்கும் இனிய நல்வாழ்த்துக்கள்.");
            out.add("நன்றி! பண்டிகையை மகிழ்ச்சியாகக் கொண்டாடுங்கள்.");
        } else if (has(m, "வாழ்த்து", "பாராட்டு", "சூப்பர்", "ஆல் தி பெஸ்ட்")) {
            out.add("மிக்க நன்றி! உங்கள் வாழ்த்துக்கு நன்றி.");
            out.add("நன்றி, இது எனக்கு மிகவும் ஊக்கமாக இருக்கிறது.");
            out.add("நன்றி! சீக்கிரம் கொண்டாடலாம்.");
        } else if (has(m, "நன்றி", "தேங்க்ஸ்", "thanks")) {
            out.add("பரவாயில்லை! எப்போது வேண்டுமானாலும் கேளுங்கள்.");
            out.add("இதில் என்ன இருக்கிறது, உதவ முடிந்ததில் மகிழ்ச்சி.");
            out.add("சந்தோஷம்! வேறு ஏதாவது வேண்டுமென்றால் சொல்லுங்கள்.");
        } else if (has(m, "மன்னிக்க", "மன்னித்து", "சாரி", "sorry")) {
            out.add("பரவாயில்லை, கவலைப்பட வேண்டாம்.");
            out.add("அதனால் ஒன்றும் இல்லை, விடுங்கள்.");
            out.add("சரி, சொன்னதற்கு நன்றி.");
        } else if (has(m, "எங்க இருக்க", "எங்கே இருக்க", "எங்க இருக்கீங்க", "எங்கே இருக்கிறீர்கள்", "எங்க இருக்கே")) {
            out.add("வந்துகொண்டிருக்கிறேன், சீக்கிரம் வந்துவிடுவேன்.");
            out.add("வீட்டில் தான் இருக்கிறேன். ஏதாவது வேண்டுமா?");
            out.add("கொஞ்சம் வேலையாக இருக்கிறேன், சிறிது நேரத்தில் அழைக்கிறேன்.");
        } else if (has(m, "எப்போ வருவ", "எப்ப வருவ", "எப்போது வருவ", "எத்தனை மணிக்கு வருவ", "கிளம்பிட்டியா", "கிளம்பிவிட்டாயா", "கிளம்பிட்டீங்களா", "எவ்வளவு நேரம்")) {
            out.add("கிளம்பிவிட்டேன், சீக்கிரம் வந்துவிடுவேன்.");
            out.add("கொஞ்சம் தாமதமாகும், மன்னிக்கவும். கிளம்பியதும் சொல்கிறேன்.");
            out.add("இன்னும் சிறிது நேரத்தில் கிளம்புகிறேன், வந்ததும் அழைக்கிறேன்.");
        } else if (has(m, "கால் பண்ணு", "கால் பண்ணுங்க", "போன் பண்ணு", "போன் பண்ணுங்க", "அழையுங்கள்", "அழைக்கவும்", "கூப்பிடு", "பேச முடியுமா")) {
            out.add("சரி, இப்போதே அழைக்கிறேன்.");
            out.add("கொஞ்சம் வேலையாக இருக்கிறேன், சிறிது நேரத்தில் அழைக்கிறேன்.");
            out.add("என்ன விஷயம்? அவசரம் என்றால் இங்கேயே சொல்லுங்கள்.");
        } else if (has(m, "கடன் தர", "கடன் கொடு", "கடனா", "கடன் வேண்டும்", "கடன் வேணும்") || (has(m, "பணம்", "காசு", "ரூபாய்", "₹")
                && has(m, "வேண்டும்", "வேணும்", "கொடுக்க முடியுமா", "தர முடியுமா", "குடுக்க முடியுமா", "தருவியா", "கொடுப்பியா"))) {
            // Asked to lend money: never promise it.
            out.add("பார்த்துவிட்டு உங்களுக்குச் சொல்கிறேன்.");
            out.add("மன்னிக்கவும், இப்போது என்னிடம் கொஞ்சம் கஷ்டமாக இருக்கிறது.");
            out.add("எப்போது தேவைப்படும்?");
        } else if (has(m, "பணம்", "காசு", "ரூபாய்", "கடன்", "ஜிபே", "gpay", "upi", "₹")) {
            out.add("சரி, பார்த்துவிட்டு சீக்கிரம் சரிசெய்கிறேன்.");
            out.add("தாமதத்திற்கு மன்னிக்கவும், விரைவில் கவனிக்கிறேன்.");
            out.add("விவரங்களை இன்னொரு முறை அனுப்ப முடியுமா?");
        } else if (has(m, "சாப்பிட்டியா", "சாப்பிட்டீங்களா", "சாப்பிட்டாயா", "சாப்டியா", "சாப்டீங்களா", "சாப்பிட்டீர்களா")) {
            out.add("சாப்பிட்டேன். நீங்கள் சாப்பிட்டீர்களா?");
            out.add("இன்னும் இல்லை, இப்போது சாப்பிடப் போகிறேன்.");
            out.add("இப்போதுதான் சாப்பிட்டேன், நீங்கள்?");
        } else if (has(m, "எப்படி இருக்க", "எப்படி இருக்கீங்க", "எப்படி இருக்கிறீர்கள்", "நலமா", "சௌக்கியமா")) {
            out.add("நான் நன்றாக இருக்கிறேன். நீங்கள் எப்படி இருக்கிறீர்கள்?");
            out.add("எல்லாம் நலம். வீட்டில் எல்லோரும் நலமா?");
            out.add("கொஞ்சம் வேலை அதிகம், ஆனால் நலமாக இருக்கிறேன்.");
        } else if (has(m, "என்ன பண்ற", "என்ன பண்றீங்க", "என்ன செய்கிறாய்", "என்ன செய்கிறீர்கள்", "என்ன பண்ணிட்டு")) {
            out.add("சும்மா தான் இருக்கிறேன். என்ன விஷயம்?");
            out.add("கொஞ்சம் வேலையாக இருக்கிறேன், பிறகு பேசலாமா?");
            out.add("இப்போதுதான் வேலை முடிந்தது. சொல்லுங்கள்.");
        } else if (has(m, "வந்துட்டேன்", "வந்துவிட்டேன்", "வந்து சேர்ந்தேன்", "சேர்ந்துவிட்டேன்", "வீட்டுக்கு வந்த", "ரீச் ஆயிட்டேன்")) {
            out.add("நல்லது, பத்திரமாகச் சேர்ந்ததில் மகிழ்ச்சி!");
            out.add("சரி, இப்போது நன்றாக ஓய்வெடுங்கள்.");
            out.add("சொன்னதற்கு நன்றி. பயணம் எப்படி இருந்தது?");
        } else if (has(m, "கிளம்பிட்டேன்", "கிளம்பிவிட்டேன்", "வந்துகிட்டு இருக்கேன்", "வந்துகொண்டிருக்கிறேன்", "வழியில் இருக்கிறேன்")) {
            out.add("சரி, பத்திரமாக வாருங்கள். காத்திருக்கிறேன்.");
            out.add("சரி, பக்கத்தில் வந்ததும் சொல்லுங்கள்.");
            out.add("நல்லது, சீக்கிரம் சந்திக்கலாம்!");
        } else if (has(m, "காலை வணக்கம்", "குட் மார்னிங்")) {
            out.add("காலை வணக்கம்! இன்றைய நாள் இனிதாக அமையட்டும்.");
            out.add("காலை வணக்கம்! நன்றாகத் தூங்கினீர்களா?");
            out.add("காலை வணக்கம், எப்படி இருக்கிறீர்கள்?");
        } else if (has(m, "இனிய இரவு", "குட் நைட்", "இரவு வணக்கம்")) {
            out.add("இனிய இரவு! நன்றாகத் தூங்குங்கள்.");
            out.add("இனிய இரவு, நாளை பேசலாம்.");
            out.add("சரி, நல்லபடியாக ஓய்வெடுங்கள்.");
        } else if (has(m, "வாங்கிட்டு", "வாங்கி வா", "வாங்கிக்கொண்டு", "வாங்கணும்", "வாங்க வேண்டும்", "வாங்கிடு", "வாங்கு", "கொண்டு வா", "எடுத்துட்டு வா")) {
            // "பால் வாங்கிட்டு வா" (buy milk on the way) is a request, not an invitation.
            out.add("சரி, மறக்காமல் வாங்கிக்கொண்டு வருகிறேன்.");
            out.add("சரி, வேறு ஏதாவது வேண்டுமா?");
            out.add("கொஞ்சம் தாமதமாகும், பரவாயில்லையா?");
        } else if (has(m, "வர முடியுமா", "வருவியா", "வருவீங்களா", "வருகிறாயா", "வருகிறீர்களா", "வரீங்களா", "வர்றியா", "போகலாமா", "போலாமா", "சந்திக்கலாமா", "பார்க்கலாமா")
                || hasWord(m, "வாங்க", "வா")) {
            out.add("கண்டிப்பாக வருகிறேன்!");
            out.add("மன்னிக்கவும், இந்த முறை வர முடியாது. அடுத்த முறை கண்டிப்பாக வருகிறேன்.");
            out.add("சரி, எத்தனை மணிக்கு, எங்கே?");
        } else if (has(m, "அனுப்பு", "அனுப்புங்க", "அனுப்ப முடியுமா", "ஷேர் பண்ணு")) {
            out.add("சரி, சிறிது நேரத்தில் அனுப்புகிறேன்.");
            out.add("இப்போது என்னிடம் இல்லை, கிடைத்ததும் அனுப்புகிறேன்.");
            out.add("எது வேண்டும் என்று சரியாகச் சொல்லுங்கள்.");
        } else if (m.matches("^(வணக்கம்|ஹாய்|ஹலோ|hi|hello)[\\s!.,]*$")) {
            out.add("வணக்கம்! எப்படி இருக்கிறீர்கள்?");
            out.add("வணக்கம்! என்ன விஷயம், சொல்லுங்கள்.");
            out.add("வணக்கம்! உங்களிடமிருந்து செய்தி வந்தது மகிழ்ச்சி.");
        } else if (asks) {
            out.add("ஆமாம், சரிதான்.");
            out.add("பார்த்துவிட்டு உங்களுக்குச் சொல்கிறேன்.");
            out.add("இல்லை, அப்படி இல்லை. ஏன் கேட்கிறீர்கள்?");
        } else {
            out.add("சரி, சொன்னதற்கு நன்றி!");
            out.add("புரிந்தது, பிறகு பேசலாம்.");
            out.add("சரி, பார்த்துவிட்டு சொல்கிறேன்.");
        }
        return out;
    }

    /** Whole Tamil words only: "வாங்க" (come) must not match "வாங்கிட்டு" (buy and bring). */
    private static boolean hasWord(String m, String... words) {
        for (String w : words) {
            if (java.util.regex.Pattern.compile("(?<![\\u0B80-\\u0BFF])" + java.util.regex.Pattern.quote(w) + "(?![\\u0B80-\\u0BFF])").matcher(m).find()) return true;
        }
        return false;
    }

    private static boolean has(String m, String... words) {
        for (String w : words) if (m.contains(w)) return true;
        return false;
    }

    private static void add(List<String> out, boolean tamil, String ta, String en) {
        out.add(tamil ? ta : en);
    }
}
