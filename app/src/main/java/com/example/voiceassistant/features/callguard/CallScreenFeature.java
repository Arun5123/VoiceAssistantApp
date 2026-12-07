package com.example.voiceassistant.features.callguard;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;

/**
 * Call screening for numbers that aren't in the contacts, the honest Android way: Jarvis says what
 * the number itself tells (a Chennai landline, a call from Saudi Arabia, a 140 telemarketer),
 * silences spam-looking calls only if the user asked, and after a missed unknown call offers to
 * text "Who is this, please?" (after a yes). It can't speak to the caller on the call. What the user
 * can say:
 * <ul>
 *   <li>"Turn on call screening", "screen unknown calls", "turn off call screening", "is call screening on?"</li>
 *   <li>"Silence spam calls", "stop silencing spam calls"</li>
 *   <li>"That was spam", "text the last unknown caller who is this"</li>
 *   <li>"Can you answer calls for me?", "ask the caller who it is" — explained plainly</li>
 * </ul>
 */
public class CallScreenFeature implements Feature {

    @Override
    public String id() {
        return "callscreen";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return ScreenCommand.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        ScreenCommand.Kind kind = ScreenCommand.parse(command);
        Context ctx = c.context();
        if (kind == null) {
            c.reply(c.t("அழைப்பு திரையிடலை ஆன் செய்யவா?", "Do you want me to turn on call screening?"));
            return;
        }
        boolean role = CallGuard.hasScreeningRole(ctx);
        String roleStep = c.t(" ஒரு படி மீதம்: Jarvis அமைப்புகளில் \"Call screening\" அழுத்தி, Jarvis-ஐ அழைப்பு திரையிடும் ஆப்பாகத் தேர்ந்தெடுங்கள்.",
                " One step left: in Jarvis Settings tap \"Call screening\" and let Android make Jarvis your call screening app.");
        switch (kind) {
            case ON:
                background(() -> CallGuard.setScreening(ctx, true));
                c.reply(c.t("சரி. தொடர்புகளில் இல்லாத எண் அழைத்தால், அந்த எண்ணைப் பற்றித் தெரிந்ததைச் சொல்வேன்; தவறிய அழைப்புக்கு \"யார் நீங்கள்?\" என்று மெசேஜ் அனுப்பட்டுமா என்று கேட்பேன். அழைப்பவரிடம் நான் பேச முடியாது.",
                        "Okay. When a number that isn't in your contacts calls, I'll tell you what I can about it, and if you miss it "
                                + "I'll offer to text them \"Who is this, please?\". I can't talk to the caller on the call; Android doesn't allow that.")
                        + (role ? "" : roleStep));
                return;
            case OFF:
                background(() -> CallGuard.setScreening(ctx, false));
                c.reply(c.t("சரி, அழைப்பு திரையிடலை நிறுத்தினேன்.", "Okay, call screening is off."));
                return;
            case SPAM_ON:
                background(() -> CallGuard.setSilenceSpam(ctx, true));
                c.reply(c.t("சரி. ஸ்பேம் போன்ற அழைப்புகள் (140 விளம்பர எண்கள், சரிபார்க்க முடியாத எண்கள், நீங்கள் ஸ்பேம் என்று சொன்னவை) சத்தமில்லாமல் வரும்; தவறிய அழைப்புகளில் தெரியும்.",
                        "Okay. Spam-looking calls will ring silently: 140 telemarketing numbers, numbers the network couldn't verify, "
                                + "unusual foreign numbers and ones you told me were spam. They still show in missed calls, so nothing is lost.")
                        + (role ? "" : roleStep));
                return;
            case SPAM_OFF:
                background(() -> CallGuard.setSilenceSpam(ctx, false));
                c.reply(c.t("சரி, எல்லா அழைப்புகளும் வழக்கம்போல் ஒலிக்கும்.", "Okay, spam-looking calls will ring normally again."));
                return;
            case STATUS:
                background(() -> {
                    boolean on = CallGuard.screeningOn(ctx);
                    boolean spam = CallGuard.silenceSpam(ctx);
                    MainThread.get().post(() -> c.reply(status(c, on, spam, role)));
                });
                return;
            case MARK_SPAM:
                background(() -> {
                    String number = CallGuard.markLastUnknownAsSpam(ctx);
                    MainThread.get().post(() -> c.reply(number == null
                            ? c.t("சமீபத்தில் தெரியாத எண்ணிலிருந்து தவறிய அழைப்பு இல்லை.", "I don't have a recent missed call from an unknown number to mark.")
                            : c.t(CallerInfo.spoken(number) + " ஸ்பேம் என்று குறித்தேன்.", "Marked " + CallerInfo.spoken(number)
                            + " as spam." + (CallGuard.silenceSpam(ctx) ? " It will ring silently next time." : ""))));
                });
                return;
            case ASK_WHO:
                background(() -> {
                    String number = CallGuard.lastUnknown(ctx);
                    MainThread.get().post(() -> {
                        if (number == null) {
                            c.reply(c.t("சமீபத்தில் தெரியாத எண்ணிலிருந்து தவறிய அழைப்பு இல்லை.", "I don't have a recent missed call from an unknown number."));
                        } else if (!CallerInfo.textable(number)) {
                            c.reply(c.t("அந்த எண்ணுக்கு மெசேஜ் அனுப்ப முடியாது.", "That number can't get a text: " + CallerInfo.spoken(number) + " isn't a mobile number."));
                        } else {
                            CallGuard.offerWhoIsThis(c, number);
                        }
                    });
                });
                return;
            case CANT_TALK:
            default:
                c.reply(c.t("அழைப்பின்போது அழைப்பவரிடம் நான் பேச முடியாது; Android எந்த ஆப்பையும் அனுமதிப்பதில்லை. தெரியாத எண் அழைத்தால் அதைப் பற்றிச் சொல்வேன், தவறிய அழைப்புக்கு \"யார் நீங்கள்?\" என்று மெசேஜ் அனுப்பலாம்.",
                        "I can't talk to the caller on the call. Android doesn't let any app do that. What I can do: tell you what the "
                                + "number shows when it rings, silence spam if you want, and after you miss it, text them \"Who is this, please?\"."));
        }
    }

    private static String status(Conversation c, boolean on, boolean spam, boolean role) {
        if (!on && !spam) return c.t("அழைப்பு திரையிடல் ஆஃபில் உள்ளது.", "Call screening is off. Say \"turn on call screening\" to start.");
        String s = c.t("அழைப்பு திரையிடல் " + (on ? "ஆன்" : "ஆஃப்") + ", ஸ்பேம் அமைதி " + (spam ? "ஆன்" : "ஆஃப்") + ".",
                "Call screening is " + (on ? "on" : "off") + ", and spam silencing is " + (spam ? "on" : "off") + ".");
        if (!role) s += c.t(" Jarvis இன்னும் அழைப்பு திரையிடும் ஆப்பாக இல்லை; அமைப்புகளில் \"Call screening\" அழுத்துங்கள்.",
                " Jarvis isn't your call screening app yet, so tap \"Call screening\" in Jarvis Settings.");
        return s;
    }

    private static void background(Runnable r) {
        new Thread(r, "call-screen").start();
    }
}
