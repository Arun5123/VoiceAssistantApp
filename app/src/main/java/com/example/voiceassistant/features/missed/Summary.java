package com.example.voiceassistant.features.missed;

import com.example.voiceassistant.utils.Conversation;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The spoken catch-up: at most one sentence each for calls, notifications, today's reminders and
 * bills, then the most useful next step as an {@link Offer} (call a person back, or read the
 * messages). Pure text building, so it is unit-tested with a fake conversation.
 */
final class Summary {
    /** Bills this many days ahead count as "due soon". */
    static final int BILL_DAYS = 3;
    private static final int MAX_NAMES = 3;

    static final class Offer {
        enum Kind { CALL, READ }

        final Kind kind;
        final String question;
        final String command; // READ: the command to run
        final String name;    // CALL: who ("" for an unknown number)
        final String number;  // CALL

        private Offer(Kind kind, String question, String command, String name, String number) {
            this.kind = kind;
            this.question = question;
            this.command = command;
            this.name = name;
            this.number = number;
        }
    }

    final String text;
    /** Best first; empty when there's nothing to act on. */
    final List<Offer> offers;
    final boolean nothing;

    private Summary(String text, List<Offer> offers, boolean nothing) {
        this.text = text;
        this.offers = offers;
        this.nothing = nothing;
    }

    static Summary of(Conversation c, Report r) {
        List<CallDigest.Caller> callers = CallDigest.missedSince(r.calls, r.callsFrom());
        List<NoteDigest.App> apps = NoteDigest.group(r.notes);
        if (r.since > 0) {
            // A known away stretch (drive, meeting, nap): the ranked catch-up for just that stretch.
            List<Offer> offers = offers(c, callers, apps);
            return new Summary(CatchUp.text(c, r, callers), offers, offers.isEmpty() && callers.isEmpty() && r.events.isEmpty());
        }
        List<Report.Reminder> reminders = remindersToday(r);
        LocalDate today = Instant.ofEpochMilli(r.now).atZone(r.zone).toLocalDate();
        List<BillDigest.Due> bills = BillDigest.dueSoon(r.sms, today, BILL_DAYS, r.zone);

        List<String> parts = new ArrayList<>();
        if (!callers.isEmpty()) parts.add(calls(c, r, callers));
        if (!apps.isEmpty()) parts.add(notes(c, apps));
        if (!reminders.isEmpty()) parts.add(reminders(c, r, reminders, parts.size() >= 2 && !bills.isEmpty()));
        if (!bills.isEmpty()) parts.add(bills(c, today, bills));

        if (parts.isEmpty()) return new Summary(caughtUp(c, r), new ArrayList<>(), true);
        return new Summary(String.join(" ", parts), offers(c, callers, apps), false);
    }

    // ------------------------------------------------------------------ calls

    private static String calls(Conversation c, Report r, List<CallDigest.Caller> callers) {
        int total = CallDigest.total(callers);
        if (callers.size() == 1) {
            CallDigest.Caller one = callers.get(0);
            String who = who(c, one);
            String at = time(r, one.latest);
            if (one.count == 1) {
                return c.t(at + "க்கு " + who + " இடமிருந்து ஒரு மிஸ்டு கால் வந்தது.", "You missed a call from " + who + " at " + at + ".");
            }
            return c.t(who + " இடமிருந்து " + one.count + " மிஸ்டு கால்கள், கடைசியாக " + at + "க்கு.",
                    "You missed " + one.count + " calls from " + who + ", the last at " + at + ".");
        }
        List<String> each = new ArrayList<>();
        int listed = 0;
        for (int i = 0; i < callers.size() && i < MAX_NAMES; i++) {
            CallDigest.Caller x = callers.get(i);
            each.add(c.t(who(c, x) + " " + x.count, x.count + " from " + who(c, x)));
            listed += x.count;
        }
        if (total > listed) each.add(c.t("மற்றவர்கள் " + (total - listed), (total - listed) + " from others"));
        return c.t(total + " மிஸ்டு கால்கள்: " + join(c, each) + ".", "You missed " + total + " calls: " + join(c, each) + ".");
    }

    private static String who(Conversation c, CallDigest.Caller x) {
        return x.name.isEmpty() ? c.t("தெரியாத எண்", "an unknown number") : x.name;
    }

    // ------------------------------------------------------------------ notifications

