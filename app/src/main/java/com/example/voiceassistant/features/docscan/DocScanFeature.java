package com.example.voiceassistant.features.docscan;

import android.content.Intent;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.vault.DocType;
import com.example.voiceassistant.utils.Conversation;

import java.util.regex.Pattern;

/** "Scan this to PDF", "make a PDF of this page", "scan this and save it": Google's on-phone document scanner. */
public class DocScanFeature implements Feature {
    private static final Pattern HOW_TO = Pattern.compile("^(?:how (?:to|do i|do you|can i|should i)|what is|what's|why|which)\\b");
    static final Pattern SCAN_PDF = Pattern.compile(
            "\\bpdf\\b.*\\b(?:scan|make|create|save)\\b|\\b(?:scan|make|create|save)\\b.*\\bpdf\\b"
                    + "|\\bscan\\b.*\\b(?:and|to)\\s+(?:save|keep|store)\\b|\\bdocument scan(?:ner)? to pdf\\b");

    @Override
    public String id() {
        return "docscan";
    }

    @Override
    public boolean matches(String command) {
        // "how to make a pdf" / "how do I convert word to pdf" are web questions.
        if (!SCAN_PDF.matcher(command).find() || HOW_TO.matcher(command).find()) return false;
        // "scan my PAN card and save it" goes to the document vault; "...to PDF" stays here.
        return command.contains("pdf") || DocType.fromCommand(command) == null;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // before the camera's "scan this document" (read aloud)
    }

    @Override
    public void handle(Conversation c, String command) {
        Intent scan = new Intent(c.context(), DocScanActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        boolean ok;
        try {
            c.context().startActivity(scan);
            ok = true;
        } catch (RuntimeException e) {
            ok = false;
        }
        c.launchAndEnd(ok, c.t("ஸ்கேனரைத் திறக்கிறேன். பக்கங்களை ஸ்கேன் செய்து 'Done' அழுத்துங்கள்.",
                "Opening the scanner. Scan your pages, then tap Done, and I'll save the PDF in Downloads."));
    }
}
