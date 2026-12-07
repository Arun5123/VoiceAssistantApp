package com.example.voiceassistant.features.callguard;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.assist.TextPolisher;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.autoreply.SpokenTime;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Polite auto-decline: for a while, Jarvis declines calls and texts the caller the user's words
 * once, then says who called when the time is up. Starting a window always needs a yes after the
 * read-back. What the user can say:
 * <ul>
 *   <li>"If anyone calls in the next hour, text them I'm in a meeting"</li>
 *   <li>"Decline calls till 5 except Amma", "reject calls for 30 minutes and tell them I'm driving"</li>
 *   <li>"Decline calls from everyone until 4" (unknown numbers too), "... without texting"</li>
 *   <li>"Stop declining", "take calls again", "am I declining calls?", "who did you decline?"</li>
 *   <li>While confirming: "yes", "no", "change the message to ...", "don't text them", "everyone"</li>
 * </ul>
 * Only contacts are covered unless the user says everyone; someone who calls twice within 3
 * minutes rings through.
 */
public class AutoDeclineFeature implements Feature {
    private static final Pattern CHANGE = Pattern.compile(
            "^(?:no,? )?(?:change (?:it|the message|the text) to|(?:text|tell) them|say|make it say|the message is) (.+?)(?: instead)?$");
    private static final Pattern NO_TEXT = Pattern.compile("\\b(?:don'?t text|no text|without (?:a )?(?:text|message)|just decline|don'?t message)\\b");
    private static final Pattern EVERYONE = Pattern.compile("\\b(?:everyone|everybody|unknown numbers too|include unknown(?: numbers)?|all numbers)\\b");
    private static final Pattern CONTACTS_ONLY = Pattern.compile("\\b(?:only contacts|contacts only|just (?:my )?contacts|only my contacts)\\b");

