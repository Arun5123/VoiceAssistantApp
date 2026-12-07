package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.ConversationState;
import com.example.voiceassistant.utils.ConversationState.Source;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Batch 12, decision 6: the spoken-yes contract. Every outside effect Jarvis's conversation code can take (SMS, WhatsApp, email,
 * a call, the call text-back auto-reply) happens only from a live claim whose last utterance was a fresh "yes", in English, Tamil
 * or Tanglish. Never from a replayed, queued, unlock-resumed, Did-you-mean-accepted or taught utterance, never after the
 * question expired, and a "stop" (or lock, call, a new request) after the yes disarms it. Share, add to cart and UPI live in
 * files this workstream does not own: OutsideEffectArchitectureTest lists them and NEEDS-conversation.md ports them.
 */
public class SpokenYesContractTest {
    private long now = 5_000_000L;
    private final List<String> sent = new ArrayList<>();
    private FakeConversation c;
    private final MessageFlow.Delivery realDelivery = MessageFlow.delivery;
    private final CallAnnouncer.TextSender realSender = CallAnnouncer.sender;
    private final NotificationFlow.Sender realNotify = NotificationFlow.sender;

    @Before
    public void setUp() {
        ConversationState.get().resetForTests(() -> now);
        c = new FakeConversation(null);
        MessageFlow.delivery = (conv, app, contact, text) -> sent.add(app + " " + contact.getName() + ": " + text);
        CallAnnouncer.sender = (ctx, number, text) -> sent.add("SMS " + number + ": " + text);
        NotificationFlow.sender = (ctx, item, text) -> sent.add("NOTIFY " + item.title + ": " + text);
    }

    @After
    public void tearDown() {
        MessageFlow.delivery = realDelivery;
        CallAnnouncer.sender = realSender;
        NotificationFlow.sender = realNotify;
        ConversationState.get().resetForTests(null);
    }

    /** One outside-effect path: brings the flow to its confirm question. */
    private interface Path { void toQuestion(); }

    private void message(MessagingApps.App app) {
        MessageFlow.start(c, new Contact("1", "Amma", "9876543210"), "I am coming at 6", app);
        assertTrue(c.user("english"));
        assertTrue(c.last(), c.last().contains("Shall I send it?"));
    }

    private EmailDraftFlowTest.FakeEnv env;

    private void email() {
        env = new EmailDraftFlowTest.FakeEnv();
        new EmailDraftFlow(c, env).begin(EmailComposer.parse("email ravi about the meeting saying i'll be late"));
        assertTrue(c.last(), c.last().contains("Shall I send it?"));
    }

    private void call() {
        Confirm.ask(c, "call", "Call Ravi?", true, p -> { if (p.use()) sent.add("CALL Ravi"); },
                new ConversationState.Line("சரி, அழைக்கவில்லை.", "Okay, I won't call."));
    }

    private void textBack() {
        CallAnnouncer.offerTextBackForTests(c, "Ravi", "9876543210");
        assertTrue(c.last(), c.last().contains("Shall I text Ravi"));
    }

    /** N4 (2026-12-02): the reply to a read-out notification (Telegram, Signal, WhatsApp read as notifications). */
    private void notifyReply() {
        com.example.voiceassistant.services.NotificationReaderService.Item item = com.example.voiceassistant.services.NotificationReaderService
                .testItem("k1", "org.telegram.messenger", "Telegram", "Ravi", "Are you coming?", now, null, null, false);
        NotificationFlow.confirmReplyForTests(c, item, "Yes, on my way.", () -> {});
        assertTrue(c.last(), c.last().contains("Shall I send it?"));
    }

    private Path[] paths() {
        return new Path[]{() -> message(MessagingApps.App.SMS), () -> message(MessagingApps.App.WHATSAPP), this::email, this::call, this::textBack,
                this::notifyReply};
    }

    private static final String[] NAMES = {"SMS", "WhatsApp", "email", "call", "auto-reply text-back", "notification reply"};

    private int effects() {
        return sent.size() + (env != null && env.opened != null ? 1 : 0);
    }

    private void reset() {
        sent.clear();
        env = null;
        ConversationState.get().resetForTests(() -> now);
        c = new FakeConversation(null);
    }

    @Test
    public void aLiveFreshYesActsOnceOnEveryPath() {
        for (String yes : new String[]{"yes", "சரி", "aama"}) {
            Path[] p = paths();
            for (int i = 0; i < p.length; i++) {
                reset();
                p[i].toQuestion();
                c.user(yes);
                assertEquals(NAMES[i] + " on \"" + yes + "\" " + sent + " " + c.said, 1, effects());
            }
        }
    }

    @Test
    public void noReplayedQueuedResumedDidYouMeanOrTaughtYesEverActs() {
        for (Source src : new Source[]{Source.REPLAYED, Source.QUEUED, Source.UNLOCK_RESUMED, Source.DID_YOU_MEAN, Source.TAUGHT}) {
            Path[] p = paths();
            for (int i = 0; i < p.length; i++) {
                reset();
                p[i].toQuestion();
                ConversationState.get().withSource(src, () -> c.user("yes"));
                assertEquals(NAMES[i] + " from " + src + ": " + sent, 0, effects());
            }
        }
    }

    @Test
    public void anExpiredQuestionNeverActs() {
        Path[] p = paths();
        for (int i = 0; i < p.length; i++) {
            reset();
            p[i].toQuestion();
            now += ConversationState.YES_NO_MS + 1_000;
            c.user("yes");
            assertEquals(NAMES[i] + " after expiry: " + sent, 0, effects());
            now += 60_000;
        }
    }

    @Test
    public void noAndStopNeverAct() {
        for (String no : new String[]{"no", "வேண்டாம்", "venam", "stop", "cancel"}) {
            Path[] p = paths();
            for (int i = 0; i < p.length; i++) {
                reset();
                p[i].toQuestion();
                c.user(no);
                assertEquals(NAMES[i] + " on " + no + ": " + sent, 0, effects());
            }
        }
    }

    @Test
    public void stopLockOrCallAfterTheYesDisarmsAPendingCall() {
        for (ConversationState.Reason why : new ConversationState.Reason[]{ConversationState.Reason.GLOBAL_EXIT,
                ConversationState.Reason.LOCK, ConversationState.Reason.CALL}) {
            reset();
            final ConversationState.Permit[] held = new ConversationState.Permit[1];
            // The real call is placed after "Calling Ravi" is spoken: the permit is spent later.
            Confirm.ask(c, "call", "Call Ravi?", true, p -> held[0] = p, new ConversationState.Line("x", "Okay, I won't call."));
            c.user("yes");
            ConversationState.get().clear(why);
            assertFalse(why.toString(), held[0].use());
        }
    }

    @Test
    public void readBackNamesThePersonTheAppTheWordsAndAmountsInWords() {
        MessageFlow.start(c, new Contact("1", "Amma", "9876543210"), "I sent 1500 rupees for rent", MessagingApps.App.WHATSAPP);
        c.user("english");
        String q = c.last();
        assertTrue(q, q.contains("Amma on WhatsApp"));
        assertTrue(q, q.contains("That is one thousand five hundred rupees."));
        assertTrue(q, q.endsWith("Shall I send it?"));
        assertTrue(sent.isEmpty());
    }

    @Test
    public void unportedFlagStillNeedsAFreshYes() {
        ConversationState.get().setPorted("message", false);
        message(MessagingApps.App.SMS);
        ConversationState.get().withSource(Source.UNLOCK_RESUMED, () -> c.user("yes"));
        assertTrue(sent.isEmpty());
        assertNull(ConversationState.get().permit("message"));
    }
}
