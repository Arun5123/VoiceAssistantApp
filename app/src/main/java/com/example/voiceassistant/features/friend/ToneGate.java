package com.example.voiceassistant.features.friend;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The sensitivity gate of the friend: health, hospital, death, job loss, money loss and bad results are answered by the
 * supportive handler and never by a cheerful template ("Good luck with it!"). Runs before the win, chat and event handlers
 * in {@link FriendIntent#parse}. When unsure it fails toward a neutral, caring reply, and casual counterparts ("I have a
 * meeting tomorrow", "I got the job") are left alone so the friend does not sound gloomy. Pure.
 */
final class ToneGate {
    private ToneGate() {}

    enum Serious { DEATH, JOB_LOSS, MONEY_LOSS, BAD_RESULT, BUSINESS }

    private static final Pattern QUESTION = Pattern.compile("^(?:what|when|where|which|who|why|how|do|does|did|is|are|can|could|will|would|should|shall|any|tell|show|give|remind|set|add|note|remember|call|open|search|find|read|play|send|message|text|please|let|explain|help)\\b");
    private static final Pattern DEATH = Pattern.compile("\\b(?:passed away|passed on|is no more|are no more|was no more|died|has died|have died|is dead|breathed (?:his|her) last|is gone forever)\\b");
    private static final Pattern NOT_PERSON = Pattern.compile("\\b(?:phone|battery|laptop|mobile|app|process|engine|bike|car|signal|network|wifi|internet|plant|server|screen|charger|power|torch|light|fan)\\b");
    private static final Pattern JOB = Pattern.compile("\\b(?:i|we) (?:lost my job|lost our jobs?|got fired|was fired|were fired|got laid off|was laid off|were laid off|got terminated|was terminated|got sacked|was sacked|got let go|was let go|have been laid off|have been fired|got removed from (?:my )?job)\\b"
            + "|\\b(?:they|company|boss|manager) (?:fired|sacked|laid off|terminated|let go of|removed) me\\b|\\bmy (?:job|contract) (?:is|was|got) (?:gone|terminated|cancelled|canceled|over)\\b|\\bi(?:'m| am) (?:jobless|unemployed|out of work|out of a job)\\b|\\bno job\\b");
    private static final Pattern MONEY = Pattern.compile("\\b(?:i|we) (?:lost|have lost|had lost) (?:a lot of |lots of |all my |all of my |so much |my )?(?:money|savings|(?:₹|rs\\.? ?|inr ?)[0-9,]+|[0-9,]+ ?(?:rupees|rs|inr|lakhs?|lacs?|crores?|thousand|k)\\b)(?: in| on| because of| due to| to| from)?"
            // a bare amount ("I lost 50000 in the market") is money only with a money place after it, or a 4+ digit amount on its own
            // ("I lost 2 kg" and "we lost 3 matches" stay casual)
            + "|\\b(?:i|we) (?:lost|have lost|had lost) [0-9][0-9,]*(?: (?:in|on|to|from|because of|due to|with) (?:the |a |an |my |our |this |that )?(?:share ?market|stock market|market|shares?|stocks?|trading|trade|crypto|bitcoin|business|chit(?: fund)?|scam|fraud|scammers?|fraudsters?|online (?:games?|gaming|betting|trading)|betting|gambling|rummy|investments?|f ?(?:and|&) ?o|options|futures|intraday|mutual funds?|loan app|lottery)\\b)"
            + "|\\b(?:i|we) (?:lost|have lost|had lost) [0-9][0-9,]{3,}[.!]?$"
            + "|\\b(?:got|was|were|been) (?:cheated|scammed|robbed|duped|conned)\\b|\\b(?:my )?(?:shares|stocks|investments?|portfolio|crypto|business|chit|chit fund)\\b[^.]{0,30}\\b(?:crashed|collapsed|wiped out|gone|lost|down badly|are down|is down)\\b|\\bi(?:'m| am) (?:in debt|bankrupt|broke)\\b|\\bi have (?:a lot of )?debts?\\b");
    private static final Pattern BAD_RESULT = Pattern.compile("\\b(?:i|we) (?:failed(?= (?:in |my |the |all |both |our )?(?:exam|exams|test|tests|subject|subjects|paper|papers|semester|class|course|interview|neet|jee|board|boards|maths?|physics|chemistry|english|finals?|12th|10th|driving test|licen[cs]e)\\b)|failed$|did not pass|didn't pass|couldn't pass|could not pass|did not clear|didn't clear|couldn't clear|could not clear|got rejected|was rejected|were rejected|didn't get (?:selected|in|through|the job|the seat|the offer)|did not get (?:selected|in|through|the job|the seat|the offer)|flunked|got low marks|got very low marks|scored (?:very )?(?:low|badly|poorly))\\b"
            + "|\\bmy (?:results?|marks|score|scores|interview|exam|test) (?:are|is|was|were|went) (?:bad|badly|poor|poorly|terrible|worst|horrible|not good|not great|low|disappointing)\\b|\\bi(?:'m| am) (?:rejected|failed)\\b|\\b(?:failed|fail) in (?:the |my )?(?:exam|exams|test|subject|papers?|interview)\\b");
    private static final Pattern BUSINESS = Pattern.compile("\\bmy (?:business|shop|company|startup|store|work|farm) (?:is|are|was) (?:going down|doing badly|doing bad|failing|closing|shut|shutting down|in loss|in trouble|not doing well|closed down|not running)\\b|\\b(?:i|we) (?:closed|shut|had to close|had to shut) (?:down )?(?:my |our |the )?(?:business|shop|company|startup|store)\\b");

    /** What serious thing the sentence says, or null (also null for questions, requests and things that are not about a person). */
    static Serious detect(String command) {
        if (command == null) return null;
        String c = Feelings.norm(command).toLowerCase(Locale.ROOT);
        if (c.isEmpty() || c.endsWith("?") || QUESTION.matcher(c).find() || c.split(" ").length > 22) return null;
        if (DEATH.matcher(c).find() && !NOT_PERSON.matcher(c).find()) return Serious.DEATH;
        if (JOB.matcher(c).find()) return Serious.JOB_LOSS;
        if (BAD_RESULT.matcher(c).find()) return Serious.BAD_RESULT;
        if (MONEY.matcher(c).find()) return Serious.MONEY_LOSS;
        if (BUSINESS.matcher(c).find()) return Serious.BUSINESS;
        return null;
    }

    static Line reply(Serious s, String name, Pick pick) {
        String n = name == null || name.isEmpty() ? "" : ", " + name;
        switch (s) {
            case DEATH:
                return pick.of("serious.death",
                        Line.of("மிகவும் வருந்துகிறேன்" + n + ". இது பெரிய இழப்பு. எவ்வளவு நேரம் வேண்டுமானாலும் எடுத்துக்கொள்ளுங்கள்; நான் இங்கே இருக்கிறேன்.",
                                "I'm so sorry" + n + ". That's a real loss. Take all the time you need; I'm here with you."),
                        Line.of("கேட்கவே மிகவும் வருத்தமாக இருக்கிறது" + n + ". உங்களுடன் இருக்கிறேன். பேச வேண்டும் என்றால் சொல்லுங்கள், அமைதியாக இருக்க வேண்டும் என்றாலும் சரி.",
                                "I'm so sorry to hear that" + n + ". I'm with you. Talk if you want to, or just sit quietly; either is fine."));
            case JOB_LOSS:
                return pick.of("serious.job",
                        Line.of("அடடா, இது மிகவும் கடினம்" + n + ". இப்போது அதிர்ச்சியாகவும் கவலையாகவும் இருப்பது இயல்புதான். என்ன நடந்தது என்று சொல்ல விரும்பினால் கேட்கிறேன்.",
                                "I'm so sorry" + n + ". That's a hard blow, and feeling shocked and worried is normal. If you want to tell me what happened, I'm listening."),
                        Line.of("இது உங்கள் தவறு இல்லை என்று நம்புகிறேன்" + n + ". இன்று சுலபமாக எடுத்துக்கொள்ளுங்கள். அடுத்த படியை யோசிக்க நான் உதவுகிறேன், ஆனால் முதலில் மூச்சு விடுங்கள்.",
                                "That's rough" + n + ". Go easy on yourself today. I can help you think about next steps whenever you're ready, but breathe first."));
            case MONEY_LOSS:
                return pick.of("serious.money",
                        Line.of("அய்யோ, வருந்துகிறேன்" + n + ". பணம் போவது மிகவும் வலிக்கும். என்ன நடந்தது என்று சொல்லுங்கள், கேட்கிறேன். ஏமாற்றப்பட்டிருந்தால் உடனே 1 9 3 0 க்கு அழையுங்கள்.",
                                "I'm really sorry" + n + ". Losing money hurts. Tell me what happened, I'm listening. And if you were cheated, call 1 9 3 0 right away."),
                        Line.of("கடினமான நேரம்" + n + ". இப்போதே பெரிய முடிவுகள் எடுக்க வேண்டாம். நான் இருக்கிறேன்; என்ன நடந்தது என்று சொல்லுங்கள்.",
                                "That's a hard moment" + n + ". Try not to make big decisions right now. I'm here; tell me what happened."));
            case BAD_RESULT:
                return pick.of("serious.result",
                        Line.of("வருத்தமாக இருக்கிறது" + n + ". இது உங்களை அளவிடாது; ஒரு முடிவு மட்டும்தான். முடிந்தால் என்ன நடந்தது என்று சொல்லுங்கள்.",
                                "I'm sorry" + n + ". That stings, but one result doesn't measure you. Tell me about it if you'd like."),
                        Line.of("அடடா, ஏமாற்றமாக இருக்கும்" + n + ". இன்று உங்களிடம் மென்மையாக இருங்கள். சரியாகும்போது அடுத்து என்ன செய்யலாம் என்று சேர்ந்து பார்க்கலாம்.",
                                "That's disappointing" + n + ". Be kind to yourself today. When you're ready we can look at what's next together."));
            default:
                return pick.of("serious.business",
                        Line.of("இது கவலையான நேரம்" + n + ". என்ன நடக்கிறது என்று சொல்ல விரும்பினால் கேட்கிறேன். நீங்கள் தனியாகச் சுமக்க வேண்டியதில்லை.",
                                "That sounds like a worrying time" + n + ". If you want to tell me what's going on, I'm listening. You don't have to carry it alone."));
        }
    }

    /**
     * The answer after the serious-news reply ("it was maths, I studied so hard"): a listening line, no helpline. Crisis
     * words in the answer are caught before this by the crisis guard, which has its own reply.
     */
    static Line listening(Serious s, Pick pick) {
        if (s == Serious.DEATH) {
            return pick.of("serious.listen.death",
                    Line.of("சொன்னதற்கு நன்றி. அவர்களைப் பற்றி எதை வேண்டுமானாலும் சொல்லுங்கள்; நான் கேட்கிறேன்.",
                            "Thank you for telling me. Tell me anything you like about them; I'm listening."),
                    Line.of("புரிகிறது. இப்படிப்பட்ட நேரத்தில் எதுவும் சரியாகத் தோன்றாது. நான் உங்களுடன் இருக்கிறேன்.",
                            "I understand. Nothing feels right at a time like this. I'm right here with you."));
        }
        return pick.of("serious.listen",
                Line.of("புரிகிறது. அது கஷ்டமாகத்தான் இருக்கும். சொன்னதற்கு நன்றி; இன்னும் சொல்ல விரும்பினால் கேட்கிறேன்.",
                        "I hear you. That's genuinely hard. Thanks for telling me; I'm here if you want to say more."),
                Line.of("இது ஒரே நேரத்தில் தாங்க நிறைய. இன்று உங்களிடம் மென்மையாக இருங்கள்; நான் இங்கேயே இருக்கிறேன்.",
                        "That's a lot to take in. Go easy on yourself today; I'm around."));
    }

    private static final Pattern CHEERFUL = Pattern.compile("(?i)\\b(?:good luck|you(?:'ve| have) got this|rooting for you|congrat\\w*|great news|awesome|fantastic|wonderful news|nice,|that sounds lovely|have a great time|enjoy it|cheers|yay|woohoo)\\b");

    /** Whether a line is a cheerful template, for the tests and for the last-chance check before a serious reply goes out. */
    static boolean cheerful(String line) {
        return line != null && CHEERFUL.matcher(line).find();
    }
}
