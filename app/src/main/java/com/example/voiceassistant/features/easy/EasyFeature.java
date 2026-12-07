package com.example.voiceassistant.features.easy;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.util.Log;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * For a person who cannot read or write well: everything by voice, in simple words, Tamil first.
 * <ul>
 *   <li>Read and explain: "explain this letter / bill / medicine / bus board / price tag / note" (camera screen),
 *       "what does this message mean", "explain this screen".</li>
 *   <li>Scam guard: "is this message a scam", "is this link safe", "someone called and asked for my OTP",
 *       "should I give my OTP".</li>
 *   <li>"Speak simply" / "speak normally" (simple mode, see {@link Simplifier}).</li>
 *   <li>Step by step: "how do I send money / recharge / book gas / check my balance / make a video call /
 *       send a photo". Waits for "next". Never pays or sends anything itself.</li>
 *   <li>Sums: change, daily wage, moneylender interest, counting notes, weight times price.</li>
 *   <li>Papers and schemes: ration card, Aadhaar, PAN, pension, PM-Kisan, Ayushman, CMCHIS, helplines.</li>
 *   <li>Time, date, battery in simple words (simple mode), "who sent the last message", "open the simple home screen".</li>
 * </ul>
 */
public class EasyFeature implements Feature {
    private static final String TAG = "EasyFeature";
    private static final MainThread MAIN = MainThread.get();
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();

    private static final Pattern NEXT = Pattern.compile("\\b(?:next|ok|okay|done|continue|go on|go ahead|yes|finished|completed|did it|sari|aama|aamam|over|ready|got it)\\b");
    private static final Pattern AGAIN = Pattern.compile("\\b(?:repeat|again|say that again|once more|what|pardon|sorry)\\b");
    private static final Pattern BACK = Pattern.compile("\\b(?:back|previous|before|go back)\\b");
    private static final Pattern STOP = Pattern.compile("\\b(?:stop|cancel|enough|quit|no|leave it|never mind|that's all|thats all|exit)\\b");

    @Override
    public String id() {
        return "easy";
    }

    @Override
    public boolean matches(String command) {
        return EasyIntent.parse(command) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        EasyIntent i = EasyIntent.parse(command);
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        boolean ta = c.tamil();
        switch (i.type) {
            case SIMPLE_ON:
                simpleOn(c, ctx);
                return;
            case SIMPLE_OFF:
                // Also puts back the reply language and speed that simple mode set (EasyStore.applyDefaults).
                EasyStore.setSimple(ctx, false);
                c.reply(ConfigManager.isTamilReplies(ctx) ? "சரி, இனி வழக்கம்போல் பேசுகிறேன்." : "Okay, I will speak the normal way again.");
                return;
            case HOME:
                openActivity(c, SimpleHomeActivity.intent(ctx),
                        c.t("பெரிய பொத்தான்களைத் திறக்கிறேன்.", "Opening the big buttons."));
                return;
            case CAMERA:
                openActivity(c, EasyReadActivity.intent(ctx, i.hint, ta), cameraMessage(c, i.hint));
                return;
            case EXPLAIN_SMS:
                explainSms(c, ctx, i.scamFocus);
                return;
            case EXPLAIN_SCREEN:
                explainScreen(c);
                return;
            case CHECK_LINK:
                checkLink(c, ctx, i.text);
                return;
            case SCAM_DESCRIBE:
                c.reply(ScamGuard.explain(ScamGuard.assess(i.text)).get(ta));
                return;
            case SCAM_SHARE_ASK:
                c.reply(ScamGuard.NOT_SURE_CALL.get(ta));
                return;
            case GUIDE:
                guide(c, Guides.of(i.guide), 0);
                return;
            case SUM_CHANGE:
                c.reply(Sums.change(i.nums[0], i.nums[1]).get(ta));
                return;
            case SUM_WAGE:
                c.reply(Sums.wage(i.nums[0], i.nums[1]).get(ta));
                return;
            case SUM_LOAN:
                c.reply(Sums.loan(i.nums[0], i.nums[1], i.nums[2]).get(ta));
                return;
            case SUM_NOTES:
                c.reply(Sums.countNotes(i.notes).get(ta));
                return;
            case SUM_WEIGHT:
                c.reply(Sums.weight(i.nums[0], i.nums[1]).get(ta));
                return;
            case GOVT: {
                Say s = GovtGuide.about(i.govt);
                boolean datedFact = i.govt != GovtGuide.Topic.CYBER && i.govt != GovtGuide.Topic.HELPLINES;
                c.reply((datedFact ? s.plus(GovtGuide.AS_OF_SAY) : s).get(ta));
                return;
            }
            case TIME: {
                LocalDateTime now = LocalDateTime.now();
                c.reply(ta ? "இப்போது " + Words.clock(now.getHour(), now.getMinute(), true) + "."
                        : "It is " + Words.clock(now.getHour(), now.getMinute(), false) + ".");
                return;
            }
            case DATE:
                c.reply(Words.today(LocalDate.now(), ta));
                return;
            case BATTERY:
                c.reply(battery(ctx, ta));
                return;
            case WHO_SENT:
                whoSent(c, ctx);
                return;
            default:
                c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
        }
    }