    private static String notes(Conversation c, List<NoteDigest.App> apps) {
        int total = NoteDigest.total(apps);
        if (apps.size() == 1) {
            NoteDigest.App a = apps.get(0);
            String from = from(c, a);
            if (a.messaging()) {
                return c.t(a.name + "-ல் " + a.count + " படிக்காத மெசேஜ்" + (from.isEmpty() ? "" : ", " + from) + ".",
                        "You have " + a.count + " unread " + a.name + " message" + (a.count == 1 ? "" : "s")
                                + (from.isEmpty() ? "" : " from " + from) + ".");
            }
            return c.t(a.name + "-ல் " + a.count + " அறிவிப்பு" + (a.count == 1 ? "" : "கள்") + ".",
                    "You have " + a.count + " notification" + (a.count == 1 ? "" : "s") + " from " + a.name + ".");
        }
        List<String> each = new ArrayList<>();
        int listed = 0;
        for (int i = 0; i < apps.size() && i < MAX_NAMES; i++) {
            NoteDigest.App a = apps.get(i);
            String from = from(c, a);
            each.add(c.t(a.name + "-ல் " + a.count + (from.isEmpty() ? "" : " (" + from + ")"),
                    a.count + " on " + a.name + (from.isEmpty() ? "" : " from " + from)));
            listed += a.count;
        }
        if (total > listed) each.add(c.t("மற்றவை " + (total - listed), (total - listed) + " more"));
        return c.t(total + " படிக்காத அறிவிப்புகள்: " + join(c, each) + ".",
                "You have " + total + " unread notifications: " + join(c, each) + ".");
    }

    /** "Amma and Ravi", "Amma, Ravi and others", or "". */
    private static String from(Conversation c, NoteDigest.App a) {
        if (a.senders.isEmpty()) return "";
        List<String> names = new ArrayList<>(a.senders.subList(0, Math.min(2, a.senders.size())));
        if (a.senders.size() > 2) names.add(c.t("மற்றவர்கள்", "others"));
        return join(c, names);
    }

    // ------------------------------------------------------------------ reminders

    static List<Report.Reminder> remindersToday(Report r) {
        List<Report.Reminder> out = new ArrayList<>();
        long from = r.startOfDay(), to = r.endOfDay();
        for (Report.Reminder x : r.reminders) if (x.at >= from && x.at < to && !x.text.isEmpty()) out.add(x);
        out.sort((a, b) -> Long.compare(a.at, b.at));
        return out;
    }

    private static String reminders(Conversation c, Report r, List<Report.Reminder> list, boolean brief) {
        if (list.size() > 2 || brief) {
            Report.Reminder next = list.get(0);
            if (list.size() == 1) {
                return c.t("இன்று நினைவூட்டல்: " + next.text + ", " + time(r, next.at) + ".",
                        "Reminder today: " + next.text + " at " + time(r, next.at) + ".");
            }
            return c.t("இன்று இன்னும் " + list.size() + " நினைவூட்டல்கள்; அடுத்தது " + time(r, next.at) + "க்கு " + next.text + ".",
                    "You have " + list.size() + " reminders left today; the next is " + next.text + " at " + time(r, next.at) + ".");
        }
        List<String> each = new ArrayList<>();
        for (Report.Reminder x : list) each.add(c.t(time(r, x.at) + "க்கு " + x.text, x.text + " at " + time(r, x.at)));
        return c.t("இன்றைய நினைவூட்டல்கள்: " + join(c, each) + ".", "Still on for today: " + join(c, each) + ".");
    }

    // ------------------------------------------------------------------ bills

    private static String bills(Conversation c, LocalDate today, List<BillDigest.Due> bills) {
        if (bills.size() == 1) {
            BillDigest.Due b = bills.get(0);
            String amount = b.amount > 0 ? rupees(b.amount) : "";
            return c.t(b.biller + " பில்" + (amount.isEmpty() ? "" : " " + amount + " ரூபாய்") + " " + whenTa(today, b.date) + " கட்ட வேண்டும்.",
                    "Your " + b.biller + " bill" + (amount.isEmpty() ? "" : " of " + amount + " rupees") + " is due " + whenEn(today, b.date) + ".");
        }
        List<String> each = new ArrayList<>();
        for (int i = 0; i < bills.size() && i < MAX_NAMES; i++) {
            BillDigest.Due b = bills.get(i);
            each.add(c.t(b.biller + " " + whenTa(today, b.date), b.biller + " " + whenEn(today, b.date)));
        }
        return c.t("விரைவில் கட்ட வேண்டிய பில்கள்: " + join(c, each) + ".", "Bills due soon: " + join(c, each) + ".");
    }

