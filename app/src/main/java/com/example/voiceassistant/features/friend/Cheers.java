package com.example.voiceassistant.features.friend;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Wins the user reports ("I got promoted") and the days a friend marks (birthday, work anniversary, salary day, streaks). Pure. */
final class Cheers {
    private Cheers() {}

    enum Kind { PROMOTION, JOB, PASSED, HIKE, WON, FINISHED, BOUGHT, FAMILY, DID_IT, GOOD_NEWS }

    static final class Win {
        final Kind kind;
        /** What it was, second person ("the exam"), or "". */
        final String about;

        Win(Kind kind, String about) {
            this.kind = kind;
            this.about = about;
        }
    }

    private static final String I = "(?:i|we)(?:'ve| have| just| finally|'ve just| have just| have finally)* ";
    private static final Pattern PROMOTED = Pattern.compile("^" + I + "(?:got |was |am |been |have been )?promoted$|^" + I + "(?:got|received) (?:a |my )?promotion$");
    private static final Pattern JOB = Pattern.compile("^" + I + "(?:got|received) (?:the |a |an |my )?(?:new |dream )?(?:job|offer|offer letter|placement)(?: (?:at|in|with) .{2,30})?$"
            + "|^" + I + "(?:got |been |was |am )?(?:selected|placed|hired|shortlisted)(?: (?:at|in|for|by) .{2,30})?$|^" + I + "cleared (?:the |my )?(?:interview|final round|hr round)$");
    private static final Pattern PASSED = Pattern.compile("^" + I + "(?:passed|cleared|qualified|aced|topped|got through)(?: (?:in |the |my |all |all my )*(exam|exams|test|neet|jee|upsc|tnpsc|viva|"
            + "semester|class|subject|subjects|course|certification|driving test|licence test|license test|entrance|board exams?))?$");
    private static final Pattern HIKE = Pattern.compile("^" + I + "(?:got|received) (?:a |my |the )?(?:hike|raise|bonus|increment|salary hike|pay rise|appraisal)$");
    private static final Pattern WON = Pattern.compile("^(?:i|we) (?:just |finally )?(?:won|win)(?: (?:the |a |my |first |an? )?(.{2,30}))?$|^i came first(?: in (?:the |my )?(.{2,30}))?$");
    private static final Pattern FINISHED = Pattern.compile("^" + I + "(?:finished|completed|submitted|delivered|shipped|launched|released) (?:my |the |our |a )?(project|assignment|thesis|"
            + "course|marathon|book|report|release|app|website|portfolio|first 10k|10k|half marathon|certification|presentation|work|app launch)$");
    private static final Pattern BOUGHT = Pattern.compile("^" + I + "(?:bought|got|purchased) (?:a |my |our )?(?:brand )?new (car|bike|house|flat|home|scooter|laptop|phone|tv|apartment|plot|land)$");
    private static final Pattern FAMILY = Pattern.compile("^(?:i(?:'m| am)|we(?:'re| are)) (?:getting married|engaged|expecting|having a baby|going to be (?:a )?(?:dad|father|mom|mother|uncle|aunt|grandparents?))$"
            + "|^" + I + "(?:got (?:engaged|married)|are engaged|have a baby|had a baby)$|^my (?:wife|sister|daughter|brother) (?:had a baby|gave birth|is pregnant)$");
    private static final Pattern DID_IT = Pattern.compile("^(?:i|we) (?:did|made|nailed|crushed) it$|^(?:i|we) (?:did|made) it(?: finally)?$");
    private static final Pattern GOOD_NEWS = Pattern.compile("^(?:i have|i've got|got|guess what|i got) (?:some |a bit of )?(?:good|great|big|exciting|wonderful|amazing) news$|^guess what$");

