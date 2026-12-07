package com.example.voiceassistant.features.companion;

import android.content.Context;

import com.example.voiceassistant.features.companion.store.MsgRecord;

import java.util.ArrayList;
import java.util.List;

/** Runs a {@link DeletePlan} one WhatsApp call after another (each answers on the main thread) and reports what really went. */
public final class DeleteRunner {
    public static final class Outcome {
        public int chatsDeleted;
        public int messagesDeleted;
        public final List<String> failed = new ArrayList<>();
        /** Records now gone (WhatsApp ones deleted on the phone) or hidden (SMS, mail, other). */
        public final List<MsgRecord> gone = new ArrayList<>();
        public int hidden;
    }

    public interface Finished {
        void finished(Outcome outcome);
    }

    private final Context ctx;
    private final Deleter deleter;
    private final DeletePlan plan;
    private final Finished finished;
    private final Outcome out = new Outcome();
    private final List<Runnable> steps = new ArrayList<>();
    private int next;

    private DeleteRunner(Context ctx, Deleter deleter, DeletePlan plan, Finished finished) {
        this.ctx = ctx;
        this.deleter = deleter;
        this.plan = plan;
        this.finished = finished;
    }

    public static void run(Context ctx, Deleter deleter, DeletePlan plan, Finished finished) {
        new DeleteRunner(ctx, deleter, plan, finished).start();
    }

    private void start() {
        for (boolean business : new boolean[]{false, true}) {
            List<DeletePlan.ChatUnit> units = new ArrayList<>();
            for (DeletePlan.ChatUnit u : plan.chats) if (u.business == business) units.add(u);
            for (List<DeletePlan.ChatUnit> part : DeletePlan.chunk(units, DeletePlan.MAX_PER_CALL)) steps.add(() -> chats(part, business));
        }
        for (DeletePlan.MessageUnit u : plan.messages) {
            for (List<String> part : DeletePlan.chunk(u.texts(), DeletePlan.MAX_PER_CALL)) steps.add(() -> messages(u, part));
        }
        out.gone.addAll(plan.hideOnly);
        out.hidden = plan.hideOnly.size();
        advance();
    }

    private void advance() {
        if (next >= steps.size()) {
            finished.finished(out);
            return;
        }
        steps.get(next++).run();
    }

    private void chats(List<DeletePlan.ChatUnit> units, boolean business) {
        List<String> titles = new ArrayList<>();
        for (DeletePlan.ChatUnit u : units) titles.add(u.title);
        try {
            deleter.deleteChats(ctx, titles, business, (deleted, failed, spoken) -> {
                List<String> bad = failed == null ? new ArrayList<>() : failed;
                for (DeletePlan.ChatUnit u : units) {
                    if (deleted > 0 && !bad.contains(u.title)) {
                        out.chatsDeleted++;
                        out.gone.addAll(u.records);
                    } else {
                        out.failed.add(u.title);
                    }
                }
                advance();
            });
        } catch (RuntimeException e) {
            for (String t : titles) out.failed.add(t);
            advance();
        }
    }

    private void messages(DeletePlan.MessageUnit unit, List<String> texts) {
        try {
            deleter.deleteMessages(ctx, unit.title, texts, unit.business, (deleted, failed, spoken) -> {
                List<String> bad = failed == null ? new ArrayList<>() : failed;
                for (MsgRecord r : unit.records) {
                    if (!texts.contains(r.text)) continue;
                    if (deleted > 0 && !bad.contains(r.text)) {
                        out.messagesDeleted++;
                        out.gone.add(r);
                    } else {
                        out.failed.add(unit.title);
                    }
                }
                advance();
            });
        } catch (RuntimeException e) {
            out.failed.add(unit.title);
            advance();
        }
    }

    /** The spoken result: what was deleted on WhatsApp, what failed, and the honest note about SMS and mail. */
    public static String speak(Outcome o, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        int wa = o.chatsDeleted + o.messagesDeleted;
        if (wa > 0) {
            sb.append(tamil ? "வாட்ஸ்அப்பில் " + o.chatsDeleted + " அரட்டைகளையும் " + o.messagesDeleted + " செய்திகளையும் நீக்கினேன். "
                    : "Deleted " + o.chatsDeleted + (o.chatsDeleted == 1 ? " chat" : " chats") + " and " + o.messagesDeleted
                    + (o.messagesDeleted == 1 ? " message" : " messages") + " on WhatsApp. ");
        }
        if (!o.failed.isEmpty()) {
            java.util.Set<String> names = new java.util.LinkedHashSet<>(o.failed);
            sb.append(tamil ? names.size() + " இடங்களில் நீக்க முடியவில்லை: " : "I couldn't delete in " + names.size() + (names.size() == 1 ? " chat: " : " chats: "));
            int shown = 0;
            for (String f : names) {
                if (shown++ == 3) break;
                sb.append(shown > 1 ? ", " : "").append(f);
            }
            sb.append(". ");
        }
        if (o.hidden > 0) {
            sb.append(tamil ? o.hidden + " SMS அல்லது மெயில்களை என் பட்டியலிலிருந்து நீக்கினேன், அவை அந்தந்த ஆப்பில் அப்படியே இருக்கும். "
                    : "I removed " + o.hidden + " SMS or mail " + (o.hidden == 1 ? "message" : "messages")
                    + " from my list; they stay in their own apps. ");
        }
        if (sb.length() == 0) sb.append(tamil ? "எதையும் நீக்க முடியவில்லை." : "I couldn't delete anything.");
        return sb.toString().trim();
    }
}
