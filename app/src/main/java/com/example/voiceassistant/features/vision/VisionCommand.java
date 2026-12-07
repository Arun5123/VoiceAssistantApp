package com.example.voiceassistant.features.vision;

import java.util.regex.Pattern;

/**
 * Decides whether an (English, normalized) utterance asks for the camera, and in which mode.
 * Pure Java so the phrase matching can be unit-tested.
 */
public final class VisionCommand {

    public enum Mode { CODES, TEXT, DOCUMENT, TRANSLATE }

    public final Mode mode;
    /** The user wants Tamil script read, which the on-device recogniser can't do. */
    public final boolean tamilScript;

    private VisionCommand(Mode mode, boolean tamilScript) {
        this.mode = mode;
        this.tamilScript = tamilScript;
    }

    // "q r", "q.r", "qr" all come out of the recogniser.
    private static final String CODE = "(?:q\\s?\\.?\\s?r\\b(?:\\s?codes?)?|bar\\s?codes?|upi\\s?(?:qr\\s?)?codes?|scanner)";
    private static final Pattern POLITE = Pattern.compile(
            "^(?:(?:hey\\s+)?jarvis\\s+|please\\s+|can you\\s+|could you\\s+|will you\\s+|would you\\s+|kindly\\s+)+");

    private static final Pattern SCAN_CODE = Pattern.compile(
            "\\b(?:scan|scanning|read|open|start|launch|use|check)\\b.*\\b" + CODE
                    + "|\\b(?:q\\s?\\.?\\s?r|bar\\s?code)\\s?(?:code\\s?)?scanner\\b"
                    + "|\\bscan\\s+(?:and|to)\\s+pay\\b|\\bscan\\s+(?:this|the|a|that)\\s+code\\b");

    private static final Pattern DOCUMENT = Pattern.compile(
            "\\b(?:read|scan)\\s+(?:out\\s+)?(?:this|the|that|a)\\s+(?:document|page|paper|letter|form|receipt|bill|newspaper|book page)\\b"
                    + "|\\bdocument\\s+scanner\\b");

    private static final String WRITING = "(?:text|sign|signs|signboard|sign board|board|name board|label|notice|poster|menu|banner|"
            + "card|writing|words)";

    private static final Pattern TRANSLATE = Pattern.compile(
            // Anchored at the end so "translate the text hello friends into tamil" (dictated words) stays with the translator.
            "\\btranslate\\s+(?:this|the|that|these)\\s+(?:\\w+\\s+)?" + WRITING
                    + "(?:\\s+(?:in|into|to)\\s+(?:tamil|english))?(?:\\s+for me)?(?:\\s+please)?$"
                    + "|\\btranslate\\s+what(?:'s|\\s+is)?\\s+written\\b"
                    + "|\\btranslate\\b.*\\b(?:camera|in front of me)\\b");

    private static final Pattern READ_TEXT = Pattern.compile(
            "\\bread\\s+(?:out\\s+|aloud\\s+)?(?:this|the|that|these)\\s+(?:\\w+\\s+)?" + WRITING + "\\b"
                    + "|\\bread\\s+(?:out\\s+)?what(?:'s|\\s+is)?\\s+written\\b"
                    + "|\\bread\\b.*\\b(?:with|using|from)\\s+(?:the\\s+|my\\s+)?camera\\b"
                    + "|\\bread\\b.*\\bin front of me\\b"
                    + "|^what does (?:this|that|the) " + WRITING + " say\\b"
                    + "|^what(?:'s|\\s+is) written (?:here|on (?:this|that|the))\\b"
                    + "|\\btext (?:reader|scanner)\\b");

    /** Things the camera can't be meant for; "read the text message" is the inbox, not OCR. */
    private static final Pattern NOT_OURS = Pattern.compile(
            "\\b(?:message|messages|sms|notification|notifications|email|emails|mail|inbox|notes|whatsapp|chat|news)\\b");

    /** "read the last text", "read the text from amma", "read that text" mean an SMS, not the camera. */
    private static final Pattern SMS_TEXT = Pattern.compile(
            "\\b(?:last|latest|new|recent|unread|incoming|my|his|her|their)\\s+texts?\\b|\\btexts?\\s+(?:from|by|sent)\\b"
                    + "|^read\\s+(?:out\\s+)?(?:the|that)\\s+texts?$|\\btexts\\b");

    private static final Pattern TAMIL_SCRIPT = Pattern.compile(
            "\\btamil\\s+(?:text|letters|script|writing|words|sign|signs|signboard|board|name board|notice|poster|label|"
                    + "document|page|newspaper|paper|book|menu|banner)\\b"
                    + "|\\b(?:written|printed)\\s+in\\s+tamil\\b|\\bfrom\\s+tamil\\b|\\btamil\\s+(?:to|into)\\s+english\\b");

    private static final Pattern INTO_TAMIL = Pattern.compile("\\b(?:in|into|to)\\s+tamil\\b");

    /** The parsed request, or null when the utterance isn't a camera command. */
    public static VisionCommand parse(String command) {
        if (command == null) return null;
        String c = POLITE.matcher(command.trim().toLowerCase()).replaceFirst("").trim();
        if (c.isEmpty()) return null;
        // "what is a qr code" / "how do barcodes work" are questions for the web answerer.
        if (c.matches("^(?:what is|what's|whats|what are|how do|how does|how to|why|who)\\b.*")
                && !READ_TEXT.matcher(c).find()) {
            return null;
        }
        boolean tamilScript = TAMIL_SCRIPT.matcher(c).find();

        if (NOT_OURS.matcher(c).find() || SMS_TEXT.matcher(c).find()) return null;
        if (TRANSLATE.matcher(c).find()) return new VisionCommand(Mode.TRANSLATE, tamilScript);
        if (SCAN_CODE.matcher(c).find() && !c.contains("document")) return new VisionCommand(Mode.CODES, false);
        if (DOCUMENT.matcher(c).find()) {
            return new VisionCommand(!tamilScript && INTO_TAMIL.matcher(c).find() ? Mode.TRANSLATE : Mode.DOCUMENT, tamilScript);
        }
        if (READ_TEXT.matcher(c).find()) {
            // "read this board in Tamil" means: translate what it says and read that.
            return new VisionCommand(!tamilScript && INTO_TAMIL.matcher(c).find() ? Mode.TRANSLATE : Mode.TEXT, tamilScript);
        }
        return null;
    }

    public static boolean matches(String command) {
        return parse(command) != null;
    }
}
