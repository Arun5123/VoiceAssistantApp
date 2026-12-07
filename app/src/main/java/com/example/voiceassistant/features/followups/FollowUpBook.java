package com.example.voiceassistant.features.followups;

import com.example.voiceassistant.features.followups.Promise.Kind;
import com.example.voiceassistant.features.followups.Promise.Side;
import com.example.voiceassistant.features.followups.Promise.Status;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The follow-up list and its rules, with no Android: which incoming messages are tracked, when a
 * later message or call means the promise was kept, what is due now, and when to check next.
 * {@link FollowUps} keeps one of these in the store and calls it from the phone's events.
 */
public final class FollowUpBook {
    /** Promises kept this long after they are closed or dropped (for "Ravi sent it" said late). */
    static final int KEEP_DAYS = 14;
    /** Open promises nobody brought up again are dropped after this. */
    static final int STALE_DAYS = 45;
    /** How often Jarvis brings the same promise up before it lets it go. */
    static final int MAX_ALERTS = 2;
    /** Jarvis doesn't start a conversation about a follow-up before 8 AM or after 9:30 PM. */
    static final LocalTime QUIET_END = LocalTime.of(8, 30);
    static final LocalTime QUIET_START = LocalTime.of(21, 30);

    public final List<Promise> items;

    public FollowUpBook(List<Promise> items) {
        this.items = items == null ? new ArrayList<>() : items;
    }

    // ------------------------------------------------------------------ incoming messages

    /** Apps whose messages are never promises to track (Jarvis itself, the dialer, system). */
    private static final Pattern IGNORED_APPS = Pattern.compile("com\\.example\\.voiceassistant.*|android|com\\.android\\.systemui"
            + "|com\\.google\\.android\\.dialer|com\\.samsung\\.android\\.dialer");

    /** Delivery signs: "sent", "here it is", "PFA", an attachment, "paid", "transferred". */
    private static final Pattern DELIVERED = Pattern.compile("(?i)(?<![\\w'])(sent|shared|attached|attachment|pfa|please find|"
            + "here it is|here you go|here is|here's|heres|done|paid|transferred|credited|deposited|forwarded|mailed|emailed|"
            + "uploaded|check (your|ur) (mail|email|inbox|whatsapp)|anupitten|anuppitten|anupiten|anupichitten|"
            + "potten|pottachu|pottuten|anupiyachu|anuppiyachu|panniten|pannitten|pannitaen|kuduthutten|koduthutten|"
            + "kattitten|katiten|mudinjidhu|mudichiten|ready)(?![\\w'])"
            + "|📎|📄|📷|🖼|🎥|📹|📸|📁|\\bdocument\\b|\\bphoto\\b|\\bimage\\b|\\bvideo\\b|\\bpdf\\b|\\.pdf|\\.docx?|\\.xlsx?"
            + "|அனுப்பிட்டேன்|அனுப்பினேன்|அனுப்பியாச்சு|போட்டாச்சு|பண்ணிட்டேன்|கொடுத்துட்டேன்|கட்டிட்டேன்|முடிஞ்சது");

    /** "Sorry, I couldn't send it", "not yet": a message that is not the thing arriving. */
    private static final Pattern NOT_DELIVERED = Pattern.compile("(?i)(?<![\\w'])(not yet|couldn't|couldnt|could not|can't|cant|"
            + "won't|wont|didn't|didnt|haven't|havent|not sent|not done|will send|will pay|i'll|ill send|sorry|delay|tomorrow|"
            + "innum illa|inum illa|mudiyala)(?![\\w'])|இன்னும் இல்லை|முடியல");

    /** What the message listener decided. */
    public enum Outcome { IGNORED, NEW_PROMISE, UPDATED_PROMISE, KEPT, HEARD }

