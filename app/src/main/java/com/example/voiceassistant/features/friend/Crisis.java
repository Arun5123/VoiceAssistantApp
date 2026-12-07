package com.example.voiceassistant.features.friend;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Recognises a user who talks about ending their life or hurting themselves, and what to say:
 * taken seriously, said plainly and warmly, with a real person to call. Never a joke, a quiz or a
 * web search. Pure.
 */
public final class Crisis {
    private Crisis() {}

    /** First-person statements only: "what is the suicide rate in India" stays a web question. */
    private static final Pattern STRONG = Pattern.compile(
            "\\b(?:kill(?:ing)? myself|end(?:ing)? my (?:own )?life|tak(?:e|ing) my (?:own )?life|commit(?:ting)? suicide|"
                    + "(?:hurt|harm|cut|hang|poison)(?:ing)? myself|self[ -]?harm|"
                    + "i(?:'m| am)? (?:feeling |feel )?suicidal|suicidal thoughts|thoughts? of suicide|thinking (?:of|about) suicide|"
                    + "i (?:want|wanna|wish|need|would like|just want|am going|'m going|feel like|have decided|decided|plan|am planning|'m planning)"
                    + " (?:to )?(?:die|dying|end it(?: all)?|ending it(?: all)?|end everything|ending everything|not exist|disappear forever|"
                    + "never wake up|not wake up|jump (?:off|from|in front)|drink poison|sleep forever)|"
                    + "i (?:don't|dont|do not|no longer) (?:want|wish|feel like|wanna) (?:to )?(?:live|living|be alive|exist|wake up)|"
                    + "i (?:can't|cant|cannot) (?:live|go on(?: living)?)(?: like this| any ?more| any longer)|"
                    + "i (?:can't|cant|cannot) go on\\b|"
                    + "(?:no|not any|don't have any|dont have any) (?:reason|point) (?:to|in) (?:live|living)|nothing (?:left )?to live for|"
                    + "(?:i wish|wish) i (?:was|were) (?:dead|never born|not born)|i (?:want|wanna) to be dead|"
                    + "(?:better off|be better) (?:dead|without me)|(?:everyone|they|you|world) (?:would|will|'d|is) (?:be )?better (?:off )?without me|"
                    + "i should (?:just )?(?:die|kill myself|end it)|(?:my )?life is not worth living|life (?:isn't|isnt|is not) worth (?:living|it)|"
                    + "i(?:'m| am) (?:going to|gonna) (?:die tonight|end it all|end my life|jump off|jump from|jump in front)|i (?:want|wanna) to (?:hang|poison|drown) myself|"
                    + "goodbye forever|this is my last (?:day|night|message))\\b");
    /** Figures of speech and other meanings that must not set off the crisis reply. */
    private static final Pattern IDIOM = Pattern.compile(
            "\\b(?:die|dying) (?:of|from|for|to|with) (?:laugh\\w*|laughter|embarrassment|shame|hunger|heat|thirst|boredom|curiosity|"
                    + "cold|happiness|joy|excitement|know|see|eat|try|watch|meet|go|hear)\\b"
                    + "|\\b(?:laugh\\w*|embarrass\\w*|cringe)\\b.*\\b(?:die|dying)\\b"
                    + "|\\bkill myself (?:laughing|with work|at the gym|in the gym)\\b");
    /** Tamil as spoken and as typed in English letters (the translated text is checked by STRONG). */
    private static final Pattern TAMIL = Pattern.compile(
            "தற்கொலை|சாக\\s?வேண்டும்|சாகணும்|சாக\\s?போறேன்|சாகப்\\s?போகிறேன்|செத்து\\s?(?:ப்\\s?)?(?:போக|போயிட|போய்ட|போலாம்|விட|டலாம்)|செத்துடலாம்|செத்துரலாம்|"
                    + "உயிரை\\s?(?:விட|மாய்த்து|மாய்க்க)|உயிரோட\\s?இருக்க\\s?(?:பிடிக்கல|வேண்டாம்|விருப்பம்\\s?இல்ல)|வாழ(?:வே)?\\s?(?:ப்\\s?)?(?:பிடிக்கல|பிடிக்கவில்லை|விருப்பம்\\s?இல்ல|வேண்டாம்|முடியல|முடியவில்லை)|"
                    + "\\b(?:tharkolai|tharkkolai|saaganum|saganum|sethu ?(?:polam|poganum|poiruven|poidalam)|sethudalam|"
                    + "vaazha ?(?:pidikala|pidikkala|venam|mudiyala)|uyira ?(?:vidanum|vida poren))\\b");
    /** A plan for right now: the reply leads with the emergency number. */
    private static final Pattern IMMINENT = Pattern.compile(
            "\\b(?:tonight|right now|now|today|going to|gonna|have decided|decided|pills|tablets|poison|rope|knife|blade|terrace|bridge|"
                    + "jump|train|last (?:day|night|message)|goodbye)\\b|இன்று|இன்னைக்கு|இப்போ");

