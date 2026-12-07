package com.example.voiceassistant.features.shortcuts;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.Locale;

/**
 * Voice shortcuts the user teaches:
 * <ul>
 *   <li>"When I say good night, turn on DND, set an alarm for 6 and tell me tomorrow's first meeting"
 *       (read back, saved after yes); "create a shortcut called movie time" (Jarvis asks for the steps)</li>
 *   <li>"Good night": runs each step in order through the normal commands, each with its own
 *       confirmations; "stop the shortcut" drops the rest</li>
 *   <li>"What shortcuts do I have?", "what does good night do?", "delete the good night shortcut",
 *       "delete all my shortcuts", "change good night"</li>
 * </ul>
 * A phrase Jarvis already answers (like "good night") becomes a shortcut only after the user agrees.
 */
public class ShortcutsFeature implements Feature {
    @Override
    public String id() {
        return "shortcuts";
    }

    @Override
    public boolean matches(String command) {
        if (Shortcuts.isTrigger(command)) return true;
        ShortcutParser.Command p = ShortcutParser.parse(command, null);
        if (p == null) return false;
        switch (p.kind) {
            case STOP:
                return ShortcutRunner.isRunning();
            case CHANGE:
            case SHOW:
                return Shortcuts.get(p.trigger) != null || command.contains("shortcut");
            case DEFINE:
                return !p.steps.isEmpty() || command.contains("shortcut") || command.matches("^(?:jarvis )?when(?:ever)? i say .*");
            default:
                return true;
        }
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // a saved phrase wins over what Jarvis would otherwise do (the user agreed when saving it)
    }