    /**
     * Takes one incoming message: a new promise is stored, a later one from the same person about
     * the same kind of thing moves the deadline, and a delivery ("sent", a document) closes it.
     *
     * @param owner the user's first name, so a group message is tracked only when it names them
     */
    public Outcome onMessage(String app, String sender, String text, boolean group, LocalDateTime at, String owner) {
        if (text == null || text.trim().isEmpty() || sender == null) return Outcome.IGNORED;
        if (app != null && IGNORED_APPS.matcher(app).matches()) return Outcome.IGNORED;
        String[] split = People.split(sender, group);
        String who = split[0];
        String groupName = split[1];
        boolean inGroup = group || !groupName.isEmpty();
        if (who.isEmpty() || People.isBusiness(who) || isMe(who)) return Outcome.IGNORED;

        Outcome heard = heard(who, app, text, at);
        PromiseExtractor.Found f = PromiseExtractor.extract(text, at);
        if (f == null) return heard;
        if (inGroup && !mentionsOwner(text, owner)) return heard;
        Promise same = openFrom(who, f.kind, Side.THEIRS);
        if (same != null) {
            // "I'll send it by Monday" after "by Friday": the deadline moves; Jarvis asks again later.
            same.dueAt = f.due.at;
            same.timed = f.due.timed;
            same.vague = f.due.vague;
            same.alertedAt = null;
            same.recheckAt = null;
            same.alerts = 0;
            same.quote = text.trim();
            if (!f.thing.isEmpty()) {
                same.thing = f.thing;
                same.what = f.what;
            }
            same.heardAt = null;
            same.heardText = "";
            return Outcome.UPDATED_PROMISE;
        }
        Promise p = new Promise();
        p.id = newId();
        p.who = who;
        p.group = groupName;
        p.app = app == null ? "" : app;
        p.kind = f.kind;
        p.side = Side.THEIRS;
        p.what = f.what;
        p.thing = f.thing;
        p.quote = text.trim();
        p.tamilScript = f.tamilScript;
        p.tanglish = f.tanglish;
        p.madeAt = at;
        p.dueAt = f.due.at;
        p.timed = f.due.timed;
        p.vague = f.due.vague;
        items.add(p);
        return Outcome.NEW_PROMISE;
    }

    /**
     * A message from someone with an open promise: a delivery closes the promise (calls need a
     * call; replies need any answer), anything else is noted for the reminder.
     */
    Outcome heard(String who, String app, String text, LocalDateTime at) {
        Outcome out = Outcome.IGNORED;
        for (Promise p : items) {
            if (!p.open() || p.side != Side.THEIRS || !People.same(p.who, who)) continue;
            if (p.madeAt != null && !at.isAfter(p.madeAt)) continue;
            if (keeps(p, text)) {
                p.status = Status.DONE;
                p.closedAt = at;
                p.heardAt = at;
                p.heardText = text.trim();
                out = Outcome.KEPT;
            } else {
                p.heardAt = at;
                p.heardText = text.trim();
                if (out == Outcome.IGNORED) out = Outcome.HEARD;
            }
        }
        return out;
    }

