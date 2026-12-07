package com.example.voiceassistant.features.askpop;

/** Lines for the notification and the pop-up. Pure. */
final class AskLines {
    private AskLines() {}

    static String notificationTitle(String question, boolean tamil) {
        String q = question == null ? "" : question.replaceAll("\\s+", " ").trim();
        if (q.length() > 70) q = q.substring(0, 67).trim() + "...";
        return (tamil ? "Jarvis கேட்டது: " : "Jarvis asked: ") + q;
    }

    static String confirmHeader(boolean tamil) {
        return tamil ? "இதைச் செய்யட்டுமா? முழு விவரம்:" : "Please check what will happen:";
    }

    static String dismiss(boolean tamil) {
        return tamil ? "பிறகு" : "Not now";
    }

    static String send(boolean tamil) {
        return tamil ? "அனுப்பு" : "Send";
    }

    static String typeHint(boolean tamil) {
        return tamil ? "உங்கள் பதில்" : "Your answer";
    }
}
