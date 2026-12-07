package com.example.voiceassistant.features.health;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Spoken texts for the health features, in English and Tamil. */
final class HealthText {
    private HealthText() {}

    static final int WATER_GOAL = 8;

    static String glasses(int n, boolean tamil) {
        if (tamil) return n + " கிளாஸ்";
        return n == 1 ? "1 glass" : n + " glasses";
    }

    static String waterLogged(int added, String unit, int total, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        if (tamil) {
            sb.append("பதிவு செய்தேன். ");
            if (unit.equals("bottle") || unit.equals("litre") || unit.equals("ml")) {
                sb.append("அது ").append(glasses(added, true)).append(" என கணக்கிட்டேன். ");
            }
            sb.append("இன்று ").append(glasses(total, true)).append(" தண்ணீர் குடித்துள்ளீர்கள். ");
        } else {
            sb.append("Logged. ");
            if (unit.equals("bottle") || unit.equals("litre") || unit.equals("ml")) {
                sb.append("I've counted that as ").append(glasses(added, false)).append(". ");
            }
            sb.append("That's ").append(glasses(total, false)).append(" of water today. ");
        }
        sb.append(goalLine(total, tamil));
        return sb.toString().trim();
    }

    static String waterStatus(int total, boolean remindersOn, int intervalMinutes, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        if (total == 0) {
            sb.append(tamil ? "இன்று இதுவரை தண்ணீர் எதுவும் பதிவு செய்யவில்லை. குடித்தவுடன் 'நான் ஒரு கிளாஸ் தண்ணீர் குடித்தேன்' என்று சொல்லுங்கள்."
                    : "You haven't logged any water today. Just tell me \"I drank a glass of water\" when you do.");
        } else {
            sb.append(tamil ? "இன்று " + glasses(total, true) + " தண்ணீர் குடித்துள்ளீர்கள். "
                    : "You've had " + glasses(total, false) + " of water today. ");
            sb.append(goalLine(total, tamil));
        }
        if (remindersOn) {
            sb.append(' ').append(tamil ? "தண்ணீர் நினைவூட்டல்கள் " + every(intervalMinutes, true) + " இயக்கத்தில் உள்ளன."
                    : "Water reminders are on, " + every(intervalMinutes, false) + ".");
        }
        return sb.toString().trim();
    }

    private static String goalLine(int total, boolean tamil) {
        int left = WATER_GOAL - total;
        if (left > 0) {
            return tamil ? "இலக்கை அடைய இன்னும் " + glasses(left, true) + "." : left + " more to reach your goal of 8.";
        }
        return tamil ? "இன்றைய 8 கிளாஸ் இலக்கை அடைந்துவிட்டீர்கள், அருமை!" : "You've reached your goal of 8 glasses. Well done!";
    }

    /** "every 2 hours" / "every 30 minutes" / "ஒவ்வொரு 2 மணி நேரத்துக்கும்". */
    static String every(int minutes, boolean tamil) {
        if (tamil) {
            if (minutes % 60 == 0) return minutes == 60 ? "ஒவ்வொரு மணி நேரமும்" : "ஒவ்வொரு " + (minutes / 60) + " மணி நேரத்துக்கும்";
            return "ஒவ்வொரு " + minutes + " நிமிடத்துக்கும்";
        }
        if (minutes % 60 == 0) return minutes == 60 ? "every hour" : "every " + (minutes / 60) + " hours";
        if (minutes > 60) return String.format(Locale.ROOT, "every %d hours %d minutes", minutes / 60, minutes % 60);
        return "every " + minutes + " minutes";
    }

    /** "11 PM", "10:30 PM", "12 midnight". */
    static String clock(int hour, int minute, boolean tamil) {
        if (tamil) {
            String period = hour < 4 ? "இரவு" : hour < 12 ? "காலை" : hour < 16 ? "மதியம்" : hour < 19 ? "மாலை" : "இரவு";
            int h12 = hour % 12 == 0 ? 12 : hour % 12;
            return period + " " + h12 + (minute > 0 ? ":" + String.format(Locale.ROOT, "%02d", minute) : "") + " மணி";
        }
        if (hour == 0 && minute == 0) return "midnight";
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        return h12 + (minute > 0 ? ":" + String.format(Locale.ROOT, "%02d", minute) : "") + (hour < 12 ? " AM" : " PM");
    }