    /** Whether {@code text} (a later message from them) means {@code p} was kept. */
    static boolean keeps(Promise p, String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.isEmpty()) return false;
        switch (p.kind) {
            case CALL:
                return false; // only a call keeps a call
            case REPLY:
                return !NOT_DELIVERED.matcher(t).find() || t.length() > 60;
            default:
                if (NOT_DELIVERED.matcher(t).find()) return false;
                return DELIVERED.matcher(t).find() || mentionsThing(p, t);
        }
    }

    /** "Here's the report" after "I'll send the report": the thing's own word arrived. */
    private static boolean mentionsThing(Promise p, String t) {
        String thing = p.thing.replaceAll("^(the|a|an|your|their|this|that|some) ", "").toLowerCase(Locale.ROOT);
        if (thing.length() < 3 || thing.startsWith("rs ")) return false;
        String last = thing.substring(thing.lastIndexOf(' ') + 1);
        return last.length() >= 3 && t.toLowerCase(Locale.ROOT).matches("(?s).*\\b" + Pattern.quote(last) + "s?\\b.*")
                && t.length() < 40;
    }

    /** A call with {@code name} ended: {@code seconds} > 0 keeps their "I'll call you" (and the user's own "I'll call Ravi"). */
    public boolean onCall(String name, long seconds, LocalDateTime at) {
        if (name == null || name.trim().isEmpty() || seconds <= 0) return false;
        boolean changed = false;
        for (Promise p : items) {
            if (!p.open() || p.kind != Kind.CALL || !People.same(p.who, name)) continue;
            if (p.madeAt != null && at.isBefore(p.madeAt)) continue;
            p.status = Status.DONE;
            p.closedAt = at;
            changed = true;
        }
        return changed;
    }

    private static boolean isMe(String who) {
        return who.matches("(?i)you|me|me \\(you\\)|நீங்கள்");
    }

    private static boolean mentionsOwner(String text, String owner) {
        if (owner == null || owner.trim().length() < 2) return false;
        String first = People.firstName(owner).toLowerCase(Locale.ROOT);
        return first.length() >= 2 && text.toLowerCase(Locale.ROOT).matches("(?s).*(?<![\\p{L}])" + Pattern.quote(first) + "(?![\\p{L}]).*");
    }

    // ------------------------------------------------------------------ voice

    /** Adds a promise the user told Jarvis about; a matching open one is replaced. */
    public Promise addSpoken(VoiceCommand.Parsed v, LocalDateTime now) {
        Promise same = openFrom(v.who, v.kind, v.side);
        Promise p = same != null ? same : new Promise();
        if (same == null) {
            p.id = newId();
            items.add(p);
        }
        p.who = v.who;
        p.kind = v.kind;
        p.side = v.side;
        p.what = v.what;
        p.thing = v.thing;
        p.quote = v.said;
        p.madeAt = now;
        p.dueAt = v.due.at;
        p.timed = v.due.timed;
        p.vague = v.due.vague;
        p.alertedAt = null;
        p.recheckAt = null;
        p.alerts = 0;
        p.status = Status.OPEN;
        return p;
    }

    // ------------------------------------------------------------------ finding

    public Promise byId(String id) {
        for (Promise p : items) if (p.id.equals(id)) return p;
        return null;
    }

    private Promise openFrom(String who, Kind kind, Side side) {
        for (Promise p : items) {
            if (p.open() && p.side == side && p.kind == kind && People.same(p.who, who)) return p;
        }
        return null;
    }

    /** Open promises, soonest deadline first; {@code side} null for both. */
    public List<Promise> open(Side side) {
        List<Promise> out = new ArrayList<>();
        for (Promise p : items) if (p.open() && (side == null || p.side == side)) out.add(p);
        out.sort(Comparator.comparing(p -> p.dueAt));
        return out;
    }

    /** Open promises naming {@code who} ("Ravi"), soonest first. */
    public List<Promise> openWith(String who) {
        List<Promise> out = new ArrayList<>();
        for (Promise p : open(null)) if (People.same(p.who, who)) out.add(p);
        return out;
    }

    /** Whether any open promise is with someone called {@code who}. */
    public boolean knows(String who) {
        return !openWith(who).isEmpty();
    }

    // ------------------------------------------------------------------ due

    /** Open promises whose check time has come and that Jarvis hasn't brought up since, oldest deadline first. */
    public List<Promise> due(LocalDateTime now) {
        List<Promise> out = new ArrayList<>();
        for (Promise p : open(null)) {
            if (p.alertedAt == null && !p.checkAt().isAfter(now)) out.add(p);
        }
        return out;
    }

    /** When the alarm should next wake: the earliest pending check, moved out of the quiet hours; null for none. */
    public LocalDateTime nextCheck(LocalDateTime now) {
        LocalDateTime best = null;
        for (Promise p : open(null)) {
            if (p.alertedAt != null) continue;
            LocalDateTime at = p.checkAt();
            if (at.isBefore(now)) at = now.plusMinutes(1);
            if (best == null || at.isBefore(best)) best = at;
        }
        return best == null ? null : awake(best);
    }

    /** {@code at}, or the next 8:30 AM when it falls in the night. */
    static LocalDateTime awake(LocalDateTime at) {
        LocalTime t = at.toLocalTime();
        if (t.isBefore(QUIET_END)) return at.toLocalDate().atTime(QUIET_END);
        if (t.isAfter(QUIET_START)) return at.toLocalDate().plusDays(1).atTime(QUIET_END);
        return at;
    }

    // ------------------------------------------------------------------ changes

    public void alerted(Promise p, LocalDateTime now) {
        p.alertedAt = now;
        p.alerts++;
    }

    /** Bring it up again at {@code at}. */
    public void snooze(Promise p, LocalDateTime at) {
        p.recheckAt = at;
        p.alertedAt = null;
    }

    /** "No" to a reminder: ask once more tomorrow evening, then let it go. Returns false when it was let go. */
    public boolean later(Promise p, LocalDateTime now) {
        if (p.alerts >= MAX_ALERTS) {
            drop(p, now);
            return false;
        }
        snooze(p, now.toLocalDate().plusDays(1).atTime(18, 0));
        return true;
    }

    public void done(Promise p, LocalDateTime now) {
        p.status = Status.DONE;
        p.closedAt = now;
    }

    public void drop(Promise p, LocalDateTime now) {
        p.status = Status.DROPPED;
        p.closedAt = now;
    }

    public void nudged(Promise p, LocalDateTime now) {
        p.nudgedAt = now;
        // Give them a day after the reminder before asking again.
        snooze(p, now.plusDays(1).withSecond(0).withNano(0));
    }

    /** Forgets closed promises after two weeks and open ones nobody touched for 45 days. */
    public void tidy(LocalDateTime now) {
        items.removeIf(p -> (!p.open() && p.closedAt != null && p.closedAt.isBefore(now.minusDays(KEEP_DAYS)))
                || (p.open() && p.checkAt() != null && p.checkAt().isBefore(now.minusDays(STALE_DAYS))));
    }

    static String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
