package com.example.voiceassistant.features.groupmsg;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.schedmsg.SchedMsgFeature;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Group messages by voice, on WhatsApp or Telegram. Jarvis finds the group (from the groups it has
 * seen in notifications and the names the user gave them), writes the words neatly, reads them
 * back and sends only after a yes. What the user can say:
 * <ul>
 *   <li>"Tell the family group I'll be late", "message the office group that the meeting is moved to 4"</li>
 *   <li>"Let the cricket group know I can't make it on Telegram", "send I'm on my way to the family group"</li>
 *   <li>"Family group means Kutty Family", "save Kutty Family as the family group", "forget the family group"</li>
 *   <li>"Which groups do you know?"</li>
 *   <li>While confirming: "yes", "no", "change it to ...", "make it more polite", "on Telegram instead"</li>
 * </ul>
 * Early pass, so "tell the family group ..." reaches it before the general message command.
 */
public class GroupMsgFeature implements Feature {
    private static final Feature SCHEDULED = new SchedMsgFeature();

    private static final Pattern CHANGE = Pattern.compile(
            "^(?:no,? )?(?:change it to|change the message to|say|instead say|write|it should say|replace it with) (.+?)(?: instead)?$");
    private static final Pattern POLITE = Pattern.compile("\\b(?:polite|politer|formal|respectful|nicer)\\b");
    private static final Pattern SWITCH_APP = Pattern.compile("\\b(?:on|in|via|use|through) (whatsapp business|whatsapp|telegram)(?: instead)?\\b");
    private static final Pattern CANCEL = Pattern.compile("^(?:cancel|stop|forget it|never ?mind|leave it|don'?t send(?: it)?)$");

    @Override
    public String id() {
        return "groupmsg";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        GroupCommand cmd = GroupCommand.parse(command);
        if (cmd == null) return false;
        // "Message the office group tomorrow at 9 that ..." is a scheduled message.
        return cmd.kind != GroupCommand.Kind.SEND || !SCHEDULED.matches(command);
    }

