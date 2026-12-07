package com.example.voiceassistant.features.search;

import android.content.Context;

import com.example.voiceassistant.assist.ConversationLog;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.diary.Diary;
import com.example.voiceassistant.features.lists.MemoryStore;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.NotesStore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "What did I say about the car loan?", "search my notes for passport", "did I write anything about
 * Ravi's wedding": looks through notes, things Jarvis was asked to remember, the diary and past
 * requests, reads the best matches, and (with the on-device AI installed) sums them up.
 */
public class PersonalSearchFeature implements Feature {
    private static final Pattern ASK = Pattern.compile(
            "^(?:what did i (?:say|write|note|tell you|save|mention) about|search (?:my )?(?:notes|diary|memory|memories)(?: for| about)?|"
                    + "find (?:in )?my (?:notes|diary)(?: about| for)?|did i (?:write|say|note|save|mention) (?:anything )?about|"
                    + "what do i have (?:saved |noted )?about|anything in my notes about)\\s+(?:the |my )?(.+)$");

    @Override
    public String id() {
        return "search";
    }

    @Override
    public boolean matches(String command) {
        return ASK.matcher(command).matches();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "search ..." would otherwise go to Google, "my notes" to reading all notes
    }

    @Override
    public void handle(Conversation c, String command) {
        Matcher m = ASK.matcher(command);
        if (!m.matches()) return;
        String topic = m.group(1).replaceAll("[?.!]+$", "").trim();
        Context ctx = c.context().getApplicationContext();
        c.progress(c.t("உங்கள் குறிப்புகளில் தேடுகிறேன்...", "Looking through your notes and diary..."), null);
        new Thread(() -> {
            Map<String, List<String>> texts = new LinkedHashMap<>();
            texts.put("note", reversed(NotesStore.recent(ctx, 500)));
            texts.put("memory", MemoryStore.facts(ctx));
            texts.put("diary", Diary.texts(ctx));
            List<String> said = new ArrayList<>();
            for (ConversationLog.Line l : ConversationLog.lines(ctx)) if (l.fromUser && !ASK.matcher(l.text.toLowerCase()).matches()) said.add(l.text);
            texts.put("request", said);
            List<PersonalSearch.Hit> hits = PersonalSearch.search(topic, texts, 3);
            String summary = hits.size() >= 2 ? Jarvis.ai(ctx, "You summarise the user's own notes in one or two short spoken "
                    + "sentences, addressing them as 'you'. Use only what the notes say.", "Topic: " + topic + "\nNotes:\n" + join(hits)) : null;
            MainThread.get().post(() -> answer(c, topic, hits, summary));
        }, "personal-search").start();
    }

    private static void answer(Conversation c, String topic, List<PersonalSearch.Hit> hits, String summary) {
        if (hits.isEmpty()) {
            c.reply(c.t(topic + " பற்றி உங்கள் குறிப்புகளில் எதுவும் இல்லை.",
                    "I couldn't find anything about " + topic + " in your notes, diary or memories."));
            return;
        }
        if (summary != null && !summary.isEmpty()) {
            c.reply(summary);
            return;
        }
        StringBuilder sb = new StringBuilder(c.t(topic + " பற்றி கிடைத்தது: ", "Here's what I found about " + topic + ". "));
        for (PersonalSearch.Hit h : hits) {
            String from = "note".equals(h.source) ? "In a note: " : "memory".equals(h.source) ? "You asked me to remember: "
                    : "request".equals(h.source) ? "You once said: " : "";
            sb.append(from).append(h.text.replaceAll("[.!?]*$", "")).append(". ");
        }
        c.reply(sb.toString().trim());
    }

    private static List<String> reversed(List<String> newestFirst) {
        List<String> out = new ArrayList<>(newestFirst);
        java.util.Collections.reverse(out);
        return out;
    }

    private static String join(List<PersonalSearch.Hit> hits) {
        StringBuilder sb = new StringBuilder();
        for (PersonalSearch.Hit h : hits) sb.append("- ").append(h.text).append('\n');
        return sb.toString();
    }
}
