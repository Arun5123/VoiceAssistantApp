package com.example.voiceassistant.assist;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import androidx.core.content.FileProvider;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * WhatsApp voice messages: recording one and sending it to a contact (after the user heard how
 * long it is and said "send"), and playing one that arrived (opens the chat and presses its play
 * button through the accessibility service).
 */
public final class WhatsAppVoice {
    private WhatsAppVoice() {}

    private static final String TAG = "WhatsAppVoice";
    /**
     * WhatsApp's own label for a voice note, alone ("🎤 Voice message (0:12)", "🎵 Audio", "குரல் செய்தி"),
     * maybe after a group sender ("Ravi: 🎤 Voice message (0:12)"). A text that only mentions audio
     * ("send me the audio file") is a text.
     */
    private static final Pattern VOICE_NOTE = Pattern.compile(
            "(?is)^(?:[^:\\n]{1,40}:\\s*)?(?:🎤|🎙\\uFE0F?|🎵|🔊)?\\s*(?:"
                    + "🎤.*|(?:voice message|voice note|audio|குரல் செய்தி|குரல் பதிவு|ஆடியோ)\\s*(?:\\(\\d{1,2}:\\d{2}\\))?\\s*)$");
    private static final Pattern LENGTH = Pattern.compile("\\((\\d{1,2}):(\\d{2})\\)");
    private static final Pattern SEND = TextMatcher.keywords("send", "send it", "அனுப்பு", "அனுப்புங்க");
    private static final Pattern PLAY = TextMatcher.keywords("play", "play it", "listen", "hear it", "ப்ளே", "கேட்க", "போட்டு காட்டு");
    private static final Pattern AGAIN = TextMatcher.keywords("again", "record again", "redo", "re record", "once more",
            "மீண்டும்", "திரும்ப");

    // ------------------------------------------------------------------ received voice notes

    public static boolean isVoiceNote(NotificationReaderService.Item item) {
        return (item.packageName.equals("com.whatsapp") || item.packageName.equals("com.whatsapp.w4b"))
                && isVoiceNoteText(item.text);
    }

    /** Whether a WhatsApp notification's text is a voice note's label. */
    static boolean isVoiceNoteText(String text) {
        return text != null && VOICE_NOTE.matcher(text.trim()).matches();
    }

