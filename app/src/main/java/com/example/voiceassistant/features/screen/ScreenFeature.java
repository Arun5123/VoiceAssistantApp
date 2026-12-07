package com.example.voiceassistant.features.screen;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.List;
import java.util.regex.Pattern;

/**
 * "Read this screen", "summarise this page", "what's on my screen": reads the app in front through
 * the accessibility service (on the phone) and reads it aloud in parts, or gives a short summary.
 */
public class ScreenFeature implements Feature {
    /**
     * The screen, page or article in front of the user. "Read the message from Ravi" / "read my message" stay with the
     * message reader, and "read the article about cricket" / "summary of this week's news" are web questions.
     */
    private static final String END = "(?: (?:to|for) me| aloud| out loud| out| on (?:the|my) screen| please)*$";
    private static final Pattern READ = Pattern.compile(
            "\\bread (?:out )?(?:(?:this|the|my) (?:screen|page|article|post)|this (?:message|chat))" + END
                    + "|\\bwhat(?:'s| is) on (?:my|the|this) screen\\b"
                    + "|\\bread (?:it|this) (?:to|for) me\\b|\\bread (?:out )?(?:what'?s|what is) on (?:my|the) screen\\b");
    private static final Pattern SUMMARY = Pattern.compile(
            "\\b(?:summari[sz]e|summary of|sum up|give me the gist of|tldr)\\b(?: (?:the|this|my))? (?:screen|page|article|post|chat)" + END
                    + "|\\b(?:summari[sz]e|sum up|give me the gist of|tldr)(?: (?:of ))?(?: this| it)" + END
                    + "|\\bsummary of (?:this|it)" + END);
    private static final Pattern MORE = TextMatcher.keywords("continue", "more", "go on", "next", "yes", "keep going",
            "தொடர்", "இன்னும்");
    private static final int PART = 900;

    @Override
    public String id() {
        return "screen";
    }

    @Override
    public boolean matches(String command) {
        return READ.matcher(command).find() || SUMMARY.matcher(command).find();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        if (!AssistantAccessibilityService.isRunning()) {
            c.reply(c.t("திரையைப் படிக்க, அமைப்புகளில் ஜார்விஸ் அணுகல் (Accessibility) அனுமதியை இயக்குங்கள்.",
                    "To read your screen I need the Accessibility permission. Turn on Jarvis under Accessibility in the app's Settings."));
            return;
        }
        List<String> texts = AssistantAccessibilityService.screenText(c.context().getPackageName());
        if (texts == null && AssistantAccessibilityService.screenWasBlocked()) {
            c.reply(c.t("இது வங்கி, பணம் அல்லது கடவுச்சொல் ஆப். அதன் திரையை நான் ஒருபோதும் படிப்பதில்லை.",
                    "That's a banking, payment or password app. I never read those screens."));
            return;
        }
        if (texts == null) {
            c.reply(c.t("திரையில் படிக்க எதுவும் இல்லை.", "I can't see any text on the screen. Open the page first, then ask me."));
            return;
        }
        String all = ScreenText.join(texts);
        if (SUMMARY.matcher(command).find()) {
            String summary = ScreenText.summary(all, 3);
            c.reply(summary.isEmpty() ? c.t("சுருக்கம் தர போதுமான உரை இல்லை.", "There isn't enough text on the screen to summarise.")
                    : c.t("சுருக்கம்: ", "Here's the gist: ") + summary);
            return;
        }
        readFrom(c, all, 0);
    }

    private void readFrom(Conversation c, String text, int start) {
        int end = ScreenText.cut(text, start, PART);
        String part = text.substring(start, end).trim();
        if (end >= text.length()) {
            c.reply(part);
            return;
        }
        c.ask(part + c.t(" ... தொடரட்டுமா?", " ... Shall I continue?"), reply -> {
            if (TextMatcher.contains(reply, MORE) && !c.isNo(reply)) {
                readFrom(c, text, end);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }
}
