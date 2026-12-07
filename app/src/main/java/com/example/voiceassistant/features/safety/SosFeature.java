package com.example.voiceassistant.features.safety;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/**
 * Emergency SOS. The user can say:
 * <ul>
 *   <li>"emergency", "send sos", "sos", "I need help urgently", "call for help": after a 10-second
 *       countdown ("cancel" stops it, "send now" skips it) texts the emergency contacts the SOS
 *       template, a map link and the battery level, then offers to call the first contact.</li>
 *   <li>"I'm safe", "false alarm", "cancel the SOS" (within an hour of an SOS): offers to text the
 *       same contacts that the owner is safe.</li>
 * </ul>
 * Location, best first: a fresh fix, Android's last-known fix, then Jarvis's own saved fix
 * ("last known location at 10:42 AM"). If Location is off and Jarvis's accessibility service is on,
 * the SOS turns Location on from quick settings (the owner asked for this, for SOS only). The first
 * text never waits for that; if a better fix arrives within three minutes, one "Updated location"
 * text follows. Every text is confirmed by the radio and retried on the other SIM, so Jarvis never
 * says "sent" when there was no signal.
 */
public class SosFeature implements Feature {
    static final long COUNTDOWN_MS = 10_000;
    /** How long a fresh fix may take before the last-known/saved location is used. */
    private static final long LOCATION_TIMEOUT_MS = 15_000;
    /** After the first text, how long a better fix may still trigger one "Updated location" text. */
    static final long FOLLOW_UP_MS = 3 * 60_000L;
    /** How long to wait for the radio to confirm the texts left. */
    private static final long SMS_CONFIRM_MS = 15_000;
    /** "I'm safe" is understood for this long after an SOS went out. */
    private static final long ALL_CLEAR_WINDOW_MS = 60 * 60_000L;
    private static final int NOTIFY_ID = 7311;

    /** The latest SOS (main thread only), so "cancel" or "I'm safe" said later can still reach it. */
    private static Session active;

    private static boolean counting() {
        return active != null && active.state == Session.State.WAITING;
    }

    private static boolean sending() {
        return active != null && active.state == Session.State.SENDING;
    }

    private static boolean recentlySent() {
        return active != null && active.sentAt > 0 && !active.allClearSent
                && System.currentTimeMillis() - active.sentAt < ALL_CLEAR_WINDOW_MS;
    }

    @Override
    public String id() {
        return "safety_sos";
    }

    @Override
    public boolean matches(String command) {
        // While counting down, "cancel" / "send now" said after the wake word (the follow-up
        // window may have closed) must reach the countdown, not the stop built-in.
        return SafetyText.isSosCommand(command)
                || ((counting() || sending()) && SafetyText.isCountdownControl(command))
                || (recentlySent() && SafetyText.isAllClearCommand(command));
    }