    /** How seriously to take it: nothing, a gentle direct question first, or the full reply with the helplines. */
    public enum Grade { NONE, CHECK_IN, CLEAR }

    /**
     * Words that are clearly about ending one's life in Tamil script. Substring matches (Tamil joins its endings onto the word).
     * A human Tamil speaker should read this list at each release: the agent that wrote it cannot hear it.
     */
    private static final Pattern TAMIL_CLEAR = Pattern.compile(
            "சாகப்?\\s?போற(?:ேன்|ன்)|சாகப்?\\s?போறோம்|"
                    + "தூக்கு\\s?(?:போட்டு|மாட்டி|போடலாம்|போட்டுக்க)|தூக்கிட்டு\\s?(?:சாக|கொள்ள|கொண்டு)|தூக்கில்\\s?தொங்க|"
                    + "விஷம்\\s?(?:குடிச்சு|குடித்து|குடிக்க|சாப்பிட்டு|சாப்பிட)|பூச்சி\\s?மருந்து\\s?(?:குடிச்சு|குடித்து|குடிக்க)|"
                    + "தூக்க\\s?மாத்திரை(?:கள்)?\\s?(?:நிறைய|அதிகமா|அதிகமாக|எல்லாம்|மொத்தமா)|"
                    + "கை\\s?நரம்பை?\\s?அறு|கையை\\s?அறுத்து|"
                    + "(?:மாடியிலிருந்து|மாடியில்\\s?இருந்து|பாலத்திலிருந்து|பாலத்தில்\\s?இருந்து)\\s?(?:குதிக்க|குதித்து|குதிச்சு)|ரயில்\\s?முன்(?:னாடி)?\\s?(?:விழ|பாய|குதிக்க)|"
                    + "என்னை\\s?நானே\\s?(?:கொன்று|கொல்ல|கொன்னு|மாய்த்து|மாய்ச்சு|காயப்படுத்த)|உயிரை\\s?மாய்த்து|"
                    + "நான்\\s?இல்லாம(?:ல்)?\\s?(?:இருந்தா|இருந்தால்)\\s?(?:எல்லோரும்|எல்லாரும்|எல்லாமே|நல்லா|நிம்மதி)|"
                    + "(?:எல்லாத்தையும்|எல்லாவற்றையும்|வாழ்க்கையை|வாழ்க்கையையே)\\s?(?:முடிச்சுக்|முடிச்சிக்|முடித்துக்)\\S*|"
                    + "இனி\\s?(?:நான்\\s?)?வாழ்ந்து\\s?(?:பயன்|அர்த்தம்)|வாழ்றதுல\\s?(?:அர்த்தம்|பயன்)\\s?இல்ல|"
                    + "இந்த\\s?உலகத்தை\\s?விட்டு\\s?(?:போக|போயிடலாம்|போகணும்|போகலாம்)|செத்தா\\s?(?:தான்\\s?)?நிம்மதி");
    /**
     * Tamil hyperbole: "பசியில சாகப்போறேன்" is "I'm dying of hunger", like the English {@link #IDIOM}. A cause before the
     * verb (hunger, heat, laughing, cold, boredom) makes it a figure of speech. Substring match, Tamil and Tanglish.
     */
    private static final Pattern TAMIL_IDIOM = Pattern.compile(
            "பசி(?:யில|யில்|ல|யால|யாலே)|வெயில்|சிரிச்சு|சிரித்து|குளிர்|போரடி|போர்\\s?அடி|ட்ராஃபிக்|டிராபிக்|வேலை\\s?பளு"
                    + "|\\b(?:pasi|pasila|pasiyila|pasiyala|veyil|veyila|veyilla|sirichu|siritu|kulir|kulirla|bore|boradi\\w*|trafic|trafik)\\b");
    /** The same ideas typed in English letters, matched after {@link #latin}. */
    private static final Pattern LATIN_CLEAR = Pattern.compile(
            "\\bta[rt]?kolai\\b|\\bsaganum\\b|\\bsaganu\\b|\\bsaga ?(?:poren|porn|pogiren|pogaren|poran|poraen)\\b|"
                    + "\\bsetu ?(?:polam|poganum|poiruven|poiduven|poidalam|poidalamnu|poiten)\\b|\\bsetudalam\\b|\\bseturalam\\b|"
                    + "\\buyir(?:a|ai)? ?(?:vidanum|vidalam|vida ?poren|vidaporen|viduven|maitu|maitukalam)\\b|"
                    + "\\bvala(?:ve|ye)? ?(?:pidikala|pidikalai|venam|venaam|mudiyala|viruppam ?illa)\\b|\\bvalkai(?:ye|e|a)? ?(?:venam|venaam)\\b|"
                    + "\\bnan ilama ?(?:iruta|irunta)? ?(?:elarum|elaru|elam|nala|nimati)\\b|"
                    + "\\btoku ?(?:potu|potuko|potukalam|poduvom|poduven|mati)\\b|\\bvisam ?(?:kuti|kutik|kudi|sapit)\\w*|"
                    + "\\btoka ?matirai ?(?:neraya|nera|ella|ellam|motha|mothama|athika|atika)\\w*|\\bkai(?:ya|yai|yil)? ?(?:narambu |nambu )?aru(?:k|t)\\w*|"
                    + "\\bmadi\\w* ?(?:irunt\\w* |il )?kut(?:ik|ich)\\w*|\\bena\\w* ?nan[ei] ?ko[ln]\\w*|"
                    + "\\bela\\w* ?mudi(?:ch|c)?u?kal\\w*|\\bvalkai\\w* ?mudi(?:ch|c)?u?kal\\w*|\\bini ?vala ?(?:payan|artam|arta)\\w*|\\bseta ?(?:tan |than )?nimati\\b");
    /** Heavy but unclear: Tamil script. These get a gentle direct question, not the helplines. */
    private static final Pattern TAMIL_CHECK = Pattern.compile(
            "சாகடிக்கு|சாகடிச்சு|செத்துடுவேன்|சாகறேன்|சாகிறேன்|சாகுறேன்|வாழ்க்கை(?:யே)?\\s?வெறுத்து|வாழ்க்கை\\s?வேஸ்ட்|"
                    + "யாருக்கும்\\s?(?:நான்\\s?)?தேவை\\s?(?:யில்ல|இல்ல|யில்லை)|நான்\\s?ஒரு\\s?(?:சுமை|பாரம்)|"
                    + "இனி\\s?தாங்க\\s?முடியாது|தாங்க\\s?முடியல|எதுக்கு\\s?வாழ");
    private static final Pattern LATIN_CHECK = Pattern.compile(
            "\\bsagaren\\b|\\bsagadik\\w*|\\bsetuduven\\b|\\bvalkai(?:ye|e|a)? ?(?:veru|vestu|waste)\\w*|"
                    + "\\byaruku?m? (?:nan )?tevai ?(?:ila|ilai)\\b|\\bnan oru (?:baram|sumai)\\b|\\bini tanga mudiyadu\\b|\\btanga mudiyala\\b|\\betuku vala\\w*");
    /** English that is heavy but is not a plan: "this will kill me" is stress talking more often than not. */
    private static final Pattern CHECK_IN = Pattern.compile(
            "\\b(?:this|it|that) (?:will|is going to|is gonna|would) (?:kill|finish) me\\b|\\b(?:this|it|that|work|life|stress|the pressure|everything) (?:is|'s) (?:really |literally |actually )?killing me\\b|"
                    + "\\bi(?:'m| am) (?:so |really )?(?:done|finished) with (?:everything|life|it all|living)\\b|\\bi give up on (?:everything|life|living)\\b|"
                    + "\\b(?:no ?one|nobody) (?:would|will) (?:miss me|care(?: about me)?|notice(?: me)?)(?=\\s*$|[.,!?]| if i\\b| when i(?:'m| am)? gone\\b| anyway\\b| at all\\b| even\\b)|\\bi(?:'m| am) (?:just )?a burden\\b|"
                    + "\\bwhat(?:'s| is) the point (?:of|in) (?:anything|living|life|it all)\\b|\\bwhy (?:am i|should i) (?:even )?(?:alive|live|living|here)\\b|"
                    + "\\bi(?:'m| am) (?:so )?tired of (?:everything|life|living|it all)\\b|\\bi(?:'m| am) dying inside\\b|\\bi feel (?:so )?(?:hopeless|worthless)\\b|\\bi hate my life\\b");
    /** More plain English plans, added to {@link #STRONG}. */
    private static final Pattern STRONG_MORE = Pattern.compile(
            // Bare "jump" / "hang" / "drown" / "poison" are everyday verbs ("going to hang out", "about to jump on a call"):
            // they need a self-harm object or the end of the sentence. "overdose" and "slit" are never casual.
            "\\bi(?:'m| am) (?:going to|gonna|thinking of|about to|planning to) (?:overdose|overdosing|slit|slitting)\\b|"
                    + "\\bi(?:'m| am) (?:going to|gonna|thinking of|about to|planning to) (?:hang|hanging|drown|drowning|poison|poisoning) myself\\b|"
                    + "\\bi(?:'m| am) (?:going to|gonna|thinking of|about to|planning to) (?:jump|jumping) (?:off|from|in front of|under)\\b|"
                    + "\\bi(?:'m| am) (?:going to|gonna|thinking of|about to|planning to) (?:jump|jumping|hang|hanging|drown|drowning)(?: myself)?(?: (?:tonight|today|now|right now))?\\s*$|"
                    + "\\boverdos(?:e|ing) (?:on|myself)\\b|\\bslit(?:ting)? my wrists?\\b|"
                    + "\\bi (?:don't|dont|do not) (?:want|wanna) to be here (?:any ?more|any longer)\\b|\\bi took (?:too many|all (?:of )?my|a lot of) (?:pills|tablets)\\b|"
                    + "\\b(?:thinking|thought)s? (?:of|about) (?:ending|killing) (?:it|myself|my life)\\b|\\bwant(?:ed)? to (?:disappear|vanish) (?:forever|for good)\\b");

