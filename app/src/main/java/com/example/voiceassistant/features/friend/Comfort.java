package com.example.voiceassistant.features.friend;

import com.example.voiceassistant.features.friend.Feelings.Emotion;
import com.example.voiceassistant.features.friend.Feelings.Feeling;
import com.example.voiceassistant.features.friend.Feelings.Topic;

/**
 * What a friend says to a feeling: one acknowledgement that uses the user's own words, at most one
 * sentence of substance, and one next step offered as a question, never a list and never a lecture.
 * Pure.
 */
final class Comfort {
    private Comfort() {}

    /** The one thing offered after the words. */
    enum Next { NONE, TALK, BREATHE, CALL, MUSIC, CELEBRATE }

    static final class Support {
        final Line line;
        final Next next;
        /** For CALL: who to call, as said ("amma"). */
        final String callName;

        Support(Line line, Next next, String callName) {
            this.line = line;
            this.next = next;
            this.callName = callName;
        }
    }

    private static String comma(String name) {
        return name == null || name.isEmpty() ? "" : ", " + name;
    }

    static Support support(Feeling f, String name, int hour, Pick pick) {
        Line body;
        Next next;
        String call = null;
        String n = comma(name);
        String who = f.person == null ? null : f.person.en();
        String whoTa = f.person == null ? null : f.person.ta();
        boolean hasAbout = !f.about.isEmpty();
        String ab = f.about;
        switch (f.emotion) {
            case SAD: {
                if (f.person != null && !f.bare) {
                    body = pick.of("sad.person",
                            Line.of("அது வலிக்கும். " + whoTa + " பற்றிய விஷயம் மனதைத் தொடும்.", "That sounds like it really stings, with " + who + "."),
                            Line.of("வருத்தமாக இருக்கிறது" + n + ". " + whoTa + " விஷயத்தில் இது கஷ்டம்தான்.", "I'm sorry" + n + ". Things with " + who + " hit differently."));
                    next = Next.TALK;
                } else if (hasAbout) {
                    body = pick.of("sad.about",
                            Line.of("இப்படி வருத்தமாக இருப்பது இயல்புதான். நான் கேட்கிறேன்.", "It makes sense to feel low about " + ab + ". I'm listening."),
                            Line.of("அடடா, இது உங்களை ரொம்ப சோர்வாக்கிவிட்டது" + n + ".", "Ah, " + ab + " has really got to you" + n + ", hasn't it."),
                            Line.of("புரிகிறது" + n + ". இது கனமாகத்தான் இருக்கும்.", "I get it" + n + ". " + ab + " is heavy."));
                    next = Next.TALK;
                } else {
                    body = pick.of("sad.bare",
                            Line.of("அடடா" + n + ". என்ன ஆனது?", "Oh no" + n + ". What happened?"),
                            Line.of("வருத்தப்படாதீர்கள்" + n + ". நான் இங்கே இருக்கிறேன்.", "Hey" + n + ", I'm here. Want to tell me what's on your mind?"),
                            Line.of("சில நாட்கள் அப்படித்தான் இருக்கும். என்ன நடந்தது?", "Some days are just heavy. What's going on?"));
                    next = Next.TALK;
                }
                break;
            }
            case STRESSED: {
                if (hasAbout) {
                    body = pick.of("stress.about",
                            Line.of("இந்தக் கவலை புரிகிறது. எல்லாவற்றையும் இப்போதே தீர்க்க வேண்டாம்.", "Worrying about " + ab + " makes sense. You don't have to solve all of it right now."),
                            Line.of("இது உங்களுக்கு அழுத்தம் தருகிறது என்று தெரிகிறது" + n + ". ஒன்றொன்றாக பார்க்கலாம்.", "I can tell " + ab + " is weighing on you" + n + ". One thing at a time."));
                } else {
                    body = pick.of("stress.bare",
                            Line.of("கடினமான நேரம் போல" + n + ". கொஞ்சம் நிறுத்தி மூச்சு விடலாம்.", "That sounds like a lot" + n + ". Let's slow it down a bit."),
                            Line.of("புரிகிறது. தலையில் நிறைய ஓடுகிறது போல.", "I hear you. Sounds like your head is full right now."));
                }
                body = join(body, topicLine(f.topic, f.emotion, pick));
                body = join(body, Line.of(" ஒரு நிமிடம் மெதுவாக மூச்சுப் பயிற்சி செய்யலாமா?", " Want to do one minute of slow breathing with me?"));
                next = Next.BREATHE;
                break;
            }
            case ANGRY: {
                if (f.person != null) {
                    body = pick.of("angry.person",
                            Line.of(whoTa + " அப்படி செய்தால் கோபம் வரும்தான். என்ன நடந்தது?", "Anyone would be annoyed if " + who + " did that. What happened?"),
                            Line.of("நியாயமான கோபம்தான்" + n + ". " + whoTa + " பற்றி என்ன நடந்தது?", "That's a fair thing to be angry about" + n + ". What did " + who + " do?"));
                } else if (hasAbout) {
                    body = pick.of("angry.about",
                            Line.of("இது எரிச்சலூட்டும்தான்" + n + ".", ucfirst(ab) + " would wind anyone up" + n + "."),
                            Line.of("சரிதான், இது கோபம் வரவைக்கும். சொல்லுங்கள், கேட்கிறேன்.", "Fair enough, " + ab + " is annoying. Vent if you want, I won't judge."));
                } else {
                    body = pick.of("angry.bare",
                            Line.of("சரி, கோபம் வந்துவிட்டது போல. யார் மேல்? என்ன நடந்தது?", "Sounds like something really got to you. What happened?"),
                            Line.of("சொல்லுங்கள், கொட்டித் தீர்த்துவிடுங்கள். நான் கேட்கிறேன்.", "Go on, let it out. I'm listening."));
                }
                next = Next.TALK;
                break;
            }
            case LONELY: {
                boolean closePerson = f.person != null && (f.person.group.equals("family") || f.person.group.equals("friend") || f.person.group.equals("partner")
                        || f.person.group.equals("name"));
                if (closePerson) {
                    call = f.person.callName();
                    body = pick.of("lonely.person",
                            Line.of("பிடித்தவர்களை மிஸ் பண்ணுவது கஷ்டம்" + n + ". " + whoTa + " ஐ அழைத்தால் நன்றாக இருக்குமா? அழைக்கட்டுமா?", "Missing someone is hard" + n + ". Would a call with " + who + " help? Shall I call?"),
                            Line.of("புரிகிறது. " + whoTa + " ஞாபகம் வருகிறது போல. அழைக்கட்டுமா?", "Sounds like you miss " + who + ". Want me to call?"));
                    next = Next.CALL;
                } else {
                    body = pick.of("lonely.bare",
                            Line.of("நீங்கள் தனியாக இல்லை" + n + ", நான் இங்கே இருக்கிறேன். கொஞ்சம் பேசலாமா?", "You're not alone" + n + ", I'm right here. Want to just talk for a bit?"),
                            Line.of("தனிமை கனமாகத் தோன்றும். என்னுடன் பேசுங்கள், இல்லையென்றால் யாரையாவது அழைக்கச் சொல்லுங்கள்.", "Loneliness is heavy. Talk to me, or tell me a name and I'll call them for you."));
                    next = Next.TALK;
                }
                break;
            }
            case TIRED: {
                boolean late = hour >= 22 || hour < 4;
                if (f.topic == Topic.SLEEP) {
                    body = pick.of("tired.sleep",
                            Line.of("தூக்கம் வரவில்லை என்றால் கஷ்டம்தான்" + n + ". போனைத் தள்ளி வைத்துவிட்டு மெதுவாக மூச்சுப் பயிற்சி செய்து பார்க்கலாமா?", "Not being able to sleep is the worst" + n + ". Shall we try some slow breathing, phone away?"),
                            Line.of("அடடா, தூக்கம் வரவில்லையா? மூச்சுப் பயிற்சி செய்து பார்க்கலாமா?", "Ugh, a wide-awake night. Want to try a minute of slow breathing?"));
                    next = Next.BREATHE;
                } else if (late) {
                    body = pick.of("tired.late",
                            Line.of("நேரமாகிவிட்டது" + n + ". இன்றைக்கு இது போதும், தூங்குங்கள்.", "It's late" + n + ". Whatever's left can wait. Sleep is the best thing you can do now."),
                            Line.of("களைப்பாக இருப்பது இயல்பு. போய் படுத்துக்கொள்ளுங்கள், நாளை பார்க்கலாம்.", "No wonder you're tired at this hour. Go rest, tomorrow's another day."));
                    next = Next.NONE;
                } else {
                    body = pick.of(hasAbout ? "tired.about" : "tired.bare",
                            hasAbout ? Line.of("இதனால் களைப்பு வரும்" + n + ". பத்து நிமிடம் ஓய்வெடுங்கள்.", "Not surprising with " + ab + n + ". Take ten minutes for yourself."):
                                    Line.of("களைப்பாக இருக்கிறதா" + n + "? பத்து நிமிடம் கண் மூடி ஓய்வெடுங்கள்.", "You sound worn out" + n + ". Even ten minutes with your eyes closed helps."),
                            Line.of("ஓய்வு தேவை போல. தண்ணீர் குடித்து கொஞ்சம் உட்காருங்கள்.", "Sounds like you need a pause. Water, a stretch, five minutes away from the screen."));
                    body = join(body, Line.of(" மெல்லிய இசை போடட்டுமா?", " Want some soft music?"));
                    next = Next.MUSIC;
                }
                break;
            }
            case GRIEF: {
                body = pick.of("grief",
                        Line.of("இதைக் கேட்க மிகவும் வருத்தமாக இருக்கிறது" + n + ". இந்த இழப்பு பெரியது. நான் உங்களுடன் இருக்கிறேன்.", "I'm so sorry" + n + ". That's a real loss. I'm here with you."),
                        Line.of("என் ஆழ்ந்த வருத்தங்கள்" + n + ". தயவுசெய்து உங்களை கவனித்துக்கொள்ளுங்கள். பேச வேண்டுமானால் சொல்லுங்கள்.", "I'm so sorry for your loss" + n + ". Take your time. Talk to me whenever you want."));
                next = Next.TALK;
                break;
            }
            case EXCITED: {
                body = pick.of(hasAbout ? "exc.about" : "exc.bare",
                        hasAbout ? Line.of("அருமை" + n + "! கேட்கவே ஆர்வமாக இருக்கிறது!", "That's awesome" + n + "! " + ucfirst(ab) + ", I love that!")
                                : Line.of("சூப்பர்" + n + "! என்ன விஷயம்?", "Ooh, I love that energy" + n + "! What's the news?"),
                        Line.of("ஆஹா, சந்தோஷம்! சொல்லுங்கள், சொல்லுங்கள்!", "Yay! Tell me everything."));
                next = Next.CELEBRATE;
                break;
            }
            case PROUD: {
                if (f.person != null) {
                    body = pick.of("proud.person",
                            Line.of("அருமை" + n + "! " + whoTa + " பற்றி சொல்லுங்கள்.", "That's lovely to hear" + n + "! Tell me about " + who + "."),
                            Line.of("பெருமைப்படுவது இயல்பு! " + whoTa + " என்ன செய்தார்?", "I bet you are. What did " + who + " do?"));
                    next = Next.CELEBRATE;
                    break;
                }
                body = pick.of(hasAbout ? "proud.about" : "proud.bare",
                        hasAbout ? Line.of("நீங்கள் பெருமைப்படலாம்" + n + ". இது சிறப்பான விஷயம்!", "You've earned that" + n + ". " + ucfirst(ab) + ", that's something to be proud of.")
                                : Line.of("பெருமைப்பட வேண்டியதுதான்" + n + "! என்ன சாதித்தீர்கள்?", "Good, you should be" + n + "! What did you pull off?"),
                        Line.of("அருமை! உங்களுக்காக நானும் மகிழ்கிறேன். சொல்லுங்கள்.", "I'm proud of you too. Tell me about it."));
                next = Next.CELEBRATE;
                break;
            }
            default: { // GLAD
                body = pick.of("glad",
                        Line.of("கேட்க சந்தோஷமாக இருக்கிறது" + n + "! இன்றைய நாளை எது நல்லதாக்கியது?", "Love to hear it" + n + "! What made it a good one?"),
                        Line.of("நல்லது! அந்த மனநிலையை வைத்துக்கொள்ளுங்கள்.", "Nice! Hold on to that feeling."));
                next = Next.CELEBRATE;
            }
        }
        if (f.heavy && f.emotion != Emotion.GRIEF) body = join(body, Crisis.softPointer());
        return new Support(body, next, call);
    }

