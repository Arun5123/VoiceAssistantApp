package com.example.voiceassistant.features.friend;

import com.example.voiceassistant.features.friend.LifeEvent.Kind;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Picks the things the user mentions in passing ("I have an interview tomorrow", "my mother is in
 * hospital", "I'm starting gym from Monday") out of a sentence, and says what a friend would say
 * when it is kept, on the morning of it and afterwards. Pure.
 */
final class LifeEvents {
    private LifeEvents() {}

    /** What was found in one sentence. */
    static final class Found {
        final Kind kind;
        final String person;
        /** "your interview" / "your father's surgery" and the Tamil twin. */
        final String en;
        final String ta;
        /** Null when the sentence names no day. */
        final LocalDate date;
        /** Already happened ("I had an interview today"): ask how it went now. */
        final boolean past;

        Found(Kind kind, String person, String en, String ta, LocalDate date, boolean past) {
            this.kind = kind;
            this.person = person;
            this.en = en;
            this.ta = ta;
            this.date = date;
            this.past = past;
        }
    }

    private static final Pattern QUESTION = Pattern.compile("^(?:remember|what|when|where|which|who|why|how|do|does|did|is|are|am|can|could|will|would|should|"
            + "shall|any|tell|show|give|remind|set|add|schedule|book|create|note|call|open|search|find|check|read|cancel|delete|remove|"
            + "play|send|message|text|please|take|turn|start|stop|make|save|list|let)\\b");
    private static final Pattern NOT_ABOUT_ME = Pattern.compile("\\b(?:remind|reminder|alarm|calendar|schedule|timer|notes?|"
            + "movie|film|show|series|song|shopping|list)\\b");

    private static final String PAST = "(?:i had|i just had|i've had|i have had|i just finished|i finished|i've just finished|i attended|i gave|"
            + "i appeared for|i just came from|i came from|i just got back from|i went for|i just completed|i completed|just finished|just had)";
    private static final String FUTURE = "(?:i have|i've got|i have got|i got|i'm having|i am having|i've|we have|we've got|we're having|we are having|"
            + "i'm going for|i am going for|i'm going to|i am going to|i'm appearing for|i am appearing for|i'm attending|i am attending|"
            + "there is|there's|i will have|i'll have|i got a call for|i got called for|i've been called for)";

    private static final Pattern INTERVIEW = Pattern.compile("\\b(?:interview|interviews|walk[ -]in|hr round|technical round|final round)\\b");
    private static final Pattern EXAM = Pattern.compile("\\b(?:exam|exams|viva|semester exam|board exam|entrance test|unit test|class test|test paper|neet|jee|tnpsc|upsc)\\b");
    private static final Pattern RESULTS = Pattern.compile("\\b(?:results?|marks) (?:are |is |will be |coming |come |comes )?(?:coming|out|on|tomorrow|today|announced|declared|release[sd]?)\\b|\\bresults? day\\b");
    private static final Pattern SURGERY = Pattern.compile("\\b(?:surgery|operation|biopsy|procedure|angiogram|bypass|transplant|delivery|scan|mri|ct scan|"
            + "chemo|dialysis|blood test|check[ -]?up)\\b");
    private static final Pattern DOCTOR = Pattern.compile("\\b(?:doctor(?:'s)? appointment|doctor visit|dentist|dental|hospital visit|"
            + "see the doctor|visit the doctor|eye test|follow[ -]up visit|consultation)\\b");
    private static final Pattern TRIP = Pattern.compile("\\b(?:trip|vacation|holiday|tour|picnic|outing|honeymoon|pilgrimage|going (?:to|for) (?:ooty|kodaikanal|goa|chennai|madurai|"
            + "bangalore|bengaluru|mumbai|delhi|kerala|munnar|pondicherry|coimbatore|hyderabad|tirupati|rameswaram|kanyakumari|the beach|a temple))\\b");
    private static final Pattern WEDDING = Pattern.compile("\\b(?:wedding(?! anniversary)|marriage(?! anniversary)|engagement|reception|housewarming|house warming|baby shower|"
            + "naming ceremony|family function|function|party|get[ -]together|reunion|birthday party|anniversary party)\\b");
    private static final Pattern PRESENTATION = Pattern.compile("\\b(?:presentation|demo|pitch|client meeting|review meeting|big meeting|"
            + "go[ -]live|release|deployment|launch|appraisal|performance review|code review|sprint review|audit|deadline|submission|"
            + "seminar|speech|talk)\\b");
    private static final Pattern MATCH = Pattern.compile("\\b(?:match|tournament|race|marathon|final|league game|football game|cricket game|competition|contest|audition)\\b");
    private static final Pattern START_NOUN = Pattern.compile("(?:starting|start|joining|join|beginning|begin|enrolling in|taking up|trying)\\s+(?:the |a |my |new |some |to )*"
            + "(gym|diet|yoga|course|classes|class|running|walking|swimming|workouts?|exercise|training|coaching|tuition|meditation|"
            + "dance classes|music classes|tailoring|cycling|jogging|keto|intermittent fasting|a new habit|new habit)\\b");
    private static final Pattern FIRST_DAY = Pattern.compile("\\b(?:first day (?:at|in|of)|(?:joining|joined|starting|start) (?:a |my )?(?:new )?(?:job|company|office|college|school)|"
            + "new job|first day)\\b");
    private static final Pattern MOVE = Pattern.compile("\\b(?:moving|shifting|relocating|changing house|new house|new flat|new apartment|moving out|moving in)\\b");
    private static final Pattern SICK_STATE = Pattern.compile("\\b(?:in (?:the )?hospital|admitted|in icu|in the icu|not well|unwell|sick|ill|"
            + "down with [a-z]+|having (?:a )?fever|running (?:a )?fever|got (?:a )?fever|has (?:a )?fever|injured|had an accident|hurt|"
            + "not feeling well|has dengue|has covid|has typhoid|has malaria|bedridden)\\b");

    /** The event in a statement, or null. {@code command} is English, lower case. */
    static Found extract(String command, LocalDate today) {
        String c = Feelings.norm(command);
        if (c.isEmpty() || c.split(" ").length > 20) return null;
        if (c.matches(".*\\b(?:late for|cancel+ed|postponed|rescheduled|delayed|missed|got over|is over|was over|went well|went badly|didn't go)\\b.*")) return null;
        if (QUESTION.matcher(c).find() || NOT_ABOUT_ME.matcher(c).find() || c.endsWith("?") || (command != null && command.trim().endsWith("?"))) return null;
        LocalDate date = When.parse(c, today);
        People.Person person = People.find(c);

        Found sick = sick(c, person);
        if (sick != null) return sick;

        boolean past = c.matches(".*\\b" + PAST + "\\b.*") || (date != null && date.isBefore(today) && !c.matches(".*\\b(?:starting|moving|going)\\b.*"));
        boolean moving = c.matches(".*\\b(?:moving|shifting|relocating|joining|starting|beginning)\\b.*");
        boolean future = moving || c.matches(".*\\b" + FUTURE + "\\b.*") || c.matches("^(?:my|our) .+ (?:is|are) .*") || c.matches(".*\\b(?:is|are) (?:scheduled|coming up|on)\\b.*")
                || date != null && !date.isBefore(today) && c.matches(".*\\b(?:going|appearing|attending|have|got|having|starts?|starting|is|are)\\b.*");
        if (!past && !future) return null;
        if (past && date != null && date.isAfter(today)) past = false;

        Matcher m = START_NOUN.matcher(c);
        if (m.find() && !past && c.matches(".*\\b(?:i'm|i am|i will|i'll|i have decided|we are|we're|from)\\b.*")) {
            String noun = m.group(1).replaceAll("^a new habit$|^new habit$", "new habit");
            return new Found(Kind.START, "", startEn(noun), startTa(noun), date, false);
        }
        if (!past && FIRST_DAY.matcher(c).find() && c.matches(".*\\b(?:first day|joining|starting|start)\\b.*")) {
            return new Found(Kind.FIRST_DAY, "", "your first day", "உங்கள் முதல் நாள்", date, false);
        }
        if (!past && MOVE.matcher(c).find() && c.matches(".*\\b(?:i'm|i am|we're|we are|i will|we will|we'll|i'll)\\b.*")) {
            return new Found(Kind.MOVE, "", "the move", "இடம் மாறுவது", date, false);
        }
        if (INTERVIEW.matcher(c).find()) return found(Kind.INTERVIEW, person, "interview", "நேர்காணல்", date, past);
        if (RESULTS.matcher(c).find()) return found(Kind.RESULTS, person, "results", "தேர்வு முடிவுகள்", date, past);
        if (EXAM.matcher(c).find()) return found(Kind.EXAM, person, "exam", "தேர்வு", date, past);
        if (SURGERY.matcher(c).find()) return found(Kind.SURGERY, person, surgeryWord(c), surgeryTa(c), date, past);
        if (DOCTOR.matcher(c).find()) return found(Kind.DOCTOR, person, "doctor visit", "டாக்டர் சந்திப்பு", date, past);
        if (WEDDING.matcher(c).find()) return found(Kind.WEDDING, person, weddingWord(c), "நிகழ்ச்சி", date, past);
        if (TRIP.matcher(c).find()) return found(Kind.TRIP, person, "trip", "பயணம்", date, past);
        if (MATCH.matcher(c).find()) return found(Kind.MATCH, person, "match", "போட்டி", date, past);
        if (PRESENTATION.matcher(c).find()) return found(Kind.PRESENTATION, person, presentationWord(c), "வேலை", date, past);
        return null;
    }

    private static Found sick(String c, People.Person person) {
        if (person == null || !SICK_STATE.matcher(c).find()) return null;
        if (c.matches("^(?:i'm|i am|im|i feel|i have|i've|i got)\\b.*") && !c.matches(".*\\b(?:my|our|amma|appa)\\b.*")) return null;
        if (!c.matches(".*\\b(?:is|are|was|has|got|been|had|admitted|in hospital)\\b.*")) return null;
        // "is" must belong to the person: "my mother is in hospital", "amma is not well", "ravi has fever"
        if (!c.matches("^(?:my |our )?.{2,40}? (?:is|are|has|has been|was|got|had) .*") && !c.matches(".*\\b(?:admitted|in (?:the )?hospital)\\b.*")) return null;
        String p = person.word;
        return new Found(Kind.SICK, p, person.en(), person.ta(), null, false);
    }

    private static Found found(Kind kind, People.Person person, String noun, String ta, LocalDate date, boolean past) {
        // "a trip to Ooty": Ooty is not a person; "Ravi's wedding" is.
        if (person != null && (kind == Kind.TRIP || kind == Kind.MATCH || kind == Kind.PRESENTATION || kind == Kind.EXAM && person.group.equals("name")
                || person.group.equals("name") && !person.possessive)) person = null;
        boolean own = person == null || person.group.equals("work") || person.group.equals("pet");
        String en = own ? "your " + noun : genitive(person) + " " + noun;
        String tamil = own ? "உங்கள் " + ta : person.ta() + " " + ta;
        return new Found(kind, own || person == null ? "" : person.word, en, tamil, date, past);
    }

    private static String genitive(People.Person p) {
        String e = p.en();
        return e.endsWith("s") ? e + "'" : e + "'s";
    }

    private static String surgeryWord(String c) {
        Matcher m = SURGERY.matcher(c);
        m.find();
        String w = m.group().replace("check up", "check-up").replace("checkup", "check-up");
        return w.equals("procedure") ? "procedure" : w;
    }

    private static String surgeryTa(String c) {
        String w = surgeryWord(c);
        if (w.contains("scan") || w.equals("mri")) return "ஸ்கேன்";
        if (w.contains("check")) return "செக்கப்";
        if (w.contains("test")) return "பரிசோதனை";
        return "அறுவை சிகிச்சை";
    }

    private static String weddingWord(String c) {
        Matcher m = WEDDING.matcher(c);
        m.find();
        return m.group().replace("house warming", "housewarming");
    }

    private static String presentationWord(String c) {
        Matcher m = PRESENTATION.matcher(c);
        m.find();
        return m.group().replace("go live", "go-live");
    }

    private static String startEn(String noun) {
        return noun.matches("gym|course|classes|class|diet|training|coaching") ? "the " + noun : noun;
    }

    private static String startTa(String noun) {
        switch (noun) {
            case "gym": return "ஜிம்";
            case "diet": return "டயட்";
            case "yoga": return "யோகா";
            case "course": case "classes": case "class": return "வகுப்பு";
            case "running": case "jogging": return "ஓட்டப் பயிற்சி";
            case "walking": return "நடைப்பயிற்சி";
            case "swimming": return "நீச்சல்";
            default: return noun;
        }
    }

    /** Serious news said to the friend ("I lost my job"), kept so the friend checks in gently the next evening. */
    static Found hardNews(ToneGate.Serious s) {
        switch (s) {
            case DEATH: return new Found(Kind.HARD_NEWS, "", "your loss", "உங்கள் இழப்பு", null, true);
            case JOB_LOSS: return new Found(Kind.HARD_NEWS, "", "the job news", "வேலை விஷயம்", null, true);
            case MONEY_LOSS: return new Found(Kind.HARD_NEWS, "", "the money trouble", "பண விஷயம்", null, true);
            case BAD_RESULT: return new Found(Kind.HARD_NEWS, "", "the result", "அந்த முடிவு", null, true);
            default: return new Found(Kind.HARD_NEWS, "", "the business worry", "தொழில் கவலை", null, true);
        }
    }

    static boolean wantsLuck(Kind k) {
        return k == Kind.INTERVIEW || k == Kind.EXAM || k == Kind.RESULTS || k == Kind.SURGERY || k == Kind.PRESENTATION || k == Kind.MATCH
                || k == Kind.FIRST_DAY || k == Kind.DOCTOR;
    }

    // ------------------------------------------------------------------ keeping it

    /** The event to keep for a found statement. {@code nowMillis} is "now". */
    static LifeEvent keep(Found f, LocalDate today, long nowMillis) {
        LocalDate day = f.date;
        String date = day == null ? "" : day.toString();
        long follow;
        switch (f.kind) {
            case SICK:
                follow = LifeBook.eveningOf(today.plusDays(1));
                break;
            case TRIP:
                follow = LifeBook.eveningOf((day == null ? today.plusDays(1) : day).plusDays(2));
                break;
            case START:
                follow = LifeBook.eveningOf((day == null ? today : day).plusDays(3));
                break;
            case MOVE:
                follow = LifeBook.eveningOf((day == null ? today : day).plusDays(2));
                break;
            case RESULTS:
            case SURGERY:
                follow = LifeBook.eveningOf(day == null ? today.plusDays(1) : day);
                break;
            default:
                follow = LifeBook.eveningOf(day == null ? today.plusDays(1) : day);
        }
        // Told at 9 PM about "today": the 7 PM time has passed, so the next day's evening it is.
        if (follow < nowMillis + 2L * 3_600_000L) follow = LifeBook.eveningOf(today.plusDays(1));
        return new LifeEvent(f.kind, f.person, f.en, f.ta, date, follow, 0, false, nowMillis);
    }

    // ------------------------------------------------------------------ what Jarvis says

    private static String suffix(Found f, LocalDate today, boolean ta) {
        return f.date == null ? "" : " " + When.say(f.date, today, ta);
    }

    /** The reply when an event is kept. */
    static Line kept(Found f, LocalDate today, Pick pick) {
        String sa = suffix(f, today, true), se = suffix(f, today, false);
        switch (f.kind) {
            case SICK: {
                String who = f.en;
                return pick.of("event.sick",
                        Line.of(f.ta + " உடல்நிலை சரியில்லை என்று கேட்க வருத்தமாக இருக்கிறது. சீக்கிரம் குணமாகட்டும். நாளை எப்படி இருக்கிறார் என்று கேட்கிறேன்.",
                                "I'm sorry to hear that about " + who + ". I hope " + People.pronoun(f.person) + (People.pronoun(f.person).equals("they") ? " get" : " gets") + " better soon. I'll ask how " + (People.pronoun(f.person).equals("they") ? "they are" : People.pronoun(f.person) + " is") + " doing tomorrow."),
                        Line.of(f.ta + " நலமாக வேண்டும் என்று நினைக்கிறேன். உங்களுக்கும் கஷ்டமாக இருக்கும். நாளை விசாரிக்கிறேன்.",
                                "That must be worrying. I'm thinking of " + who + ". I'll check in tomorrow to see how it's going; and if you need to call someone, just say."));
            }
            case SURGERY:
            case DOCTOR:
                return pick.of("event.care",
                        Line.of(f.ta + sa + " என்று சொன்னீர்கள். எல்லாம் நல்லபடியாக நடக்கட்டும். முடிந்ததும் எப்படி போனது என்று கேட்கிறேன்; பேச வேண்டுமானால் நான் இருக்கிறேன்.",
                                cap(f.en) + se + ", okay. I hope it all goes smoothly. I'll ask afterwards how it went, and I'm here if you want to talk."),
                        Line.of("புரிகிறது. " + f.ta + sa + ". கவலைப்படாதீர்கள், நல்லதே நடக்கும். பிறகு கேட்கிறேன்.",
                                "Thinking of you with " + f.en + se + ". Try not to worry too much. I'll check in after."));
            case INTERVIEW:
            case EXAM:
            case PRESENTATION:
            case MATCH:
            case RESULTS:
                return luck(f, sa, se, pick);
            case TRIP:
            case WEDDING:
                return pick.of("event.happy",
                        Line.of(f.ta + sa + " - அருமை! நன்றாக என்ஜாய் பண்ணுங்கள். எப்படி இருந்தது என்று பிறகு கேட்கிறேன்.",
                                "Nice, " + f.en + se + "! Enjoy it. I'll ask how it went."),
                        Line.of("சூப்பர்! " + f.ta + sa + ". நல்லா போகட்டும், பிறகு சொல்லுங்கள்.",
                                "That sounds lovely. Have a great time with " + f.en + "; I'll want to hear all about it."));
            case START:
                return pick.of("event.start",
                        Line.of("நல்ல முடிவு! " + f.ta + " ஆரம்பிக்கிறீர்கள்" + sa + ". சில நாள் கழித்து எப்படி போகிறது என்று கேட்கிறேன்.",
                                "Good for you, starting " + f.en + se + ". The first few days are the hardest. I'll ask you how it's going."),
                        Line.of("அருமை! " + f.ta + " தொடங்குவது பெரிய விஷயம். சில நாளில் கேட்கிறேன்.",
                                "Love that. Starting " + f.en + " is the hard part. I'll check in on how it's going."));
            case FIRST_DAY:
                return pick.of("event.first",
                        Line.of("புது ஆரம்பம்" + sa + "! பதட்டம் இருக்கும், சரியாகிவிடும். சாயங்காலம் எப்படி இருந்தது என்று கேட்கிறேன்.",
                                "A fresh start" + se + ". Nerves are normal, you'll be fine. I'll ask you in the evening how it went."),
                        Line.of("வாழ்த்துகள்! முதல் நாள்" + sa + ". நல்லபடியாக போகும்.",
                                "Good luck with the first day" + se + ". They always remember the person who smiles. I'll ask how it went."));
            default:
                return pick.of("event.move",
                        Line.of("இடம் மாறுவது அலுப்பான வேலை, ஆனால் புதிய தொடக்கம். இரண்டு நாள் கழித்து எப்படி போகிறது என்று கேட்கிறேன்.",
                                "Moving is tiring but it's a fresh start. I'll ask in a couple of days how it's going."),
                        Line.of("சரி, ஒவ்வொன்றாக பேக் பண்ணுங்கள். உதவி வேண்டுமானால் சொல்லுங்கள்.",
                                "Packing is the worst part. Shout if you want me to list things for you. I'll check in how the move is going."));
        }
    }

    /**
     * What a friend says when the user mentions it and has asked not to be followed up on: fits the event
     * (concern for someone ill, luck for an interview, joy for a trip) and promises no question afterwards.
     */
    static Line keptQuiet(Found f, LocalDate today) {
        String sa = suffix(f, today, true), se = suffix(f, today, false);
        switch (f.kind) {
            case SICK:
                return Line.of(f.ta + " உடல்நிலை சரியில்லை என்று கேட்க வருத்தமாக இருக்கிறது. சீக்கிரம் குணமாகட்டும்.",
                        "I'm sorry to hear that about " + f.en + ". I hope " + People.pronoun(f.person) + (People.pronoun(f.person).equals("they") ? " get" : " gets") + " better soon.");
            case SURGERY:
            case DOCTOR:
                return Line.of(f.ta + sa + " என்று சொன்னீர்கள். எல்லாம் நல்லபடியாக நடக்கட்டும்.",
                        cap(f.en) + se + ", okay. I hope it all goes smoothly.");
            case INTERVIEW:
            case EXAM:
            case PRESENTATION:
            case MATCH:
            case RESULTS:
            case FIRST_DAY:
                return Line.of(f.ta + sa + " என்று சொன்னீர்கள். உங்களால் முடியும், வாழ்த்துகள்!",
                        cap(f.en) + se + ", okay. You've got this, good luck!");
            case TRIP:
            case WEDDING:
                return Line.of(f.ta + sa + " - அருமை! நன்றாக என்ஜாய் பண்ணுங்கள்.", "Nice, " + f.en + se + "! Enjoy it.");
            case START:
                return Line.of("நல்ல முடிவு! " + f.ta + " ஆரம்பிக்கிறீர்கள்" + sa + ".", "Good for you, starting " + f.en + se + ".");
            default:
                return Line.of("சரி, புரிந்தது. புதிய தொடக்கம் நன்றாக அமையட்டும்.", "Got it. I hope it goes well.");
        }
    }

    /** True when the words are about something the user could have told Jarvis ("the gym", "my release", "my mother"). */
    static boolean isEventWord(String phrase) {
        String c = Feelings.norm(phrase);
        if (c.isEmpty()) return false;
        if (INTERVIEW.matcher(c).find() || EXAM.matcher(c).find() || SURGERY.matcher(c).find() || DOCTOR.matcher(c).find() || TRIP.matcher(c).find()
                || WEDDING.matcher(c).find() || MATCH.matcher(c).find() || PRESENTATION.matcher(c).find() || MOVE.matcher(c).find()) return true;
        if (c.matches(".*\\b(?:results?|release|launch|go-?live|gym|diet|yoga|course|classes|class|hospital|first day|new job|workout|marathon|move|moving|"
                + "running|walking|swimming|training|coaching|appointment|trip|operation)\\b.*")) return true;
        return LifeBook.keyWords(c).size() <= 2 && People.find("my " + c.replaceAll("^(?:my|the|our) ", "")) != null && !c.matches(".*\\b(?:number|phone|contact|address|email|mail|photo|birthday|name)\\b.*");
    }

    private static Line luck(Found f, String sa, String se, Pick pick) {
        return pick.of("event.luck2",
                Line.of(f.ta + sa + " என்று சொன்னீர்கள். உங்களால் முடியும், நல்லபடியாக நடக்கும். எப்படி போனது என்று பிறகு கேட்கிறேன்.",
                        cap(f.en) + se + ", okay. You've got this. I'll ask you afterwards how it went."),
                Line.of("வாழ்த்துகள்! " + f.ta + sa + ". தயாராகிவிட்டீர்கள், பதட்டப்பட வேண்டாம். முடிந்ததும் சொல்லுங்கள்.",
                        "Good luck with " + f.en + se + "! Breathe, you've prepared. Tell me how it goes."),
                Line.of("சரி, " + f.ta + sa + " நல்லபடியாக நடக்கட்டும். முடிந்ததும் கேட்கிறேன்.",
                        "Noted: " + f.en + se + ". Rooting for you. I'll check in after."));
    }

    /** Morning of the day: a short good-luck. */
    static Line luckMorning(LifeEvent e, String name, Pick pick) {
        String n = name == null || name.isEmpty() ? "" : ", " + name;
        String nt = name == null || name.isEmpty() ? "" : ", " + name;
        if (e.kind == Kind.SURGERY || e.kind == Kind.DOCTOR) {
            return Line.of("காலை வணக்கம்" + nt + ". இன்று " + e.ta + ". உங்களை நினைத்துக்கொள்கிறேன், எல்லாம் நல்லபடியாக நடக்கட்டும்.",
                    "Good morning" + n + ". " + cap(e.en) + " is today. Thinking of you, I hope it all goes smoothly.");
        }
        return pick.of("event.morning",
                Line.of("காலை வணக்கம்" + nt + "! இன்று " + e.ta + ". வாழ்த்துகள், நன்றாகச் செய்வீர்கள்!",
                        "Good morning" + n + ". " + cap(e.en) + " is today. You've got this."),
                Line.of("இன்று " + e.ta + " இருக்கிறது" + nt + ". ஆழ்ந்து மூச்சு விடுங்கள், நன்றாகப் போகும்.",
                        "Today's the day for " + e.en + n + ". Deep breath, you're ready."),
                Line.of("இன்று " + e.ta + ". வாழ்த்துகள்! முடிந்ததும் சொல்லுங்கள்.",
                        "Good luck with " + e.en + " today! Tell me how it goes."));
    }

    /** The follow-up question, a day (or more) after. */
    static Line followUp(LifeEvent e, String name, Pick pick) {
        String hey = name == null || name.isEmpty() ? "" : name + ", ";
        switch (e.kind) {
            case SICK:
                return pick.of("follow.sick",
                        Line.of(hey + e.ta + " இன்று எப்படி இருக்கிறார்?", "Hey " + hey + "how is " + e.en + " doing today?"),
                        Line.of(hey + e.ta + " உடல்நிலை இப்போது எப்படி?", "Been thinking about " + e.en + ". How " + (People.pronoun(e.person).equals("they") ? "are they" : "is " + People.pronoun(e.person)) + " doing now?"));
            case TRIP:
            case WEDDING:
                return pick.of("follow.fun",
                        Line.of(hey + e.ta + " எப்படி இருந்தது?", "Hey " + hey + "how was " + e.en + "?"),
                        Line.of(hey + e.ta + " பற்றி சொல்லுங்கள், எப்படி இருந்தது?", "So, " + e.en + ". How was it? Tell me everything."));
            case START:
                return pick.of("follow.start",
                        Line.of(hey + e.ta + " எப்படி போகிறது?", "Hey " + hey + "how's " + e.en + " going so far?"),
                        Line.of(hey + e.ta + " தொடர்ந்து செய்கிறீர்களா?", "Are you sticking with " + e.en + "?"));
            case MOVE:
                return Line.of(hey + "இடம் மாறுவது எப்படி போகிறது?", "Hey " + hey + "how's the move going?");
            case HARD_NEWS:
                return Line.of(hey + e.ta + " பற்றி நினைத்துக்கொண்டிருந்தேன். இப்போது எப்படி இருக்கிறீர்கள்?",
                        "Hey " + hey + "I've been thinking about you since you told me about " + e.en + ". How are you holding up?");
            case FIRST_DAY:
                return Line.of(hey + "முதல் நாள் எப்படி இருந்தது?", "Hey " + hey + "how was the first day?");
            case MATCH:
                return Line.of(hey + e.ta + " எப்படி போனது? வெற்றியா?", "Hey " + hey + "how did " + e.en + " go? Did you win?");
            case RESULTS:
                return Line.of(hey + e.ta + " வந்ததா? எப்படி?", "Hey " + hey + "did " + e.en + " come? How did it go?");
            case SURGERY:
                return Line.of(hey + e.ta + " நல்லபடியாக முடிந்ததா?", "Hey " + hey + "how did " + e.en + " go? I hope everything's okay.");
            default:
                return pick.of("follow.went",
                        Line.of(hey + e.ta + " எப்படி போனது?", "Hey " + hey + "how did " + e.en + " go?"),
                        Line.of(hey + e.ta + " பற்றி கேட்க நினைத்தேன், எப்படி போனது?", "I was wondering about " + e.en + ". How did it go?"));
        }
    }

    /** Reaction to the answer to a follow-up: person-like, never a lecture. */
    static Line afterAnswer(LifeEvent e, String answer, Pick pick) {
        int score = Feelings.polarity(answer);
        String a = answer == null ? "" : answer.toLowerCase(Locale.ROOT);
        boolean noNews = a.matches(".*\\b(?:not yet|didn't get|haven't|no news|still waiting|waiting)\\b.*");
        if (e.kind == Kind.SICK) {
            if (score > 0 || a.matches(".*\\b(?:better|fine|ok|okay|discharged|recovering|improving|good)\\b.*")) {
                return pick.of("after.sick.good",
                        Line.of("அது நல்ல செய்தி! நிம்மதியாக இருக்கிறது.", "That's a relief to hear. I'm really glad."),
                        Line.of("சந்தோஷம்! சீக்கிரம் முழுவதும் குணமாகட்டும்.", "Good, that's good news. I hope the recovery stays smooth."));
            }
            return pick.of("after.sick.bad",
                    Line.of("வருத்தமாக இருக்கிறது. உங்கள் பக்கத்தில் நான் இருக்கிறேன். நீங்களும் ஓய்வெடுங்கள்.", "I'm sorry. That's hard on you too. I'm here if you want to talk, and look after yourself as well."),
                    Line.of("கஷ்டமான நேரம். எதாவது உதவி வேண்டுமானால் சொல்லுங்கள்.", "That's a tough stretch. Tell me if there's anything I can do, even just calling someone for you."));
        }
        if (e.kind == Kind.HARD_NEWS) {
            if (score > 0 || a.matches(".*\\b(?:better|fine|ok|okay|managing|alright|good)\\b.*")) {
                return Line.of("கேட்க நிம்மதியாக இருக்கிறது. ஒவ்வொரு நாளாக எடுத்துக்கொள்ளுங்கள்; நான் இங்கே இருக்கிறேன்.",
                        "I'm glad to hear that. Take it one day at a time; I'm here.");
            }
            return Line.of("புரிகிறது, இன்னும் கஷ்டமாகத்தான் இருக்கும். பேச விரும்பும்போது சொல்லுங்கள், கேட்கிறேன்.",
                    "That makes sense; it takes time. Whenever you want to talk, I'm listening.");
        }
        if (noNews) {
            return Line.of("சரி, காத்திருப்பது கடினம். செய்தி வந்ததும் சொல்லுங்கள்.", "Waiting is the hardest part. Tell me when you hear.");
        }
        if (score >= 1) {
            return pick.of("after.good",
                    Line.of("சூப்பர்! கேட்கவே சந்தோஷமாக இருக்கிறது. உங்களுக்கு பெருமைப்படலாம்.", "That's great to hear! You should be proud."),
                    Line.of("அருமை! நான் சொன்னேனே, உங்களால் முடியும் என்று.", "Brilliant! Told you that you had it."),
                    Line.of("நல்ல செய்தி! கொண்டாடுங்கள்.", "Good news! Go treat yourself a little."));
        }
        if (score <= -1) {
            return pick.of("after.bad",
                    Line.of("அடடா, வருத்தமாக இருக்கிறது. ஒரு நாள் எல்லாவற்றையும் தீர்மானிக்காது. நான் கேட்கிறேன், சொல்ல விரும்பினால் சொல்லுங்கள்.",
                            "Ah, I'm sorry. One day doesn't decide everything. I'm listening if you want to talk about it."),
                    Line.of("சரி, கஷ்டமாக இருந்திருக்கும். இன்று கொஞ்சம் ஓய்வெடுங்கள்.", "That sounds rough. Be easy on yourself tonight."));
        }
        return pick.of("after.mid",
                Line.of("சரி, சொன்னதற்கு நன்றி. எப்படி உணர்கிறீர்கள்?", "Okay, thanks for telling me. How are you feeling about it?"),
                Line.of("புரிந்தது. முடிந்துவிட்டது என்பதே நிம்மதிதான்.", "Got it. At least it's done now."));
    }

    static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