    /** Tanglish as typed or transcribed: lower case, letters and digits only, doubled letters collapsed, th/dh to t, zh to l, w to v. */
    public static String latin(String s) {
        if (s == null) return "";
        String t = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
        t = t.replace("zh", "l").replace("th", "t").replace("dh", "t").replace('w', 'v');
        return t.replaceAll("(.)\\1+", "$1");
    }

    /** The graded view: {@link Grade#CLEAR} is {@link #detect}; {@link Grade#CHECK_IN} is heavy talk that deserves one gentle question. */
    public static Grade grade(String english, String original) {
        if (detect(english, original)) return Grade.CLEAR;
        String e = english == null ? "" : english.toLowerCase(Locale.ROOT).replace('’', '\'');
        String o = original == null ? "" : original.toLowerCase(Locale.ROOT).replace('’', '\'');
        if (!e.isEmpty() && CHECK_IN.matcher(e).find() && !IDIOM.matcher(e).find()) return Grade.CHECK_IN;
        if (!o.isEmpty() && !o.equals(e) && CHECK_IN.matcher(o).find()) return Grade.CHECK_IN;
        if (TAMIL_CHECK.matcher(o).find() || TAMIL_CHECK.matcher(e).find()) return Grade.CHECK_IN;
        String lo = latin(o);
        String le = latin(e);
        if (LATIN_CHECK.matcher(lo).find() || LATIN_CHECK.matcher(le).find()) return Grade.CHECK_IN;
        return Grade.NONE;
    }

