package com.example.voiceassistant.features.wishes;

import android.content.Context;

import com.example.voiceassistant.assist.CalendarHelper;
import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.briefing.ContactDates;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Birthday and anniversary wishes: who celebrates (contacts and calendar), a personal wish drafted
 * for them (their kin nickname, a tone that fits, English or Tamil), sent on the right app after a
 * clear yes.
 *
 * <p>What the user can say:
 * <ul>
 *   <li>"whose birthday is today", "any birthdays this week", "anniversaries this month"</li>
 *   <li>"send a birthday wish", "send Ravi a birthday wish", "write an anniversary message for Amma in Tamil",
 *       "draft a birthday wish for my wife on WhatsApp"</li>
 *   <li>then: "another one", "in Tamil", "say ...", "change it", "as a voice note", "on Telegram", "send it", "no"</li>
 *   <li>"turn off birthday alerts", "turn on birthday alerts", "are birthday alerts on"
 *       (the 9 AM check that offers today's wishes)</li>
 * </ul>
 * "When is Ravi's birthday" stays with the briefing's birthday feature.
 */
public class WishesFeature implements Feature {
    /** Word questions belong to the dictionary ("meaning of birthday"). */
    private static final Pattern WORD_QUESTION = Pattern.compile(
            "\\b(?:meaning|define|definition|spell|spelling|synonyms?|antonyms?|translate|pronounce|pronunciation)\\b");

    @Override
    public String id() {
        return "wishes";
    }

    @Override
    public boolean matches(String command) {
        return command != null && !WORD_QUESTION.matcher(command).find() && WishCommands.parse(command) != null;
    }

    /** Before the briefing's birthday feature and the built-in messaging. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        WishCommands.Parsed p = WishCommands.parse(command);
        if (p == null) {
            c.reply(c.t("மன்னிக்கவும், அது புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (p.type) {
            case ALERTS_ON:
                WishAlerts.setOn(c.context(), true);
                c.reply(c.t("சரி, ஒவ்வொரு காலையும் 9 மணிக்கு இன்றைய பிறந்தநாள், திருமண நாட்களைச் சொல்லி வாழ்த்து எழுதித் தருகிறேன்.",
                        "Okay, every morning at 9 I'll tell you whose birthday or anniversary it is and offer to write a wish."));
                return;
            case ALERTS_OFF:
                WishAlerts.setOn(c.context(), false);
                c.reply(c.t("சரி, காலை பிறந்தநாள் நினைவூட்டல்களை நிறுத்திவிட்டேன். 'இன்று யாருக்கு பிறந்தநாள்' என்று எப்போது வேண்டுமானாலும் கேளுங்கள்.",
                        "Okay, no more morning birthday alerts. You can still ask whose birthday it is any time."));
                return;
            case ALERTS_STATUS:
                c.reply(WishAlerts.isOn(c.context())
                        ? c.t("ஆம், காலை 9 மணிக்கு பிறந்தநாள் நினைவூட்டல் இயங்குகிறது.", "Yes, the 9 AM birthday alerts are on.")
                        : c.t("இல்லை, காலை பிறந்தநாள் நினைவூட்டல் அணைக்கப்பட்டுள்ளது.", "No, the morning birthday alerts are off."));
                return;
            case LIST:
                list(c, p);
                return;
            case WISH:
            default:
                wish(c, p);
        }
    }

    // ------------------------------------------------------------------ lists

    private void list(Conversation c, WishCommands.Parsed p) {
        Context ctx = c.context();
        if (!canRead(ctx)) {
            noPermission(c);
            return;
        }
        boolean tamil = p.tamil != null ? p.tamil : c.tamil();
        People.WORK.execute(() -> {
            List<ContactDates.Upcoming> found = filter(CelebrationSource.within(ctx, p.fromDay, p.toDay, p.kind), p.kind);
            String text = Celebrations.listReply(found, p.kind, p.range, tamil, 6);
            List<ContactDates.Upcoming> todays = new ArrayList<>();
            for (ContactDates.Upcoming u : found) if (u.days == 0) todays.add(u);
            List<WishFlow.Person> people = persons(todays, todays.isEmpty() ? null : CelebrationSource.phonesById(ctx));
            MainThread.get().post(() -> {
                if (people.isEmpty()) c.reply(text);
                else WishFlow.offer(c, text, people);
            });
        });
    }

    // ------------------------------------------------------------------ wishes

    private void wish(Conversation c, WishCommands.Parsed p) {
        Occasion occasion = p.kind == ContactDates.ANNIVERSARY ? Occasion.ANNIVERSARY : Occasion.BIRTHDAY;
        MessagingApps.App app = appFor(p.app);
        if (p.name != null) {
            WishFlow.forName(c, p.name, occasion, -1, app, p.tamil);
            return;
        }
        Context ctx = c.context();
        if (!canRead(ctx)) {
            c.ask(c.t("யாருக்கு வாழ்த்து?", "Who's the wish for?"), reply -> {
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி.", "Okay."));
                    return true;
                }
                String name = WishCommands.cleanName(reply);
                if (name == null || name.split(" ").length > 3) return false;
                WishFlow.forName(c, name, occasion, -1, app, p.tamil);
                return true;
            });
            return;
        }
        People.WORK.execute(() -> {
            List<ContactDates.Upcoming> today = filter(CelebrationSource.within(ctx, 0, 0, p.kind), p.kind);
            List<WishFlow.Person> people = persons(today, today.isEmpty() ? null : CelebrationSource.phonesById(ctx));
            MainThread.get().post(() -> {
                if (!people.isEmpty()) {
                    WishFlow.offer(c, "", people);
                    return;
                }
                boolean anniv = occasion == Occasion.ANNIVERSARY;
                c.ask(c.t("இன்று யாருக்கும் " + (anniv ? "திருமண நாள்" : "பிறந்தநாள்") + " இல்லை. யாருக்கு வாழ்த்து எழுதட்டும்?",
                        "Nobody has " + (anniv ? "an anniversary" : "a birthday") + " today that I know of. Who's the wish for?"), reply -> {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி.", "Okay."));
                        return true;
                    }
                    String name = WishCommands.cleanName(reply);
                    if (name == null || name.split(" ").length > 3) return false;
                    WishFlow.forName(c, name, occasion, -1, app, p.tamil);
                    return true;
                });
            });
        });
    }

    // ------------------------------------------------------------------ helpers

    private static boolean canRead(Context ctx) {
        return ContactHelper.hasPermission(ctx) || CalendarHelper.hasPermission(ctx);
    }

    private static void noPermission(Conversation c) {
        c.reply(c.t("பிறந்தநாட்களைப் பார்க்க தொடர்புகள் அல்லது காலண்டர் அனுமதி தேவை. ஆப்பில் Settings-ஐத் தட்டி அனுமதி கொடுங்கள்.",
                "I need Contacts or Calendar permission to see birthdays. Please tap Settings in the app and allow them."));
    }

    /** Keeps one kind (-1: both). */
    static List<ContactDates.Upcoming> filter(List<ContactDates.Upcoming> list, int kind) {
        if (kind < 0) return list;
        List<ContactDates.Upcoming> out = new ArrayList<>();
        for (ContactDates.Upcoming u : list) if (u.entry.kind == kind) out.add(u);
        return out;
    }

    /**
     * People to wish: the contact with a phone number when the date came from the contacts, else
     * the name alone (a calendar entry, found by name when wishing).
     */
    static List<WishFlow.Person> persons(List<ContactDates.Upcoming> list, Map<String, Contact> phones) {
        List<WishFlow.Person> out = new ArrayList<>();
        for (ContactDates.Upcoming u : list) {
            Contact contact = phones == null || u.entry.contactId == null || u.entry.contactId.isEmpty()
                    ? null : phones.get(u.entry.contactId);
            out.add(new WishFlow.Person(contact, contact != null ? contact.getName() : u.entry.name, u.entry.kind, u.years));
        }
        return out;
    }

    static MessagingApps.App appFor(String key) {
        if (key == null) return null;
        switch (key) {
            case "whatsapp": return MessagingApps.App.WHATSAPP;
            case "whatsapp business": return MessagingApps.App.WHATSAPP_BUSINESS;
            case "telegram": return MessagingApps.App.TELEGRAM;
            case "signal": return MessagingApps.App.SIGNAL;
            case "sms": return MessagingApps.App.SMS;
            default: return null;
        }
    }
}
