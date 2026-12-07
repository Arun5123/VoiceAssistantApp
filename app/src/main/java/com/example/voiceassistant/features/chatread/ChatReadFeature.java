package com.example.voiceassistant.features.chatread;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Reads a chat aloud. "Read this chat" reads the last messages of the WhatsApp / Telegram /
 * Messages chat on screen ("what did she say on WhatsApp" too); "read my WhatsApp chat with Ravi",
 * "read Ravi's chat" or "what did Ravi say on WhatsApp" opens that chat first. Then "Shall I reply?":
 * "yes", "tell him I'm coming" or "tell Ravi I'm coming" hand over to the usual send-message flow,
 * which asks before sending; "say that again" repeats. Needs Jarvis's Accessibility access; the screen
 * text never leaves the phone.
 */
public class ChatReadFeature implements Feature {
    private static final long OPEN_WAIT_MS = 2500;
    private static final long RETRY_WAIT_MS = 1500;
    private static final String[] WHATSAPP_PACKAGES = {"com.whatsapp", "com.whatsapp.w4b"};

    private static volatile Predicate<String> commandRunner;
    private static volatile Set<String> contactNames;
    private static volatile long contactNamesAt;
    private static final long NAMES_TTL_MS = 30 * 60 * 1000L;

    /**
     * How a follow-up command ("send a whatsapp message to Ravi") is run as if the user said it. By
     * default {@link VoiceAssistantService#submitText} (as missed/PhoneActions does); tests or the
     * integrator may replace it. When it can't run the command, Jarvis tells the user what to say.
     */
    public static void setCommandRunner(Predicate<String> runner) {
        commandRunner = runner;
    }

    private static Predicate<String> runner() {
        Predicate<String> r = commandRunner;
        return r != null ? r : VoiceAssistantService::submitText;
    }

    @Override
    public String id() {
        return "chatread";
    }

    @Override
    public boolean matches(String command) {
        return ChatCommand.matches(command);
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "read this chat" would otherwise read the whole screen; "chat with Ravi" isn't a notification read
    }

    @Override
    public void handle(Conversation c, String command) {
        ChatCommand.Request req = ChatCommand.parse(command);
        if (req == null) {
            c.reply(c.t("எந்த அரட்டையைப் படிக்க வேண்டும்?", "Which chat should I read? Say \"read this chat\" or \"read my WhatsApp chat with\" and a name."));
            return;
        }
        if (!AssistantAccessibilityService.isRunning()) {
            askForAccessibility(c);
            return;
        }
        if (req.thisChat) {
            readScreen(c, null, false, req.app, false);
            return;
        }
        if (req.app == ChatScreen.App.TELEGRAM) {
            c.reply(c.t("டெலிகிராம் அரட்டையை என்னால் திறக்க முடியாது. அதைத் திறந்து, \"இந்த அரட்டையைப் படி\" என்று சொல்லுங்கள்.",
                    "I can open WhatsApp chats only. Open the Telegram chat yourself, then say \"read this chat\"."));
            return;
        }
        if (!ContactHelper.hasPermission(c.context())) {
            c.reply(c.t("தொடர்புகளைப் பார்க்க அனுமதி தேவை. அமைப்புகளில் Contacts அனுமதியை இயக்குங்கள்.",
                    "I need the Contacts permission to find " + req.name + ". Turn it on in the app's Settings."));
            return;
        }
        findContact(c, req.name);
    }

