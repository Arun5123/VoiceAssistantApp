package com.example.voiceassistant.features.schedmsg;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.assist.TextPolisher;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Scheduled messages: Jarvis writes the message, reads it back, and sends it by itself at the time
 * the user chose (after their yes now), says it's sending, then posts a notification.
 * What the user can say:
 * <ul>
 *   <li>"Remind Ravi in 3 days about the payment"</li>
 *   <li>"Send Amma a message tomorrow at 9 saying good morning"</li>
 *   <li>"Message Ravi on Friday to follow up on the document", "WhatsApp Priya tonight that I'll be late"</li>
 *   <li>"Schedule a message to Ravi" (asks when and what)</li>
 *   <li>While confirming: "yes", "no", "change it to ...", "make it more polite", "in Tamil",
 *       "on SMS instead", "make it 6 pm"</li>
 *   <li>"What messages are scheduled?", "cancel the message to Ravi", "cancel all scheduled messages"</li>
 * </ul>
 * Early pass, so "remind Ravi ..." reaches it before the user's own reminders ("remind me ..." stays there).
 */
public class SchedMsgFeature implements Feature {
    private static final String TAG = "SchedMsgFeature";

    @Override
    public String id() {
        return "schedmsg";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return SchedMsgCommand.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        SchedMsgCommand cmd = SchedMsgCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (cmd.kind) {
            case LIST: list(c); break;
            case CANCEL: cancel(c, cmd.person); break;
            default: schedule(c, cmd); break;
        }
    }

    /** What is being put together. */
    private static final class Plan {
        String spoken = "";
        String person = "";
        String number = "";
        String app = "";
        long at = -1;
        SchedMsgCommand.Content kind = SchedMsgCommand.Content.NONE;
        String words = "";
        String text = "";
        boolean tamilText;
    }

    // ---------------------------------------------------------------- schedule

    private void schedule(Conversation c, SchedMsgCommand cmd) {
        Context ctx = c.context();
        Plan plan = new Plan();
        plan.spoken = cmd.person;
        plan.kind = cmd.content;
        plan.words = cmd.text;
        plan.app = cmd.app;
        plan.tamilText = c.tamil() && tamilOriginal(c);
        if (!cmd.when.isEmpty()) {
            plan.at = SchedWhen.resolve(cmd.when, System.currentTimeMillis());
            if (plan.at < 0) {
                c.reply(c.t("அந்த நேரம் புரியவில்லை, அல்லது அது கடந்துவிட்டது. உதாரணமாக \"நாளை காலை 9 மணிக்கு\" என்று சொல்லுங்கள்.",
                        "I couldn't work out that time, or it has already passed. Try something like \"tomorrow at 9\"."));
                return;
            }
        }
        background(() -> {
            Contact contact = findContact(ctx, cmd.person);
            List<MessagingApps.App> installed = MessagingApps.installed(ctx);
            ui(() -> {
                if (contact == null || contact.getPhoneNumber() == null || contact.getPhoneNumber().replaceAll("[^0-9]", "").length() < 6) {
                    String name = SchedMsgDraft.firstName(cmd.person);
                    c.reply(c.t(name + " உங்கள் தொடர்புகளில் எண்ணுடன் இல்லை. முதலில் அவரைச் சேமித்துவிட்டு மீண்டும் சொல்லுங்கள்.",
                            "I couldn't find " + name + " with a phone number in your contacts. Save them first, then ask me again."));
                    return;
                }
                plan.person = contact.getName();
                plan.number = contact.getPhoneNumber();
                if (plan.app.isEmpty()) plan.app = installed.contains(MessagingApps.App.WHATSAPP) ? "whatsapp" : "sms";
                if (!"sms".equals(plan.app) && !isInstalled(installed, plan.app)) {
                    String label = ScheduledMessage.appLabel(plan.app, c.tamil());
                    c.reply(c.t(label + " இந்த போனில் இல்லை.", label + " isn't installed on this phone."));
                    return;
                }
                next(c, plan);
            });
        });
    }

