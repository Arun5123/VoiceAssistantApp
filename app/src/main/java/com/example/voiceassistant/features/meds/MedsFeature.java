package com.example.voiceassistant.features.meds;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * Medicine tracker. "Add my BP tablet at 8 am every day", "I take vitamin D at 9 pm daily" (and
 * "at 8 am and 8 pm" for two doses), "list my medicines", "remove the vitamin D medicine" (asks
 * first), "I took my BP tablet", "did I take my medicines today", "did I take my BP tablet", "how
 * regular have I been with my medicines this week" (doses taken, percent, days missed), "what time do
 * I take my BP tablet", "did I take my BP tablet yesterday", "I took my BP tablet yesterday". At each
 * dose time Jarvis asks "Time for your BP tablet. Have you taken it?" ({@link MedsReceiver}).
 * Reminders ("remind me to take my BP tablet every day at 8 am") stay with the routines feature,
 * habits, "... to my medicine list", expenses and notes with theirs. Refills ({@link MedsRefill}):
 * "I have 30 tablets of Metformin", "I refilled Metformin, 60 tablets", "how many Metformin tablets
 * are left", "my pharmacy is Apollo, 98765 43210", "message the pharmacy"; when a count runs low
 * (about five days) the answer to a taken dose offers to message the pharmacy.
 */
public class MedsFeature implements Feature {
    private final MedsRepo fixedRepo;
    private final LongSupplier clock;
    private final RefillRepo fixedRefill;
    private final RefillSender fixedSender;

    public MedsFeature() {
        this(null, System::currentTimeMillis);
    }

    MedsFeature(MedsRepo repo, LongSupplier clock) {
        this(repo, clock, repo == null ? null : RefillRepo.memory(), repo == null ? null : RefillSender.none());
    }

    MedsFeature(MedsRepo repo, LongSupplier clock, RefillRepo refill, RefillSender sender) {
        this.fixedRepo = repo;
        this.clock = clock;
        this.fixedRefill = refill;
        this.fixedSender = sender;
    }

    @Override
    public String id() {
        return "meds";
    }

    @Override
    public boolean matches(String command) {
        List<String> known = fixedRepo != null ? fixedRepo.load().names() : MedsStore.cachedNames();
        return RefillParser.parse(command, known) != null || MedsParser.parse(command, known) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "list my medicines" isn't a shopping list; "add ... at 8 am" isn't a one-off reminder
    }

    private MedsRepo repo(Conversation c) {
        return fixedRepo != null ? fixedRepo : new MedsStore(c.context());
    }

    private MedsRefill refill(Conversation c) {
        MedsRepo repo = repo(c);
        return new MedsRefill(repo, fixedRefill != null ? fixedRefill : new RefillStore(c.context()),
                fixedSender != null ? fixedSender : new PhoneRefillSender(c.context()), clock,
                (cc, name) -> add(cc, repo, name, new ArrayList<>(), 0));
    }

    /** Says {@code text}, or folds it into the "running low, shall I message the pharmacy?" question. */
    private void replyAfterTaken(Conversation c, String text) {
        if (!refill(c).offerIfLow(c, text)) c.reply(text);
    }