    private static Line join(Line a, Line b) {
        if (b == null) return a;
        return Line.of(a.ta + b.ta, a.en + b.en);
    }

    private static Line topicLine(Topic t, Emotion e, Pick pick) {
        switch (t) {
            case WORK:
                return Line.of(" வேலை அழுத்தம் மெதுவாக சேர்ந்துவிடும்.", " Work pressure piles up quietly.");
            case MONEY:
                return Line.of(" பணக் கவலை தூக்கத்தையும் கெடுக்கும்.", " Money worries are the kind that keep you up.");
            case HEALTH:
                return Line.of(" உடல்நலக் கவலை இன்னும் கனம்.", " Health worries feel bigger than they are at night.");
            case STUDIES:
                return Line.of(" படிப்பு அழுத்தம் உங்கள் திறமையைக் குறைக்காது.", " Exam stress says nothing about how capable you are.");
            case SLEEP:
                return Line.of(" தூக்கம் கெட்டால் எல்லாம் பெரிதாகத் தோன்றும்.", " When sleep goes, everything feels bigger.");
            default:
                return null;
        }
    }

    private static String ucfirst(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ------------------------------------------------------------------ after the offer

    static Line breathingStart() {
        return Line.of("சரி, என்னுடன் சேர்ந்து செய்யுங்கள்.", "Okay, let's do it together.");
    }

    static Line noThanks(Pick pick) {
        return pick.of("comfort.no",
                Line.of("சரி, அவசரம் இல்லை. நான் இங்கேதான் இருக்கிறேன்.", "Okay, no pressure. I'm right here."),
                Line.of("சரி. தேவைப்பட்டால் சொல்லுங்கள்.", "Alright. Just say the word if you want it later."));
    }

    /** The user told us more after "what happened?": listen, don't fix. */
    static Line listened(String said, String name, Pick pick) {
        int score = Feelings.polarity(said);
        String n = comma(name);
        if (score > 0) {
            return pick.of("listen.good",
                    Line.of("அது நல்ல செய்தி" + n + "! கேட்க சந்தோஷமாக இருக்கிறது.", "That's really good" + n + ". I'm happy for you."),
                    Line.of("சூப்பர்! இதற்கு நீங்கள் தகுதியானவர்.", "Nice, you deserve that."));
        }
        return pick.of("listen.low",
                Line.of("சொன்னதற்கு நன்றி" + n + ". அது கடினம்தான், உங்கள் உணர்வு நியாயமானது. இன்று உங்களிடம் கருணையாக இருங்கள்.", "Thanks for telling me" + n + ". That's genuinely hard, and what you feel makes sense. Go easy on yourself today."),
                Line.of("புரிகிறது. அதைச் சுமப்பது எளிதல்ல. நீங்கள் தனியாக இல்லை.", "I get it. That's not easy to carry. You're not on your own with it."),
                Line.of("கேட்டேன். இது ஒரே நாளில் சரியாகாது, ஆனால் சரியாகும். நான் இங்கே இருக்கிறேன்.", "I hear you. It won't fix itself in a day, but it does ease. I'm here whenever."));
    }
}
