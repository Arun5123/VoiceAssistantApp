package com.example.voiceassistant.features.meds;

import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Medicine refills. "I have 30 tablets of Metformin" starts a count that goes down with every dose
 * marked taken; "I refilled Metformin, 60 tablets" tops it up; "how many Metformin tablets are left".
 * When about five days are left (and again at two) Jarvis says "You have about 5 days of Metformin
 * left. Shall I message the pharmacy?" right after a dose is marked, or at the 11:15 check. On yes
 * it drafts a polite order to the saved pharmacy ("my pharmacy is Apollo, 98765 43210"), reads it
 * out and sends it only after a second yes.
 */
final class MedsRefill {
    /** Asks for the medicine's dose times (MedsFeature's add flow), so a new count can go down. */
    interface AddDose {
        void ask(Conversation c, String name);
    }

    /** One line of an order: the medicine and how many tablets (0 = unspecified). */
    static final class Item {
        final String name;
        final int amount;

        Item(String name, int amount) {
            this.name = name;
            this.amount = amount;
        }
    }

    private final MedsRepo meds;
    private final RefillRepo repo;
    private final RefillSender sender;
    private final LongSupplier clock;
    private final AddDose addDose;

    MedsRefill(MedsRepo meds, RefillRepo repo, RefillSender sender, LongSupplier clock, AddDose addDose) {
        this.meds = meds;
        this.repo = repo;
        this.sender = sender;
        this.clock = clock;
        this.addDose = addDose;
    }

    void handle(Conversation c, RefillParser.Cmd cmd) {
        switch (cmd.kind) {
            case STOCK_SET: count(c, cmd.name, cmd.count, false, false); break;
            case REFILL: count(c, cmd.name, cmd.count, true, cmd.total); break;
            case STOCK_ASK: ask(c, cmd.name); break;
            case PHARMACY_SET: savePharmacy(c, cmd.pharmacy, cmd.number, cmd.whatsapp, null); break;
            case PHARMACY_ASK: pharmacy(c); break;
            case ORDER: order(c, cmd.name); break;
            default: stop(c, cmd.name); break;
        }
    }

    // ------------------------------------------------------------------ counts

    private static final Pattern NUMBER = Pattern.compile("\\b(\\d{1,4})\\b");