    private static void askForAccessibility(Conversation c) {
        c.ask(c.t("அரட்டையைப் படிக்க ஜார்விஸுக்கு Accessibility அனுமதி தேவை. அமைப்புகளைத் திறக்கட்டுமா?",
                "To read a chat I need Jarvis's Accessibility access, and it's off. Shall I open the settings so you can turn it on?"), reply -> {
            if (c.isYes(reply)) {
                boolean opened;
                try {
                    c.context().startActivity(AssistantAccessibilityService.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    opened = true;
                } catch (RuntimeException e) {
                    opened = false;
                }
                c.launchAndEnd(opened, c.t("Installed apps-இல் ஜார்விஸைத் தேர்ந்து இயக்குங்கள்.",
                        "Turn on Jarvis there (it may be under Installed apps), then ask me again."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ "with Ravi": find and open

    private void findContact(Conversation c, String spoken) {
        Context app = c.context().getApplicationContext();
        new Thread(() -> {
            List<Contact> found;
            boolean unclear;
            try {
                String alias = ContactAliases.resolve(app, spoken);
                String query = alias != null ? alias : spoken;
                found = ContactHelper.findMatches(app, query, ConfigManager.getMinSimilarity(app));
                unclear = ContactHelper.isAmbiguous(app, query, found);
            } catch (RuntimeException e) { // a revoked permission or a contacts provider error must not crash the app
                found = java.util.Collections.emptyList();
                unclear = false;
            }
            List<Contact> matches = found;
            boolean ambiguous = unclear;
            MainThread.get().post(() -> {
                if (matches.isEmpty()) {
                    c.reply(c.t(spoken + " உங்கள் தொடர்புகளில் இல்லை.", "I couldn't find " + spoken + " in your contacts."));
                } else if (ambiguous) {
                    choose(c, matches.subList(0, Math.min(3, matches.size())));
                } else {
                    open(c, matches.get(0));
                }
            });
        }, "chatread-contact").start();
    }

    private void choose(Conversation c, List<Contact> options) {
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < options.size(); i++) {
            if (i > 0) names.append(i == options.size() - 1 ? c.t(" அல்லது ", " or ") : ", ");
            names.append(options.get(i).getName());
        }
        c.ask(c.t("யாருடைய அரட்டை? ", "Which one: ") + names + "?", reply -> {
            Contact picked = pick(reply, options);
            if (picked != null) {
                open(c, picked);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    /** "Ravi Kumar", "Kumar", "the second one". */
    static Contact pick(String reply, List<Contact> options) {
        String r = reply.toLowerCase(Locale.ROOT);
        String[] ordinals = {"first", "second", "third"};
        for (int i = 0; i < options.size() && i < ordinals.length; i++) if (r.contains(ordinals[i])) return options.get(i);
        Contact best = null;
        int bestScore = 0;
        for (Contact o : options) {
            int score = 0;
            for (String w : o.getName().toLowerCase(Locale.ROOT).split("\\s+")) {
                if (w.length() > 1 && r.matches(".*\\b" + java.util.regex.Pattern.quote(w) + "\\b.*")) score++;
            }
            if (score > bestScore) {
                best = o;
                bestScore = score;
            } else if (score == bestScore && score > 0) {
                best = null; // still a tie
            }
        }
        return best;
    }

    private void open(Conversation c, Contact contact) {
        String number = ChatNumbers.international(contact.getPhoneNumber(), ChatNumbers.DEFAULT_COUNTRY);
        String name = contact.getName();
        if (number == null) {
            c.reply(c.t(name + " எண் சரியாக இல்லை.", "I don't have a proper mobile number for " + name + "."));
            return;
        }
        c.progress(c.t(name + " உடனான வாட்ஸ்அப் அரட்டையைத் திறக்கிறேன்…", "Opening your WhatsApp chat with " + name + "…"),
                () -> MainThread.get().post(() -> {
                    if (!launchWhatsApp(c.context(), number)) {
                        c.reply(c.t("வாட்ஸ்அப் இந்த போனில் இல்லை.", "WhatsApp doesn't seem to be installed on this phone."));
                        return;
                    }
                    MainThread.get().postDelayed(() -> readScreen(c, name, true, ChatScreen.App.WHATSAPP, true), OPEN_WAIT_MS);
                }));
    }

    /** Opens the chat (nothing is typed or sent); false when WhatsApp isn't installed. */
    private static boolean launchWhatsApp(Context context, String number) {
        Uri uri = Uri.parse("https://api.whatsapp.com/send?phone=" + number);
        for (String pkg : WHATSAPP_PACKAGES) {
            try {
                context.startActivity(new Intent(Intent.ACTION_VIEW, uri).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (ActivityNotFoundException e) {
                // try WhatsApp Business next
            } catch (RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ reading the screen

    /**
     * Reads the screen on the main thread, parses it on a background thread (contact names mark
     * senders in group chats), then speaks. When Jarvis just opened the chat, an empty screen is
     * read once more after a short wait.
     */
    private void readScreen(Conversation c, String name, boolean opened, ChatScreen.App app, boolean retry) {
        Context context = c.context().getApplicationContext();
        List<String> texts;
        try {
            texts = Jarvis.screenText(context);
        } catch (RuntimeException e) { // the service went away mid-read
            texts = null;
        }
        List<String> shown = texts;
        new Thread(() -> {
            Set<String> known;
            try {
                known = names(context);
            } catch (RuntimeException e) {
                known = java.util.Collections.emptySet();
            }
            ChatScreen parsed;
            try {
                parsed = ChatParser.parse(shown, known, app);
            } catch (RuntimeException e) { // never let odd screen text crash the app from this thread
                parsed = ChatParser.parse(null, known, app);
            }
            ChatScreen screen = parsed;
            MainThread.get().post(() -> {
                if (retry && screen.messages.isEmpty() && !screen.notOnApp) {
                    MainThread.get().postDelayed(() -> readScreen(c, name, opened, app, false), RETRY_WAIT_MS);
                    return;
                }
                // The runner is called on the main thread (after "Okay." is spoken); false makes Jarvis say what to say instead.
                ChatReplyFlow.present(c, screen, name, opened, app, runner());
            });
        }, "chatread-parse").start();
    }

    /** Contact names, kept for half an hour (empty without the Contacts permission). */
    private static Set<String> names(Context context) {
        Set<String> cached = contactNames;
        if (cached != null && System.currentTimeMillis() - contactNamesAt < NAMES_TTL_MS) return cached;
        Set<String> out = new HashSet<>();
        if (ContactHelper.hasPermission(context)) {
            for (Contact contact : ContactHelper.loadContactsWithPhones(context)) {
                if (contact.getName() != null) out.add(contact.getName().trim());
            }
            contactNames = out;
            contactNamesAt = System.currentTimeMillis();
        }
        return out;
    }
}