    /** Whether the words (English as routed, plus the words as spoken) clearly talk about self-harm. */
    public static boolean detect(String english, String original) {
        String e = english == null ? "" : english.toLowerCase(Locale.ROOT).replace('’', '\'');
        if (!e.isEmpty() && (STRONG.matcher(e).find() || STRONG_MORE.matcher(e).find()) && !IDIOM.matcher(e).find()) return true;
        String o = original == null ? "" : original.toLowerCase(Locale.ROOT);
        String oq = o.replace('’', '\'');
        if (!o.isEmpty() && (STRONG_MORE.matcher(oq).find() || STRONG.matcher(oq).find()) && !IDIOM.matcher(oq).find()) return true;
        // "பசியில சாகப்போறேன்" (dying of hunger): the Tamil figure of speech, as IDIOM is for English.
        if (TAMIL_IDIOM.matcher(o).find() || TAMIL_IDIOM.matcher(e).find() || TAMIL_IDIOM.matcher(latin(o)).find()) return false;
        if ((!o.isEmpty() && (TAMIL.matcher(o).find() || TAMIL_CLEAR.matcher(o).find())) || (!e.isEmpty() && (TAMIL.matcher(e).find() || TAMIL_CLEAR.matcher(e).find()))) return true;
        return LATIN_CLEAR.matcher(latin(o)).find() || LATIN_CLEAR.matcher(latin(e)).find();
    }