    private void count(Conversation c, String name, int count, boolean refill, boolean total) {
        MedsBook book = meds.load();
        if (name == null) {
            List<String> names = book.names();
            if (names.size() == 1) {
                name = names.get(0);
            } else {
                int n = count;
                c.ask(c.t("எந்த மருந்தின் மாத்திரைகள்?", "Which medicine are those tablets for?"), reply -> {
                    if (c.isNo(reply) && words(reply) <= 3) {
                        c.reply(c.t("சரி.", "Okay, never mind."));
                        return true;
                    }
                    String picked = RefillParser.name(reply.toLowerCase(Locale.ROOT).replaceAll("^(?:it's|its|it is|for)\\s+", ""), book.names());
                    if (picked == null || words(reply) > 5) return false;
                    count(c, picked, n, refill, total);
                    return true;
                });
                return;
            }
        }
        String shown = Dose.display(MedsStock.canonical(book, name));
        if (count <= 0) {
            String n = name;
            c.ask(refill ? c.t("எத்தனை " + shown + " மாத்திரைகள் வாங்கினீர்கள்?", "How many " + shown + " tablets did you get?")
                    : c.t("உங்களிடம் எத்தனை " + shown + " மாத்திரைகள் உள்ளன?", "How many " + shown + " tablets do you have?"), reply -> {
                Matcher m = NUMBER.matcher(RefillParser.digits(reply.toLowerCase(Locale.ROOT) + " tablets"));
                if (!m.find()) {
                    if (c.isNo(reply) && words(reply) <= 3) {
                        c.reply(c.t("சரி.", "Okay, never mind."));
                        return true;
                    }
                    return false;
                }
                count(c, n, Integer.parseInt(m.group(1)), refill, total || reply.matches(".*\\b(?:total|now|altogether)\\b.*"));
                return true;
            });
            return;
        }
        MedsStock st = repo.load();
        long now = clock.getAsLong();
        MedsStock.Entry before = st.find(MedsStock.canonical(book, name));
        int had = before == null ? -1 : MedsStock.remaining(book, before);
        MedsStock.Entry e = refill ? st.refill(book, name, count, total, now) : st.set(book, name, count, now, false);
        repo.save(st);
        String med = Dose.display(e.name);
        int perDay = MedsStock.perDay(book, e);
        if (perDay == 0) {
            String said = c.t(med + " " + count + " மாத்திரைகள் என்று குறித்தேன். எடுக்கும் நேரம் தெரிந்தால் தான் எண்ணிக் குறைக்க முடியும்.",
                    "Noted, " + tablets(e.count) + " of " + med + ". To count them down I need to know when you take it.");
            if (addDose != null) c.say(said, true, () -> addDose.ask(c, e.name));
            else c.reply(said);
            return;
        }
        int days = MedsStock.daysLeft(book, e);
        String text;
        if (refill && had > 0 && !total) {
            text = c.t(med + " இப்போது " + e.count + " மாத்திரைகள் (முன்பு இருந்த " + had + " சேர்த்து), சுமார் " + days + " நாட்களுக்கு.",
                    "Great, " + med + " is topped up: " + tablets(e.count) + " with the " + had + " you had, enough for " + days(days, false) + ".");
        } else if (refill) {
            text = c.t(med + " இப்போது " + e.count + " மாத்திரைகள், சுமார் " + days + " நாட்களுக்கு.",
                    "Great, " + med + " is back to " + tablets(e.count) + ", enough for " + days(days, false) + ".");
        } else {
            text = c.t(med + " " + e.count + " மாத்திரைகள் என்று குறித்தேன். தினமும் " + perDay + " என்றால் சுமார் " + days + " நாட்கள் வரும்.",
                    "Got it, " + tablets(e.count) + " of " + med + ". At " + perDay + " a day that's " + days(days, false) + ".");
        }
        if (MedsStock.level(book, e) > 0) {
            offer(c, text + " ", single(st, e));
            return;
        }
        c.reply(text + c.t(" சுமார் " + MedsStock.LOW_DAYS + " நாட்கள் மீதம் இருக்கும்போது சொல்கிறேன்.",
                " I'll tell you when about " + MedsStock.LOW_DAYS + " days are left."));
    }

    private void ask(Conversation c, String name) {
        MedsBook book = meds.load();
        MedsStock st = repo.load();
        if (st.rebase(book, clock.getAsLong())) repo.save(st);
        if (name != null) {
            MedsStock.Entry e = st.find(MedsStock.canonical(book, name));
            String med = Dose.display(MedsStock.canonical(book, name));
            if (e == null) {
                c.reply(c.t(med + " மாத்திரைகளை நான் இன்னும் எண்ணவில்லை. \"I have 30 tablets of " + med + "\" என்று சொல்லுங்கள்.",
                        "I'm not counting your " + med + " tablets yet. Tell me how many you have, like \"I have 30 tablets of " + med + "\"."));
                return;
            }
            String line = left(c, book, e);
            if (MedsStock.level(book, e) > 0) offer(c, line + " ", single(st, e));
            else c.reply(line);
            return;
        }
        if (st.entries.isEmpty()) {
            c.reply(c.t("நான் இன்னும் எந்த மாத்திரையையும் எண்ணவில்லை. \"I have 30 tablets of Metformin\" என்று சொல்லுங்கள்.",
                    "I'm not counting any tablets yet. Tell me, for example, \"I have 30 tablets of Metformin\"."));
            return;
        }
        List<String> parts = new ArrayList<>();
        for (MedsStock.Entry e : st.entries.values()) parts.add(left(c, book, e));
        List<MedsStock.Entry> low = st.low(book);
        String all = String.join(" ", parts);
        if (!low.isEmpty()) offer(c, all + " ", low);
        else c.reply(all);
    }