    /** Asks for whatever is still missing, then reads the message back. */
    private void next(Conversation c, Plan plan) {
        String name = SchedMsgDraft.firstName(plan.person);
        if (plan.at < 0) {
            c.ask(c.t(name + " அவர்களுக்கு எப்போது அனுப்ப வேண்டும்?", "When should I send it to " + name + "?"), reply -> {
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, I'll leave it."));
                    return true;
                }
                long at = SchedWhen.resolve(SchedMsgCommand.clean(reply), System.currentTimeMillis());
                if (at < 0) return false;
                plan.at = at;
                next(c, plan);
                return true;
            });
            return;
        }
        if (plan.kind == SchedMsgCommand.Content.NONE || plan.words.isEmpty()) {
            c.ask(c.t("மெசேஜில் என்ன சொல்ல வேண்டும்?", "What should the message say?"), reply -> {
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, I'll leave it."));
                    return true;
                }
                String words = spokenWords(c, reply);
                // BUG-B14-1 (P2): a feature's command said here is not the message; ask which it is first.
                if (Confirm.commandOrDraft(c, reply, words, w -> {
                    plan.kind = SchedMsgCommand.Content.SAY;
                    plan.words = w;
                    plan.text = "";
                    next(c, plan);
                })) return true;
                plan.kind = SchedMsgCommand.Content.SAY;
                plan.words = words;
                plan.text = "";
                next(c, plan);
                return true;
            });
            return;
        }
        if (plan.text.isEmpty()) plan.text = SchedMsgDraft.draft(plan.kind, plan.words, plan.person, plan.tamilText);
        confirm(c, plan);
    }

    private static final Pattern NEW_TEXT = Pattern.compile("^(?:no,? )?(?:change|make|edit) (?:it|the message|the text|that)(?: to say| say| to| into)? (.+)$"
            + "|^(?:no,? )?(?:say|write|just say) (.+?)(?: instead)?$");
    private static final Pattern APP_SWITCH = Pattern.compile("^(?:no,? )?(?:send it |use |do it )?(?:on|via|by|through|in|using)? ?(whatsapp|telegram|sms|signal|text message)(?: instead)?$");

    private void confirm(Conversation c, Plan plan) {
        Context ctx = c.context();
        String appTa = ScheduledMessage.appLabel(plan.app, true);
        String appEn = ScheduledMessage.appLabel(plan.app, false);
        String whenTa = SchedMsgs.when(plan.at, true);
        String whenEn = SchedMsgs.when(plan.at, false);
        c.ask(c.t(plan.person + " அவர்களுக்கு " + whenTa + ", " + appTa + "-இல் இந்த மெசேஜ்: \"" + plan.text + "\". திட்டமிடட்டுமா?",
                "Here's the message for " + plan.person + ", going " + whenEn + " on " + appEn + ": \"" + plan.text + "\". Shall I schedule it?"),
                reply -> {
                    String r = SchedMsgCommand.clean(reply);
                    Matcher m = NEW_TEXT.matcher(r);
                    if (m.matches()) {
                        String said = m.group(1) != null ? m.group(1) : m.group(2);
                        if (said.matches("(?:more )?(?:polite|formal|casual|friendly|shorter|in tamil|in english)")) {
                            restyle(c, plan, said);
                        } else {
                            plan.kind = SchedMsgCommand.Content.SAY;
                            plan.words = tamilOriginal(c) ? c.original().trim() : said;
                            plan.text = SchedMsgDraft.draft(plan.kind, plan.words, plan.person, plan.tamilText);
                        }
                        confirm(c, plan);
                        return true;
                    }
                    if (r.matches("(?:make it |write it |a bit |in )?(?:more )?(?:polite|formal|casual|friendly|tamil|english)(?: please)?")) {
                        restyle(c, plan, r);
                        confirm(c, plan);
                        return true;
                    }
                    Matcher a = APP_SWITCH.matcher(r);
                    if (a.matches()) {
                        plan.app = SchedMsgCommand.appName(a.group(1));
                        confirm(c, plan);
                        return true;
                    }
                    if (c.isNo(reply) && SchedWhen.resolve(r, System.currentTimeMillis()) < 0) {
                        c.reply(c.t("சரி, திட்டமிடவில்லை.", "Okay, I won't schedule it."));
                        return true;
                    }
                    if (c.isYes(reply)) {
                        save(c, plan);
                        return true;
                    }
                    long at = SchedWhen.resolve(r.replaceAll("^(?:no,? )?(?:change the time to|make it|send it|at a different time,?) ?", ""),
                            System.currentTimeMillis());
                    if (at > 0 && r.length() < 50) {
                        plan.at = at;
                        confirm(c, plan);
                        return true;
                    }
                    return false;
                });
    }

    private static void restyle(Conversation c, Plan plan, String how) {
        if (how.contains("tamil") || how.contains("english")) {
            plan.tamilText = how.contains("tamil");
            plan.text = SchedMsgDraft.draft(plan.kind, plan.words, plan.person, plan.tamilText);
        } else if (how.contains("polite") || how.contains("formal")) {
            plan.text = TextPolisher.polite(plan.text);
        } else {
            plan.text = TextPolisher.casual(plan.text);
        }
    }

    private void save(Conversation c, Plan plan) {
        Context ctx = c.context();
        ScheduledMessage m = new ScheduledMessage();
        m.person = plan.person;
        m.number = plan.number;
        m.app = plan.app;
        m.text = plan.text;
        m.at = plan.at;
        String whenTa = SchedMsgs.when(plan.at, true);
        String whenEn = SchedMsgs.when(plan.at, false);
        String note = warning(ctx, c, plan.app);
        background(() -> {
            SchedMsgs.add(ctx, m);
            ui(() -> c.reply(c.t("சரி, " + whenTa + " " + plan.person + " அவர்களுக்கு அனுப்பி, உங்களுக்குச் சொல்கிறேன்." + note,
                    "Done. I'll send it to " + plan.person + " " + whenEn + " and let you know." + note)));
        });
    }

    /** What could stop the send later, said now so the user can fix it. */
    private static String warning(Context ctx, Conversation c, String app) {
        if ("sms".equals(app)) {
            boolean granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
            return granted ? "" : c.t(" ஆனால் SMS அனுப்ப Jarvis-க்கு அனுமதி தேவை; அமைப்புகளில் அதை அனுமதியுங்கள்.",
                    " One thing: Jarvis needs permission to send SMS, so please allow it in Settings before then.");
        }
        if (!AssistantAccessibilityService.isRunning()) {
            return c.t(" ஆனால் Accessibility-இல் Jarvis-ஐ இயக்கினால்தான் அனுப்ப முடியும்.",
                    " One thing: please keep Jarvis's accessibility access on, or I can't send it.");
        }
        return c.t(" அப்போது போன் லாக் ஆக இருந்தால், திறந்தவுடன் அனுப்புவேன்.", " If the phone is locked then, I'll send it as soon as you unlock it.");
    }

    // ---------------------------------------------------------------- list and cancel

    private void list(Conversation c) {
        Context ctx = c.context();
        boolean ta = c.tamil();
        background(() -> {
            List<ScheduledMessage> all = SchedMsgs.load(ctx);
            all.sort((a, b) -> Long.compare(a.at, b.at));
            String text = SchedMsgText.list(all, ta, at -> SchedMsgs.when(at, ta));
            if (!all.isEmpty()) {
                text += ta ? " ஒன்றை நிறுத்த \"ரவிக்கான மெசேஜை ரத்து செய்\" என்று சொல்லுங்கள்." : " To stop one, say \"cancel the message to\" and the name.";
            }
            String out = text;
            ui(() -> c.reply(out));
        });
    }

    private void cancel(Conversation c, String person) {
        Context ctx = c.context();
        boolean ta = c.tamil();
        background(() -> {
            List<ScheduledMessage> all = SchedMsgs.load(ctx);
            List<ScheduledMessage> hits = person.isEmpty() ? all : ScheduledMessage.forPerson(all, person);
            hits.sort((a, b) -> Long.compare(a.at, b.at));
            String name = SchedMsgDraft.firstName(person);
            ui(() -> {
                if (hits.isEmpty()) {
                    c.reply(person.isEmpty() ? c.t("திட்டமிட்ட மெசேஜ்கள் எதுவும் இல்லை.", "You don't have any scheduled messages.")
                            : c.t(name + " அவர்களுக்கு திட்டமிட்ட மெசேஜ் எதுவும் இல்லை.", "There's no scheduled message to " + name + "."));
                    return;
                }
                String q;
                if (hits.size() == 1) {
                    ScheduledMessage m = hits.get(0);
                    q = c.t(m.person + " அவர்களுக்கு " + SchedMsgs.when(m.at, true) + " போக வேண்டிய \"" + m.text + "\" மெசேஜை ரத்து செய்யட்டுமா?",
                            "Cancel the message to " + m.person + " " + SchedMsgs.when(m.at, false) + ", \"" + m.text + "\"?");
                } else {
                    q = person.isEmpty()
                            ? c.t("எல்லா " + hits.size() + " திட்டமிட்ட மெசேஜ்களையும் ரத்து செய்யட்டுமா?", "Cancel all " + hits.size() + " scheduled messages?")
                            : c.t(name + " அவர்களுக்கு " + hits.size() + " மெசேஜ்கள் உள்ளன. எல்லாவற்றையும் ரத்து செய்யட்டுமா?",
                            "You have " + hits.size() + " messages scheduled for " + name + ". Cancel all of them?");
                }
                c.ask(q, reply -> {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I've kept it."));
                        return true;
                    }
                    if (!c.isYes(reply)) return false;
                    background(() -> {
                        int n = SchedMsgs.remove(ctx, hits);
                        ui(() -> c.reply(n == 1 ? c.t("ரத்து செய்தேன், அது அனுப்பப்படாது.", "Cancelled. It won't be sent.")
                                : c.t(n + " மெசேஜ்களை ரத்து செய்தேன்.", "Cancelled " + n + " messages.")));
                    });
                    return true;
                });
            });
        });
    }

    // ---------------------------------------------------------------- helpers

    /** Contacts lookup with the user's nicknames ("Amma" -> the saved contact). Background thread. */
    static Contact findContact(Context ctx, String spoken) {
        String query = spoken;
        try {
            String alias = ContactAliases.resolve(ctx, spoken);
            if (alias != null) query = alias;
        } catch (RuntimeException ignored) {
            // no nickname store yet
        }
        try {
            return ContactHelper.hasPermission(ctx) ? ContactHelper.findContactByName(ctx, query) : null;
        } catch (RuntimeException e) {
            Log.w(TAG, "Contact lookup failed", e);
            return null;
        }
    }

    private static boolean isInstalled(List<MessagingApps.App> installed, String app) {
        for (MessagingApps.App a : installed) {
            if (a.packageName != null && a.packageName.equals(packageOf(app))) return true;
        }
        return false;
    }

    private static String packageOf(String app) {
        ScheduledMessage m = new ScheduledMessage();
        m.app = app;
        return m.packageName();
    }

    private static boolean tamilOriginal(Conversation c) {
        String o = c.original();
        return o != null && o.matches("(?s).*[\\u0B80-\\u0BFF].*");
    }

    /** The user's words for the message: as spoken when in Tamil, else the English reply. */
    private static String spokenWords(Conversation c, String reply) {
        if (tamilOriginal(c)) return c.original().trim();
        return reply.trim().replaceAll("(?i)^(?:say|tell (?:him|her|them)|that) ", "");
    }

    private static void background(Runnable r) {
        new Thread(r, "schedmsg-feature").start();
    }

    private static void ui(Runnable r) {
        MainThread.get().post(r);
    }
}
