package com.example.voiceassistant.features.ai;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Ask the AI: write a birthday wish for my sister", "AI, give me three dinner ideas": the
 * on-phone language model, for open-ended requests the web search can't answer.
 */
public class AskAiFeature implements Feature {
    private static final Pattern ASK = Pattern.compile(
            "^(?:ask (?:the |my )?(?:offline |local |phone )?ai|(?:hey )?ai|use (?:the )?ai to|offline ai)\\b[:,\\s]*(.+)$");
    /** "download the AI", "install the offline AI model"; not "get me the latest AI news" (a web question). */
    private static final Pattern DOWNLOAD = Pattern.compile("^(?:please )?(?:download|install|get|set up|setup)(?: the| an| your)?"
            + " (?:on[- ]?device |offline |local |phone |jarvis )?(?:ai|a i|language model)(?: model)?(?: now| for me| please)?$");
    /** "turn on AI chat", "chat with the small brain", "turn off the offline AI chat": the model-chat switch (off by default). */
    private static final Pattern CHAT_SWITCH = Pattern.compile("^(?:please )?(?:(turn|switch) (on|off) (?:the )?(?:(?:offline |local |phone |small )?(?:ai|brain) chat|(?:ai|small brain) for chat(?:ting)?)"
            + "|(enable|disable) (?:the )?(?:(?:offline |local |phone |small )?(?:ai|brain) chat)"
            + "|(stop|start) (?:chatting|chat) with the (?:small brain|offline ai|local ai))$");
    private static final String SYSTEM = "You are Jarvis, a friendly personal voice assistant. Answer in 1 to 4 short sentences "
            + "of plain spoken English, with no lists, markdown or emojis.";

    @Override
    public String id() {
        return "ai";
    }

    @Override
    public boolean matches(String command) {
        return ASK.matcher(command).matches() || DOWNLOAD.matcher(command).matches() || CHAT_SWITCH.matcher(command).matches();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        Matcher sw = CHAT_SWITCH.matcher(command);
        if (sw.matches()) {
            String g = sw.group(2) != null ? sw.group(2) : sw.group(3) != null ? sw.group(3) : sw.group(4);
            boolean on = "on".equals(g) || "enable".equals(g) || "start".equals(g);
            AiPolicy.setChatEnabled(ctx, on);
            c.reply(on ? c.t("சரி, பேசும்போது சிறிய AI ஐப் பயன்படுத்துகிறேன். அது மெதுவாக இருக்கலாம்.",
                    "Okay. In friendly chat I may use the small on-phone brain. It can be slow, and I never use it for commands, health, money or family.")
                    : c.t("சரி, சிறிய AI அணைக்கப்பட்டது. விதிகள் மூலம் மட்டும் பேசுவேன்.", "Okay, the small brain is off. I'll chat with rules only."));
            return;
        }
        Matcher m = ASK.matcher(command);
        if (!LocalAi.isReady(ctx)) {
            offerDownload(c, ctx);
            return;
        }
        if (!m.matches()) {
            c.reply(c.t("ஆன்-டிவைஸ் AI ஏற்கனவே தயார்.", "The on-device AI is already installed. Say: ask the AI, and your question."));
            return;
        }
        String question = m.group(1);
        c.progress(c.t("யோசிக்கிறேன், சில வினாடிகள் ஆகும்...", "Thinking. This takes a few seconds on the phone..."), null);
        new Thread(() -> {
            String answer = LocalAi.generate(ctx, SYSTEM, question);
            MainThread.get().post(() -> c.reply(answer == null || answer.isEmpty()
                    ? c.t("மன்னிக்கவும், AI பதில் தரவில்லை.", "Sorry, the on-device AI couldn't answer that.")
                    : answer));
        }, "ask-ai").start();
    }

    private static void offerDownload(Conversation c, Context ctx) {
        if (LocalAi.isDownloading()) {
            c.reply(c.t("AI பதிவிறக்கம் நடந்துகொண்டிருக்கிறது.", "The on-device AI is still downloading. I'll tell you when it's ready."));
            return;
        }
        if (!LocalAi.onWifi(ctx)) {
            c.reply(c.t("ஆன்-டிவைஸ் AI சுமார் 550 MB. Wi-Fi இல் இருக்கும்போது கேளுங்கள்.",
                    "The on-device AI is a one-time 550 megabyte download. Ask me again when you're on Wi-Fi."));
            return;
        }
        c.ask(c.t("ஆன்-டிவைஸ் AI இன்னும் இல்லை. சுமார் 550 MB Wi-Fi இல் பதிவிறக்கட்டுமா?",
                "The on-device AI isn't installed yet. It's a one-time 550 megabyte download over Wi-Fi. Shall I download it?"), reply -> {
            if (c.isYes(reply)) {
                AiDownload.start(ctx);
                c.reply(c.t("பதிவிறக்குகிறேன். முடிந்ததும் சொல்கிறேன்.", "Downloading now. I'll let you know when it's ready."));
            } else if (c.isNo(reply)) {
                c.reply(c.t("சரி, பிறகு பார்க்கலாம்.", "Okay, maybe later."));
            } else {
                return false; // an unrelated reply is a new command, not a "no"
            }
            return true;
        });
    }
}