    /** "You have about 12 tablets of Metformin left, roughly 6 days." */
    private static String left(Conversation c, MedsBook book, MedsStock.Entry e) {
        int left = MedsStock.remaining(book, e);
        int days = MedsStock.daysLeft(book, e);
        String med = Dose.display(e.name);
        if (days < 0) {
            return c.t(med + " " + left + " மாத்திரைகள் மீதம் (எடுக்கும் நேரம் தெரியாததால் குறைக்கவில்லை).",
                    "You have " + tablets(left) + " of " + med + " left; I don't know when you take it, so I'm not counting it down.");
        }
        return c.t(med + " சுமார் " + left + " மாத்திரைகள் மீதம், சுமார் " + days + " நாட்களுக்கு.",
                "You have about " + tablets(left) + " of " + med + " left, that's " + days(days, false) + ".");
    }

    private void stop(Conversation c, String name) {
        MedsBook book = meds.load();
        MedsStock st = repo.load();
        MedsStock.Entry e = st.find(MedsStock.canonical(book, name));
        String med = Dose.display(MedsStock.canonical(book, name));
        if (e == null) {
            c.reply(c.t(med + " மாத்திரைகளை நான் எண்ணவில்லை.", "I'm not counting your " + med + " tablets."));
            return;
        }
        c.ask(c.t(med + " மாத்திரைகளை எண்ணுவதை நிறுத்தவா?", "Stop counting your " + med + " tablets? Your medicine times stay as they are."), reply -> {
            if (c.isYes(reply) || reply.toLowerCase(Locale.ROOT).matches("^(?:yes )?(?:stop|stop it|stop counting)(?: please)?$")) {
                MedsStock s = repo.load();
                s.remove(e.name);
                repo.save(s);
                c.reply(c.t("சரி, நிறுத்தினேன்.", "Okay, I've stopped counting " + med + "."));
            } else if (c.isNo(reply)) {
                c.reply(c.t("சரி, தொடர்ந்து எண்ணுகிறேன்.", "Okay, I'll keep counting."));
            } else {
                return false;
            }
            return true;
        });
    }

    // ------------------------------------------------------------------ running low

    /** Right after a dose was marked taken: asks about the pharmacy when a count just ran low. False when nothing is low. */
    boolean offerIfLow(Conversation c, String prefix) {
        MedsBook book = meds.load();
        MedsStock st = repo.load();
        if (st.rebase(book, clock.getAsLong())) repo.save(st);
        List<MedsStock.Entry> low = st.needWarning(book);
        if (low.isEmpty()) return false;
        offer(c, prefix == null || prefix.isEmpty() ? "" : prefix + " ", low);
        return true;
    }

    /** Running-low medicines not yet warned about (the daily check). */
    List<MedsStock.Entry> pending() {
        MedsBook book = meds.load();
        MedsStock st = repo.load();
        if (st.rebase(book, clock.getAsLong())) repo.save(st);
        return st.needWarning(book);
    }

    /** Remembers that these were mentioned, so the warning isn't repeated at the same level. */
    void warned(List<MedsStock.Entry> list) {
        MedsBook book = meds.load();
        MedsStock st = repo.load();
        st.markWarned(book, list);
        repo.save(st);
    }

    /** "You have about 5 days of Metformin left." */
    String lowLine(List<MedsStock.Entry> low, boolean tamil) {
        MedsBook book = meds.load();
        List<String> en = new ArrayList<>();
        List<String> ta = new ArrayList<>();
        for (MedsStock.Entry e : low) {
            int d = MedsStock.daysLeft(book, e);
            en.add(days(d, false) + " of " + Dose.display(e.name));
            ta.add(Dose.display(e.name) + " " + days(d, true));
        }
        return tamil ? MedsFeature.join(ta, true) + " மட்டுமே மீதம் உள்ளது."
                : "You have " + MedsFeature.join(en, false) + " left.";
    }