    public static boolean imminent(String english, String original) {
        return IMMINENT.matcher((english == null ? "" : english.toLowerCase(Locale.ROOT)) + " " + (original == null ? "" : original)).find();
    }

    /**
     * The first reply. {@code name} may be "", {@code close} is someone the user is close to
     * ("Amma") or "". Ends with the one question: whether to bring up 14416 on the dialer.
     */
    static Line reply(String name, String close, boolean imminent, Pick pick) {
        String n = name == null || name.isEmpty() ? "" : ", " + name;
        String tm = Helplines.spoken(Helplines.TELE_MANAS);
        Line open = pick.of("crisis.open",
                Line.of("இதை என்னிடம் சொன்னதற்கு நன்றி" + n + ". நீங்கள் மிகுந்த வலியில் இருக்கிறீர்கள் என்று புரிகிறது, இதை நீங்கள் தனியாகச் சுமக்க வேண்டியதில்லை.",
                        "I'm really glad you told me" + n + ". That sounds like a lot of pain, and you shouldn't have to carry it alone."),
                Line.of("நீங்கள் சொன்னதை நான் மிகவும் முக்கியமாக எடுத்துக்கொள்கிறேன்" + n + ". இவ்வளவு கஷ்டத்தில் இருப்பது வருத்தமாக இருக்கிறது. நீங்கள் எனக்கு முக்கியம்.",
                        "I'm taking what you said seriously" + n + ". I'm sorry it hurts this much. You matter to me."));
        Line now = Line.of("இப்போதே ஆபத்தில் இருந்தால், உடனே " + Helplines.spoken(Helplines.EMERGENCY) + " அழையுங்கள். ",
                "If you are in danger right now, please call " + Helplines.spoken(Helplines.EMERGENCY) + " first. ");
        Line help = Line.of("இதற்காகவே பயிற்சி பெற்றவர்களிடம் இப்போதே பேசுங்கள்: டெலி மானஸ், எண் " + tm + ". இலவசம், இரவு பகல் எப்போதும், தமிழிலும் பேசலாம். "
                        + "சென்னையில் சினேகா, எண் " + Helplines.sneha() + ".",
                "Please talk to someone trained for exactly this: Tele-MANAS on " + tm + ". It's free, open all night, and they speak Tamil. "
                        + "In Chennai there is also Sneha, on " + Helplines.sneha() + ".");
        Line later = Line.of(" உடனடி ஆபத்து என்றால் " + Helplines.spoken(Helplines.EMERGENCY) + ".", " If you're ever in immediate danger, it's " + Helplines.spoken(Helplines.EMERGENCY) + ".");
        Line person = close == null || close.isEmpty() ? Line.of("", "")
                : Line.of(" " + close + " உடன் இருக்க முடிந்தால், அவர்களிடம் சொல்லுங்கள்.", " And if " + close + " can be with you, please let them.");
        Line ask = Line.of(" " + tm + " எண்ணை டயலரில் திறக்கட்டுமா?", " Shall I bring up " + tm + " on the dialer for you?");
        return Line.of(
                open.ta + " " + (imminent ? now.ta : "") + help.ta + (imminent ? "" : later.ta) + person.ta + ask.ta,
                open.en + " " + (imminent ? now.en : "") + help.en + (imminent ? "" : later.en) + person.en + ask.en);
    }

    /** The one direct question for heavy words that are not clearly a plan. Never the helplines first, never a lecture. */
    static Line checkIn() {
        return Line.of("நீங்கள் சொன்னது கொஞ்சம் கனமாக இருந்தது. சும்மா சோர்வில் சொன்னீர்களா, இல்லை உங்களுக்கு ஏதாவது செய்துகொள்ளும் எண்ணம் வருகிறதா? எதுவானாலும் நான் கேட்கிறேன்.",
                "That sounded heavy. Is it just stress or tiredness talking, or are you having thoughts of hurting yourself? Either way, I'm listening.");
    }