    // "call for help" would otherwise go to the call built-in, "send sos" to messaging.
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        if (counting()) {
            // Never start a second countdown (that would text everyone twice).
            active.onReply(command);
            return;
        }
        if (sending()) {
            if (SafetyText.isCountdownControl(command)
                    && SafetyText.classifyCountdownReply(command) == SafetyText.CountdownReply.CANCEL) {
                c.reply(c.t("அது ஏற்கனவே அனுப்பப்படுகிறது, இப்போது நிறுத்த முடியாது. அனுப்பிய பிறகு 'நான் பாதுகாப்பாக இருக்கிறேன்' என்று சொன்னால், அவர்களுக்குத் தெரியப்படுத்துகிறேன்.",
                        "It's already going out, so I can't stop it now. Once it's sent, say \"I'm safe\" and I'll let them know."));
            } else {
                c.reply(c.t("அவசர செய்தியை இப்போதே அனுப்பிக்கொண்டிருக்கிறேன்.", "I'm sending the emergency message right now."));
            }
            return;
        }
        if (recentlySent() && SafetyText.isAllClearCommand(command)) {
            active.offerAllClear(c, SafetyText.isFalseAlarm(command));
            return;
        }
        Context ctx = c.context();
        List<SafetyStore.EmergencyContact> contacts = SafetyStore.contacts(ctx);
        if (contacts.isEmpty()) {
            c.ask(c.t("அவசர தொடர்புகள் இன்னும் சேர்க்கப்படவில்லை. Jarvis அமைப்புகளில் 'Emergency SOS' திறந்து மூன்று பேர் வரை சேர்க்கலாம். "
                            + "இப்போது 112 அவசர எண்ணை டயலரில் திறக்கட்டுமா?",
                    "You haven't added any emergency contacts yet. In Jarvis settings, tap Emergency SOS to add up to three people. "
                            + "Shall I open the dialer with the emergency number 112 now?"), reply -> {
                if (c.isYes(reply)) {
                    c.launchAndEnd(SafetyDevice.dial(ctx, "112"),
                            c.t("112 டயலரில் தயார். அழைக்க பச்சை பொத்தானை அழுத்துங்கள்.",
                                    "112 is ready in the dialer. Press the green button to call."));
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி. தயவுசெய்து பாதுகாப்பாக இருங்கள்.", "Okay. Please stay safe."));
                    return true;
                }
                return false;
            });
            return;
        }
        if (active != null) active.stopLocation();
        active = new Session(c, contacts);
        active.begin();
    }

    /** One SOS; every path ends in exactly one spoken reply. */
    private static final class Session {
        private enum State { WAITING, SENDING, DONE }

        private final Conversation c;
        private final Context ctx;
        private final List<SafetyStore.EmergencyContact> contacts;
        private final Handler main = new Handler(Looper.getMainLooper());
        private final Locator locator;
        private final LocationWatch watch;
        private final Runnable timeUp = () -> send(3_000);
        private final Runnable followUpDeadline = this::followUpDeadline;
        private State state = State.WAITING;
        private long deadline;
        private QuickSettingsLocation.Result qsResult;
        private boolean triedQs;

        // After the first text went out.
        private long sentAt;
        private LocationFix sentFix;
        private final List<SafetyStore.EmergencyContact> sentTo = new ArrayList<>();
        private boolean followUpWanted;
        private boolean followUpSent;
        private Runnable pendingFollowUp;
        private boolean allClearSent;

        Session(Conversation c, List<SafetyStore.EmergencyContact> contacts) {
            this.c = c;
            this.ctx = c.context().getApplicationContext();
            this.contacts = contacts;
            this.locator = new Locator(ctx);
            this.watch = new LocationWatch(ctx, this::onLiveFix);
        }

        private static String names(List<SafetyStore.EmergencyContact> list, boolean tamil) {
            List<String> n = new ArrayList<>();
            for (SafetyStore.EmergencyContact e : list) n.add(e.name);
            return SafetyText.joinNames(n, tamil);
        }

        private String names(List<SafetyStore.EmergencyContact> list) {
            return names(list, c.tamil());
        }

        void begin() {
            locator.start(LOCATION_TIMEOUT_MS);
            watch.start(COUNTDOWN_MS + LOCATION_TIMEOUT_MS + SMS_CONFIRM_MS + FOLLOW_UP_MS);
            triedQs = QuickSettingsLocation.canTry(ctx);
            deadline = System.currentTimeMillis() + COUNTDOWN_MS;
            main.postDelayed(timeUp, COUNTDOWN_MS);
            String who = names(contacts);
            c.ask(c.t(who + " அவர்களுக்கு 10 வினாடிகளில் அவசர செய்தி அனுப்புகிறேன்."
                            + (triedQs ? " நீங்கள் இருக்கும் இடத்தைப் பகிர Location-ஐ இயக்குகிறேன்." : "")
                            + " நிறுத்த 'கேன்சல்' என்று சொல்லுங்கள்.",
                    "Sending an emergency message to " + who + " in 10 seconds."
                            + (triedQs ? " Turning on Location to share where you are." : "")
                            + " Say cancel to stop."), this::onReply);
            // Straight away, so a fix has the whole countdown to arrive. The watch is already
            // listening and picks up fixes as soon as Location comes on.
            if (triedQs) QuickSettingsLocation.turnOn(ctx, r -> qsResult = r);
        }

        boolean onReply(String reply) {
            if (state != State.WAITING) return false;
            switch (SafetyText.classifyCountdownReply(reply)) {
                case CANCEL:
                    state = State.DONE;
                    main.removeCallbacks(timeUp);
                    stopLocation();
                    String also = qsResult == QuickSettingsLocation.Result.TURNED_ON
                            ? c.t(" Location இயக்கத்திலேயே உள்ளது; வேண்டுமானால் quick settings-ல் அணைக்கலாம்.",
                            " I'd turned Location on for it; you can switch it off from quick settings if you like.")
                            : "";
                    c.reply(c.t("சரி, அவசர செய்தியை ரத்து செய்தேன். யாருக்கும் எதுவும் அனுப்பவில்லை." + also,
                            "Okay, I've cancelled it. Nothing was sent." + also));
                    return true;
                case SEND_NOW:
                    main.removeCallbacks(timeUp);
                    send(4_000);
                    return true;
                default:
                    // Unclear speech during an emergency must not cancel it: keep counting down.
                    long left = Math.max(1, (deadline - System.currentTimeMillis() + 999) / 1000);
                    c.ask(c.t(left + " வினாடிகளில் அனுப்புகிறேன். நிறுத்த 'கேன்சல்', உடனே அனுப்ப 'அனுப்பு' என்று சொல்லுங்கள்.",
                            "Sending in " + left + " seconds. Say cancel to stop, or send now."), this::onReply);
                    return true;
            }
        }

        private void send(long maxLocationWaitMs) {
            if (state != State.WAITING) return;
            state = State.SENDING;
            locator.whenDone(maxLocationWaitMs, watch.fixes(), choice -> {
                long now = System.currentTimeMillis();
                String text = SafetyText.buildSosMessage(SafetyStore.template(ctx), choice.fix,
                        SafetyDevice.batteryPercent(ctx), TimeZone.getDefault(), now);
                if (!SafetyDevice.canSendSms(ctx)) {
                    openSmsApp(text, true);
                    return;
                }
                SmsDelivery.send(ctx, contacts, text, SMS_CONFIRM_MS, outcome -> report(text, outcome, choice));
            });
        }

        void stopLocation() {
            main.removeCallbacks(followUpDeadline);
            if (pendingFollowUp != null) main.removeCallbacks(pendingFollowUp);
            pendingFollowUp = null;
            locator.cancel();
            watch.stop();
        }

        private void openSmsApp(String text, boolean noPermission) {
            state = State.DONE;
            stopLocation();
            List<String> numbers = new ArrayList<>();
            for (SafetyStore.EmergencyContact e : contacts) numbers.add(e.number);
            if (!SafetyDevice.openSmsApp(ctx, numbers, text)) {
                offer112(c.t("மன்னிக்கவும், அவசர செய்தியை அனுப்ப முடியவில்லை.", "Sorry, I couldn't send the emergency message."));
                return;
            }
            String why = noPermission
                    ? c.t(" அடுத்த முறை நானே அனுப்ப, Jarvis அமைப்புகளில் SMS அனுமதியை வழங்குங்கள்.",
                    " To let me send it myself next time, allow the SMS permission in Jarvis settings.")
                    : "";
            c.launchAndEnd(true, c.t("அவசர செய்தியை Messages-ல் தயார் செய்தேன். அனுப்பு பொத்தானை அழுத்துங்கள்." + why,
                    "The emergency text is ready in Messages. Please press send." + why));
        }

        /** Nothing could be sent: offer the emergency number, which works on any network. */
        private void offer112(String lead) {
            c.ask(c.t(lead + " 112 ஐ டயலரில் திறக்கட்டுமா? அவசர அழைப்புகள் எந்த நெட்வொர்க்கிலும் செல்லும்.",
                    lead + " Shall I open the dialer with 112? Emergency calls go through on any network."), reply -> {
                if (c.isYes(reply)) {
                    c.launchAndEnd(SafetyDevice.dial(ctx, "112"),
                            c.t("112 டயலரில் தயார். பச்சை பொத்தானை அழுத்துங்கள்.", "112 is ready. Press the green button to call."));
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி. சிக்னல் கிடைக்கும் இடத்துக்குச் சென்று மீண்டும் 'SOS' என்று சொல்லுங்கள்.",
                            "Okay. If you can, move to where there's signal and say SOS again."));
                    return true;
                }
                return false;
            });
        }

        private void report(String text, SmsDelivery.Outcome outcome, LocationPlan.Choice choice) {
            if (outcome.sent.isEmpty()) {
                if (outcome.noSignalOnly()) {
                    state = State.DONE;
                    stopLocation();
                    offer112(c.t("அவசர செய்தி போகவில்லை: மொபைல் சிக்னல் இல்லை.",
                            "The emergency message didn't go out: there's no mobile signal."));
                } else {
                    openSmsApp(text, false);
                }
                return;
            }
            state = State.DONE;
            long now = System.currentTimeMillis();
            sentAt = now;
            sentFix = choice.fix;
            sentTo.addAll(outcome.sent);
            followUpWanted = LocationPlan.needsFollowUp(sentFix, now) && watch.running();
            if (followUpWanted) main.postDelayed(followUpDeadline, FOLLOW_UP_MS);
            else stopLocation();
            // A fix may already have arrived while the texts were going out.
            if (followUpWanted) for (LocationFix f : new ArrayList<>(watch.fixes())) onLiveFix(f);

            String to = names(sentTo, false);
            String toTa = names(sentTo, true);
            StringBuilder en = new StringBuilder();
            StringBuilder ta = new StringBuilder();
            if (choice.fix == null) {
                en.append("I've sent the emergency message to ").append(to)
                        .append(", but I couldn't get your location, so it says the location isn't available.");
                ta.append(toTa).append(" அவர்களுக்கு அவசர செய்தி அனுப்பினேன், ஆனால் உங்கள் இருப்பிடம் கிடைக்கவில்லை.");
            } else if (choice.stale(now)) {
                String when = SafetyText.when(choice.fix.timeMs, TimeZone.getDefault(), now);
                en.append("I've sent the emergency message to ").append(to)
                        .append(" with your last known location, from ").append(when).append('.');
                ta.append(toTa).append(" அவர்களுக்கு அவசர செய்தியுடன் உங்கள் கடைசியாகத் தெரிந்த இருப்பிடத்தை (").append(when)
                        .append(") அனுப்பினேன்.");
            } else {
                en.append("I've sent the emergency message with your location to ").append(to).append('.');
                ta.append(toTa).append(" அவர்களுக்கு உங்கள் இருப்பிடத்துடன் அவசர செய்தி அனுப்பினேன்.");
            }
            if (choice.stale(now)) appendWhyNoLocation(en, ta);
            if (followUpWanted) {
                en.append(" I'll send them an updated location as soon as I get a better fix.");
                ta.append(" சரியான இருப்பிடம் கிடைத்ததும் அவர்களுக்குப் புதுப்பித்து அனுப்புகிறேன்.");
            }
            List<SafetyStore.EmergencyContact> missed = outcome.notSent();
            if (!missed.isEmpty()) {
                en.append(" I couldn't reach ").append(names(missed, false))
                        .append(outcome.noSignal.isEmpty() ? "." : ": the signal is weak.");
                ta.append(' ').append(names(missed, true)).append(" அவர்களுக்கு அனுப்ப முடியவில்லை.");
            }
            SafetyStore.EmergencyContact first = sentTo.get(0);
            en.append(" Shall I call ").append(first.name).append(" now?");
            ta.append(' ').append(first.name).append(" அவர்களை இப்போது அழைக்கட்டுமா?");
            c.ask(c.t(ta.toString(), en.toString()), reply -> {
                if (c.isYes(reply)) {
                    c.launchAndEnd(SafetyDevice.call(ctx, first.number),
                            c.t(first.name + " அவர்களை அழைக்கிறேன்.", "Calling " + first.name + "."));
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி. பாதுகாப்பாக இருங்கள், நான் இங்கேயே இருக்கிறேன்.",
                            "Okay. Stay safe, I'm right here if you need me."));
                    return true;
                }
                return false;
            });
        }

        /** One short reason the location was old or missing, with the fix for next time. */
        private void appendWhyNoLocation(StringBuilder en, StringBuilder ta) {
            if (!Locator.hasPermission(ctx)) {
                en.append(" Jarvis doesn't have location permission; allow it in Settings so I can share where you are.");
                ta.append(" Jarvis-க்கு இருப்பிட அனுமதி இல்லை; Settings-ல் அனுமதி வழங்குங்கள்.");
            } else if (!Locator.locationOn(ctx)) {
                if (!triedQs) {
                    en.append(" Location is off, and I can switch it on myself in an emergency if you turn on Jarvis's accessibility service.");
                    ta.append(" Location அணைக்கப்பட்டுள்ளது; Jarvis accessibility சேவையை இயக்கினால் அவசரத்தில் நானே இயக்குவேன்.");
                } else {
                    en.append(" Location is off and I couldn't switch it on.");
                    ta.append(" Location அணைக்கப்பட்டுள்ளது, என்னால் இயக்க முடியவில்லை.");
                }
            }
        }

        // ------------------------------------------------------------ the one follow-up text

        private void onLiveFix(LocationFix fix) {
            if (sentAt == 0 || !followUpWanted || followUpSent) return; // before the first text: whenDone reads watch.fixes()
            if (!LocationPlan.worthUpdate(sentFix, fix, System.currentTimeMillis())) return;
            long hold = LocationPlan.holdMs(fix);
            if (pendingFollowUp != null && hold > 0) return; // already waiting for a sharper one
            if (pendingFollowUp != null) main.removeCallbacks(pendingFollowUp);
            pendingFollowUp = this::sendFollowUp;
            main.postDelayed(pendingFollowUp, hold);
        }

        private void followUpDeadline() {
            if (pendingFollowUp != null) {
                main.removeCallbacks(pendingFollowUp);
                sendFollowUp();
            } else {
                watch.stop();
            }
        }

        private void sendFollowUp() {
            pendingFollowUp = null;
            if (followUpSent || allClearSent) return;
            long now = System.currentTimeMillis();
            List<LocationFix> worthy = new ArrayList<>();
            for (LocationFix f : watch.fixes()) if (LocationPlan.worthUpdate(sentFix, f, now)) worthy.add(f);
            LocationFix best = LocationFix.best(worthy, now);
            if (best == null) return;
            followUpSent = true;
            main.removeCallbacks(followUpDeadline);
            watch.stop();
            String text = SafetyText.buildUpdateMessage(best, TimeZone.getDefault(), now);
            boolean tamil = Jarvis.tamil(ctx);
            SmsDelivery.send(ctx, sentTo, text, SMS_CONFIRM_MS, outcome -> {
                if (outcome.sent.isEmpty()) return; // the first text already reached them
                String en = "I've sent " + names(outcome.sent, false) + " your updated location.";
                String ta = names(outcome.sent, true) + " அவர்களுக்கு உங்கள் புதுப்பித்த இருப்பிடத்தை அனுப்பினேன்.";
                tell(tamil ? ta : en);
            });
        }

        /** Speaks only when Jarvis is idle (never over the owner); otherwise a notification. */
        private void tell(String text) {
            if (!Jarvis.converse(conv -> conv.say(text, false, null))) {
                Jarvis.notify(ctx, NOTIFY_ID, "Emergency SOS", text);
            }
        }

        // ------------------------------------------------------------ "I'm safe"

        void offerAllClear(Conversation conv, boolean falseAlarm) {
            String who = names(sentTo, conv.tamil());
            conv.ask(conv.t("நீங்கள் பாதுகாப்பாக இருப்பதில் மகிழ்ச்சி. " + who + " அவர்களுக்கு அதைத் தெரியப்படுத்தட்டுமா?",
                    "I'm glad you're safe. Shall I text " + who + " to let them know?"), reply -> {
                if (conv.isYes(reply)) {
                    allClearSent = true;
                    stopLocation();
                    String text = SafetyText.buildSafeMessage(falseAlarm);
                    if (!SafetyDevice.canSendSms(ctx)) {
                        List<String> numbers = new ArrayList<>();
                        for (SafetyStore.EmergencyContact e : sentTo) numbers.add(e.number);
                        conv.launchAndEnd(SafetyDevice.openSmsApp(ctx, numbers, text),
                                conv.t("செய்தி Messages-ல் தயார். அனுப்பு பொத்தானை அழுத்துங்கள்.",
                                        "The message is ready in Messages. Please press send."));
                        return true;
                    }
                    SmsDelivery.send(ctx, sentTo, text, SMS_CONFIRM_MS, outcome -> {
                        if (outcome.sent.isEmpty()) {
                            allClearSent = false;
                            conv.reply(conv.t("மன்னிக்கவும், செய்தி போகவில்லை. சிக்னல் வந்ததும் மீண்டும் சொல்லுங்கள்.",
                                    "Sorry, that didn't go through. Say it again once you have signal."));
                        } else {
                            conv.reply(conv.t(names(outcome.sent, true) + " அவர்களுக்கு நீங்கள் பாதுகாப்பாக இருப்பதைத் தெரிவித்தேன்.",
                                    "Done, I've let " + names(outcome.sent, false) + " know you're safe."));
                        }
                    });
                    return true;
                }
                if (conv.isNo(reply)) {
                    conv.reply(conv.t("சரி, எதுவும் அனுப்பவில்லை.", "Okay, I won't send anything."));
                    return true;
                }
                return false;
            });
        }
    }
}