    static String steps(long steps, boolean partial, String startedAt, boolean tamil) {
        return steps(steps, partial, startedAt, tamil, 0);
    }

    /** With a daily goal, the progress towards it replaces the general tip. */
    static String steps(long steps, boolean partial, String startedAt, boolean tamil, int goal) {
        String tip = goal > 0 ? StepGoal.progress(steps, goal, tamil).trim() : stepsTip(steps, tamil);
        String n = String.format(Locale.ROOT, "%,d", steps);
        if (tamil) {
            String s = "இன்று சுமார் " + n + " அடிகள் நடந்துள்ளீர்கள்";
            if (partial) s += " (" + startedAt + " முதல் கணக்கிட்டது)";
            return s + ". இது தொலைபேசியின் சென்சார் கணக்கு, தோராயமானது. " + tip;
        }
        String s = "You've walked about " + n + " steps today";
        if (partial) s += ", counting from " + startedAt;
        return s + ". It's the phone's sensor count, so it's approximate. " + tip;
    }

    private static String stepsTip(long steps, boolean tamil) {
        if (steps >= 10000) return tamil ? "10,000 அடிகளைத் தாண்டிவிட்டீர்கள், அருமை!" : "That's over 10,000. Great job!";
        if (steps >= 7000) return tamil ? "நல்ல நடை!" : "Nice going!";
        return tamil ? "சிறிது நடை போடலாமா?" : "Maybe a short walk later?";
    }

    // ---- guided 4-7-8 breathing ----

    static final class Step {
        final String text;
        /** Silence after the text is spoken, ms. */
        final long pauseMs;

        Step(String text, long pauseMs) {
            this.text = text;
            this.pauseMs = pauseMs;
        }
    }

    static final int BREATH_ROUNDS = 3;

    /** The whole session; the last step closes the conversation. */
    static List<Step> breathing(boolean tamil) {
        List<Step> steps = new ArrayList<>();
        steps.add(new Step(tamil
                ? "சரி, நாம் சேர்ந்து 4-7-8 மூச்சுப் பயிற்சி மூன்று சுற்றுகள் செய்வோம். வசதியாக அமருங்கள், தோள்களைத் தளர்த்துங்கள். "
                + "முதலில் வாய் வழியாக முழுவதுமாக மூச்சை வெளியே விடுங்கள்."
                : "Okay, let's do three rounds of 4-7-8 breathing together. Sit comfortably and relax your shoulders. "
                + "First, breathe out completely through your mouth.", 3000));
        for (int round = 1; round <= BREATH_ROUNDS; round++) {
            String in;
            if (tamil) {
                in = (round == 1 ? "" : "சுற்று " + round + ". ") + "மூக்கு வழியாக அமைதியாக மூச்சை உள்ளே இழுங்கள், நான்கு எண்ணும் வரை.";
            } else {
                in = (round == 1 ? "" : "Round " + round + ". ") + "Breathe in quietly through your nose, for a count of four.";
            }
            steps.add(new Step(in, 4000));
            steps.add(new Step(tamil ? "மூச்சை அடக்குங்கள், ஏழு எண்ணும் வரை." : "Hold your breath, for seven.", 7000));
            steps.add(new Step(tamil ? "இப்போது வாய் வழியாக மெதுவாக வெளியே விடுங்கள், எட்டு எண்ணும் வரை."
                    : "Now breathe out slowly through your mouth, for eight.", 8000));
        }
        steps.add(new Step(tamil
                ? "அருமை. மூன்று சுற்றுகள் முடிந்தன. சில நொடிகள் இயல்பாக மூச்சு விடுங்கள். மன அழுத்தம் தொடர்ந்தால் நம்பிக்கையான ஒருவரிடம் பேசுங்கள்."
                : "Well done. That's three rounds. Breathe normally for a few moments. If the stress stays with you, "
                + "do talk to someone you trust.", 0));
        return steps;
    }
}
