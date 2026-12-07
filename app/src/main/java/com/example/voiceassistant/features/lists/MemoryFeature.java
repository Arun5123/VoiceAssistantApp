package com.example.voiceassistant.features.lists;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;

/**
 * Personal memory: "remember that my car is parked on level 2 slot 14", "where did I park",
 * "what is my locker number", "what do you remember", "forget my locker number".
 *
 * Overrides the built-ins because the built-in notes command also catches "remember that"; note
 * phrasings ("note down", "take a note", "read my notes") are never matched here.
 */
public class MemoryFeature implements Feature {
    private static final float RECALL_MIN = 0.5f;
    /** Stricter for "what is my X": only answer when X is clearly something we were told. */
    private static final float IF_KNOWN_MIN = 0.75f;
    /** Share of the fact's subject the question must name for "what is my X". */
    private static final float IF_KNOWN_SUBJECT = 0.6f;
    private static final int MAX_LISTED = 6;

    /**
     * Loads the facts and lists so matches() can recognise "what is my locker number" and
     * "I bought milk" without a Context. App-start hook.
     */
    public static void warmUp(Context context) {
        try {
            Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            MemoryStore.load(app);
            ListsStore.load(app);
        } catch (RuntimeException ignored) {
            // Not fatal: "what is my ..." just won't be recognised until the first memory command.
        }
    }

    @Override
    public String id() {
        return "memory";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        // BUG-29: this feature runs in the early pass, so it would claim "forget what I taught you" before the learned-phrase
        // store (normal pass) is asked. Those sentences are about taught phrases, not remembered facts.
        if (com.example.voiceassistant.features.understand.UnderstandFeature.isForgetTaught(command)) return false;
        MemoryParser.Parsed p = MemoryParser.parse(command);
        if (p == null) return false;
        if (p.kind != MemoryParser.Kind.RECALL_IF_KNOWN) return true;
        MemoryBook cached = MemoryStore.cached();
        return cached != null && cached.best(p.text, IF_KNOWN_MIN, IF_KNOWN_SUBJECT) >= 0;
    }