    /** The win in a sentence, or null. */
    static Win win(String command) {
        String c = Feelings.norm(command).replaceAll("^(?:oh |hey |yay |woohoo |guess what[, ]+)", "");
        if (c.isEmpty() || c.split(" ").length > 14) return null;
        if (c.matches(".*\\d.*") && !FAMILY.matcher(c).matches()) return null; // "I got 5000 salary" belongs to money
        if (PROMOTED.matcher(c).matches()) return new Win(Kind.PROMOTION, "");
        if (HIKE.matcher(c).matches()) return new Win(Kind.HIKE, "");
        if (JOB.matcher(c).matches()) return new Win(Kind.JOB, "");
        Matcher m = PASSED.matcher(c);
        if (m.matches()) return new Win(Kind.PASSED, m.group(1) == null ? "" : "your " + m.group(1));
        m = FINISHED.matcher(c);
        if (m.matches()) return new Win(Kind.FINISHED, "your " + m.group(1));
        m = BOUGHT.matcher(c);
        if (m.matches()) return new Win(Kind.BOUGHT, "your new " + m.group(1));
        if (FAMILY.matcher(c).matches()) return new Win(Kind.FAMILY, "");
        m = WON.matcher(c);
        if (m.matches()) {
            String a = m.group(1) != null ? m.group(1) : m.group(2);
            return new Win(Kind.WON, a == null ? "" : "the " + a.replaceAll("^the ", ""));
        }
        if (DID_IT.matcher(c).matches()) return new Win(Kind.DID_IT, "");
        if (GOOD_NEWS.matcher(c).matches()) return new Win(Kind.GOOD_NEWS, "");
        return null;
    }

    /** The cheer: specific to what was said, ending in one question that invites the story. */
    static Line cheer(Win w, String name, Pick pick) {
        String n = name == null || name.isEmpty() ? "" : ", " + name;
        switch (w.kind) {
            case PROMOTION:
                return pick.of("cheer.promo",
                        Line.of("வாழ்த்துகள்" + n + "! இது உங்கள் உழைப்புக்குக் கிடைத்த பரிசு. எப்படி கொண்டாடப் போகிறீர்கள்?", "Congratulations" + n + "! That's all your hard work paying off. How are you celebrating?"),
                        Line.of("சூப்பர்! பதவி உயர்வா? உங்களுக்கு தகுதியானதுதான். வீட்டில் சொல்லிவிட்டீர்களா?", "A promotion! You earned it. Have you told your family yet?"));
            case HIKE:
                return pick.of("cheer.hike",
                        Line.of("அருமை" + n + "! உழைப்புக்கு மரியாதை கிடைத்திருக்கிறது. சிறிது கொண்டாடலாமே?", "Nice one" + n + "! Recognition for your work. Going to treat yourself a bit?"),
                        Line.of("வாழ்த்துகள்! இந்த உயர்வு உங்களுக்குத் தகுதியானது.", "Congrats! That raise is well deserved."));
            case JOB:
                return pick.of("cheer.job",
                        Line.of("வாழ்த்துகள்" + n + "! புது வேலை, புது தொடக்கம். எப்போது சேர வேண்டும்?", "Congratulations" + n + "! A new job, a fresh start. When do you start?"),
                        Line.of("அருமையான செய்தி! உங்கள் முயற்சி வீண் போகவில்லை.", "That's wonderful news! All that effort paid off."));
            case PASSED:
                return pick.of("cheer.pass",
                        Line.of("வாழ்த்துகள்" + n + "! " + (w.about.isEmpty() ? "" : "உங்கள் " + examTa(w.about) + " ") + "பாஸ் ஆனது பெரிய விஷயம். எப்படி இருக்கிறது?", "You passed" + (w.about.isEmpty() ? "" : " " + w.about) + "! Congratulations" + n + ". How does it feel?"),
                        Line.of("சூப்பர்! கடின உழைப்புக்கு பலன். சந்தோஷமாக இருக்கிறேன்.", "Yes! All that studying paid off. I'm so happy for you."));
            case WON:
                return pick.of("cheer.won",
                        Line.of("வெற்றி! வாழ்த்துகள்" + n + "! என்ன நடந்தது?", "You won! Congratulations" + n + "! Tell me how it happened."),
                        Line.of("அருமை, நீங்கள்தான் சிறந்தவர்! எப்படி வென்றீர்கள்?", "Brilliant, that's a proper win! How did it go down?"));
            case FINISHED:
                return pick.of("cheer.done",
                        Line.of("முடித்துவிட்டீர்களா" + n + "! வாழ்த்துகள். இப்போது கொஞ்சம் ஓய்வெடுங்கள்.", "You finished " + (w.about.isEmpty() ? "it" : w.about) + n + "! Well done. You've earned a proper break."),
                        Line.of("சூப்பர்! ஒரு பெரிய வேலை முடிந்தது. எப்படி உணர்கிறீர்கள்?", "That's a big one off your plate! How does it feel?"));
            case BOUGHT:
                return pick.of("cheer.bought",
                        Line.of("வாழ்த்துகள்" + n + "! புதியது வாங்கியதில் மகிழ்ச்சி. எப்படி இருக்கிறது?", "Congratulations on " + w.about + n + "! How does it feel?"),
                        Line.of("அருமை! நல்லா அனுபவியுங்கள்.", "Lovely, enjoy it!"));
            case FAMILY:
                return pick.of("cheer.family",
                        Line.of("என்ன ஒரு மகிழ்ச்சியான செய்தி" + n + "! மனமார்ந்த வாழ்த்துகள். வீட்டில் எல்லோரும் எப்படி?", "What wonderful news" + n + "! Heartfelt congratulations. How is everyone at home taking it?"),
                        Line.of("வாழ்த்துகள்! எவ்வளவு சந்தோஷம். சொல்லுங்கள், சொல்லுங்கள்.", "Congratulations! That's such happy news. Tell me more."));
            case DID_IT:
                return pick.of("cheer.didit",
                        Line.of("சூப்பர்" + n + "! என்ன செய்து முடித்தீர்கள்?", "Yes" + n + "! What did you do?"),
                        Line.of("அதானே! நான் சொன்னேனே. என்ன விஷயம்?", "I knew you would! So what was it?"));
            default:
                return pick.of("cheer.news",
                        Line.of("சொல்லுங்கள்" + n + ", கேட்க ஆவலாக இருக்கிறேன்!", "Tell me" + n + ", I'm all ears!"),
                        Line.of("ஆஹா! என்ன செய்தி?", "Ooh! What's the news?"));
        }
    }

