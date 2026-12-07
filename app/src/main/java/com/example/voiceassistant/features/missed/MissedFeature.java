package com.example.voiceassistant.features.missed;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.focusfilter.AwayWindow;
import com.example.voiceassistant.utils.Conversation;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * "What did I miss?", "catch me up", "anything I missed", "fill me in", "what happened while I was
 * driving / in the meeting / asleep": one short summary of
 * missed calls today (not the ones already returned), unread notifications by app, reminders still
 * due today and bills from SMS due in the next few days. Then the most useful next step: "Shall I
 * call Ravi back?" (calls only after yes) or "Shall I read the WhatsApp messages?".
 *
 * <p>When Jarvis knows the user was away (focus / driving / meeting / Do Not Disturb, or the screen
 * off for over half an hour) the answer covers just that stretch, ranked by {@link CatchUp}: urgent
 * first, missed calls (contacts first), who messaged with their latest line, emails from real people,
 * bank debits and OTPs, calendar alerts, then how many promotions and group chats were skipped.
 */
public class MissedFeature implements Feature {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    /** What the user was doing: "driving", "in the meeting", "asleep", "having a nap". */
    private static final String AWAY = "(?:away|gone|out|busy|sleeping|asleep|napping|driving|working|focusing"
            + "|in (?:a |the |my )?(?:meeting|class|call|focus mode)|on (?:a |the )?(?:call|drive|road)"
            + "|(?:having|taking) (?:a )?(?:nap|shower|bath)|at (?:the )?(?:gym|temple|movies|hospital))";

    /** Whole-utterance phrases, so "what did I miss in the match" stays a web question. */
    private static final Pattern ASK = Pattern.compile(
            "^(?:(?:hey |ok |okay |so |jarvis |hi )*)(?:"
                    + "what (?:all )?(?:did|have) i (?:miss|missed)|what (?:have )?i(?:'?ve| have)? missed|what i missed"
                    + "|did i miss (?:anything|something|much)(?: important)?|(?:is there )?anything (?:that )?i missed"
                    + "|anything i should know(?: about)?|have i missed (?:anything|something)"
                    + "|catch me up|fill me in|bring me up to speed|give me a catch ?up|catch ?up"
                    // BUG-22: "did anyone call me while I was away" is this summary (plain "did anyone call me" stays with the call log).
                    + "|did (?:anyone|anybody|someone|somebody) (?:call|ring|phone|try to call)(?: me)? (?:while|when) i (?:was|were) " + AWAY
                    + "|what happened while i was " + AWAY
                    + "|what (?:did i miss|happened|came in) (?:while|when) i (?:was|were) " + AWAY
                    + ")(?: on everything)?(?: so far)?(?: today)?(?: (?:while|when) i was " + AWAY + ")?"
                    + "(?: jarvis)?(?: please)?$");

    private final MissedFlow.Actions actions;

    public MissedFeature() {
        this(new PhoneActions());
    }

    MissedFeature(MissedFlow.Actions actions) {
        this.actions = actions;
    }

    @Override
    public String id() {
        return "missed";
    }

    @Override
    public boolean matches(String command) {
        return command != null && ASK.matcher(command.trim()).find();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "what did I miss" would otherwise be a web search
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        String name = Jarvis.ownerName(ctx);
        c.progress(c.t("ஒரு நிமிடம், பார்க்கிறேன்...", "Let me check..."), null);
        EXECUTOR.execute(() -> {
            Report r;
            try {
                r = MissedSources.gather(ctx, name, AwayWindow.hintOf(command));
            } catch (RuntimeException e) {
                MainThread.get().post(() -> c.reply(c.t("மன்னிக்கவும், இப்போது பார்க்க முடியவில்லை.",
                        "Sorry, I couldn't check that just now.")));
                return;
            }
            MainThread.get().post(() -> MissedFlow.start(c, r, actions));
        });
    }
}