    @Override
    public String id() {
        return "autodecline";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return DeclineCommand.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        DeclineCommand cmd = DeclineCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("எவ்வளவு நேரம் அழைப்புகளை நிராகரிக்கணும்?", "Until when should I decline calls?"));
            return;
        }
        Context ctx = c.context();
        switch (cmd.kind) {
            case STOP:
                background(() -> {
                    String summary = CallGuard.stop(ctx, c.tamil());
                    main(() -> c.reply(summary == null
                            ? c.t("நான் இப்போது அழைப்புகளை நிராகரிக்கவில்லை.", "I wasn't declining calls.")
                            : c.t("சரி, அழைப்புகள் மீண்டும் ஒலிக்கும். ", "Okay, calls will ring again. ") + summary));
                });
                return;
            case STATUS:
                background(() -> {
                    DeclineSession s = CallGuard.session(ctx);
                    long now = System.currentTimeMillis();
                    main(() -> {
                        if (!s.isActive(now)) {
                            c.reply(c.t("நான் இப்போது அழைப்புகளை நிராகரிக்கவில்லை.", "I'm not declining calls right now."));
                            return;
                        }
                        c.reply(describe(c, s, now) + " " + s.summary(c.tamil()));
                    });
                });
                return;
            case START:
            default:
                start(c, cmd);
        }
    }

    // ------------------------------------------------------------------ starting a window

    private void start(Conversation c, DeclineCommand cmd) {
        Context ctx = c.context();
        long now = System.currentTimeMillis();
        long end;
        boolean spoken;
        if (cmd.window.isEmpty()) {
            end = now + 3_600_000L;
            spoken = false;
        } else {
            end = DeclineCommand.resolveEnd(cmd.window, now, CallGuard.tz());
            spoken = !cmd.window.matches(".*(?:hour|minute|min|hr).*");
        }
        if (end <= now) {
            c.ask(c.t("எப்போது வரை?", "Until when? For example, \"till 5\" or \"for an hour\"."), reply -> {
                String w = reply.toLowerCase(Locale.ROOT).trim().replaceFirst("^(?:until|till|for|for the next|in the next) ", "");
                long e = DeclineCommand.resolveEnd(w, System.currentTimeMillis(), CallGuard.tz());
                if (e <= System.currentTimeMillis()) {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி.", "Okay, I won't decline anything."));
                        return true;
                    }
                    return false;
                }
                prepare(c, cmd, e, !w.matches(".*(?:hour|minute|min|hr).*"));
                return true;
            });
            return;
        }
        prepare(c, cmd, end, spoken);
    }

    private void prepare(Conversation c, DeclineCommand cmd, long end, boolean untilSpoken) {
        Context ctx = c.context();
        String missing = missingPermission(c, !cmd.noText);
        if (missing != null) {
            c.reply(missing);
            return;
        }
        background(() -> {
            DeclineSession s = new DeclineSession();
            s.until = end;
            s.untilSpoken = untilSpoken;
            s.everyone = cmd.everyone;
            s.text = cmd.noText ? "" : DeclineCommand.callerText(cmd.text, TextPolisher::casual);
            s.exceptions.addAll(resolve(ctx, cmd.exceptions));
            boolean replacing = CallGuard.session(ctx).isActive(System.currentTimeMillis());
            main(() -> confirm(c, s, replacing));
        });
    }

    private void confirm(Conversation c, DeclineSession s, boolean replacing) {
        long now = System.currentTimeMillis();
        String q = (replacing ? c.t("இது இப்போதைய அமைப்பை மாற்றும். ", "This replaces the current one. ") : "")
                + plan(c, s, now) + c.t(" தொடங்கட்டுமா?", " Shall I start?");
        c.ask(q, reply -> {
            String r = reply.toLowerCase(Locale.ROOT).trim();
            if (NO_TEXT.matcher(r).find()) {
                s.text = "";
                confirm(c, s, replacing);
                return true;
            }
            Matcher m = CHANGE.matcher(r);
            if (m.matches()) {
                s.text = DeclineCommand.callerText(m.group(1), TextPolisher::casual);
                confirm(c, s, replacing);
                return true;
            }
            if (CONTACTS_ONLY.matcher(r).find()) {
                s.everyone = false;
                confirm(c, s, replacing);
                return true;
            }
            if (EVERYONE.matcher(r).find()) {
                s.everyone = true;
                confirm(c, s, replacing);
                return true;
            }
            if (c.isYes(reply)) {
                s.startedAt = System.currentTimeMillis();
                CallGuard.start(c.context(), s);
                c.reply(c.t("சரி, தொடங்கினேன். முடிந்ததும் யார் அழைத்தார்கள் என்று சொல்கிறேன்.",
                        "Done. I'll tell you who called when it ends. Say \"stop declining\" any time."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, தொடங்கவில்லை.", "Okay, I won't."));
                return true;
            }
            return false;
        });
    }

    /** "Until 5 PM I'll decline calls from your contacts, except Amma, and text them: "..." Unknown numbers will still ring." */
    static String plan(Conversation c, DeclineSession s, long now) {
        boolean ta = c.tamil();
        String when = s.untilSpoken ? SpokenTime.clock(s.until, CallGuard.tz(), ta) : minutes(s.until - now, ta);
        List<String> names = new ArrayList<>();
        for (DeclineSession.Person p : s.exceptions) if (!p.hidden) names.add(p.name);
        String except = names.isEmpty() ? "" : DeclineSession.join(names, ta);
        if (ta) {
            String who = s.everyone ? "எல்லா அழைப்புகளையும்" : "உங்கள் தொடர்புகளின் அழைப்புகளை";
            return (s.untilSpoken ? when + " வரை " : "அடுத்த " + when + " ") + who + " நிராகரிப்பேன்"
                    + (except.isEmpty() ? "" : ", " + except + " தவிர") + "."
                    + (s.text.isEmpty() ? " மெசேஜ் அனுப்ப மாட்டேன்." : " அவர்களுக்கு ஒருமுறை அனுப்புவேன்: \"" + s.text + "\". ஒவ்வொரு மெசேஜும் \"Sent by Jarvis, my automated assistant.\" என்று முடியும்.")
                    + (s.everyone ? "" : " தெரியாத எண்கள் வழக்கம்போல் ஒலிக்கும்.")
                    + " 3 நிமிடத்தில் மீண்டும் அழைப்பவர்களை ஒலிக்க விடுவேன்.";
        }
        String who = s.everyone ? "all calls" : "calls from your contacts";
        return (s.untilSpoken ? "Until " + when : "For the next " + when) + ", I'll decline " + who
                + (except.isEmpty() ? "" : " except " + except)
                + (s.text.isEmpty() ? ", without texting." : " and text each caller once: \"" + s.text + "\". Each text ends with: \"Sent by Jarvis, my automated assistant.\"")
                + (s.everyone ? "" : " Unknown numbers will still ring.")
                + " Anyone who calls twice within 3 minutes gets through.";
    }

    private static String describe(Conversation c, DeclineSession s, long now) {
        String until = SpokenTime.clock(s.until, CallGuard.tz(), c.tamil());
        return c.t(until + " வரை அழைப்புகளை நிராகரிக்கிறேன்.", "I'm declining " + (s.everyone ? "all calls" : "calls from your contacts")
                + " until " + until + ".");
    }

    private static String minutes(long ms, boolean ta) {
        long min = Math.max(1, Math.round(ms / 60_000.0));
        if (min % 60 == 0) {
            long h = min / 60;
            return ta ? h + " மணி நேரம்" : (h == 1 ? "hour" : h + " hours");
        }
        if (min > 60) {
            long h = min / 60, m = min % 60;
            return ta ? h + " மணி " + m + " நிமிடம்" : h + (h == 1 ? " hour " : " hours ") + m + " minutes";
        }
        return ta ? min + " நிமிடம்" : min + " minutes";
    }

    /** Why the window can't work, or null. Without the screening role, declining needs the answer-calls permission. */
    private static String missingPermission(Conversation c, boolean texting) {
        Context ctx = c.context();
        boolean role = CallGuard.hasScreeningRole(ctx);
        boolean answer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && granted(ctx, Manifest.permission.ANSWER_PHONE_CALLS);
        boolean callLog = granted(ctx, Manifest.permission.READ_CALL_LOG) && granted(ctx, Manifest.permission.READ_PHONE_STATE);
        if (!role && !(answer && callLog)) {
            return c.t("அழைப்புகளைப் பார்த்து நிராகரிக்க அனுமதி தேவை. Jarvis அமைப்புகளில் \"Allow feature permissions\" அழுத்துங்கள்.",
                    "I need permission to see and decline calls. Open Jarvis Settings and tap \"Allow feature permissions\", then ask me again.");
        }
        if (!granted(ctx, Manifest.permission.READ_CONTACTS)) {
            return c.t("யார் அழைக்கிறார்கள் என்று அறிய தொடர்புகள் அனுமதி தேவை.", "I need to read your contacts to know who's calling. Please allow Contacts in Jarvis Settings.");
        }
        if (texting && !granted(ctx, Manifest.permission.SEND_SMS)) {
            return c.t("மெசேஜ் அனுப்ப அனுமதி தேவை. அல்லது \"மெசேஜ் இல்லாமல் நிராகரி\" என்று சொல்லுங்கள்.",
                    "I need permission to send texts. Please allow SMS in Jarvis Settings, or say \"decline calls without texting\".");
        }
        return null;
    }

    private static boolean granted(Context ctx, String permission) {
        return ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED;
    }

    /** Spoken names -> people with their numbers ("Amma" through the saved nicknames). Background thread. */
    private static List<DeclineSession.Person> resolve(Context ctx, List<String> spoken) {
        List<DeclineSession.Person> out = new ArrayList<>();
        for (String name : spoken) {
            String query = name;
            try {
                String alias = ContactAliases.resolve(ctx, name);
                if (alias != null) query = alias;
            } catch (RuntimeException ignored) {
                // no nicknames saved yet
            }
            Contact contact = null;
            try {
                contact = ContactHelper.hasPermission(ctx) ? ContactHelper.findContactByName(ctx, query) : null;
            } catch (RuntimeException ignored) {
                // contacts unreadable: keep the name only
            }
            String display = name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
            // The name as the user says it ("Amma") in the read-back; the number does the matching.
            out.add(new DeclineSession.Person(display, contact == null ? "" : contact.getPhoneNumber()));
            if (contact != null && contact.getName() != null && !contact.getName().equalsIgnoreCase(display)) {
                out.add(new DeclineSession.Person(contact.getName(), "", true));
            }
        }
        return out;
    }

    private static void background(Runnable r) {
        new Thread(r, "auto-decline").start();
    }

    private static void main(Runnable r) {
        MainThread.get().post(r);
    }
}