    @Override
    public void handle(Conversation c, String command) {
        Shortcuts.load(c.context());
        Shortcuts.Shortcut saved = Shortcuts.get(command);
        if (saved != null) {
            ShortcutRunner.start(c, saved);
            return;
        }
        ShortcutParser.Command p = parse(c, command);
        if (p == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (p.kind) {
            case STOP:
                ShortcutRunner.stop();
                c.reply(c.t("சரி, மீதியை நிறுத்தினேன்.", "Okay, I've stopped the rest of the shortcut."));
                return;
            case LIST:
                list(c);
                return;
            case SHOW:
                show(c, p.trigger);
                return;
            case DELETE:
                delete(c, p.trigger);
                return;
            case DELETE_ALL:
                deleteAll(c);
                return;
            case CHANGE:
                change(c, p.trigger);
                return;
            default:
                define(c, p.trigger, p.steps);
        }
    }

    /** The definition from the spoken words when they still have commas ("good night, turn on DND, ..."). */
    private static ShortcutParser.Command parse(Conversation c, String command) {
        String o = c.original();
        if (o != null && o.contains(",") && !o.matches(".*[\\u0B80-\\u0BFF].*")) {
            String withCommas = o.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("[^a-z0-9',:\\s]", " ")
                    .replaceAll("\\s+", " ").trim();
            ShortcutParser.Command p = ShortcutParser.parse(withCommas, o);
            if (p != null && p.kind == ShortcutParser.Kind.DEFINE) return p;
        }
        return ShortcutParser.parse(command, o);
    }

    private void define(Conversation c, String trigger, List<String> steps) {
        if (steps.isEmpty()) {
            askSteps(c, trigger);
            return;
        }
        confirm(c, trigger, steps);
    }

    private void askSteps(Conversation c, String trigger) {
        c.ask(c.t("'" + trigger + "' என்றால் நான் என்ன செய்ய வேண்டும்? உதாரணம்: 'DND ஆன் செய், 6 மணிக்கு அலாரம் வை'.",
                "What should I do when you say '" + trigger + "'? For example: turn on Do Not Disturb and set an alarm for 6."), reply -> {
            if (c.isNo(reply) && reply.split("\\s+").length <= 2) {
                c.reply(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, never mind."));
                return true;
            }
            List<String> steps = ShortcutParser.splitSteps(reply);
            if (steps.isEmpty()) return false;
            confirm(c, trigger, steps);
            return true;
        });
    }

    /** Reads the steps back and saves after yes, warning when the phrase already means something. */
    private void confirm(Conversation c, String trigger, List<String> steps) {
        for (String s : steps) {
            if (ShortcutParser.normalize(s).equals(trigger) || Shortcuts.isTrigger(s)) {
                c.reply(c.t("ஒரு ஷார்ட்கட்டுக்குள் இன்னொரு ஷார்ட்கட் வைக்க முடியாது. படிகளைத் தனியாகச் சொல்லுங்கள்.",
                        "A shortcut can't run another shortcut. Tell me the steps themselves instead."));
                return;
            }
        }
        boolean replaces = Shortcuts.get(trigger) != null;
        boolean shadows = ShortcutParser.looksBuiltIn(trigger) || otherFeatureHandles(trigger);
        String back = ShortcutParser.readBack(steps);
        String note = shadows
                ? c.t(" கவனிக்க: '" + trigger + "' என்பதற்கு நான் ஏற்கனவே பதில் சொல்கிறேன்; இனி இந்த ஷார்ட்கட் தான் ஓடும்.",
                " Just so you know, I already respond to '" + trigger + "'; from now on it will run this shortcut instead.")
                : "";
        String replace = replaces ? c.t(" இது பழைய '" + trigger + "' ஷார்ட்கட்டை மாற்றும்.", " This replaces your current '" + trigger + "' shortcut.") : "";
        c.ask(c.t("நீங்கள் '" + trigger + "' என்றால்: " + back + "." + note + replace + " சேமிக்கட்டுமா?",
                "When you say '" + trigger + "', I'll " + back + "." + note + replace + " Shall I save it?"), reply -> {
            if (c.isYes(reply)) {
                Shortcuts.put(c.context(), new Shortcuts.Shortcut(trigger, steps, shadows));
                c.reply(c.t("சேமித்தேன். '" + trigger + "' என்று சொன்னால் போதும்.", "Saved. Just say '" + trigger + "' whenever you like."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, சேமிக்கவில்லை.", "Okay, I haven't saved it."));
                return true;
            }
            return false;
        });
    }

    /** Whether a feature (other than shortcuts) already answers this phrase. */
    static boolean otherFeatureHandles(String phrase) {
        for (Feature f : FeatureRegistry.all()) {
            if (f instanceof ShortcutsFeature) continue;
            try {
                if (f.matches(phrase)) return true;
            } catch (RuntimeException ignored) {
                // a broken matcher doesn't count
            }
        }
        return false;
    }

    private void list(Conversation c) {
        List<Shortcuts.Shortcut> all = Shortcuts.all(c.context());
        if (all.isEmpty()) {
            c.reply(c.t("இன்னும் ஷார்ட்கட் எதுவும் இல்லை. உதாரணம்: 'நான் குட் நைட் என்றால் DND ஆன் செய், 6 மணிக்கு அலாரம் வை'.",
                    "You haven't made any shortcuts yet. Try: when I say good night, turn on Do Not Disturb and set an alarm for 6."));
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < all.size(); i++) {
            Shortcuts.Shortcut s = all.get(i);
            if (i > 0) sb.append(i == all.size() - 1 ? c.t(", மற்றும் ", " and ") : ", ");
            int n = s.steps.size();
            sb.append("'").append(s.trigger).append("' (").append(n).append(c.t(" படிகள்", n == 1 ? " step" : " steps")).append(")");
        }
        int n = all.size();
        c.reply(c.t("உங்களிடம் " + n + " ஷார்ட்கட்கள்: " + sb + ".", "You have " + n + " shortcut" + (n == 1 ? "" : "s") + ": " + sb + "."));
    }

    private void show(Conversation c, String trigger) {
        Shortcuts.Shortcut s = Shortcuts.get(trigger);
        if (s == null) {
            notFound(c, trigger);
            return;
        }
        c.reply(c.t("'" + s.trigger + "' என்றால்: " + ShortcutParser.readBack(s.steps) + ".",
                "When you say '" + s.trigger + "', I " + ShortcutParser.readBack(s.steps) + "."));
    }

    private void delete(Conversation c, String trigger) {
        Shortcuts.Shortcut s = Shortcuts.get(trigger);
        if (s == null) {
            notFound(c, trigger);
            return;
        }
        c.ask(c.t("'" + s.trigger + "' ஷார்ட்கட்டை நீக்கட்டுமா?", "Delete your '" + s.trigger + "' shortcut?"), reply -> {
            if (c.isYes(reply)) {
                Shortcuts.remove(c.context(), s.trigger);
                c.reply(c.t("நீக்கினேன்.", "Done, it's deleted."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                return true;
            }
            return false;
        });
    }

    private void deleteAll(Conversation c) {
        int n = Shortcuts.all(c.context()).size();
        if (n == 0) {
            c.reply(c.t("நீக்க ஷார்ட்கட் எதுவும் இல்லை.", "You don't have any shortcuts to delete."));
            return;
        }
        c.ask(c.t("உங்கள் " + n + " ஷார்ட்கட்களையும் நீக்கட்டுமா?", "Delete all " + n + " of your shortcuts?"), reply -> {
            if (c.isYes(reply)) {
                Shortcuts.clear(c.context());
                c.reply(c.t("எல்லாவற்றையும் நீக்கினேன்.", "All your shortcuts are deleted."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, எதையும் நீக்கவில்லை.", "Okay, I haven't deleted anything."));
                return true;
            }
            return false;
        });
    }

    private void change(Conversation c, String trigger) {
        Shortcuts.Shortcut s = Shortcuts.get(trigger);
        if (s == null) {
            notFound(c, trigger);
            return;
        }
        c.ask(c.t("இப்போது '" + s.trigger + "': " + ShortcutParser.readBack(s.steps) + ". புதிதாக என்ன செய்ய வேண்டும்?",
                "Right now '" + s.trigger + "' will " + ShortcutParser.readBack(s.steps) + ". What should it do instead?"), reply -> {
            if (c.isNo(reply) && reply.split("\\s+").length <= 2) {
                c.reply(c.t("சரி, மாற்றவில்லை.", "Okay, I've left it as it is."));
                return true;
            }
            List<String> steps = ShortcutParser.splitSteps(reply);
            if (steps.isEmpty()) return false;
            confirm(c, s.trigger, steps);
            return true;
        });
    }

    private static void notFound(Conversation c, String trigger) {
        c.reply(c.t("'" + trigger + "' என்ற ஷார்ட்கட் இல்லை. 'என் ஷார்ட்கட்கள் என்ன' என்று கேட்கலாம்.",
                "You don't have a shortcut called '" + trigger + "'. Ask 'what shortcuts do I have' to hear them."));
    }
}
