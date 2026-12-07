package com.example.voiceassistant.features.mailsweep;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The spoken summary of a sweep: grouped by app and account, honest about what could not be read. */
final class SweepSpeech {
    private SweepSpeech() {}

    private static String plural(int n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    private static String tamilCount(int n) {
        return n + " மெயில்" + (n == 1 ? "" : "கள்");
    }

    /** "Ravi, Amazon and 2 others" from the senders of these rows, newest first. */
    static String senders(List<MailRow> rows, boolean tamil) {
        Set<String> names = new LinkedHashSet<>();
        for (MailRow r : rows) if (!r.sender.isEmpty()) names.add(r.sender);
        List<String> all = new ArrayList<>(names);
        if (all.isEmpty()) return "";
        int shown = Math.min(3, all.size());
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < shown; i++) {
            if (i > 0) b.append(i == shown - 1 && all.size() == shown ? (tamil ? " மற்றும் " : " and ") : ", ");
            b.append(all.get(i));
        }
        int more = all.size() - shown;
        if (more > 0) b.append(tamil ? " மற்றும் இன்னும் " + more + " பேர்" : " and " + plural(more, "other", "others"));
        return b.toString();
    }

    static String speak(SweepResult r, boolean tamil) {
        StringBuilder b = new StringBuilder();
        for (SweepResult.AppResult app : r.apps) line(b, app, tamil);
        int removed = r.totalRemoved();
        if (removed > 0) {
            b.append(tamil ? "நீங்கள் ஏற்கனவே பார்த்த " + removed + " மெயிலை நினைவிலிருந்து நீக்கினேன். "
                    : "I dropped " + plural(removed, "email", "emails") + " you've already dealt with. ");
        }
        return b.toString().trim();
    }

    private static void line(StringBuilder b, SweepResult.AppResult app, boolean tamil) {
        String name = app.app.label(tamil);
        switch (app.status) {
            case NOT_INSTALLED:
                b.append(tamil ? name + " இந்த போனில் இல்லை. " : name + " isn't installed. ");
                return;
            case NOT_SHOWN:
                b.append(tamil ? name + " திரையில் வரவில்லை, அதனால் தவிர்த்தேன். போன் லாக் ஆக இருந்தால் அன்லாக் செய்து மீண்டும் கேளுங்கள். "
                        : "I couldn't get " + name + " on the screen, so I skipped it. If the phone is locked, unlock it and ask again. ");
                return;
            case UNREADABLE:
                b.append(tamil ? name + " பட்டியலைப் படிக்க முடியவில்லை. அதன் இன்பாக்ஸ் திரையில் இருக்கட்டும், மீண்டும் கேளுங்கள். "
                        : "I couldn't read " + name + "'s inbox list. Leave it on its inbox screen and ask me again. ");
                return;
            default:
                break;
        }
        for (SweepResult.Account a : app.accounts) {
            String where = a.name.isEmpty() ? name : name + ", " + a.name;
            if (!a.read) {
                b.append(tamil ? where + " ஐ மாற்றவோ படிக்கவோ முடியவில்லை. " : "I couldn't open " + where + ". ");
                continue;
            }
            int n = a.waiting.size();
            if (n == 0) {
                b.append(tamil ? where + ": காத்திருக்கும் மெயில் இல்லை. " : where + ": nothing waiting. ");
                continue;
            }
            String who = senders(a.waiting, tamil);
            b.append(tamil ? where + ": " + tamilCount(n) + (who.isEmpty() ? "" : ", " + who + " இடமிருந்து") + ". "
                    : where + ": " + plural(n, "email", "emails") + " waiting" + (who.isEmpty() ? "" : ", from " + who) + ". ");
        }
        if (app.app == MailApp.GMAIL || app.signedIn > 1) {
            if (app.accountsUnknown) {
                b.append(tamil ? "எந்த கணக்குகள் உள்ளன என்று தெரியவில்லை, திரையில் இருந்த கணக்கை மட்டும் படித்தேன். "
                        : "I couldn't tell which accounts are signed in, so I only read the one on screen. ");
            } else if (app.unreadAccounts() > 0) {
                b.append(tamil ? "சில கணக்குகளைப் படிக்க முடியவில்லை. " : "Some accounts could not be read. ");
            }
        }
    }

    /** How the walk is announced, before it starts. */
    static String starting(List<MailApp> apps, boolean tamil) {
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < apps.size(); i++) {
            if (i > 0) names.append(tamil ? " மற்றும் " : " and ");
            names.append(apps.get(i).label(tamil));
        }
        return tamil ? names + " திறந்து மெயில்களைப் பார்க்கிறேன்." : "Opening " + names + " to check your email.";
    }

    /** The line for one mail when reading them out. */
    static String item(MailRow r, boolean tamil) {
        String who = r.sender.isEmpty() ? (tamil ? "தெரியாத அனுப்புநர்" : "someone") : r.sender;
        String subj = r.subject.isEmpty() ? r.snippet : r.subject;
        return tamil ? who + ": " + subj + ". " : "From " + who + ": " + subj + ". ";
    }
}