    /** "🎤 Voice message (0:12)" -> 12; 0 when the length isn't shown. */
    public static int seconds(String text) {
        if (text == null) return 0;
        Matcher m = LENGTH.matcher(text);
        return m.find() ? Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2)) : 0;
    }

    /**
     * Opens the chat and presses play on the newest voice message, then runs {@code afterPlayed}
     * once it has had time to finish. Asks the user to tap it when it can't.
     */
    public static void playReceived(Conversation c, NotificationReaderService.Item item, int seconds, Runnable afterPlayed) {
        if (!AssistantAccessibilityService.isRunning()) {
            c.launchAndEnd(NotificationReaderService.open(item),
                    c.t("சாட்டைத் திறந்துள்ளேன். குரல் செய்தியின் ப்ளே பட்டனை அழுத்துங்கள். நானே இயக்க, அமைப்புகளில் ஜார்விஸ் அணுகல் (Accessibility) அனுமதியை இயக்குங்கள்.",
                            "I've opened the chat. Tap play on the voice message. To let me play voice messages for you, "
                                    + "turn on Jarvis under Accessibility in the app's Settings."));
            return;
        }
        if (!NotificationReaderService.open(item)) {
            c.reply(c.t("அந்த சாட்டைத் திறக்க முடியவில்லை.", "Sorry, I couldn't open that chat."));
            return;
        }
        c.progress(c.t("இயக்குகிறேன்...", "Playing it..."), null);
        AssistantAccessibilityService.playLatestVoiceNote(item.packageName, played -> {
            if (!played) {
                c.say(c.t("ப்ளே பட்டன் கிடைக்கவில்லை. குரல் செய்தியைத் தொட்டு இயக்குங்கள்.",
                        "I couldn't find the play button. Please tap the voice message to play it."), false, null);
                return;
            }
            // Stay quiet (and not listening) while it plays.
            MainThread.get().postDelayed(afterPlayed, (seconds > 0 ? seconds : 20) * 1000L + 1500);
        });
    }

    // ------------------------------------------------------------------ sending a voice message

    /** Records a voice message for {@code contact} and sends it on WhatsApp once the user says so. */
    public static void record(Conversation c, Contact contact, MessagingApps.App app) {
        VoiceClip.clearOld(c.context());
        c.progress(c.t("சரி. பீப் ஒலிக்குப் பிறகு " + contact.getName() + " அவர்களுக்கான செய்தியைச் சொல்லுங்கள். நீங்கள் பேசி முடித்ததும் நிறுத்துவேன்.",
                "Okay. Speak your message for " + contact.getName() + " after the beep. I'll stop when you go quiet."), () -> {
            boolean started = VoiceClip.record(c.context(), result -> onRecorded(c, contact, app, result));
            if (!started) {
                c.reply(c.t("மைக்ரோஃபோனைத் திறக்க முடியவில்லை.", "Sorry, I couldn't open the microphone."));
            }
        });
    }

    private static void onRecorded(Conversation c, Contact contact, MessagingApps.App app, VoiceClip.Result r) {
        if (!r.ok()) {
            if (!r.nothingHeard) {
                c.reply(c.t("மன்னிக்கவும், பதிவு செய்ய முடியவில்லை.", "Sorry, I couldn't record that."));
                return;
            }
            c.ask(c.t("எதுவும் கேட்கவில்லை. மீண்டும் முயலலாமா?", "I didn't hear anything. Shall we try again?"), reply -> {
                if (c.isYes(reply) || TextMatcher.contains(reply, AGAIN)) {
                    record(c, contact, app);
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, ரத்து செய்தேன்.", "Okay, cancelled."));
                    return true;
                }
                return false;
            });
            return;
        }
        review(c, contact, app, r);
    }

    private static void review(Conversation c, Contact contact, MessagingApps.App app, VoiceClip.Result r) {
        c.ask(c.t(contact.getName() + " அவர்களுக்கு " + r.seconds + " வினாடி குரல் செய்தி தயார். அனுப்பட்டுமா? கேட்க 'ப்ளே', மீண்டும் பதிவு செய்ய 'மீண்டும்' என்று சொல்லுங்கள்.",
                "Got it: a " + r.seconds + "-second voice message for " + contact.getName()
                        + ". Shall I send it? You can also say play it, or record again."), reply -> {
            if (TextMatcher.contains(reply, PLAY)) {
                c.progress(c.t("இதோ.", "Here it is."), () -> VoiceClip.play(r.file, () -> review(c, contact, app, r)));
            } else if (TextMatcher.contains(reply, AGAIN)) {
                //noinspection ResultOfMethodCallIgnored
                r.file.delete();
                record(c, contact, app);
            } else if (c.isNo(reply)) {
                //noinspection ResultOfMethodCallIgnored
                r.file.delete();
                c.reply(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't send it."));
            } else if (c.isYes(reply) || TextMatcher.contains(reply, SEND)) {
                // Decision 6 (conversation N4): the send needs this fresh, live yes; a replay or an expired question never sends.
                com.example.voiceassistant.utils.ConversationState.Permit permit =
                        com.example.voiceassistant.utils.ConversationState.get().permit("whatsapp.voice");
                if (permit == null || !permit.use()) {
                    c.reply(com.example.voiceassistant.utils.ConversationState.noPermitLine().in(c.tamil()));
                    return true;
                }
                send(c, contact, app, r.file);
            } else {
                return false;
            }
            return true;
        }, com.example.voiceassistant.utils.ConversationState.Spec.confirm("whatsapp.voice").onStop("சரி, அனுப்பவில்லை.", "Okay, I won't send it."));
    }

    private static void send(Conversation c, Contact contact, MessagingApps.App app, File file) {
        Context ctx = c.context();
        if (file == null || !file.isFile()) {
            c.reply(c.t("மன்னிக்கவும், பதிவு காணவில்லை. மீண்டும் பதிவு செய்யுங்கள்.", "Sorry, I lost that recording. Please record it again."));
            return;
        }
        String phone = contact.getPhoneNumber();
        try {
            Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".files", file);
            Intent i = new Intent(Intent.ACTION_SEND)
                    .setType(file.getName().endsWith(".ogg") ? "audio/ogg" : "audio/mp4")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .setPackage(app.packageName)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            // Goes straight to this person's chat instead of WhatsApp's contact picker.
            if (phone != null && !phone.trim().isEmpty()) {
                i.putExtra("jid", MessagingApps.internationalNumber(ctx, phone) + "@s.whatsapp.net");
            }
            i.setClipData(ClipData.newRawUri("", uri));
            ctx.startActivity(i);
        } catch (ActivityNotFoundException | IllegalArgumentException | SecurityException e) {
            Log.e(TAG, "Could not share the voice message: " + e.getMessage());
            c.reply(c.t(app.label(true) + " திறக்க முடியவில்லை.", "Sorry, I couldn't open " + app.english + "."));
            return;
        }
        if (!AssistantAccessibilityService.isRunning()) {
            c.say(c.t("குரல் செய்தியை " + app.label(true) + " இல் இணைத்துள்ளேன். அனுப்பு பட்டனை அழுத்துங்கள்.",
                    "I've attached the voice message in " + app.english + ". Please tap send."), false, null);
            return;
        }
        c.progress(c.t("அனுப்புகிறேன்...", "Sending it..."), null);
        AssistantAccessibilityService.pressSendWhenReady(app.packageName, sent -> c.say(sent
                        ? c.t(contact.getName() + " அவர்களுக்கு குரல் செய்தி அனுப்பப்பட்டது.", "Sent your voice message to " + contact.getName() + ".")
                        : c.t("அனுப்பு பட்டன் கிடைக்கவில்லை, நீங்களே அழுத்துங்கள்.", "I couldn't find the send button. Please tap it."),
                false, null));
    }
}