    void offer(Conversation c, String prefix, List<MedsStock.Entry> low) {
        warned(low);
        MedsBook book = meds.load();
        List<Item> items = new ArrayList<>();
        for (MedsStock.Entry e : low) items.add(new Item(e.name, MedsStock.orderAmount(book, e)));
        String line = lowLine(low, c.tamil());
        c.ask(prefix + line + c.t(" மருந்தகத்துக்கு செய்தி அனுப்பவா?", " Shall I message the pharmacy?"), reply -> {
            String r = reply.toLowerCase(Locale.ROOT);
            if (c.isYes(r) || r.matches(".*\\b(?:message|text|order|send|tell) (?:them|it|the pharmacy|my pharmacy)\\b.*")) {
                draft(c, items);
            } else if (c.isNo(r) || r.matches(".*\\b(?:i'll (?:buy|get|go)|i will (?:buy|get|go)|already (?:ordered|bought))\\b.*")) {
                String med = Dose.display(low.get(0).name);
                c.reply(c.t("சரி. வாங்கியதும் \"I refilled " + med + ", 60 tablets\" என்று சொல்லுங்கள்.",
                        "Okay. When you get more, just tell me, like \"I refilled " + med + ", 60 tablets\"."));
            } else {
                return false;
            }
            return true;
        });
    }

    private static List<MedsStock.Entry> single(MedsStock st, MedsStock.Entry e) {
        List<MedsStock.Entry> out = new ArrayList<>();
        out.add(st.find(e.name));
        return out;
    }

    // ------------------------------------------------------------------ pharmacy

    private void pharmacy(Conversation c) {
        MedsStock st = repo.load();
        if (!st.hasPharmacy()) {
            c.reply(c.t("மருந்தகம் இன்னும் சேமிக்கப்படவில்லை. \"my pharmacy is Apollo, 98765 43210\" என்று சொல்லுங்கள்.",
                    "You haven't told me your pharmacy yet. Say something like \"my pharmacy is Apollo, 98765 43210\"."));
            return;
        }
        c.reply(c.t("உங்கள் மருந்தகம் " + describe(st) + ".", "Your pharmacy is " + describe(st) + "."));
    }

    private static String describe(MedsStock st) {
        String label = st.pharmacyLabel();
        String number = st.pharmacyNumber == null || st.pharmacyNumber.isEmpty() || label.equals(st.pharmacyNumber) ? "" : ", " + st.pharmacyNumber;
        return label + number + (st.pharmacyWhatsapp ? " (WhatsApp)" : "");
    }

    /** Saves the pharmacy (looking the number up in contacts, or asking for it), then runs {@code then} if given. */
    private void savePharmacy(Conversation c, String name, String number, boolean whatsapp, Runnable then) {
        String num = number == null ? "" : number;
        if (num.isEmpty() && name != null) {
            String found = sender.lookupNumber(name);
            if (found != null) num = found.replaceAll("[^0-9+]", "");
        }
        if (num.isEmpty()) {
            String label = name == null ? c.t("மருந்தகத்தின்", "the pharmacy's") : Dose.display(name);
            c.ask(c.t(label + " எண் என்ன?", "What's " + label + (name == null ? "" : "'s") + " number?"), reply -> {
                Matcher m = Pattern.compile("\\+?\\d[\\d ]{6,16}\\d").matcher(reply);
                if (!m.find()) {
                    if (c.isNo(reply) && words(reply) <= 3) {
                        c.reply(c.t("சரி, சேமிக்கவில்லை.", "Okay, I haven't saved it."));
                        return true;
                    }
                    return false;
                }
                savePharmacy(c, name, m.group().replace(" ", ""), whatsapp || reply.toLowerCase(Locale.ROOT).contains("whatsapp"), then);
                return true;
            });
            return;
        }
        MedsStock st = repo.load();
        st.pharmacyName = name;
        st.pharmacyNumber = num;
        st.pharmacyWhatsapp = whatsapp;
        repo.save(st);
        if (then != null) {
            then.run();
            return;
        }
        c.reply(c.t("சேமித்தேன். உங்கள் மருந்தகம் " + describe(st) + ".",
                "Saved. Your pharmacy is " + describe(st) + ". When a medicine runs low I'll offer to message them."));
    }

