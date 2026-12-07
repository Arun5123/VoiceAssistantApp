package com.example.voiceassistant.features.whatsapp;

import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * "Mostly about Sunday's lunch": what a busy group chat is about, in a few words, from the
 * on-device language model. Time-boxed (a slow phone gets the latest lines instead), and an answer
 * is only used when its words actually appear in the chat, so the model can't invent a topic.
 */
final class GroupGist {
    private GroupGist() {}

    /** The on-device model (Jarvis.ai): an answer, or null when it isn't installed. Blocking. */
    interface Ai {
        String ask(String system, String prompt);
    }

    static final String SYSTEM = "You read a WhatsApp group chat and say what it is mostly about in at most six words, "
            + "for example: Sunday's lunch. Reply with only those words.";
    private static final int PROMPT_LINES = 12;
    private static final int MAX_WORDS = 8;
    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "about", "mostly", "the", "and", "for", "with", "this", "that", "from", "they", "their", "them", "some", "chat",
            "group", "talk", "talking", "discussion", "discussing", "plans", "plan", "planning", "everyone", "people", "messages",
            "message", "members", "today", "general", "things", "stuff", "conversation", "whatsapp"));
    private static final ExecutorService AI_THREAD = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "whatsapp-gist");
        t.setDaemon(true);
        return t;
    });

    /** The chat as the model sees it: "Priya: lunch at 1 on Sunday?" lines, newest last. */
    static String prompt(Chat group) {
        StringBuilder sb = new StringBuilder("Group: ").append(DigestSpeech.speakable(group.name)).append('\n');
        for (Line l : group.last(PROMPT_LINES)) {
            String text = DigestSpeech.say(l.text, false);
            if (text.isEmpty()) continue;
            sb.append(l.sender.isEmpty() ? "Someone" : DigestSpeech.speakable(l.sender)).append(": ").append(text).append('\n');
        }
        return sb.toString().trim();
    }

    /**
     * The model's answer as a short topic ("Sunday's lunch"), or null when it is empty, too long,
     * a refusal, or not grounded in the chat (none of its words appear there).
     */
    static String clean(String answer, Chat group) {
        if (answer == null) return null;
        String a = answer.trim();
        int newline = a.indexOf('\n');
        if (newline >= 0) a = a.substring(0, newline).trim();
        a = a.replaceAll("^[\"'“‘*\\s]+|[\"'”’*\\s]+$", "")
                .replaceAll("(?i)^(?:topic|answer|summary)\\s*:\\s*", "")
                .replaceAll("(?i)^(?:the (?:chat|group|conversation|messages?) (?:is|are) )?(?:mostly |mainly )?(?:about|regarding|on)\\s+", "")
                .replaceAll("[.!?;:,\\s]+$", "")
                .trim();
        if (a.isEmpty() || a.split("\\s+").length > MAX_WORDS) return null;
        String lower = a.toLowerCase(Locale.ROOT);
        if (lower.matches(".*\\b(?:sorry|cannot|can't|unable|as an ai|assistant|i don't|not sure|no topic)\\b.*")) return null;
        return grounded(a, group) ? a : null;
    }

    /** At least one real word of the topic ("lunch", "sunday") is in the chat. */
    static boolean grounded(String topic, Chat group) {
        StringBuilder all = new StringBuilder();
        for (Line l : group.lines) all.append(' ').append(l.text.toLowerCase(Locale.ROOT));
        String chat = all.toString();
        for (String w : topic.toLowerCase(Locale.ROOT).replaceAll("'s\\b", "").split("[^\\p{L}\\p{N}]+")) {
            if (w.length() < 4 || STOP_WORDS.contains(w)) continue;
            String stem = w.length() > 5 && w.endsWith("s") ? w.substring(0, w.length() - 1) : w;
            if (chat.contains(stem)) return true;
        }
        return false;
    }

    /**
     * Topics for these groups, asked one after another on the model's own thread, waiting at most
     * {@code budgetMs} in all. Groups the model didn't finish in time are simply left out. Call off
     * the main thread.
     */
    static Map<Chat, String> compute(List<Chat> groups, Ai ai, long budgetMs) {
        Map<Chat, String> out = new IdentityHashMap<>();
        if (groups.isEmpty() || ai == null) return out;
        Map<Chat, String> found = java.util.Collections.synchronizedMap(new IdentityHashMap<>());
        java.util.concurrent.Future<?> job = AI_THREAD.submit(() -> {
            for (Chat g : groups) {
                if (Thread.currentThread().isInterrupted()) return;
                String answer;
                try {
                    answer = ai.ask(SYSTEM, prompt(g));
                } catch (RuntimeException e) {
                    return;
                }
                if (answer == null) return; // not installed: no use asking for the others
                String topic = clean(answer, g);
                if (topic != null) found.put(g, topic);
            }
        });
        try {
            job.get(budgetMs, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            job.cancel(true); // the model keeps its own pace; whatever it finished is used
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException e) {
            // a failing model just means no topics
        }
        synchronized (found) {
            out.putAll(found);
        }
        return out;
    }
}