    private static String examTa(String about) {
        return about.replace("your ", "").replaceAll(".*", "தேர்வு");
    }

    private static String finishedTa(String about) {
        return about.replace("your ", "");
    }

    /** What the user says back after the cheer ("it was the TCS interview"): a short, glad echo. */
    static Line afterStory(String said, String name, Pick pick) {
        return pick.of("cheer.after",
                Line.of("அருமை! இப்படித்தான் இருக்க வேண்டும். உங்களுக்காக மகிழ்கிறேன்.", "That's great. Really. I'm happy for you."),
                Line.of("கேட்கவே சந்தோஷம்! இதை கொண்டாடுங்கள்.", "Love that. Make sure you celebrate it properly."),
                Line.of("நீங்கள் இதற்கு தகுதியானவர். நன்றாக செய்தீர்கள்.", "You deserve this. Seriously, well done."));
    }

    // ------------------------------------------------------------------ the days a friend marks

    /** What today is for this user. -1 / false when it isn't. */
    static final class Day {
        boolean birthday;
        int turning = -1;
        /** -1: not today; 0: today but the year is unknown. */
        int workYears = -1;
        boolean salaryDay;
        int streak = -1;
    }

    /** Check-in streak lengths worth a word. */
    static boolean streakWorthy(int days) {
        return days == 3 || days == 7 || days == 14 || days == 21 || days == 30 || days == 50 || days == 100 || days == 200 || days == 365;
    }