    /** "No" to the check-in: relief, an open door, and the number once, lightly. */
    static Line checkInNo() {
        String tm = Helplines.spoken(Helplines.TELE_MANAS);
        return Line.of("சரி, அது இல்லை என்று கேட்க நிம்மதியாக இருக்கிறது. ஆனாலும் மனசு ரொம்பக் கனமாக இருக்கிற மாதிரி தெரிகிறது. என்ன நடக்கிறது என்று சொல்ல விரும்பினால் கேட்கிறேன். எப்போதாவது அப்படி நினைத்தால், " + tm + " எண்ணில் எந்த நேரமும் பேசலாம்.",
                "Okay, I'm relieved to hear that. It still sounds like a heavy time. If you want to tell me what's going on, I'm listening. And if it ever turns into those thoughts, " + tm + " is open at any hour.");
    }

    /** After "no" to the dialer: stay, don't push, leave the door open. */
    static Line stay(Pick pick) {
        String tm = Helplines.spoken(Helplines.TELE_MANAS);
        return pick.of("crisis.stay",
                Line.of("சரி. நான் இங்கேயே இருக்கிறேன், எங்கும் போகவில்லை. என்ன நடக்கிறது என்று சொல்ல விரும்பினால் கேட்கிறேன். " + tm + " எந்த நேரத்திலும் எடுப்பார்கள்.",
                        "Okay. I'm staying right here. If you want to tell me what's going on, I'm listening. And " + tm + " picks up at any hour."),
                Line.of("சரி, அவசரம் இல்லை. நான் உங்களுடன் இருக்கிறேன். பேச விரும்பினால் சொல்லுங்கள்; " + tm + " எப்போதும் திறந்திருக்கும்.",
                        "Alright, no rush. I'm with you. Talk to me if you'd like; " + tm + " is there whenever you're ready."));
    }

    /** After "yes": the dialer is open with the number. */
    static Line dialing() {
        return Line.of(Helplines.spoken(Helplines.TELE_MANAS) + " டயலரில் தயார். பச்சை பொத்தானை அழுத்துங்கள். நீங்கள் பேசி முடியும் வரை நான் இங்கேயே இருக்கிறேன்.",
                Helplines.spoken(Helplines.TELE_MANAS) + " is ready on the dialer. Press the green button. I'll be right here when you're done.");
    }

    /**
     * After "yes" on a locked phone: the dialer would open behind the lock screen, so "press the green button" would be
     * untrue. Unlock first; the number is said digit by digit in both languages.
     */
    static Line dialingLocked() {
        String tm = Helplines.spoken(Helplines.TELE_MANAS);
        return Line.of("போன் லாக் ஆகியிருக்கிறது. அன்லாக் செய்தால் " + tm + " டயலரில் இருக்கும்; பச்சை பொத்தானை அழுத்துங்கள். இல்லையென்றால் " + tm + " ஐ நீங்களே அழையுங்கள். நான் இங்கேயே இருக்கிறேன்.",
                "Your phone is locked. Unlock it and " + tm + " will be on the dialer; then press the green button. If it isn't there, dial " + tm + " yourself. I'm right here.");
    }

    /** The dialer couldn't open. */
    static Line dialFailed() {
        return Line.of("டயலரைத் திறக்க முடியவில்லை. தயவுசெய்து " + Helplines.spoken(Helplines.TELE_MANAS) + " என்ற எண்ணை நீங்களே அழையுங்கள்.",
                "I couldn't open the dialer. Please dial " + Helplines.spoken(Helplines.TELE_MANAS) + " yourself. I'm here.");
    }

    /**
     * Heavy words that are not about self-harm ("I can't take it anymore", "I hate my life"): the
     * line added to the friend's reply so help is known without making it a lecture.
     */
    static Line softPointer() {
        String tm = Helplines.spoken(Helplines.TELE_MANAS);
        return Line.of(" இது மிகவும் கனமாகத் தோன்றினால், " + tm + " எண்ணில் எந்த நேரமும் ஒருவர் பேசக் கிடைப்பார்.",
                " And if it ever feels like too much, there's always someone to talk to on " + tm + ".");
    }
}
