package com.example.voiceassistant.features.recorder;

import com.example.voiceassistant.features.MainThread;
import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.NotesStore;

import java.io.File;
import java.time.ZoneId;
import java.util.List;

/**
 * Voice notes (record / play / list / delete audio clips kept on the phone) and long dictation into
 * the text notes. Consulted before the built-ins because "stop recording" would otherwise hit the
 * generic "stop" command; the phrases matched are narrow (see {@link RecorderCommands}).
 */
public class RecorderFeature implements Feature {
    private static final MainThread MAIN = MainThread.get();
    /** Give the speaker and the assistant's recognizer a moment to let go of the audio path. */
    private static final long MIC_HANDOFF_MS = 350;
    /** A dictation interrupted (e.g. the listening window closed) can be resumed for this long. */
    private static final long DRAFT_KEEP_MS = 30 * 60_000;

    private static String draft;
    private static long draftAt;

    @Override
    public String id() {
        return "recorder";
    }

    @Override
    public boolean matches(String command) {
        return RecorderCommands.parse(command) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        RecorderCommands.Action action = RecorderCommands.parse(command);
        if (action == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (action) {
            case RECORD: record(c); break;
            case STOP_RECORDING: stopRecording(c); break;
            case PLAY: play(c); break;
            case STOP_PLAYBACK: stopPlayback(c); break;
            case LIST: list(c); break;
            case DELETE_LAST: deleteLast(c); break;
            case DELETE_ALL: deleteAll(c); break;
            case DICTATE: dictate(c); break;
        }
    }

    // ------------------------------------------------------------------ recording

    private void record(Conversation c) {
        Context ctx = c.context().getApplicationContext();
        if (VoiceRecorder.isRecording()) {
            c.reply(c.t("ஏற்கனவே பதிவு செய்துகொண்டிருக்கிறேன்.", "I'm already recording."));
            return;
        }
        if (!VoiceRecorder.hasPermission(ctx)) {
            c.reply(c.t("பதிவு செய்ய மைக்ரோஃபோன் அனுமதி தேவை. Settings, Apps, Jarvis, Permissions-ல் Microphone-ஐ அனுமதியுங்கள்.",
                    "I need the microphone permission to record. Please allow it in Settings, Apps, Jarvis, Permissions."));
            return;
        }
        VoiceNotePlayer.stop();
        boolean tamil = c.tamil();
        // Suspend first, so the wake-word loop doesn't grab the microphone when this turn ends.
        VoiceAssistantService.suspendListening();
        c.say(c.t("இப்போது பதிவு செய்கிறேன். நீங்கள் பேசி முடித்ததும் நிறுத்துவேன்.",
                "Recording now. I'll stop when you go quiet."), false, () -> MAIN.postDelayed(() -> {
            if (!VoiceRecorder.start(ctx, tamil)) {
                VoiceAssistantService.resumeListening();
                VoiceAssistantService.announce(tamil ? "மன்னிக்கவும், மைக்ரோஃபோனைத் திறக்க முடியவில்லை."
                        : "Sorry, I couldn't open the microphone.");
            }
        }, MIC_HANDOFF_MS));
    }

    private void stopRecording(Conversation c) {
        VoiceRecorder.Result r = VoiceRecorder.stop(c.context(), SilenceDetector.Verdict.CONTINUE);
        if (r == null) {
            c.reply(c.t("இப்போது எதுவும் பதிவு செய்யவில்லை.", "I'm not recording anything right now."));
        } else {
            c.reply(r.message(c.tamil()));
        }
    }

    // ------------------------------------------------------------------ saved notes

    private static List<VoiceNoteNames.Note> notes(Context ctx) {
        File d = VoiceRecorder.dir(ctx);
        return VoiceNoteNames.sortedNotes(d.list());
    }

    private static String when(Conversation c, VoiceNoteNames.Note n) {
        long now = System.currentTimeMillis();
        return c.t(VoiceNoteNames.whenTa(n.startMillis, now, ZoneId.systemDefault()),
                VoiceNoteNames.whenEn(n.startMillis, now, ZoneId.systemDefault()));
    }

    private static String noNotes(Conversation c) {
        return c.t("இன்னும் குரல் குறிப்புகள் எதுவும் இல்லை.", "You don't have any voice notes yet.");
    }

    private void play(Conversation c) {
        Context ctx = c.context().getApplicationContext();
        if (VoiceRecorder.isRecording()) {
            c.reply(c.t("இப்போது பதிவு நடக்கிறது. முதலில் அதை நிறுத்துங்கள்.",
                    "I'm recording right now. Please stop the recording first."));
            return;
        }
        List<VoiceNoteNames.Note> list = notes(ctx);
        if (list.isEmpty()) {
            c.reply(noNotes(c));
            return;
        }
        VoiceNoteNames.Note n = list.get(0);
        File f = new File(VoiceRecorder.dir(ctx), n.fileName);
        boolean tamil = c.tamil();
        // Keep the wake-word loop from hearing the playback.
        VoiceAssistantService.suspendListening();
        c.say(c.t(when(c, n) + " பதிவு செய்த குரல் குறிப்பு.",
                "Here's your voice note from " + when(c, n) + "."), false, () -> MAIN.postDelayed(() -> {
            if (!VoiceNotePlayer.play(ctx, f)) {
                VoiceAssistantService.announce(tamil ? "மன்னிக்கவும், அதை இயக்க முடியவில்லை."
                        : "Sorry, I couldn't play it.");
            }
        }, MIC_HANDOFF_MS));
    }

    private void stopPlayback(Conversation c) {
        if (VoiceNotePlayer.stop()) {
            c.reply(c.t("நிறுத்திவிட்டேன்.", "Stopped."));
        } else {
            c.reply(c.t("எந்த குரல் குறிப்பும் இயங்கவில்லை.", "No voice note is playing."));
        }
    }

    private void list(Conversation c) {
        List<VoiceNoteNames.Note> list = notes(c.context());
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        c.reply(c.t(VoiceNoteNames.listTa(list, now, zone), VoiceNoteNames.listEn(list, now, zone)));
    }

    private void deleteLast(Conversation c) {
        Context ctx = c.context().getApplicationContext();
        List<VoiceNoteNames.Note> list = notes(ctx);
        if (list.isEmpty()) {
            c.reply(noNotes(c));
            return;
        }
        VoiceNoteNames.Note n = list.get(0);
        c.ask(c.t(when(c, n) + " பதிவு செய்த " + VoiceNoteNames.lengthTa(n.seconds) + " குரல் குறிப்பை அழிக்கட்டுமா?",
                "Delete your last voice note, " + VoiceNoteNames.lengthEn(n.seconds) + ", recorded "
                        + when(c, n) + "?"), reply -> {
            if (c.isYes(reply)) {
                VoiceNotePlayer.stop();
                boolean gone = new File(VoiceRecorder.dir(ctx), n.fileName).delete();
                c.reply(gone ? c.t("அழித்துவிட்டேன்.", "Deleted it.")
                        : c.t("மன்னிக்கவும், அழிக்க முடியவில்லை.", "Sorry, I couldn't delete it."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                return true;
            }
            return false;
        });
    }

    private void deleteAll(Conversation c) {
        Context ctx = c.context().getApplicationContext();
        List<VoiceNoteNames.Note> list = notes(ctx);
        if (list.isEmpty()) {
            c.reply(noNotes(c));
            return;
        }
        int count = list.size();
        c.ask(c.t(count + " குரல் குறிப்புகளையும் அழிக்கட்டுமா?",
                count == 1 ? "Delete your one voice note?" : "Delete all " + count + " voice notes?"), reply -> {
            if (c.isYes(reply)) {
                VoiceNotePlayer.stop();
                int deleted = 0;
                for (VoiceNoteNames.Note n : list) {
                    if (new File(VoiceRecorder.dir(ctx), n.fileName).delete()) deleted++;
                }
                c.reply(c.t(deleted + " குரல் குறிப்புகளை அழித்தேன்.",
                        "Deleted " + deleted + (deleted == 1 ? " voice note." : " voice notes.")));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, எதையும் அழிக்கவில்லை.", "Okay, I didn't delete anything."));
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ long dictation

    private void dictate(Conversation c) {
        String old = draft;
        if (old != null && !old.isEmpty() && System.currentTimeMillis() - draftAt < DRAFT_KEEP_MS) {
            c.ask(c.t("முடிக்காத ஒரு குறிப்பு உள்ளது: \"" + DictationText.firstSentence(old, 12)
                            + "\". அதையே தொடரட்டுமா?",
                    "You have an unfinished dictation starting \"" + DictationText.firstSentence(old, 12)
                            + "\". Shall I continue it?"), reply -> {
                if (c.isYes(reply)) {
                    nextChunk(c, old, 0, true);
                    return true;
                }
                if (c.isNo(reply)) {
                    draft = null;
                    nextChunk(c, "", 0, true);
                    return true;
                }
                return false;
            });
            return;
        }
        draft = null;
        nextChunk(c, "", 0, true);
    }

    /** One turn of the dictation loop: ask, append what was said, repeat until "done". */
    private void nextChunk(Conversation c, String soFar, int chunks, boolean first) {
        String prompt = first
                ? c.t("சொல்லுங்கள், கேட்கிறேன். முடிந்ததும் \"முடிந்தது\" என்று சொல்லுங்கள்.",
                        "Go ahead, I'm listening. Say done when you finish.")
                : c.t("சரி, தொடருங்கள்.", "Got it. Go on.");
        c.ask(prompt, reply -> {
            if (DictationText.isCancel(reply)) {
                draft = null;
                c.reply(c.t("சரி, அந்தக் குறிப்பைச் சேமிக்கவில்லை.", "Okay, I discarded that dictation."));
                return true;
            }
            if (DictationText.isDone(reply)) {
                finish(c, soFar);
                return true;
            }
            // Keep the words as spoken (Tamil stays Tamil); the English reply is only for control words.
            String spoken = c.original();
            if (spoken == null || spoken.trim().isEmpty()) spoken = reply;
            boolean last = DictationText.endsWithDone(reply);
            if (last) spoken = DictationText.stripTrailingDone(spoken);
            String text = DictationText.append(soFar, spoken);
            draft = text;
            draftAt = System.currentTimeMillis();
            if (last || chunks + 1 >= DictationText.MAX_CHUNKS) {
                finish(c, text);
            } else {
                nextChunk(c, text, chunks + 1, false);
            }
            return true;
        });
    }

    private void finish(Conversation c, String text) {
        draft = null;
        if (text == null || text.trim().isEmpty()) {
            c.reply(c.t("நீங்கள் எதுவும் சொல்லவில்லை, அதனால் குறிப்பு சேமிக்கவில்லை.",
                    "You didn't say anything, so I didn't save a note."));
            return;
        }
        NotesStore.add(c.context(), text);
        int words = DictationText.wordCount(text);
        String first = DictationText.firstSentence(text, 20);
        c.reply(c.t(words + " சொற்கள் கொண்ட குறிப்பைச் சேமித்தேன். அது இப்படித் தொடங்குகிறது: " + first,
                "Saved your note, " + words + " words. It starts: " + first));
    }
}