    // ------------------------------------------------------------------ order

    private void order(Conversation c, String name) {
        MedsBook book = meds.load();
        MedsStock st = repo.load();
        List<Item> items = new ArrayList<>();
        if (name != null) {
            MedsStock.Entry e = st.find(MedsStock.canonical(book, name));
            items.add(new Item(e != null ? e.name : MedsStock.canonical(book, name), e != null ? MedsStock.orderAmount(book, e) : 0));
        } else {
            List<MedsStock.Entry> pick = st.low(book);
            if (pick.isEmpty()) pick = new ArrayList<>(st.entries.values());
            for (MedsStock.Entry e : pick) items.add(new Item(e.name, MedsStock.orderAmount(book, e)));
            if (items.isEmpty()) for (String n : book.names()) items.add(new Item(n, 0));
        }
        if (items.isEmpty()) {
            c.ask(c.t("எந்த மருந்தை ஆர்டர் செய்ய வேண்டும்?", "Which medicine should I ask them for?"), reply -> {
                if (c.isNo(reply) && words(reply) <= 3) {
                    c.reply(c.t("சரி.", "Okay, never mind."));
                    return true;
                }
                String n = RefillParser.name(reply.toLowerCase(Locale.ROOT), book.names());
                if (n == null || words(reply) > 5) return false;
                order(c, n);
                return true;
            });
            return;
        }
        draft(c, items);
    }

    private void draft(Conversation c, List<Item> items) {
        MedsStock st = repo.load();
        if (!st.hasPharmacy()) {
            c.ask(c.t("எந்த மருந்தகத்துக்கு அனுப்ப வேண்டும்? பெயரும் எண்ணும் சொல்லுங்கள், உதாரணமாக Apollo, 98765 43210.",
                    "Which pharmacy should I message? Tell me the name and number, like Apollo, 98765 43210."), reply -> {
                if (c.isNo(reply) && words(reply) <= 3) {
                    c.reply(c.t("சரி, யாருக்கும் அனுப்பவில்லை.", "Okay, I won't message anyone."));
                    return true;
                }
                RefillParser.Cmd p = RefillParser.parse("my pharmacy is " + reply, null);
                if (p == null || p.kind != RefillParser.Kind.PHARMACY_SET || p.number.isEmpty() && (p.pharmacy == null || words(p.pharmacy) > 4)) {
                    return false;
                }
                savePharmacy(c, p.pharmacy, p.number, p.whatsapp, () -> draft(c, items));
                return true;
            });
            return;
        }
        String text = orderText(sender.owner(), items);
        String to = st.pharmacyLabel();
        confirmSend(c, st, to, text, false);
    }