    // ------------------------------------------------------------------ simple mode

    private void simpleOn(Conversation c, Context ctx) {
        // Batch 17 (P16b): also Tamil replies (unless the owner chose the language) and a slower voice (EasyStore.applyDefaults).
        EasyStore.setSimple(ctx, true);
        ReplyLanguage.State lang = ConfigManager.replyLanguage(ctx);
        // This turn's language was read before the switch, so pick the words from the saved language.
        boolean ta = lang.tamil;
        Say said = simpleOnSay(lang, EasyStore.slowed(ctx));
        if (!EasyStore.slowed(ctx)) {
            c.reply(said.get(ta));
            return;
        }
        c.ask(said.get(ta), reply -> {
            if (c.isYes(reply)) {
                c.reply(ConfigManager.isTamilReplies(ctx) ? "சரி, இதே வேகத்தில் பேசுகிறேன்." : "Okay, I will keep this speed.");
                return true;
            }
            if (c.isNo(reply)) {
                EasyStore.undoSlower(ctx);
                c.reply(ConfigManager.isTamilReplies(ctx) ? "சரி, பழைய வேகத்தில் பேசுகிறேன்." : "Okay, back to the old speed.");
                return true;
            }
            return false;
        }, com.example.voiceassistant.utils.ConversationState.Spec.yesNo("easy.slower"));
    }

    /** What "speak simply" says: easy words, Tamil (or how to get it), and the slower voice with its question. */
    static Say simpleOnSay(ReplyLanguage.State lang, boolean slowed) {
        Say s = new Say("Okay, from now I will use easy words and short sentences.",
                "சரி, இனி எளிய வார்த்தைகளில், சின்ன வாக்கியங்களில் பேசுகிறேன்.");
        if (lang.tamil && lang.source == ReplyLanguage.Source.SIMPLE) {
            s = s.plus(new Say("I will also answer in Tamil. Say reply in English to change it.",
                    "இனி தமிழில் பதில் சொல்கிறேன். ஆங்கிலம் வேண்டுமென்றால், reply in English என்று சொல்லுங்கள்."));
        } else if (!lang.tamil) {
            s = s.plus(new Say("Say reply in Tamil if you want Tamil.", "தமிழ் வேண்டுமென்றால், reply in Tamil என்று சொல்லுங்கள்."));
        }
        if (slowed) s = s.plus(new Say("I am speaking slower now. Is this speed okay?", "இப்போது மெதுவாகப் பேசுகிறேன். இந்த வேகம் சரியா?"));
        return s;
    }

    // ------------------------------------------------------------------ camera, screen, messages

    private static String cameraMessage(Conversation c, PaperExplainer.Hint hint) {
        String what;
        switch (hint) {
            case MEDICINE:
                what = c.t("மருந்து அட்டையை", "the medicine strip");
                break;
            case NOTE:
                what = c.t("ரூபாய் நோட்டை", "the note");
                break;
            case BUS:
                what = c.t("பஸ் பலகையை", "the bus board");
                break;
            case PRICE:
                what = c.t("விலைச்சீட்டை", "the price tag");
                break;
            default:
                what = c.t("காகிதத்தை", "the paper");
        }
        return c.t("கேமராவைத் திறக்கிறேன். " + what + " நேராகப் பிடித்து, பெரிய பொத்தானை அழுத்துங்கள். படித்து, என்ன அர்த்தம் என்றும் சொல்கிறேன்.",
                "Opening the camera. Hold " + what + " steady and press the big button. I will read it and tell you what it means.");
    }

