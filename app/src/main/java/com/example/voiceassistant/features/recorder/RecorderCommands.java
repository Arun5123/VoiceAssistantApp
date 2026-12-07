package com.example.voiceassistant.features.recorder;

import java.util.regex.Pattern;

/**
 * Recognises the recorder and long-dictation phrasings (English, already normalised). Phrases are
 * narrow on purpose: the built-in notes commands ("note down", "take a note", "read my notes") and
 * screen/call recording requests must not land here.
 */
public final class RecorderCommands {
    private RecorderCommands() {}

    public enum Action { RECORD, STOP_RECORDING, PLAY, STOP_PLAYBACK, LIST, DELETE_LAST, DELETE_ALL, DICTATE }

    // "voice note", "voice notes", "voice memo", "recording", "audio note" ...
    private static final String THING = "(?:voice (?:note|notes|memo|memos|recording|recordings)"
            + "|audio (?:note|notes|recording|recordings)|recording|recordings)";
    private static final String DET = "(?:(?:the|my|a|an|that) )?(?:(?:last|latest|recent|previous|newest) )?";

    // Play/delete must end at the thing itself, so "play the recording of bohemian rhapsody" (music)
    // or "delete the voice note from ravi" (someone's chat message) aren't taken.
    private static final String TAIL = "(?: (?:please|now|for me|again|sir))?$";

    private static final Pattern NOT_OURS = Pattern.compile("\\b(?:screen|call|calls|video|camera)\\b");

    private static final Pattern RECORD = Pattern.compile(
            "\\b(?:record (?:a |an |my )?(?:voice note|voice memo|audio note|memo|my voice|audio|voice)"
                    + "|(?:start|begin) (?:a |the )?(?:voice |audio )?recording"
                    + "|(?:open|start) (?:the )?voice recorder"
                    + "|(?:make|take|create) (?:a )?voice (?:note|memo))\\b");
    private static final Pattern STOP_RECORDING = Pattern.compile(
            "^(?:please )?(?:stop|end|finish) (?:the )?(?:voice |audio )?recording(?: now)?$");
    private static final Pattern PLAY = Pattern.compile(
            "^(?:please )?(?:can you )?(?:play|play back|playback|replay) " + DET + THING + TAIL
                    + "|^(?:please )?play " + DET + THING + " back" + TAIL);
    private static final Pattern STOP_PLAYBACK = Pattern.compile(
            "^(?:please )?(?:stop|pause) (?:playing )?(?:the )?(?:voice note|voice memo|playback)(?: now)?$");
    private static final Pattern LIST = Pattern.compile(
            "\\b(?:(?:list|show|read|tell me) (?:all )?(?:of )?(?:my |the )?(?:saved )?" + THING
                    + "|how many " + THING
                    + "|what " + THING + " do i have"
                    + "|do i have any " + THING
                    + "|^my voice (?:notes|memos|recordings)$)\\b");
    private static final Pattern DELETE_ALL = Pattern.compile(
            "\\b(?:delete|remove|erase|clear) all (?:of )?(?:my |the )?" + THING + "\\b"
                    + "|\\b(?:clear|delete|erase) (?:my |the )?voice (?:notes|memos|recordings)\\b");
    private static final Pattern DELETE_LAST = Pattern.compile(
            "^(?:please )?(?:delete|remove|erase|discard) " + DET + THING + TAIL);
    private static final Pattern DICTATE = Pattern.compile(
            "\\b(?:(?:take|make|write|start) a long note|^long note$|long dictation"
                    + "|(?:start|begin) (?:a )?dictation|dictation mode|dictate a (?:long )?note"
                    + "|let me dictate|i want to dictate)\\b");

    /** The action for this command, or null when it isn't a recorder command. */
    public static Action parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        if (DICTATE.matcher(c).find()) return Action.DICTATE;
        if (NOT_OURS.matcher(c).find()) return null;
        if (STOP_RECORDING.matcher(c).find()) return Action.STOP_RECORDING;
        if (STOP_PLAYBACK.matcher(c).find()) return Action.STOP_PLAYBACK;
        if (DELETE_ALL.matcher(c).find()) return Action.DELETE_ALL;
        if (DELETE_LAST.matcher(c).find()) return Action.DELETE_LAST;
        if (LIST.matcher(c).find()) return Action.LIST;
        if (PLAY.matcher(c).find()) return Action.PLAY;
        if (RECORD.matcher(c).find()) return Action.RECORD;
        return null;
    }
}
