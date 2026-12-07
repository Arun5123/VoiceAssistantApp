package com.example.voiceassistant.features.friend;

import com.example.voiceassistant.features.friend.Feelings.Topic;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What a friend says after "how was your day?": one human sentence about what they said (good,
 * rough, or ordinary, with the topic if there was one), plus a good-luck for anything coming up that
 * they mentioned. Pure.
 */
final class DayReaction {
    private DayReaction() {}

    static final class Result {
        final Line line;
        /** Things coming up that the answer mentioned, to be kept. */
        final List<LifeEvents.Found> events;

        Result(Line line, List<LifeEvents.Found> events) {
            this.line = line;
            this.events = events;
        }
    }

    /** {@code answer} is English (translated if it was Tamil) or Tamil as spoken; {@code hour} the clock hour now. */
    static Result react(String answer, String name, int hour, LocalDate today, Pick pick) {
        String a = answer == null ? "" : answer.toLowerCase(Locale.ROOT).replace('’', '\'');
        String n = name == null || name.isEmpty() ? "" : ", " + name;
        int score = Feelings.polarity(a);
        Topic topic = Feelings.topic(a, People.find(a), Topic.NONE);

        List<LifeEvents.Found> events = new ArrayList<>();
        for (String part : a.split("[.;]| and also | also |, and | but ")) {
            LifeEvents.Found f = LifeEvents.extract(part.trim(), today);
            if (f != null && !f.past && f.date != null && !f.date.isBefore(today)) events.add(f);
            else if (f != null && f.kind == LifeEvent.Kind.SICK) events.add(f);
            if (events.size() >= 2) break;
        }

        Line main;
        if (a.trim().isEmpty() || a.matches("^(?:nothing|nothing much|same as usual|usual|normal|okay|ok|fine|just fine|so so|not much)$")) {
            main = pick.of("day.plain",
                    Line.of("சரி, ஒரு சாதாரண நாள். அதுவும் நல்லதுதான்.", "Alright, a quiet one. Those are fine too."),
                    Line.of("சரி" + n + ". சில நாட்கள் அப்படித்தான்.", "Fair enough" + n + ". Some days are just days."));
        } else if (score >= 2 || (score == 1 && !a.matches(".*\\b(?:but|however|though)\\b.*"))) {
            main = pick.of("day.good",
                    Line.of(topicGood(topic) + " கேட்க மகிழ்ச்சி" + n + "!", topicGoodEn(topic) + "Glad to hear it" + n + "!"),
                    Line.of("நல்ல நாள் போல இருக்கிறது! அதை நினைத்துக்கொண்டு தூங்குங்கள்.", "Sounds like a good one! Hold on to that feeling."),
                    Line.of("அருமை! இப்படிப்பட்ட நாட்கள்தான் தேவை.", "Nice, we need more days like that."));
        } else if (score <= -2) {
            main = pick.of("day.rough",
                    Line.of("அடடா, கடினமான நாள் போல" + n + ". " + topicBad(topic) + "இன்று இரவு கொஞ்சம் உங்களை நீங்களே கவனித்துக்கொள்ளுங்கள்.", "Ugh, that sounds like a rough one" + n + ". " + topicBadEn(topic) + "Be kind to yourself tonight."),
                    Line.of("வருத்தமாக இருக்கிறது. இன்று போதும், ஓய்வெடுங்கள். நாளை புதிய நாள்.", "I'm sorry it was heavy. That's enough for today. Tomorrow's a fresh start."));
        } else if (score < 0) {
            main = pick.of("day.meh",
                    Line.of("ஹ்ம், கொஞ்சம் சிரமம் போல. " + topicBad(topic) + "நன்றாக ஓய்வெடுங்கள்.", "Hmm, a bit of a slog. " + topicBadEn(topic) + "Get some rest."),
                    Line.of("புரிகிறது. எல்லா நாளும் எளிதல்ல. நாளை பார்க்கலாம்.", "I get it. Not every day goes smoothly. Tomorrow's another try."));
        } else {
            main = pick.of("day.ok",
                    Line.of("சரி, சொன்னதற்கு நன்றி" + n + ".", "Okay, thanks for telling me" + n + "."),
                    Line.of("புரிகிறது. நல்ல ஓய்வெடுங்கள்.", "Got it. Get some good rest."));
        }
        if (hour >= 23 || hour < 4) {
            main = Line.of(main.ta + " நேரமாகிவிட்டது, தூங்குங்கள்.", main.en + " It's late, get some sleep.");
        }
        StringBuilder en = new StringBuilder(main.en), ta = new StringBuilder(main.ta);
        for (LifeEvents.Found f : events) {
            if (f.kind == LifeEvent.Kind.SICK) {
                en.append(" And I hope ").append(f.en).append(" feels better soon.");
                ta.append(" ").append(f.ta).append(" சீக்கிரம் குணமாகட்டும்.");
            } else {
                en.append(" And good luck with ").append(f.en).append(' ').append(When.say(f.date, today, false)).append("; I'll ask how it went.");
                ta.append(" ").append(f.ta).append(" ").append(When.say(f.date, today, true)).append(" வாழ்த்துகள்; எப்படி போனது என்று கேட்பேன்.");
            }
        }
        return new Result(Line.of(ta.toString(), en.toString()), events);
    }

    private static String topicGoodEn(Topic t) {
        switch (t) {
            case WORK: return "Sounds like work behaved today. ";
            case FAMILY: case PARTNER: return "Time with your people does that. ";
            case STUDIES: return "Nice, studies going well. ";
            default: return "";
        }
    }

    private static String topicGood(Topic t) {
        switch (t) {
            case WORK: return "வேலை நன்றாக நடந்தது போல.";
            case FAMILY: case PARTNER: return "குடும்பத்துடன் இருந்தால் அப்படித்தான்.";
            case STUDIES: return "படிப்பு நன்றாக போகிறது.";
            default: return "";
        }
    }

    private static String topicBadEn(Topic t) {
        switch (t) {
            case WORK: return "Work days like that drain you. ";
            case MONEY: return "Money stress is exhausting. ";
            case HEALTH: return "I hope you're looking after your health. ";
            case FAMILY: case PARTNER: case FRIEND: return "People stuff is the hardest kind. ";
            case STUDIES: return "Studies can wear anyone down. ";
            default: return "";
        }
    }

    private static String topicBad(Topic t) {
        switch (t) {
            case WORK: return "அப்படிப்பட்ட வேலை நாள் களைப்பைத் தரும். ";
            case MONEY: return "பணக் கவலை சோர்வடைய வைக்கும். ";
            case HEALTH: return "உடல்நலத்தைப் பார்த்துக்கொள்ளுங்கள். ";
            case FAMILY: case PARTNER: case FRIEND: return "மனிதர்கள் விஷயம்தான் கடினம். ";
            case STUDIES: return "படிப்பு அழுத்தம் யாரையும் சோர்வாக்கும். ";
            default: return "";
        }
    }
}