    static String whenEn(LocalDate today, LocalDate day) {
        long d = day.toEpochDay() - today.toEpochDay();
        if (d <= 0) return "today";
        if (d == 1) return "tomorrow";
        return "on " + day.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    private static String whenTa(LocalDate today, LocalDate day) {
        long d = day.toEpochDay() - today.toEpochDay();
        if (d <= 0) return "இன்று";
        if (d == 1) return "நாளை";
        return TAMIL_DAYS[day.getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue()] + " அன்று";
    }

    private static final String[] TAMIL_DAYS = {"திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"};

    /** 1240 -> "1,240" (Indian grouping is the same up to 99,999). */
    static String rupees(double amount) {
        DecimalFormat f = new DecimalFormat(amount == Math.rint(amount) ? "#,##0" : "#,##0.00", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        return f.format(amount);
    }

    // ------------------------------------------------------------------ nothing new

    private static String caughtUp(Conversation c, Report r) {
        String name = r.ownerName.isEmpty() ? "" : ", " + r.ownerName;
        String text = c.t("எல்லாம் பார்த்துவிட்டீர்கள்" + name + "! மிஸ்டு கால், படிக்காத மெசேஜ், இன்றைய நினைவூட்டல் எதுவும் இல்லை.",
                "You're all caught up" + name + ". No missed calls, unread messages or reminders for today.");
        List<String> blind = new ArrayList<>();
        if (!r.canSeeNotifications) blind.add(c.t("அறிவிப்புகளைப் படிக்க Settings-ல் 'Allow notification reading'",
                "tap Allow notification reading in Settings so I can see your notifications"));
        if (!r.canSeeCalls || !r.canSeeSms) {
            String what = !r.canSeeCalls && !r.canSeeSms ? "missed calls and bills" : !r.canSeeCalls ? "missed calls" : "bills from SMS";
            String whatTa = !r.canSeeCalls && !r.canSeeSms ? "அழைப்புகள், பில்களுக்கு" : !r.canSeeCalls ? "அழைப்புகளுக்கு" : "பில்களுக்கு";
            blind.add(c.t(whatTa + " 'Allow feature permissions'", "tap Allow feature permissions so I can see " + what));
        }
        if (blind.isEmpty()) return text;
        return text + c.t(" ஆனால் எனக்கு எல்லாம் தெரியவில்லை: " + join(c, blind) + " அழுத்துங்கள்.",
                " But I can't see everything yet: " + join(c, blind) + ".");
    }

    // ------------------------------------------------------------------ what next

    private static List<Offer> offers(Conversation c, List<CallDigest.Caller> callers, List<NoteDigest.App> apps) {
        List<Offer> out = new ArrayList<>();
        CallDigest.Caller named = null, unknown = null;
        for (CallDigest.Caller x : callers) {
            if (!x.callable()) continue;
            if (!x.name.isEmpty() && named == null) named = x;
            if (x.name.isEmpty() && unknown == null) unknown = x;
        }
        if (named != null) {
            out.add(new Offer(Offer.Kind.CALL, c.t(named.name + "-ஐ திரும்ப அழைக்கட்டுமா?", "Shall I call " + named.name + " back?"),
                    null, named.name, named.number));
        }
        Offer read = readOffer(c, apps);
        if (read != null) out.add(read);
        if (named == null && unknown != null) {
            out.add(new Offer(Offer.Kind.CALL, c.t("அந்த எண்ணை திரும்ப அழைக்கட்டுமா?", "Shall I call that number back?"),
                    null, "", unknown.number));
        }
        return out;
    }

    /** WhatsApp first (it's where people write), else the one messaging app, else all notifications. */
    private static Offer readOffer(Conversation c, List<NoteDigest.App> apps) {
        if (apps.isEmpty()) return null;
        NoteDigest.App pick = null;
        for (NoteDigest.App a : apps) if ("whatsapp".equals(a.commandWord())) pick = a;
        if (pick == null && apps.size() == 1 && apps.get(0).commandWord() != null) pick = apps.get(0);
        if (pick != null) {
            String word = pick.commandWord();
            return new Offer(Offer.Kind.READ, c.t(pick.name + " மெசேஜ்களைப் படிக்கட்டுமா?", "Shall I read the " + pick.name + " messages?"),
                    "read my " + word + " notifications", "", "");
        }
        return new Offer(Offer.Kind.READ, c.t("அவற்றைப் படிக்கட்டுமா?", "Shall I read them?"), "read my notifications", "", "");
    }

    // ------------------------------------------------------------------ helpers

    static String time(Report r, long at) {
        ZonedDateTime z = Instant.ofEpochMilli(at).atZone(r.zone);
        int h = z.getHour() % 12 == 0 ? 12 : z.getHour() % 12;
        String ampm = z.getHour() < 12 ? "AM" : "PM";
        return z.getMinute() == 0 ? h + " " + ampm : String.format(Locale.ENGLISH, "%d:%02d %s", h, z.getMinute(), ampm);
    }

    /** "a", "a and b", "a, b and c". */
    static String join(Conversation c, List<String> items) {
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        String and = c.t(" மற்றும் ", " and ");
        return String.join(", ", items.subList(0, items.size() - 1)) + and + items.get(items.size() - 1);
    }
}