    private void openActivity(Conversation c, Intent intent, String message) {
        boolean ok;
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.context().startActivity(intent);
            ok = true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't open the screen", e);
            ok = false;
        }
        c.launchAndEnd(ok, message);
    }

    /** Newest SMS in the last 3 days, on a worker thread, or null. */
    private interface SmsCallback {
        void done(SmsInsights.Message latest, boolean canRead);
    }

    private static void latestSms(Context ctx, SmsCallback cb) {
        WORK.execute(() -> {
            SmsInsights.Message m = null;
            boolean can = false;
            try {
                can = SmsInsights.canReadInbox(ctx);
                if (can) {
                    List<SmsInsights.Message> l = SmsInsights.inbox(ctx, 3);
                    if (!l.isEmpty()) m = l.get(0);
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "Inbox read failed", e);
            }
            SmsInsights.Message fm = m;
            boolean fc = can;
            MAIN.post(() -> cb.done(fm, fc));
        });
    }

    private void explainSms(Conversation c, Context ctx, boolean scamFocus) {
        boolean ta = c.tamil();
        c.progress(c.t("உங்கள் மெசேஜைப் பார்க்கிறேன்...", "Looking at your message..."), null);
        latestSms(ctx, (m, can) -> {
            if (!can) {
                c.reply(c.t("மெசேஜைப் படிக்க எனக்கு அனுமதி இல்லை. மெசேஜைத் திறந்து வைத்து, இந்தத் திரையை விளக்கு என்று சொல்லுங்கள்.",
                        "I do not have permission to read your messages. Open the message and say: explain this screen."));
                return;
            }
            if (m == null) {
                c.reply(c.t("கடந்த மூன்று நாளில் புதிய மெசேஜ் எதுவும் இல்லை.", "There is no new message in the last three days."));
                return;
            }
            c.reply(explainText(m.body, scamFocus, ta));
        });
    }

    /** Scam check first (leans to warning), then the plain explanation of what the text means. */
    static String explainText(String body, boolean scamFocus, boolean ta) {
        ScamGuard.Verdict v = ScamGuard.assess(body);
        if (v.level != ScamGuard.Level.SAFE) return ScamGuard.explain(v).get(ta);
        PaperExplainer.Result r = PaperExplainer.explain(body, PaperExplainer.Hint.ANY, LocalDate.now());
        Say s = r.say;
        if (v.genuineOtp || v.genuineTransaction) {
            Say tag = new Say("This looks like a normal message from your bank or app, not a cheat.", "இது வங்கி அல்லது ஆப்பிலிருந்து வரும் சாதாரண மெசேஜ் போல இருக்கிறது, ஏமாற்று இல்லை.");
            return (scamFocus ? tag.plus(s) : s).get(ta);
        }
        if (scamFocus) {
            Say tag = new Say("I cannot see anything of a cheat in it, but I cannot be sure.", "இதில் ஏமாற்று எதுவும் எனக்குத் தெரியவில்லை, ஆனால் உறுதியாகச் சொல்ல முடியாது.");
            return tag.plus(s).get(ta);
        }
        return s.get(ta);
    }

    /** Same as the text explainer but for camera text, where the hint says what the camera was pointed at. */
    static String explainText(String text, PaperExplainer.Hint hint, LocalDate today, boolean ta) {
        if (hint == PaperExplainer.Hint.ANY) {
            ScamGuard.Verdict v = ScamGuard.assess(text);
            if (v.level != ScamGuard.Level.SAFE) return ScamGuard.explain(v).get(ta);
        }
        return PaperExplainer.explain(text, hint, today).say.get(ta);
    }

    private static String screenText(Context ctx) {
        if (!AssistantAccessibilityService.isRunning()) return null;
        List<String> texts = AssistantAccessibilityService.screenText(ctx.getPackageName());
        if (texts == null || texts.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (String t : texts) {
            if (t == null || t.trim().isEmpty()) continue;
            b.append(t.trim()).append(". ");
            if (b.length() > 1500) break;
        }
        return b.toString().trim();
    }

    private void explainScreen(Conversation c) {
        String text = screenText(c.context());
        if (text == null) {
            c.reply(c.t("திரையைப் பார்க்க, அமைப்புகளில் ஜார்விஸ் அணுகல் (Accessibility) அனுமதியை இயக்குங்கள்.",
                    "To see your screen I need the Accessibility permission. Turn on Jarvis under Accessibility in the app's Settings."));
            return;
        }
        if (text.isEmpty() && AssistantAccessibilityService.screenWasBlocked()) {
            c.reply(c.t("இது வங்கி, பணம் அல்லது கடவுச்சொல் ஆப். அதன் திரையை நான் ஒருபோதும் படிப்பதில்லை.",
                    "That's a banking, payment or password app. I never read those screens."));
            return;
        }
        if (text.isEmpty()) {
            c.reply(c.t("திரையில் படிக்க எதுவும் தெரியவில்லை.", "I cannot see any words on the screen."));
            return;
        }
        c.reply(explainText(text, false, c.tamil()));
    }

    private void checkLink(Conversation c, Context ctx, String linkSaid) {
        boolean ta = c.tamil();
        String link = linkSaid;
        if (link.isEmpty()) link = firstLinkOf(clipboard(ctx));
        if (link.isEmpty()) link = firstLinkOf(screenText(ctx));
        if (!link.isEmpty()) {
            c.reply(ScamGuard.explainLink(ScamGuard.checkLink(link)).get(ta));
            return;
        }
        c.progress(c.t("உங்கள் மெசேஜில் லிங்க் இருக்கிறதா என்று பார்க்கிறேன்...", "Looking for a link in your last message..."), null);
        latestSms(ctx, (m, can) -> {
            String l = m == null ? "" : ScamGuard.firstLink(m.body);
            if (l.isEmpty()) {
                c.reply(c.t("லிங்கைப் பார்க்க முடியவில்லை. மெசேஜைத் திறந்து வைத்து, இந்த லிங்க் பாதுகாப்பானதா என்று கேளுங்கள்.",
                        "I could not find a link. Open the message and ask me again: is this link safe."));
                return;
            }
            c.reply(ScamGuard.explainLink(ScamGuard.checkLink(l)).get(ta));
        });
    }

    private static String firstLinkOf(String text) {
        return text == null ? "" : ScamGuard.firstLink(text);
    }

    private static String clipboard(Context ctx) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return null;
            ClipData d = cm.getPrimaryClip();
            if (d == null || d.getItemCount() == 0 || d.getItemAt(0).getText() == null) return null;
            return d.getItemAt(0).getText().toString();
        } catch (RuntimeException e) {
            return null; // background apps can't read the clipboard on newer Android
        }
    }

    // ------------------------------------------------------------------ guided help

    private void guide(Conversation c, Guides.Guide g, int index) {
        boolean ta = c.tamil();
        if (index == 0) openGuideApp(c.context(), g);
        Say step = g.steps.get(index);
        String count = ta ? "படி " + (index + 1) + ". " : "Step " + (index + 1) + ". ";
        String prompt = count + step.get(ta);
        boolean last = index == g.steps.size() - 1;
        String tail = last ? "" : c.t(" முடிந்ததும் அடுத்து என்று சொல்லுங்கள்.", " Say next when you are done.");
        if (index == 0) prompt = c.t("சரி, " + g.title.ta + " எப்படி என்று ஒவ்வொரு படியாகச் சொல்கிறேன். ", "Okay, I will show you " + g.title.en + " one step at a time. ") + prompt;
        String spoken = prompt + (step.get(ta).contains("அடுத்து") || step.get(ta).toLowerCase().contains("say next") || step.get(ta).toLowerCase().contains("next") ? "" : tail);
        if (last) {
            c.reply(spoken + c.t(" அவ்வளவுதான். மறுபடி கேட்க வேண்டுமென்றால் சொல்லுங்கள்.", " That is all. Ask me again if you want to hear it once more."));
            return;
        }
        c.ask(spoken, reply -> {
            String r = reply == null ? "" : reply.toLowerCase();
            if (c.isNo(reply) && !NEXT.matcher(r).find() || STOP.matcher(r).find() && !NEXT.matcher(r).find()) {
                c.reply(c.t("சரி, நிறுத்திக்கொள்கிறேன். மறுபடி வேண்டுமென்றால் கேளுங்கள்.", "Okay, I will stop. Ask me again any time."));
                return true;
            }
            if (BACK.matcher(r).find() && index > 0) {
                guide(c, g, index - 1);
                return true;
            }
            if (AGAIN.matcher(r).find() && shortReply(r)) {
                guide(c, g, index);
                return true;
            }
            if (NEXT.matcher(r).find() || c.isYes(reply)) {
                guide(c, g, index + 1);
                return true;
            }
            return false; // something else: run it as a new command
        }, guideClaim());
    }

    /**
     * Batch 12 (decision 5): a guided step owns the next words for 5 minutes (the user is doing the step); next, back, again, stop,
     * yes and no are its answers, anything else is a new request and ends the guide.
     */
    private static boolean shortReply(String r) {
        int n = com.example.voiceassistant.utils.TextMatcher.wordCount(r);
        // "what?" repeats the step; "what's the news today" is a new request (batch 12 fuzz).
        return n <= 2 || n <= 4 && !r.matches("^(?:what|what's|whats|who|how|when|where)\\b.*");
    }

    public static com.example.voiceassistant.utils.ConversationState.Spec guideClaim() {
        return com.example.voiceassistant.utils.ConversationState.Spec.freeText("easy.guide", 5 * 60_000L)
                .leaves(w -> {
                    String r = w == null ? "" : w.toLowerCase();
                    // "what" repeats the step only as a short reply: "what's the weather in Chennai" is a new request (batch 12 fuzz).
                    return !(shortReply(r) && (NEXT.matcher(r).find() || BACK.matcher(r).find() || AGAIN.matcher(r).find())
                            || STOP.matcher(r).find() || com.example.voiceassistant.utils.ConversationState.isYesOrNo(r));
                })
                .onStop("சரி, நிறுத்திக்கொள்கிறேன். மறுபடி வேண்டுமென்றால் கேளுங்கள்.", "Okay, I will stop. Ask me again any time.");
    }

    private static void openGuideApp(Context ctx, Guides.Guide g) {
        for (String pkg : g.apps) {
            try {
                Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch == null) continue;
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(launch);
                return;
            } catch (RuntimeException e) {
                Log.w(TAG, "Couldn't open " + pkg, e);
            }
        }
    }

    // ------------------------------------------------------------------ safety net

    static String battery(Context ctx, boolean ta) {
        Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) return ta ? "பேட்டரி எவ்வளவு என்று தெரியவில்லை." : "I cannot tell how much battery there is.";
        int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int pct = level < 0 ? -1 : Math.round(level * 100f / Math.max(1, scale));
        int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
        return batteryText(pct, charging, ta);
    }

    static String batteryText(int pct, boolean charging, boolean ta) {
        if (pct < 0) return ta ? "பேட்டரி எவ்வளவு என்று தெரியவில்லை." : "I cannot tell how much battery there is.";
        String en = "Your phone has " + Words.number(pct) + " out of one hundred. " + (charging ? "It is charging." : "It is not charging.");
        String tx = "உங்கள் போனில் நூறில் " + pct + " சார்ஜ் இருக்கிறது. " + (charging ? "சார்ஜ் ஆகிக்கொண்டிருக்கிறது." : "சார்ஜ் போடவில்லை.");
        if (pct <= 20 && !charging) {
            en += " Please put it on charge soon.";
            tx += " சீக்கிரம் சார்ஜ் போடுங்கள்.";
        }
        return ta ? tx : en;
    }

    private void whoSent(Conversation c, Context ctx) {
        boolean ta = c.tamil();
        c.progress(c.t("பார்க்கிறேன்...", "One moment..."), null);
        latestSms(ctx, (m, can) -> {
            if (!can) {
                c.reply(c.t("மெசேஜைப் பார்க்க எனக்கு அனுமதி இல்லை.", "I do not have permission to look at your messages."));
                return;
            }
            if (m == null) {
                c.reply(c.t("புதிய மெசேஜ் எதுவும் இல்லை.", "There is no new message."));
                return;
            }
            c.reply(whoText(senderName(ctx, m.sender), m.at, System.currentTimeMillis(), ta));
        });
    }

    static String whoText(String name, long at, long now, boolean ta) {
        long mins = Math.max(0, (now - at) / 60_000);
        String when;
        if (mins < 2) when = ta ? "இப்போதுதான்" : "just now";
        else if (mins < 60) when = ta ? mins + " நிமிஷம் முன்பு" : mins + " minutes ago";
        else if (mins < 24 * 60) when = ta ? (mins / 60) + " மணி நேரம் முன்பு" : (mins / 60) + " hours ago";
        else when = ta ? (mins / 1440) + " நாள் முன்பு" : (mins / 1440) + " days ago";
        String who = name == null || name.trim().isEmpty() ? (ta ? "யாரோ ஒருவர்" : "someone") : name.trim();
        return ta ? "கடைசி மெசேஜ் " + who + " அனுப்பியது, " + when + "." : "The last message is from " + who + ", " + when + ".";
    }

    /** Contact name for a number, else the bank/app header without its "VM-" prefix, else the number. */
    static String senderName(Context ctx, String address) {
        if (address == null || address.isEmpty()) return "";
        try {
            android.net.Uri uri = android.net.Uri.withAppendedPath(android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI, android.net.Uri.encode(address));
            try (android.database.Cursor cur = ctx.getContentResolver().query(uri, new String[]{android.provider.ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
                if (cur != null && cur.moveToFirst() && cur.getString(0) != null) return cur.getString(0);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Contact lookup failed: " + e.getMessage());
        }
        String h = address.replaceFirst("^[A-Za-z]{2}-", "");
        return h.matches("[A-Za-z]{3,10}(?:-[A-Z])?") ? h.replaceFirst("-[A-Z]$", "") : address;
    }
}