    @Override
    public void handle(Conversation c, String command) {
        MemoryParser.Parsed p = MemoryParser.parse(command);
        Context ctx = c.context();
        MemoryBook book = MemoryStore.load(ctx);
        if (p == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        switch (p.kind) {
            case STORE:
                store(c, ctx, book, p.text);
                break;
            case STORE_ASK:
                Say.ask(c, "Sure. " + MemoryParser.whereQuestion(p.text), reply -> {
                    if (MemoryParser.isEmptyAnswer(reply) || c.isNo(reply)) {
                        c.reply(c.t("சரி.", "Okay."));
                        return true;
                    }
                    if (MemoryParser.isNewCommand(reply)) return false; // "what's the weather": a new request, not the place
                    store(c, ctx, MemoryStore.load(ctx), MemoryParser.combineWhere(p.text, reply));
                    return true;
                });
                break;
            case RECALL_PARKING: {
                int i = book.best(p.text, RECALL_MIN);
                if (i < 0) {
                    c.reply(c.t("நீங்கள் எங்கே நிறுத்தினீர்கள் என்று என்னிடம் சொல்லவில்லை. அடுத்த முறை \"என் கார் லெவல் 2-ல் நிற்கிறது என்று நினைவில் வை\" என்று சொல்லுங்கள்.",
                            "You haven't told me where you parked. Next time say: remember that my car is parked on level 2."));
                } else {
                    Say.reply(c, answer(book.all().get(i)));
                }
                break;
            }
            case RECALL:
            case RECALL_IF_KNOWN: {
                int i = p.kind == MemoryParser.Kind.RECALL ? book.best(p.text, RECALL_MIN)
                        : book.best(p.text, IF_KNOWN_MIN, IF_KNOWN_SUBJECT);
                if (i < 0) {
                    Say.reply(c, "I don't remember anything about " + MemoryBook.secondPerson(p.text).toLowerCase()
                            + " yet. You can say: remember that, followed by the detail.");
                } else {
                    Say.reply(c, answer(book.all().get(i)));
                }
                break;
            }
            case LIST:
                list(c, book, p.text);
                break;
            case FORGET:
                forget(c, ctx, book, p.text);
                break;
            case FORGET_ALL:
            default:
                forgetAll(c, ctx, book);
                break;
        }
    }

    private void store(Conversation c, Context ctx, MemoryBook book, String fact) {
        String replaced = book.add(fact, System.currentTimeMillis());
        MemoryStore.save(ctx, book);
        String said = MemoryBook.secondPerson(MemoryBook.cleanFact(fact));
        Say.reply(c, "Got it. I'll remember: " + said + "."
                + (replaced != null && !replaced.equalsIgnoreCase(MemoryBook.cleanFact(fact)) ? " I've replaced the older note about that." : ""));
    }

    private static String answer(MemoryBook.Fact f) {
        return MemoryBook.secondPerson(f.text) + ".";
    }

    private void list(Conversation c, MemoryBook book, String topic) {
        List<MemoryBook.Fact> facts = book.about(topic);
        if (facts.isEmpty()) {
            if (topic.isEmpty()) {
                c.reply(c.t("நீங்கள் இன்னும் எதையும் நினைவில் வைக்கச் சொல்லவில்லை. \"நினைவில் வை\" என்று சொல்லி ஏதாவது சொல்லுங்கள்.",
                        "You haven't asked me to remember anything yet. Just say: remember that, followed by the detail."));
            } else {
                Say.reply(c, "I don't remember anything about " + MemoryBook.secondPerson(topic).toLowerCase() + ".");
            }
            return;
        }
        StringBuilder sb = new StringBuilder(facts.size() == 1 ? "I remember one thing. "
                : "I remember " + facts.size() + " things. ");
        for (int i = 0; i < Math.min(MAX_LISTED, facts.size()); i++) sb.append(MemoryBook.secondPerson(facts.get(i).text)).append(". ");
        if (facts.size() > MAX_LISTED) sb.append("And ").append(facts.size() - MAX_LISTED).append(" older ones.");
        Say.reply(c, sb.toString().trim());
    }

    private void forget(Conversation c, Context ctx, MemoryBook book, String what) {
        int i = book.best(what, RECALL_MIN);
        if (i < 0) {
            Say.reply(c, "I don't have anything saved about " + MemoryBook.secondPerson(what).toLowerCase() + ".");
            return;
        }
        String text = book.all().get(i).text;
        Say.ask(c, "Shall I forget that " + lowerFirst(MemoryBook.secondPerson(text)) + "?", reply -> {
            if (c.isYes(reply)) {
                MemoryBook fresh = MemoryStore.load(ctx);
                for (int j = fresh.all().size() - 1; j >= 0; j--) {
                    if (fresh.all().get(j).text.equals(text)) fresh.remove(j);
                }
                MemoryStore.save(ctx, fresh);
                c.reply(c.t("சரி, அதை மறந்துவிட்டேன்.", "Done. I've forgotten it."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, நினைவில் வைத்திருக்கிறேன்.", "Okay, I'll keep remembering it."));
                return true;
            }
            return false;
        });
    }

    private void forgetAll(Conversation c, Context ctx, MemoryBook book) {
        int n = book.all().size();
        if (n == 0) {
            c.reply(c.t("நான் எதையும் நினைவில் வைத்திருக்கவில்லை.", "I'm not remembering anything for you right now."));
            return;
        }
        c.ask(c.t("நான் நினைவில் வைத்துள்ள " + n + " விஷயங்களையும் மறக்கட்டுமா?",
                "Shall I forget all " + n + (n == 1 ? " thing" : " things") + " I remember for you?"), reply -> {
            if (c.isYes(reply)) {
                MemoryBook fresh = MemoryStore.load(ctx);
                fresh.clear();
                MemoryStore.save(ctx, fresh);
                c.reply(c.t("சரி, எல்லாவற்றையும் மறந்துவிட்டேன்.", "Done. I've forgotten everything."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, எதையும் அழிக்கவில்லை.", "Okay, nothing was deleted."));
                return true;
            }
            return false;
        });
    }

    private static String lowerFirst(String s) {
        return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