    @Override
    public void handle(Conversation c, String command) {
        MedsRepo repo = repo(c);
        MedsBook book = repo.load();
        RefillParser.Cmd stock = RefillParser.parse(command, book.names());
        if (stock != null) {
            refill(c).handle(c, stock);
            return;
        }
        MedsParser.Cmd cmd = MedsParser.parse(command, book.names());
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், எந்த மருந்து என்று புரியவில்லை.", "Sorry, I didn't catch which medicine."));
            return;
        }
        switch (cmd.kind) {
            case ADD: add(c, repo, cmd.name, cmd.times, 0); break;
            case LIST:
                if (cmd.name == null) list(c, book);
                else listOne(c, book, cmd.name);
                break;
            case REMOVE: remove(c, repo, book, cmd); break;
            case TAKEN:
                if (cmd.yesterday) takenYesterday(c, repo, book, cmd.name);
                else taken(c, repo, book, cmd.name);
                break;
            case STATUS: status(c, repo, book, cmd.name, cmd.yesterday); break;
            default: adherence(c, book, cmd.name);
        }
    }

    // ------------------------------------------------------------------ add

    private static final Pattern MOVE = Pattern.compile("\\b(?:move|change|instead|replace|shift|switch|update|only)\\b");
    /** "don't change it", "leave it": keep the medicine as it is, whatever else the answer says. */
    private static final Pattern KEEP = Pattern.compile("\\b(?:don't|dont|do not|no need|leave it|cancel|neither|nothing)\\b");
    /** A reply to "which medicine?" that is really a new command or question. */
    private static final Pattern COMMAND_LIKE = Pattern.compile("^(?:what|what's|whats|how|when|where|who|why|which|call|open|play|"
            + "send|message|text|set|turn|show|read|search|tell|stop|go)\\b");
    private static final Pattern EXTRA = Pattern.compile("\\b(?:extra|another|add|both|also|second|third|dose|more|as well|keep both)\\b");

    private void add(Conversation c, MedsRepo repo, String name, List<int[]> times, int tries) {
        if (name == null) {
            c.ask(c.t("எந்த மருந்து, எத்தனை மணிக்கு எடுப்பீர்கள்?", "Which medicine is it, and what time do you take it?"), reply -> {
                if (c.isNo(reply) && words(reply) <= 3) {
                    c.reply(c.t("சரி.", "Okay, no problem."));
                    return true;
                }
                if (COMMAND_LIKE.matcher(reply.toLowerCase()).find()) return false;
                MedsParser.Cmd answer = MedsParser.add(reply);
                if (answer.name == null || words(answer.name) > 6) return false;
                add(c, repo, answer.name, answer.times.isEmpty() ? times : answer.times, 0);
                return true;
            });
            return;
        }
        String shown = Dose.display(name);
        if (times.isEmpty()) {
            if (tries >= 2) {
                c.reply(c.t("சரி, பிறகு பார்க்கலாம். \"add my " + shown + " at 8 am\" என்று சொல்லுங்கள்.",
                        "Okay, let's leave it for now. You can say, add my " + shown + " at 8 AM every day."));
                return;
            }
            c.ask(tries == 0 ? c.t(shown + " எத்தனை மணிக்கு எடுப்பீர்கள்?", "What time do you take your " + shown + "?")
                    : c.t("நேரம் புரியவில்லை. உதாரணமாக காலை 8 மணி என்று சொல்லுங்கள்.", "Sorry, I didn't catch the time. Say something like 8 AM, or 9 PM."), reply -> {
                if (c.isNo(reply) && words(reply) <= 3) {
                    c.reply(c.t("சரி, சேர்க்கவில்லை.", "Okay, I haven't added it."));
                    return true;
                }
                List<int[]> got = MedsTime.parseTimes(reply);
                if (got.isEmpty() && words(reply) > 6) return false;
                // "what's the weather", "call amma": a new command, not a time ("when I wake up" still is one)
                String lower = reply.toLowerCase(java.util.Locale.ROOT).trim();
                if (got.isEmpty() && COMMAND_LIKE.matcher(lower).find() && !lower.startsWith("when")) return false;
                add(c, repo, name, got, tries + 1);
                return true;
            });
            return;
        }
        MedsBook book = repo.load();
        List<Dose> found = book.find(name);
        // "vitamin" when both vitamin D and vitamin B12 are saved: a new medicine, not a dose of either
        List<Dose> existing = MedsBook.distinctNames(found).size() > 1 ? new ArrayList<>() : found;
        List<int[]> fresh = new ArrayList<>();
        for (int[] t : times) if (!has(existing, t)) fresh.add(t);
        if (existing.isEmpty()) {
            save(c, repo, book, name, fresh, false);
            return;
        }
        String known = existing.get(0).display();
        if (fresh.isEmpty()) {
            c.reply(c.t(known + " ஏற்கனவே " + when(existing, true) + " உள்ளது.", "You already have your " + known + " at " + when(existing, false) + "."));
            return;
        }
        String newAt = speak(fresh, c.tamil());
        c.ask(c.t(known + " ஏற்கனவே " + when(existing, true) + " உள்ளது. " + newAt + " கூடுதல் வேளையா, அல்லது நேரத்தை மாற்றவா?",
                "You already take your " + known + " at " + when(existing, false) + ". Is " + newAt + " an extra dose, or should I move it to " + newAt + "?"), reply -> {
            if (KEEP.matcher(reply.toLowerCase()).find()) {
                c.reply(c.t("சரி, மாற்றவில்லை.", "Okay, I've left it as it is."));
            } else if (MOVE.matcher(reply).find()) {
                MedsBook b = repo.load();
                for (Dose d : b.remove(name)) repo.cancelled(d);
                save(c, repo, b, existing.get(0).name, times, true);
            } else if (EXTRA.matcher(reply).find() || c.isYes(reply)) {
                save(c, repo, repo.load(), existing.get(0).name, fresh, false);
            } else if (c.isNo(reply)) {
                c.reply(c.t("சரி, மாற்றவில்லை.", "Okay, I've left it as it is."));
            } else {
                return false;
            }
            return true;
        });
    }

    private void save(Conversation c, MedsRepo repo, MedsBook book, String name, List<int[]> times, boolean moved) {
        if (book.doses.size() + times.size() > MedsBook.MAX_DOSES) {
            c.reply(c.t("மன்னிக்கவும், அதிகபட்சம் " + MedsBook.MAX_DOSES + " மருந்து வேளைகள் மட்டுமே.",
                    "Sorry, I can keep track of up to " + MedsBook.MAX_DOSES + " doses. Remove one you no longer take first."));
            return;
        }
        long now = clock.getAsLong();
        List<Dose> added = new ArrayList<>();
        for (int[] t : times) added.add(book.add(name, t[0], t[1], now));
        repo.save(book);
        for (Dose d : added) repo.booked(d);
        String shown = added.get(0).display();
        String at = speak(times, c.tamil());
        if (moved) {
            c.reply(c.t(shown + " நேரத்தை " + at + " என மாற்றினேன்.", "Done, I've moved your " + shown + " to " + at + "."));
        } else {
            c.reply(c.t("சரி! தினமும் " + at + " உங்கள் " + shown + " பற்றி கேட்கிறேன்.",
                    "Done. Every day at " + at + " I'll ask whether you've taken your " + shown + "."));
        }
    }

    // ------------------------------------------------------------------ list

    private void list(Conversation c, MedsBook book) {
        if (book.doses.isEmpty()) {
            c.reply(c.t("நீங்கள் இன்னும் எந்த மருந்தையும் சேர்க்கவில்லை. \"add my BP tablet at 8 am every day\" என்று சொல்லுங்கள்.",
                    "You haven't added any medicines yet. Say, add my BP tablet at 8 AM every day."));
            return;
        }
        List<String> names = book.names();
        List<String> parts = new ArrayList<>();
        for (String n : names) {
            List<Dose> ds = book.find(n);
            List<Dose> exact = new ArrayList<>();
            for (Dose d : ds) if (d.name.equals(n)) exact.add(d);
            parts.add(Dose.display(n) + (c.tamil() ? " " + when(exact, true) : " at " + when(exact, false)));
        }
        int n = names.size();
        c.reply(c.t("உங்கள் மருந்துகள்: " + join(parts, true) + ".",
                "You take " + n + (n == 1 ? " medicine: " : " medicines: ") + join(parts, false) + "."));
    }

    /** "When do I take my BP tablet": its times. */
    private void listOne(Conversation c, MedsBook book, String name) {
        List<Dose> ds = book.find(name);
        if (ds.isEmpty()) {
            if (book.doses.isEmpty()) list(c, book);
            else notFound(c, book, name);
            return;
        }
        List<String> parts = new ArrayList<>();
        List<String> partsTa = new ArrayList<>();
        for (String n : MedsBook.distinctNames(ds)) {
            List<Dose> exact = new ArrayList<>();
            for (Dose d : ds) if (d.name.equals(n)) exact.add(d);
            parts.add("your " + Dose.display(n) + " every day at " + when(exact, false));
            partsTa.add(Dose.display(n) + " தினமும் " + when(exact, true));
        }
        c.reply(c.t(join(partsTa, true) + ".", "You take " + join(parts, false) + "."));
    }

    // ------------------------------------------------------------------ remove

    /**
     * "Remove them", "yes delete it", "delete all": a short confirmation. Before, any reply containing "remove" or
     * "delete" counted, so "delete my shopping list" said instead removed every medicine.
     */
    static boolean confirmsRemove(String reply) {
        if (reply == null) return false;
        return reply.toLowerCase(java.util.Locale.ROOT).trim().replaceAll("[.!,]", "").matches(
                "^(?:yes |yeah |ok |okay |sure )?(?:go ahead and )?(?:remove|delete)(?: (?:it|them|all|everything|all of them"
                        + "|the medicines?|my medicines?|all my medicines|all the medicines))?(?: please)?$");
    }

    private void remove(Conversation c, MedsRepo repo, MedsBook book, MedsParser.Cmd cmd) {
        if (book.doses.isEmpty()) {
            c.reply(c.t("நீக்க எந்த மருந்தும் இல்லை.", "You don't have any medicines saved."));
            return;
        }
        if (cmd.all) {
            int n = book.names().size();
            c.ask(c.t("உங்கள் " + n + " மருந்துகளையும் நீக்கவா? அவற்றைப் பற்றி இனி கேட்க மாட்டேன்.",
                    "Remove all " + n + " of your medicines? I'll stop asking about them."), reply -> {
                if (c.isYes(reply) || confirmsRemove(reply)) {
                    MedsBook b = repo.load();
                    for (Dose d : new ArrayList<>(b.doses)) repo.cancelled(d);
                    b.doses.clear();
                    repo.save(b);
                    c.reply(c.t("எல்லா மருந்துகளையும் நீக்கினேன்.", "Done, I've removed all your medicines."));
                } else if (c.isNo(reply)) {
                    c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I've kept them."));
                } else {
                    return false;
                }
                return true;
            });
            return;
        }
        if (cmd.name == null) {
            c.ask(c.t("எந்த மருந்தை நீக்க வேண்டும்? " + join(displays(book.names()), true) + ".",
                    "Which one should I remove? You have " + join(displays(book.names()), false) + "."), reply -> {
                String name = MedsParser.knownIn(reply.toLowerCase(), book.names());
                if (name == null) {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி.", "Okay, nothing removed."));
                        return true;
                    }
                    return false;
                }
                confirmRemove(c, repo, book, name);
                return true;
            });
            return;
        }
        if (book.find(cmd.name).isEmpty()) {
            notFound(c, book, cmd.name);
            return;
        }
        confirmRemove(c, repo, book, cmd.name);
    }

    private void confirmRemove(Conversation c, MedsRepo repo, MedsBook book, String name) {
        List<Dose> ds = book.find(name);
        List<String> several = MedsBook.distinctNames(ds);
        if (several.size() > 1) {
            // "remove the vitamin medicine" with vitamin D and vitamin B12 saved: never remove both on one yes
            c.ask(c.t("எதை நீக்க வேண்டும்: " + join(displays(several), true) + "?",
                    "Which one: " + join(displays(several), false).replace(" and ", " or ") + "?"), reply -> {
                String picked = MedsParser.knownIn(reply.toLowerCase(), several);
                if (picked == null || MedsBook.distinctNames(book.find(picked)).size() > 1) {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, எதையும் நீக்கவில்லை.", "Okay, nothing removed."));
                        return true;
                    }
                    return false;
                }
                confirmRemove(c, repo, book, picked);
                return true;
            });
            return;
        }
        String shown = ds.get(0).display();
        c.ask(c.t(shown + " (" + when(ds, true) + ") மருந்தை நீக்கவா? இனி அதைப் பற்றி கேட்க மாட்டேன்.",
                "Remove your " + shown + " (" + when(ds, false) + ") from your medicines? I'll stop asking about it."), reply -> {
            if (c.isYes(reply) || confirmsRemove(reply)) {
                MedsBook b = repo.load();
                for (Dose d : b.remove(name)) repo.cancelled(d);
                repo.save(b);
                c.reply(c.t(shown + " நீக்கினேன்.", "Done, I've removed your " + shown + "."));
            } else if (c.isNo(reply)) {
                c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I've kept it."));
            } else {
                return false;
            }
            return true;
        });
    }

    // ------------------------------------------------------------------ taken / status

    private void taken(Conversation c, MedsRepo repo, MedsBook book, String name) {
        if (book.doses.isEmpty() || name != null && book.find(name).isEmpty()) {
            offerAdd(c, repo, book, name);
            return;
        }
        long now = clock.getAsLong();
        List<Dose> marked = book.markTakenNow(name, now);
        if (!marked.isEmpty()) {
            repo.save(book);
            for (Dose d : marked) repo.settled(d);
            List<String> names = new ArrayList<>();
            for (Dose d : marked) if (!names.contains(d.display())) names.add(d.display());
            MedsBook.Today left = book.today(name == null ? null : name, now);
            String rest = left.upcoming.isEmpty() || name != null ? ""
                    : c.t(" அடுத்து " + left.upcoming.get(0).display() + " " + left.upcoming.get(0).speak(true) + ".",
                    " Next is your " + left.upcoming.get(0).display() + " at " + left.upcoming.get(0).speak(false) + ".");
            replyAfterTaken(c, c.t("நல்லது! " + join(names, true) + " எடுத்ததாக குறித்தேன்." + rest,
                    "Great, I've marked your " + join(names, false) + " as taken." + rest));
            return;
        }
        MedsBook.Today t = book.today(name, now);
        if (!t.upcoming.isEmpty() && t.taken.isEmpty()) {
            Dose next = t.upcoming.get(0);
            c.reply(c.t(next.display() + " " + next.speak(true) + " தான். அப்போது கேட்கிறேன்.",
                    "Your " + next.display() + " isn't due till " + next.speak(false) + ". I'll check with you then."));
        } else {
            c.reply(c.t("இன்றைக்கு ஏற்கனவே குறித்துவிட்டேன். நன்றாகச் செய்கிறீர்கள்!", "You've already marked that as taken today. Nicely done!"));
        }
    }

    /** "I took my BP tablet yesterday": marks yesterday's unmarked doses of it (or of all medicines). */
    private void takenYesterday(Conversation c, MedsRepo repo, MedsBook book, String name) {
        if (book.doses.isEmpty() || name != null && book.find(name).isEmpty()) {
            offerAdd(c, repo, book, name);
            return;
        }
        long now = clock.getAsLong();
        int day = MedsTime.minusDays(MedsTime.dayKey(now), 1);
        MedsBook.Today t = book.day(name, day, now);
        if (t.pending.isEmpty()) {
            c.reply(t.taken.isEmpty() && t.skipped.isEmpty()
                    ? c.t("நேற்று எந்த மருந்தும் எடுக்க வேண்டியதில்லை.", "Nothing was due yesterday.")
                    : c.t("நேற்றையது ஏற்கனவே குறிக்கப்பட்டுள்ளது.", "Yesterday's is already marked."));
            return;
        }
        for (Dose d : t.pending) book.mark(d, day, MedsBook.Mark.TAKEN);
        repo.save(book); // not settled(): a re-ask pending now is about today's dose
        c.reply(c.t("சரி, நேற்றைய " + join(names(t.pending), true) + " எடுத்ததாக குறித்தேன்.",
                "Okay, I've marked yesterday's " + join(names(t.pending), false) + " as taken."));
    }

    private void offerAdd(Conversation c, MedsRepo repo, MedsBook book, String name) {
        if (name == null) {
            c.reply(c.t("நீங்கள் இன்னும் எந்த மருந்தையும் சேர்க்கவில்லை. \"add my BP tablet at 8 am every day\" என்று சொல்லுங்கள்.",
                    "You haven't added any medicines yet. Say, add my BP tablet at 8 AM every day, and I'll keep track."));
            return;
        }
        String shown = Dose.display(name);
        c.ask(c.t(shown + " உங்கள் மருந்து பட்டியலில் இல்லை. சேர்க்கவா?", shown + " isn't in your medicines. Shall I add it?"), reply -> {
            if (c.isYes(reply) || reply.matches("^(?:add|add it|save it)\\b.*") && !c.isNo(reply)) {
                add(c, repo, name, MedsTime.parseTimes(reply), 0);
            } else if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
            } else {
                return false;
            }
            return true;
        });
    }

    /** Answers to "have you taken it?" that mean yes ("yes", "I took it", "no, I took it already"). */
    private static final Pattern TOOK = Pattern.compile("\\b(?:took|taken|had (?:it|them)|done)\\b");
    private static final Pattern NOT_TAKEN = Pattern.compile("\\b(?:not yet|not taken|haven't|havent|have not|didn't|didnt|did not|forgot|"
            + "not done)\\b");

    private void status(Conversation c, MedsRepo repo, MedsBook book, String name, boolean yesterday) {
        if (book.doses.isEmpty()) {
            offerAdd(c, repo, book, null);
            return;
        }
        if (name != null && book.find(name).isEmpty()) {
            notFound(c, book, name);
            return;
        }
        long now = clock.getAsLong();
        if (yesterday) {
            statusYesterday(c, repo, book, name, now);
            return;
        }
        MedsBook.Today t = book.today(name, now);
        if (!t.pending.isEmpty()) {
            String done = t.taken.isEmpty() ? "" : c.t(join(names(t.taken), true) + " எடுத்துவிட்டீர்கள். ",
                    "You've taken your " + join(names(t.taken), false) + ". ");
            askPending(c, repo, t.pending, MedsTime.dayKey(now), done, false);
            return;
        }
        StringBuilder sb = new StringBuilder();
        if (!t.taken.isEmpty()) {
            sb.append(c.t("ஆம், இதுவரை உள்ளவற்றை எடுத்துவிட்டீர்கள்: " + join(names(t.taken), true) + ". ",
                    "Yes, you've taken " + (name == null ? "everything due so far today: " : "your ") + join(names(t.taken), false) + ". "));
        } else if (!t.skipped.isEmpty()) {
            sb.append(c.t(join(names(t.skipped), true) + " இன்று தவிர்த்தீர்கள். ", "You skipped your " + join(names(t.skipped), false) + " today. "));
        } else {
            sb.append(c.t("இன்று இதுவரை எதுவும் எடுக்க வேண்டியதில்லை. ", "Nothing was due yet today. "));
        }
        if (!t.upcoming.isEmpty()) {
            Dose next = t.upcoming.get(0);
            sb.append(c.t(next.display() + " " + next.speak(true) + " எடுக்க வேண்டும்.",
                    "Your " + next.display() + " is due at " + next.speak(false) + "."));
        }
        c.reply(sb.toString().trim());
    }

    /** "Did I take my BP tablet yesterday": what was taken, and asks about the unmarked ones. */
    private void statusYesterday(Conversation c, MedsRepo repo, MedsBook book, String name, long now) {
        int day = MedsTime.minusDays(MedsTime.dayKey(now), 1);
        MedsBook.Today t = book.day(name, day, now);
        if (t.taken.isEmpty() && t.skipped.isEmpty() && t.pending.isEmpty()) {
            c.reply(c.t("நேற்று எந்த மருந்தும் எடுக்க வேண்டியதில்லை.", "Nothing was due yesterday."));
            return;
        }
        if (t.pending.isEmpty()) {
            String skipped = t.skipped.isEmpty() ? "" : c.t(" " + join(names(t.skipped), true) + " தவிர்த்தீர்கள்.",
                    " You skipped your " + join(names(t.skipped), false) + ".");
            c.reply(t.taken.isEmpty() ? skipped.trim() : c.t("ஆம், நேற்று " + join(names(t.taken), true) + " எடுத்தீர்கள்." + skipped,
                    "Yes, yesterday you took your " + join(names(t.taken), false) + "." + skipped));
            return;
        }
        String done = t.taken.isEmpty() ? "" : c.t("நேற்று " + join(names(t.taken), true) + " எடுத்தீர்கள். ",
                "Yesterday you took your " + join(names(t.taken), false) + ". ");
        askPending(c, repo, t.pending, day, done, true);
    }

    /** "I haven't got your BP tablet (8 AM) marked as taken yet. Have you taken it?" and marks it on yes. */
    private void askPending(Conversation c, MedsRepo repo, List<Dose> pending, int day, String done, boolean yesterday) {
        boolean ta = c.tamil();
        List<String> due = new ArrayList<>();
        for (Dose d : pending) due.add(d.display() + " (" + d.speak(ta) + ")");
        boolean one = pending.size() == 1;
        String q = yesterday
                ? c.t(done + "நேற்றைய " + join(due, true) + " குறிக்கப்படவில்லை. எடுத்துக்கொண்டீர்களா?",
                done + "I don't have your " + join(due, false) + " marked as taken yesterday. Did you take " + (one ? "it" : "them") + "?")
                : c.t(done + join(due, true) + " இன்னும் குறிக்கப்படவில்லை. எடுத்துக்கொண்டீர்களா?",
                done + "I haven't got your " + join(due, false) + " marked as taken yet. Have you taken " + (one ? "it" : "them") + "?");
        askPending(c, repo, pending, day, q, yesterday, false);
    }

    private void askPending(Conversation c, MedsRepo repo, List<Dose> pending, int day, String question, boolean yesterday, boolean repeated) {
        boolean one = pending.size() == 1;
        c.ask(question, reply -> {
            String r = reply.toLowerCase();
            boolean negated = NOT_TAKEN.matcher(r).find();
            if (!negated && (c.isYes(r) || TOOK.matcher(r).find())) {
                // "yes", and also "no, I took it already"
                MedsBook b = repo.load();
                for (Dose d : pending) {
                    Dose live = b.byId(d.id);
                    if (live != null) b.mark(live, day, MedsBook.Mark.TAKEN);
                }
                repo.save(b);
                if (!yesterday) for (Dose d : pending) repo.settled(d); // yesterday's: today's re-ask stays
                replyAfterTaken(c, c.t("நல்லது, குறித்துவிட்டேன்!", "Great, I've marked " + (one ? "it" : "them") + " as taken."));
            } else if (negated || c.isNo(r)) {
                c.reply(yesterday
                        ? c.t("சரி, நேற்று தவறியதாக வைத்திருக்கிறேன். இன்று நேரத்தில் எடுத்துக்கொள்ளுங்கள்.",
                        "Okay, I'll leave " + (one ? "it" : "them") + " as missed. Let's not miss today's.")
                        : c.t("சரி, இப்போதே எடுத்துக்கொள்ளுங்கள். பிறகு \"I took my tablet\" என்று சொல்லுங்கள்.",
                        "Okay. Please take " + (one ? "it" : "them") + " when you can, and just tell me \"I took my "
                                + pending.get(0).display() + "\" afterwards."));
            } else if (!repeated && words(r) <= 3) {
                // an unclear short answer gets the question once more, never a web search
                askPending(c, repo, pending, day, c.t("மன்னிக்கவும், புரியவில்லை. எடுத்துக்கொண்டீர்களா? ஆம் அல்லது இல்லை என்று சொல்லுங்கள்.",
                        "Sorry, I didn't get that. Did you take " + (one ? "it" : "them") + ", yes or no?"), yesterday, true);
            } else {
                return false;
            }
            return true;
        });
    }

    // ------------------------------------------------------------------ adherence

    private void adherence(Conversation c, MedsBook book, String name) {
        if (book.doses.isEmpty()) {
            c.reply(c.t("நீங்கள் இன்னும் எந்த மருந்தையும் சேர்க்கவில்லை.", "You haven't added any medicines yet, so there's nothing to check."));
            return;
        }
        long now = clock.getAsLong();
        MedsBook.Adherence a = book.adherence(name, now, 7);
        if (a.expected == 0) {
            c.reply(c.t("இன்னும் கணக்கிட எதுவும் இல்லை; முதல் வேளைகள் இனிமேல் தான்.",
                    "There's nothing to count yet: your first doses are still to come."));
            return;
        }
        int p = a.percent();
        int today = MedsTime.dayKey(now);
        StringBuilder sb = new StringBuilder(c.t("இந்த வாரம் " + a.expected + " வேளைகளில் " + a.taken + " எடுத்தீர்கள், " + p + " சதவீதம். ",
                "This week you took " + a.taken + " of " + a.expected + " doses, that's " + p + " percent. "));
        if (a.missed.isEmpty()) {
            sb.append(c.t("ஒரு வேளையும் தவறவில்லை, அருமை!", "You didn't miss a single one. Brilliant!"));
        } else {
            List<String> en = new ArrayList<>();
            List<String> ta = new ArrayList<>();
            for (Map.Entry<String, List<Integer>> e : a.missed.entrySet()) {
                List<String> de = new ArrayList<>();
                List<String> dt = new ArrayList<>();
                for (int day : e.getValue()) {
                    String dn = MedsTime.dayName(day, today, false);
                    de.add(day >= MedsTime.minusDays(today, 1) ? dn : "on " + dn);
                    dt.add(MedsTime.dayName(day, today, true));
                }
                en.add(Dose.display(e.getKey()) + " " + join(de, false));
                ta.add(Dose.display(e.getKey()) + " " + join(dt, true));
            }
            sb.append(c.t("தவறியவை: " + join(ta, true) + ". ", "You missed your " + join(en, false) + ". "));
            sb.append(p >= 85 ? c.t("நன்றாகச் செய்கிறீர்கள்!", "Still, that's pretty good. Keep it up!")
                    : p >= 60 ? c.t("இன்னும் கொஞ்சம் கவனம் வேண்டும்.", "Let's try to be a bit more regular; I'll keep asking at each time.")
                    : c.t("பல வேளைகள் தவறியுள்ளன. நேரத்தில் கேட்கும்போது பதில் சொல்லுங்கள்.",
                    "Quite a few were missed. When I ask at medicine time, just tell me once you've taken it."));
            sb.append(c.t(" நீங்கள் சொன்னால் மட்டுமே எடுத்ததாகக் கணக்கிடுகிறேன்.", " I only count a dose as taken when you tell me."));
        }
        c.reply(sb.toString().trim());
    }

    // ------------------------------------------------------------------ helpers

    private static void notFound(Conversation c, MedsBook book, String name) {
        String shown = Dose.display(name);
        c.reply(c.t(shown + " உங்கள் மருந்துகளில் இல்லை. உங்களிடம் உள்ளவை: " + join(displays(book.names()), true) + ".",
                "I don't have " + shown + " in your medicines. You have " + join(displays(book.names()), false) + "."));
    }

    private static boolean has(List<Dose> ds, int[] t) {
        for (Dose d : ds) if (d.hour == t[0] && d.minute == t[1]) return true;
        return false;
    }

    private static String when(List<Dose> ds, boolean tamil) {
        List<String> out = new ArrayList<>();
        for (Dose d : ds) out.add(d.speak(tamil));
        return join(out, tamil);
    }

    private static String speak(List<int[]> times, boolean tamil) {
        List<String> out = new ArrayList<>();
        for (int[] t : times) out.add(tamil ? MedsTime.speakTa(t[0], t[1]) : MedsTime.speak(t[0], t[1]));
        return join(out, tamil);
    }

    private static List<String> names(List<Dose> ds) {
        List<String> out = new ArrayList<>();
        for (Dose d : ds) if (!out.contains(d.display())) out.add(d.display());
        return out;
    }

    private static List<String> displays(List<String> names) {
        List<String> out = new ArrayList<>();
        for (String n : names) out.add(Dose.display(n));
        return out;
    }

    /** "a", "a and b", "a, b and c" ("மற்றும்" in Tamil). */
    static String join(List<String> items, boolean tamil) {
        String and = tamil ? " மற்றும் " : " and ";
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        return String.join(", ", items.subList(0, items.size() - 1)) + and + items.get(items.size() - 1);
    }

    private static int words(String s) {
        return s == null || s.trim().isEmpty() ? 0 : s.trim().split("\\s+").length;
    }
}