    /** One warm morning line for today's occasions, or null when there are none. */
    static Line today(Day d, String name, Pick pick) {
        String n = name == null || name.isEmpty() ? "" : " " + name;
        StringBuilder en = new StringBuilder(), ta = new StringBuilder();
        if (d.birthday) {
            en.append("Happy birthday").append(n).append("! ").append(d.turning > 0 ? "Another year, turning " + d.turning + ". " : "")
                    .append("Wishing you a really good year ahead. ");
            ta.append("பிறந்தநாள் வாழ்த்துகள்").append(n).append("! ").append(d.turning > 0 ? d.turning + " வயது. " : "")
                    .append("இந்த வருடம் உங்களுக்கு நல்லதாக அமையட்டும். ");
        }
        if (d.workYears == 0) {
            en.append("It's your work anniversary today. Congratulations, that's worth a small celebration. ");
            ta.append("இன்று உங்கள் வேலை ஆண்டுவிழா. வாழ்த்துகள், சின்னதாக கொண்டாடலாம். ");
        } else if (d.workYears > 0) {
            en.append("It's your work anniversary today: ").append(d.workYears).append(d.workYears == 1 ? " year" : " years").append(" already. Well done. ");
            ta.append("இன்று உங்கள் வேலை ஆண்டுவிழா: ").append(d.workYears).append(" ஆண்டுகள் ஆகிவிட்டன. வாழ்த்துகள். ");
        }
        if (d.salaryDay) {
            Line s = pick.of("cheer.salary",
                    Line.of("இன்று சம்பள நாள்! மாதம் தொடங்கும் முன் கொஞ்சம் சேமிப்புக்கு ஒதுக்கி வையுங்கள்.", "It's salary day! Good moment to set a little aside before the month starts spending it."),
                    Line.of("சம்பள நாள் வாழ்த்துகள்! முதலில் பில்களையும் சேமிப்பையும் பார்த்துக்கொள்ளுங்கள்.", "Salary day, nice! Bills and savings first, treats after."));
            en.append(s.en).append(' ');
            ta.append(s.ta).append(' ');
        }
        if (d.streak > 0) {
            en.append("You've checked in with me ").append(d.streak).append(" days in a row. I like that. ");
            ta.append("தொடர்ந்து ").append(d.streak).append(" நாட்கள் என்னிடம் பேசியிருக்கிறீர்கள். எனக்கு மகிழ்ச்சி. ");
        }
        if (en.length() == 0) return null;
        return Line.of(ta.toString().trim(), en.toString().trim());
    }

    private static final Pattern ANNIVERSARY = Pattern.compile("^my (?:work|job|office|company) anniversary is (?:on |in )?(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? ([a-z]+)(?: (\\d{4}))?$"
            + "|^my (?:work|job|office|company) anniversary is (?:on |in )?([a-z]+) (\\d{1,2})(?:st|nd|rd|th)?(?:,? (\\d{4}))?$"
            + "|^i joined (?:work|my company|the company|my office|this company)(?: [a-z]+)? on (?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? ([a-z]+)(?: (\\d{4}))?$");
    private static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"};

    /** "my work anniversary is 15 June 2021" -> "06-15" or "2021-06-15"; null when it isn't one. */
    static String anniversary(String command) {
        String c = Feelings.norm(command).replaceAll("^(?:hey |ok )", "");
        Matcher m = ANNIVERSARY.matcher(c);
        if (!m.matches()) return null;
        String day, month, year;
        if (m.group(1) != null) { day = m.group(1); month = m.group(2); year = m.group(3); }
        else if (m.group(4) != null) { day = m.group(5); month = m.group(4); year = m.group(6); }
        else { day = m.group(7); month = m.group(8); year = m.group(9); }
        int mi = -1;
        for (int i = 0; i < 12; i++) if (MONTHS[i].equals(month) || (month.length() >= 3 && MONTHS[i].startsWith(month))) mi = i + 1;
        int d = Integer.parseInt(day);
        if (mi < 0 || d < 1 || d > 31) return null;
        return (year == null ? "" : year + "-") + String.format(Locale.ROOT, "%02d-%02d", mi, d);
    }
}
