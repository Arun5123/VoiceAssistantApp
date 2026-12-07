package com.example.voiceassistant.features.payguard;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.Conversation;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Payment apps and Jarvis. Say: "why can't I pay in GPay", "payment app not working", "GPay not working";
 * "step aside for payment apps" / "turn on step aside" (Jarvis switches off its screen reading while a payment app is
 * open); "stop stepping aside"; "is step aside on"; "that app is a payment app" (the app in front is added).
 */
public class PayGuardFeature implements Feature {
    private static final Pattern WHY_CANT_PAY = Pattern.compile("^(?:why|how come) (?:(?:i|it) )?(?:can ?not|can'?t|cant|won'?t|wont|doesn'?t|"
            + "doesnt|does not|isn'?t|isnt|is not|not) (?:i |it |my |the )?(?:pay|paying|make (?:a |the )?payment|do (?:a |the )?payment"
            + "|send money)(?: (?:in|on|with|through|using|via|from) (?:the |my )?[a-z ]{2,30})?$");
    private static final String APP = "gpay|g pay|google pay|phonepe|phone pe|paytm|bhim|cred|upi|upi app|bank app|my bank app"
            + "|my bank|the bank app|payment app|payment apps|the payment app";
    private static final Pattern APP_BROKEN = Pattern.compile("^(?:why|how come) (?:is |does |the )?(?:" + APP + ")\\b.*"
            + "\\b(?:not working|isnt working|is not working|not letting me pay|wont let me pay|refus\\w*|blocking|declin\\w*|fail\\w*)$");
    private static final Pattern WHY_NOT_LET_ME_PAY = Pattern.compile("^(?:why|how come)\\b.*\\b(?:let me pay|letting me pay"
            + "|allow me to pay|allows me to pay|let me make (?:a )?payment)\\b.*$");
    private static final Pattern APP_NOT_WORKING = Pattern.compile("^(?:" + APP + ")\\b.*"
            + "\\b(?:not working|isnt working|is not working|not letting me pay|wont let me pay|refusing|refuses|blocking me|declining)$");
    private static final Pattern PAYMENT_NOT_WORKING = Pattern.compile("^(?:the )?(?:payment|pay|upi|banking|bank) (?:app|apps)? ?"
            + "(?:is |are )?(?:not working|refusing|blocking|not letting me pay|wont let me pay)$");

    private static final Pattern STEP_ON = Pattern.compile("^(?:please )?(?:turn on|switch on|enable) (?:the )?step(?:ping)? aside"
            + "(?: (?:for|when|during|before) (?:the )?(?:payment|payments|payment apps?|upi|banking|bank apps?|bank|money transfers?|paying))?$");
    private static final Pattern STEP_FOR = Pattern.compile("^(?:please )?step(?:ping)? aside (?:for|when|during|before) (?:the )?"
            + "(?:payment|payments|payment apps?|upi|banking|bank apps?|bank|money transfers?|paying)$");
    private static final Pattern STEP_OFF = Pattern.compile("^(?:please )?(?:stop|dont|do not|turn off|switch off|disable|no more)"
            + " (?:the )?step(?:ping)? aside\\b.*");
    private static final Pattern AUTO_ON = Pattern.compile("^(?:please )?(?:(?:turn|switch) (?:my )?screen reading back on (?:automatically|by itself)"
            + "|(?:turn on|enable) (?:the )?(?:automatic|auto) screen reading(?: back on)?)$");
    private static final Pattern AUTO_OFF = Pattern.compile("^(?:please )?(?:(?:dont|do not|stop|no need to) (?:turn|switch) (?:my )?screen reading back on "
            + "(?:automatically|by itself)|(?:turn off|disable) (?:the )?(?:automatic|auto) screen reading(?: back on)?)$");
    private static final Pattern STEP_STATUS = Pattern.compile("^is (?:the )?step(?:ping)? aside (?:on|off|enabled|turned on)$");
    private static final Pattern MARK_PAY = Pattern.compile("^(?:that|this|the app i am in|the app im in|this app|that app) (?:app )?"
            + "is (?:a |an )?(?:payment|bank|banking|upi) app$"
            + "|^(?:treat|mark|count|add) (?:that|this|the app im in|the app i am in) (?:app )?as (?:a |an )?(?:payment|bank|banking|upi) app$");

    private static final Pattern NAMED_GPAY = Pattern.compile("\\b(?:gpay|g pay|google pay)\\b");
    private static final Pattern NAMED_PHONEPE = Pattern.compile("\\bphone ?pe\\b");
    private static final Pattern NAMED_PAYTM = Pattern.compile("\\bpaytm\\b");
    private static final Pattern NAMED_BHIM = Pattern.compile("\\bbhim\\b");
    private static final Pattern NAMED_CRED = Pattern.compile("\\bcred\\b");

    @Override
    public String id() {
        return "payguard";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "stop stepping aside" would otherwise reach the built-in stop
    }

    @Override
    public boolean matches(String command) {
        if (command == null) return false;
        String c = command.toLowerCase(Locale.ROOT).trim();
        return WHY_CANT_PAY.matcher(c).matches() || WHY_NOT_LET_ME_PAY.matcher(c).matches() || APP_BROKEN.matcher(c).matches() || APP_NOT_WORKING.matcher(c).matches()
                || PAYMENT_NOT_WORKING.matcher(c).matches() || STEP_ON.matcher(c).matches() || STEP_FOR.matcher(c).matches()
                || STEP_OFF.matcher(c).matches() || AUTO_ON.matcher(c).matches() || AUTO_OFF.matcher(c).matches() || STEP_STATUS.matcher(c).matches() || MARK_PAY.matcher(c).matches();
    }

