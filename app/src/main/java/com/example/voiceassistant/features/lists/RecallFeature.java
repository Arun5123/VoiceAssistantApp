package com.example.voiceassistant.features.lists;

import com.example.voiceassistant.assist.ConversationLog;
import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.List;

/** "What did I ask you earlier", "what was my last question", "what did you say before". */
public class RecallFeature implements Feature {
    private static final int MAX_LINES = 3;

    @Override
    public String id() {
        return "recall";
    }

    @Override
    public boolean matches(String command) {
        return RecallParser.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        RecallParser.Kind kind = RecallParser.parse(command);
        List<RecallParser.Line> log = new ArrayList<>();
        for (ConversationLog.Line l : ConversationLog.lines(c.context())) log.add(new RecallParser.Line(l.fromUser, l.text));

        if (kind == RecallParser.Kind.YOUR_ANSWER) {
            String last = RecallParser.lastAssistantLine(log);
            if (last == null) {
                c.reply(c.t("இதற்கு முன் நான் எதுவும் சொல்லவில்லை.", "I haven't said anything before this."));
                return;
            }
            inReplyLanguage(c, last, text -> c.reply(c.t("நான் சொன்னது: ", "I said: ") + text));
            return;
        }
        List<String> lines = RecallParser.lastUserLines(log, MAX_LINES);
        if (lines.isEmpty()) {
            c.reply(c.t("இதற்கு முன் நீங்கள் எதுவும் கேட்கவில்லை.", "You haven't asked me anything before this."));
            return;
        }
        translateAll(c, lines, 0, new ArrayList<>(), done -> {
            StringBuilder sb = new StringBuilder();
            if (done.size() == 1) {
                sb.append(c.t("நீங்கள் கேட்டது: ", "You asked: ")).append(done.get(0)).append('.');
            } else {
                sb.append(c.t("உங்கள் கடைசி " + done.size() + " கேள்விகள், பழையது முதல்: ",
                        "Your last " + done.size() + " requests, oldest first: "));
                for (int i = 0; i < done.size(); i++) sb.append(i + 1).append(". ").append(done.get(i)).append(". ");
            }
            c.reply(sb.toString().trim());
        });
    }

    private interface TextDone {
        void done(String text);
    }

    private interface ListDone {
        void done(List<String> texts);
    }

    /** The log keeps lines as spoken; convert a Tamil line for an English reply and vice versa (on device). */
    private static void inReplyLanguage(Conversation c, String text, TextDone cb) {
        boolean isTamil = TextMatcher.isMostlyTamil(text);
        if (isTamil == c.tamil()) {
            cb.done(text);
            return;
        }
        LanguageTools.translate(text, c.tamil(), (out, ok) -> cb.done(out));
    }

    private static void translateAll(Conversation c, List<String> in, int i, List<String> out, ListDone cb) {
        if (i >= in.size()) {
            cb.done(out);
            return;
        }
        inReplyLanguage(c, in.get(i), text -> {
            out.add(text);
            translateAll(c, in, i + 1, out, cb);
        });
    }
}