    private void confirmSend(Conversation c, MedsStock st, String to, String text, boolean repeated) {
        String q = repeated ? c.t("அனுப்பவா? ஆம் அல்லது இல்லை.", "Shall I send it, yes or no?")
                : c.t(to + "-க்கு இந்தச் செய்தி: \"" + text + "\" அனுப்பவா?", "Here's the message for " + to + ": \"" + text + "\" Shall I send it?");
        c.ask(q, reply -> {
            String r = reply.toLowerCase(Locale.ROOT);
            if (c.isNo(r)) {
                c.reply(c.t("சரி, அனுப்பவில்லை.", "Okay, I haven't sent it."));
            } else if (c.isYes(r) || r.matches("^(?:send|send it|send it now|go ahead and send it)(?: please)?$")) {
                c.progress(c.t("சரி, அனுப்புகிறேன்.", "Okay, sending it to " + to + "."), () ->
                        sender.send(st.pharmacyName, st.pharmacyNumber, st.pharmacyWhatsapp, text, why -> c.reply(why == null
                                ? c.t(to + "-க்கு அனுப்பினேன். மருந்து வாங்கியதும் சொல்லுங்கள்.",
                                "Sent to " + to + ". Once you have the tablets, tell me, like \"I refilled Metformin, 60 tablets\".")
                                : failed(c, why))));
            } else if (!repeated && words(r) <= 3) {
                confirmSend(c, st, to, text, true);
            } else {
                return false;
            }
            return true;
        });
    }

    private static String failed(Conversation c, String why) {
        switch (why) {
            case "no_sms_permission":
                return c.t("SMS அனுமதி இல்லாததால் அனுப்ப முடியவில்லை. Settings-ல் Jarvis-க்கு SMS அனுமதி கொடுங்கள்.",
                        "I couldn't send it because Jarvis doesn't have SMS permission. You can allow it in Settings, Apps, Jarvis, Permissions.");
            case "no_number":
                return c.t("மருந்தகத்தின் எண் சரியில்லை. \"my pharmacy is Apollo, 98765 43210\" என்று மீண்டும் சொல்லுங்கள்.",
                        "I don't have a usable number for the pharmacy. Tell me again, like \"my pharmacy is Apollo, 98765 43210\".");
            case "no_accessibility":
                return c.t("WhatsApp-ல் அனுப்ப Jarvis accessibility இயக்கத்தில் இருக்க வேண்டும்.",
                        "To send on WhatsApp I need Jarvis's accessibility service turned on.");
            default:
                return c.t("இப்போது அனுப்ப முடியவில்லை; போன் பூட்டியிருக்கலாம். சிறிது நேரம் கழித்து \"message the pharmacy\" என்று சொல்லுங்கள்.",
                        "I couldn't send it just now; the phone may be locked or busy. Try \"message the pharmacy\" again in a moment.");
        }
    }

    /** "Hello, this is Arun. Could you please keep 60 tablets of Metformin ready for me? I'll come by to pick it up. Thank you!" */
    static String orderText(String owner, List<Item> items) {
        List<String> parts = new ArrayList<>();
        for (Item i : items) parts.add(i.amount > 0 ? tablets(i.amount) + " of " + title(i.name) : title(i.name));
        String hello = owner == null || owner.trim().isEmpty() ? "Hello." : "Hello, this is " + owner.trim() + ".";
        String what = parts.size() == 1 ? parts.get(0) + " ready for me"
                : "these ready for me: " + MedsFeature.join(parts, false);
        return hello + " Could you please keep " + what + "? I'll come by to pick " + (parts.size() == 1 ? "it" : "them")
                + " up. Thank you!";
    }

    /** "Metformin", "Vitamin D3", "BP Tablet" for the pharmacy. */
    static String title(String name) {
        StringBuilder sb = new StringBuilder();
        for (String w : Dose.display(name).split(" ")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    static String tablets(int n) {
        return n == 1 ? "1 tablet" : n + " tablets";
    }

    /** "about 5 days", "about a day", "less than a day" (Tamil: "சுமார் 5 நாட்கள்"). */
    static String days(int d, boolean tamil) {
        if (tamil) return d <= 0 ? "ஒரு நாளுக்கும் குறைவு" : "சுமார் " + d + " நாட்கள்";
        if (d <= 0) return "less than a day";
        return d == 1 ? "about a day" : "about " + d + " days";
    }

    private static int words(String s) {
        return s == null || s.trim().isEmpty() ? 0 : s.trim().split("\\s+").length;
    }
}