    @Override
    public void handle(Conversation c, String command) {
        GroupCommand cmd = GroupCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("எந்தக் குழுவுக்கு என்ன சொல்லணும்?", "Which group, and what should I tell them?"));
            return;
        }
        Context ctx = c.context();
        background(() -> {
            List<GroupMatcher.Group> known = GroupBook.known(ctx);
            Map<String, String> aliases = GroupBook.aliases(ctx);
            switch (cmd.kind) {
                case LIST:
                    main(() -> list(c, known));
                    break;
                case ALIAS: {
                    GroupMatcher.Result r = GroupMatcher.match(cmd.text, "", Collections.emptyMap(), known);
                    String title = r.found() ? r.best.title : titleCase(cmd.text);
                    GroupBook.saveAlias(ctx, cmd.group, title);
                    main(() -> c.reply(c.t("சரி. \"" + cmd.group + " குழு\" என்றால் " + title + ".",
                            "Got it. When you say the " + cmd.group + " group, I'll message " + title + ".")));
                    break;
                }
                case FORGET: {
                    boolean removed = GroupBook.forgetAlias(ctx, cmd.group);
                    main(() -> c.reply(removed
                            ? c.t(cmd.group + " குழுவின் பெயரை மறந்துவிட்டேன்.", "Okay, I've forgotten which group the " + cmd.group + " group was.")
                            : c.t(cmd.group + " குழுவுக்கு நான் பெயர் சேமிக்கவில்லை.", "I didn't have a saved name for the " + cmd.group + " group.")));
                    break;
                }
                case SEND:
                default: {
                    GroupMatcher.Result r = GroupMatcher.match(cmd.group, cmd.app, aliases, known);
                    main(() -> resolve(c, cmd, r));
                    break;
                }
            }
        });
    }

    // ------------------------------------------------------------------ finding the group

    private void resolve(Conversation c, GroupCommand cmd, GroupMatcher.Result r) {
        if (r.found()) {
            confirm(c, withApp(r.best, cmd.app), cmd.group, GroupText.compose(cmd.text, cmd.group + " " + r.best.title));
            return;
        }
        if (r.ambiguous()) {
            List<GroupMatcher.Group> choices = r.choices;
            c.ask(c.t(spokenChoices(choices, true) + " — எந்தக் குழு?", "Which one: " + spokenChoices(choices, false) + "?"), reply -> {
                GroupMatcher.Group picked = pick(reply, choices);
                if (picked == null) {
                    if (c.isNo(reply) || CANCEL.matcher(reply.trim()).matches()) {
                        c.reply(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't send it."));
                        return true;
                    }
                    return false;
                }
                confirm(c, withApp(picked, cmd.app), cmd.group, GroupText.compose(cmd.text, cmd.group + " " + picked.title));
                return true;
            });
            return;
        }
        String app = GroupSender.appName(cmd.app.isEmpty() ? GroupCommand.WHATSAPP : cmd.app);
        c.ask(c.t(cmd.group + " என்ற குழு இன்னும் எனக்குத் தெரியாது. " + app + " இல் அதன் சரியான பெயர் என்ன?",
                "I haven't seen a " + cmd.group + " group yet. What's its exact name in " + app + "?"), reply -> {
            String title = reply.trim().replaceAll("^(?:it'?s|it is|its|the name is|called|the) ", "").replaceAll(" group$", "");
            if (c.isNo(reply) || CANCEL.matcher(reply.trim()).matches()) {
                c.reply(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't send it."));
                return true;
            }
            if (title.isEmpty() || title.split(" ").length > 6) return false;
            String nice = titleCase(title);
            GroupBook.saveAlias(c.context(), cmd.group, nice);
            GroupMatcher.Group g = new GroupMatcher.Group(nice, cmd.app.isEmpty() ? GroupCommand.WHATSAPP : cmd.app, 0);
            confirm(c, g, cmd.group, GroupText.compose(cmd.text, cmd.group + " " + nice));
            return true;
        });
    }

    private static GroupMatcher.Group withApp(GroupMatcher.Group g, String app) {
        if (!g.app.isEmpty()) return g;
        return new GroupMatcher.Group(g.title, app.isEmpty() ? GroupCommand.WHATSAPP : app, g.lastSeen);
    }

    /** "the first one", "the second", "Kutty Family", "on telegram". */
    static GroupMatcher.Group pick(String reply, List<GroupMatcher.Group> choices) {
        String r = reply == null ? "" : reply.toLowerCase(Locale.ROOT).trim();
        String[] ordinals = {"first", "second", "third"};
        for (int i = 0; i < choices.size() && i < ordinals.length; i++) {
            if (r.matches(".*\\b(?:" + ordinals[i] + "|number " + (i + 1) + ")\\b.*")) return choices.get(i);
        }
        Matcher app = SWITCH_APP.matcher(r);
        if (app.find()) {
            String pkg = GroupCommand.appPackage(app.group(1));
            for (GroupMatcher.Group g : choices) if (g.app.equals(pkg)) return g;
        }
        GroupMatcher.Group best = null;
        double top = 0;
        for (GroupMatcher.Group g : choices) {
            double s = GroupMatcher.score(GroupMatcher.norm(r), GroupMatcher.norm(g.title));
            if (s > top + 0.01) {
                top = s;
                best = g;
            } else if (Math.abs(s - top) <= 0.01) {
                best = null; // still a tie
            }
        }
        return top > 0 ? best : null;
    }

    private static String spokenChoices(List<GroupMatcher.Group> choices, boolean tamil) {
        Set<String> titles = new LinkedHashSet<>();
        for (GroupMatcher.Group g : choices) titles.add(g.title);
        boolean sameTitle = titles.size() == 1;
        List<String> parts = new ArrayList<>();
        for (GroupMatcher.Group g : choices) parts.add(sameTitle ? g.title + (tamil ? " (" : " on ") + GroupSender.appName(g.app) + (tamil ? ")" : "") : g.title);
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + (tamil ? " அல்லது " : " or ") + parts.get(parts.size() - 1);
    }

    // ------------------------------------------------------------------ read back and send

    private void confirm(Conversation c, GroupMatcher.Group g, String spokenGroup, String text) {
        if (text.isEmpty()) {
            c.ask(c.t(g.title + " குழுவுக்கு என்ன சொல்லணும்?", "What should I tell " + g.title + "?"), reply -> {
                if (c.isNo(reply) || CANCEL.matcher(reply.trim()).matches()) {
                    c.reply(c.t("சரி.", "Okay."));
                    return true;
                }
                // BUG-B14-1 (P2): a feature's command said here is not the group message; ask which it is first.
                if (Confirm.commandOrDraft(c, reply, reply,
                        t -> confirm(c, g, spokenGroup, GroupText.compose(t, spokenGroup + " " + g.title)))) return true;
                confirm(c, g, spokenGroup, GroupText.compose(reply, spokenGroup + " " + g.title));
                return true;
            });
            return;
        }
        String app = GroupSender.appName(g.app);
        c.ask(c.t(app + " இல் " + g.title + " குழுவுக்கு: \"" + text + "\" அனுப்பட்டுமா?",
                "To " + g.title + " on " + app + ": \"" + text + "\" Shall I send it?"), reply -> {
            String r = reply.toLowerCase(Locale.ROOT).trim();
            Matcher change = CHANGE.matcher(r);
            if (change.matches() && !POLITE.matcher(r).find() && !SWITCH_APP.matcher(r).find()
                    && !change.group(1).matches("(?:it|that|this)")) {
                confirm(c, g, spokenGroup, GroupText.compose(change.group(1), spokenGroup + " " + g.title));
                return true;
            }
            if (POLITE.matcher(r).find()) {
                confirm(c, g, spokenGroup, GroupText.polite(text));
                return true;
            }
            Matcher sw = SWITCH_APP.matcher(r);
            if (sw.find()) {
                confirm(c, new GroupMatcher.Group(g.title, GroupCommand.appPackage(sw.group(1)), g.lastSeen), spokenGroup, text);
                return true;
            }
            if (c.isYes(reply)) {
                GroupSender.send(c, g, text);
                return true;
            }
            if (c.isNo(reply) || CANCEL.matcher(r).matches()) {
                c.reply(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't send it."));
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ list

    private static void list(Conversation c, List<GroupMatcher.Group> known) {
        Set<String> titles = new LinkedHashSet<>();
        List<GroupMatcher.Group> sorted = new ArrayList<>(known);
        sorted.sort((a, b) -> Long.compare(b.lastSeen, a.lastSeen));
        for (GroupMatcher.Group g : sorted) {
            if (titles.size() >= 8) break;
            titles.add(g.title);
        }
        if (titles.isEmpty()) {
            c.reply(c.t("இன்னும் எந்தக் குழுவின் செய்தியும் வரவில்லை. ஒரு குழுவில் செய்தி வந்ததும் அதை அறிவேன்.",
                    "I haven't seen any group messages yet. Once a group's message shows up in your notifications, I'll know it."));
            return;
        }
        String joined = String.join(", ", titles);
        c.reply(c.t("எனக்குத் தெரிந்த குழுக்கள்: " + joined + ".", "The groups I know: " + joined + "."));
    }

    // ------------------------------------------------------------------ helpers

    static String titleCase(String s) {
        StringBuilder out = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return out.toString();
    }

    private static void background(Runnable r) {
        new Thread(r, "group-msg").start();
    }

    private static void main(Runnable r) {
        MainThread.get().post(r);
    }
}