    @Override
    public void handle(Conversation c, String command) {
        String s = command.toLowerCase(Locale.ROOT).trim();
        Context ctx = c.context().getApplicationContext();
        try {
            if (AUTO_OFF.matcher(s).matches()) {
                PayGuardPrefs.setAutoReenable(ctx, false);
                c.reply(c.t("சரி, திரை வாசிப்பை நானாக மீண்டும் இயக்க மாட்டேன்; அறிவிப்பைத் தட்டுங்கள்.",
                        "Okay, I won't turn screen reading back on by myself. Tap the notice when you want it."));
            } else if (AUTO_ON.matcher(s).matches()) {
                PayGuardPrefs.setAutoReenable(ctx, true);
                c.reply(autoOnReply(c, ctx));
            } else if (STEP_OFF.matcher(s).matches()) {
                PayGuardPrefs.setStepAside(ctx, false);
                c.reply(c.t("சரி, பணம் செலுத்தும் ஆப்களுக்காக நான் ஒதுங்க மாட்டேன்.",
                        "Okay, I won't step aside for payment apps any more."));
            } else if (STEP_ON.matcher(s).matches() || STEP_FOR.matcher(s).matches()) {
                PayGuardPrefs.setStepAside(ctx, true);
                c.reply(stepOnReply(c, ctx));
            } else if (STEP_STATUS.matcher(s).matches()) {
                boolean on = PayGuardPrefs.isStepAside(ctx);
                c.reply(on ? c.t("ஆம், பணம் செலுத்தும் ஆப் திறந்தால் நான் ஒதுங்குவேன்.",
                        "Yes. When a payment app opens, I step aside.")
                        : c.t("இல்லை, நான் ஒதுங்க மாட்டேன்.", "No. I don't step aside for payment apps."));
            } else if (MARK_PAY.matcher(s).matches()) {
                markCurrentApp(c, ctx);
            } else {
                c.reply(checklist(c, ctx, s));
            }
        } catch (RuntimeException e) {
            c.reply(c.t("மன்னிக்கவும், இப்போது முடியவில்லை.", "Sorry, I couldn't check that just now."));
        }
    }

    private String autoOnReply(Conversation c, Context ctx) {
        if (AutoReenable.available(ctx)) {
            return c.t("சரி. பணம் செலுத்தும் ஆப் மூடி ஐந்து வினாடிகளில் திரை வாசிப்பை நானே இயக்குவேன்.",
                    "Okay. A few seconds after the payment app closes, I'll turn screen reading back on myself.");
        }
        return c.t("சரி, ஆனால் இதற்கு கணினி வழியாக ஒரு முறை அனுமதியும், பயன்பாட்டு அணுகலும் தேவை. அதுவரை அறிவிப்பைத் தட்டுங்கள்.",
                "Okay, but it needs a one-time permission from a computer and Usage access. Until then, tap the notice. Say fix my permissions to see what is missing.");
    }

    private String stepOnReply(Conversation c, Context ctx) {
        boolean screenReading = AssistantAccessibilityService.isEnabled(ctx);
        if (!screenReading) {
            return c.t("சரி. பணம் செலுத்தும் ஆப் திறந்ததும் மைக்கை நிறுத்தி, மிதக்கும் பட்டனை மறைப்பேன்.",
                    "Okay. When a payment app opens, I pause the mic and hide the bubble. Screen reading is already off.");
        }
        return c.t("சரி. பணம் செலுத்தும் ஆப் திறந்ததும் என் திரை வாசிப்பை அணைப்பேன்; "
                        + "அறிவிப்பைத் தட்டினால் அது மீண்டும் ஆன் ஆகும்.",
                "Okay. When a payment app opens, I switch off my screen reading, and I'll post a notice. "
                        + "Tap it to turn screen reading back on.");
    }

    private String checklist(Conversation c, Context ctx, String s) {
        String app = appNamed(s);
        PayChecklist.Facts facts = PayGuard.facts(ctx, app);
        return PayChecklist.build(facts, c.tamil());
    }

    private void markCurrentApp(Conversation c, Context ctx) {
        String pkg = PayGuard.lastPackage();
        if (pkg == null) {
            c.reply(c.t("முதலில் அந்த ஆப்பைத் திறந்து வையுங்கள்.", "Open that app first, then tell me again."));
            return;
        }
        PayGuardPrefs.addUserPackage(ctx, pkg);
        c.reply(c.t("சரி, அந்த ஆப்பைப் பணம் செலுத்தும் ஆப்பாகச் சேர்த்தேன்.",
                "Okay, I'll treat that app as a payment app."));
    }

    /** The payment app the owner named, for the checklist's first words; null when none is named. */
    static String appNamed(String s) {
        if (NAMED_GPAY.matcher(s).find()) return "Google Pay";
        if (NAMED_PHONEPE.matcher(s).find()) return "PhonePe";
        if (NAMED_PAYTM.matcher(s).find()) return "Paytm";
        if (NAMED_BHIM.matcher(s).find()) return "BHIM";
        if (NAMED_CRED.matcher(s).find()) return "CRED";
        return null;
    }
}
