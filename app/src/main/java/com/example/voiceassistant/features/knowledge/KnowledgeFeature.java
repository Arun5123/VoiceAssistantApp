package com.example.voiceassistant.features.knowledge;

import com.example.voiceassistant.features.MainThread;
import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;

import com.example.voiceassistant.answers.AnswerEngine;
import com.example.voiceassistant.answers.SentenceRanker;
import com.example.voiceassistant.answers.SpokenText;
import com.example.voiceassistant.assist.ConversationLog;
import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "Tell me more" / "read the full article" about the last answer's subject (Wikipedia extract),
 * "what happened on this day" (Wikipedia feed), and "how's the air quality in Chennai" (Open-Meteo).
 */
public class KnowledgeFeature implements Feature {
    private static final MainThread MAIN = MainThread.get();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    /** Several requests in a row (search + extract, retries): give up and say so after this. */
    private static final long TIMEOUT_MS = 25_000;
    /** On-device translation of one piece of text; longer means the language pack is stuck downloading. */
    private static final long TRANSLATE_TIMEOUT_MS = 15_000;
    /** "Tell me more" continues the history list only shortly after it was read. */
    private static final long HISTORY_FOLLOW_UP_MS = 30 * 60_000L;
    /** An old last-known location is still the right city for air quality. */
    private static final long LOCATION_MAX_AGE_MS = 24 * 3600_000L;

    // Reading state; touched on the main thread only.
    private static String articleTitle;
    private static String articleTopic;
    private static List<String> articleSentences;
    private static int articleNext;
    private static List<HistoryEvents.Event> historyEvents;
    private static int historyNext;
    private static int historyMonth;
    private static int historyDay;
    private static boolean historyToday;
    private static String historyTopicSnapshot;
    private static long historyAt;
    private static boolean lastWasHistory;

    @Override
    public String id() {
        return "knowledge";
    }

    @Override
    public boolean matches(String command) {
        return KnowledgeIntent.parse(command).kind != KnowledgeIntent.Kind.NONE;
    }

    /** Early, so "events on this day" isn't taken by the calendar and "what day in history" by the date. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        KnowledgeIntent intent = KnowledgeIntent.parse(command);
        switch (intent.kind) {
            case MORE:
            case FULL_ARTICLE:
                more(c, intent);
                break;
            case ON_THIS_DAY:
                onThisDay(c, intent);
                break;
            case AIR_QUALITY:
                air(c, intent.topic, intent.yesNo);
                break;
            default:
                c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
        }
    }

    /** Speaks exactly once: the first of the result or the timeout wins. */
    private static final class Once {
        private boolean done;

        boolean claim() {
            if (done) return false;
            done = true;
            return true;
        }
    }

    private static Once withTimeout(Conversation c) {
        Once once = new Once();
        MAIN.postDelayed(() -> {
            if (once.claim()) {
                c.reply(c.t("மன்னிக்கவும், இணையத்திலிருந்து பதில் வர நேரமாகிறது. சிறிது நேரம் கழித்து முயற்சிக்கவும்.",
                        "Sorry, the internet is taking too long to answer. Please try again in a bit."));
            }
        }, TIMEOUT_MS);
        return once;
    }

    // ---------------------------------------------------------------- tell me more

    private void more(Conversation c, KnowledgeIntent intent) {
        boolean full = intent.kind == KnowledgeIntent.Kind.FULL_ARTICLE;
        String last = AnswerEngine.lastTopic();
        if (!full && intent.topic == null && lastWasHistory && historyEvents != null
                && System.currentTimeMillis() - historyAt < HISTORY_FOLLOW_UP_MS
                && Objects.equals(last, historyTopicSnapshot)) {
            speakHistory(c, true);
            return;
        }
        String topic = intent.topic != null ? intent.topic : last;
        if (topic == null && articleTitle != null) topic = articleTitle;
        if (topic == null) {
            c.reply(c.t("எதைப் பற்றி மேலும் சொல்ல வேண்டும் என்று தெரியவில்லை. முதலில் ஒரு கேள்வி கேளுங்கள், உதாரணமாக \"பாரதியார் யார்\".",
                    "I'm not sure what to tell you more about. Ask me a question first, like \"who was Bharathiyar\"."));
            return;
        }
        if (articleSentences != null && (topic.equalsIgnoreCase(articleTitle) || topic.equalsIgnoreCase(articleTopic))) {
            speakArticle(c, full, true);
            return;
        }
        boolean explicit = intent.topic != null;
        final String subject = topic;
        Context ctx = c.context();
        Once once = withTimeout(c);
        EXECUTOR.execute(() -> {
            KnowledgeClient.Article article = null;
            List<String> sentences = new ArrayList<>();
            int start = 0;
            try {
                article = KnowledgeClient.article(subject);
                if (article != null) {
                    sentences = SentenceRanker.sentences(article.text);
                    // Skip the lead the answer engine already read out.
                    if (!explicit) start = ArticleReader.startAfterSpoken(sentences, recentSpoken(ctx));
                }
            } catch (RuntimeException e) {
                article = null;
            }
            final KnowledgeClient.Article a = article;
            final List<String> s = sentences;
            final int from = start;
            MAIN.post(() -> {
                if (!once.claim()) return;
                if (a == null || s.isEmpty()) {
                    c.reply(c.t("மன்னிக்கவும், " + subject + " பற்றி விக்கிபீடியாவில் மேலும் தகவல் கிடைக்கவில்லை.",
                            "Sorry, I couldn't find anything more about " + subject + " on Wikipedia."));
                    return;
                }
                articleTitle = a.title;
                articleTopic = subject;
                articleSentences = s;
                articleNext = Math.min(from, s.size());
                // The lead was already heard and nothing else is left: read from the top rather than say "that's all".
                if (articleNext >= s.size()) articleNext = 0;
                speakArticle(c, full, false);
            });
        });
    }

    private static List<String> recentSpoken(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            List<ConversationLog.Line> lines = ConversationLog.lines(ctx);
            for (int i = lines.size() - 1; i >= 0 && out.size() < 6; i--) {
                if (!lines.get(i).fromUser) out.add(lines.get(i).text);
            }
        } catch (RuntimeException ignored) {
            // No log: start from the top.
        }
        return out;
    }

    /** Main thread. Reads the next chunk (or ~1500 characters) and advances the cursor. */
    private static void speakArticle(Conversation c, boolean full, boolean continuing) {
        lastWasHistory = false;
        List<String> s = articleSentences;
        if (articleNext >= s.size()) {
            c.reply(c.t("விக்கிபீடியாவில் " + articleTitle + " பற்றி இருப்பது இவ்வளவுதான்.",
                    "That's all Wikipedia has on " + articleTitle + "."));
            return;
        }
        int end = full ? ArticleReader.fullEnd(s, articleNext, ArticleReader.FULL_CHARS) : ArticleReader.chunkEnd(s, articleNext);
        String text = SpokenText.toSpeakable(ArticleReader.join(s, articleNext, end));
        articleNext = end;
        boolean remaining = end < s.size();
        boolean tamil = c.tamil();
        String title = articleTitle;
        String suffixEn = full && remaining ? " Say \"tell me more\" to keep going." : "";
        String suffixTa = full && remaining ? " தொடர \"மேலும் சொல்\" என்று சொல்லுங்கள்." : "";
        translateIfNeeded(text, tamil, translated -> {
            String lead = tamil
                    ? (continuing ? "மேலும், " : title + " பற்றி மேலும்: ")
                    : (continuing ? "Continuing. " : "Here's more about " + title + ". ");
            c.reply(lead + translated + (tamil ? suffixTa : suffixEn));
        });
    }

    private interface TextResult {
        void accept(String text);
    }

    /** Wikipedia text is read in the reply language: translated on the device when the scripts differ. */
    private static void translateIfNeeded(String text, boolean tamil, TextResult result) {
        if (TextMatcher.isMostlyTamil(text) == tamil) {
            result.accept(text);
            return;
        }
        // The language pack download can stall offline: fall back to the original text so we still answer once.
        Once once = new Once();
        MAIN.postDelayed(() -> {
            if (once.claim()) result.accept(text);
        }, TRANSLATE_TIMEOUT_MS);
        try {
            LanguageTools.translate(text, tamil, (translated, ok) -> MAIN.post(() -> {
                if (once.claim()) result.accept(ok && translated != null && !translated.trim().isEmpty() ? translated : text);
            }));
        } catch (RuntimeException e) {
            if (once.claim()) result.accept(text);
        }
    }

    // ---------------------------------------------------------------- on this day

    private void onThisDay(Conversation c, KnowledgeIntent intent) {
        boolean today = intent.month == 0;
        LocalDate now = LocalDate.now();
        int month = today ? now.getMonthValue() : intent.month;
        int day = today ? now.getDayOfMonth() : intent.day;
        Once once = withTimeout(c);
        EXECUTOR.execute(() -> {
            List<HistoryEvents.Event> events;
            try {
                events = HistoryEvents.readingOrder(KnowledgeClient.onThisDay(month, day));
            } catch (RuntimeException e) {
                events = new ArrayList<>();
            }
            final List<HistoryEvents.Event> list = events;
            MAIN.post(() -> {
                if (!once.claim()) return;
                if (list.isEmpty()) {
                    c.reply(c.t("மன்னிக்கவும், இப்போது வரலாற்றுத் தகவல்களைப் பெற முடியவில்லை.",
                            "Sorry, I couldn't get the history for that day right now."));
                    return;
                }
                historyEvents = list;
                historyNext = 0;
                historyMonth = month;
                historyDay = day;
                historyToday = today;
                speakHistory(c, false);
            });
        });
    }

    /** Main thread. Reads the next three events. */
    private static void speakHistory(Conversation c, boolean continuation) {
        boolean tamil = c.tamil();
        List<HistoryEvents.Event> all = historyEvents;
        if (historyNext >= all.size()) {
            lastWasHistory = false;
            c.reply(c.t(HistoryEvents.dateName(historyMonth, historyDay, true) + " பற்றி என்னிடம் இருப்பது இவ்வளவுதான்.",
                    "That's all I have for " + HistoryEvents.dateName(historyMonth, historyDay, false) + "."));
            return;
        }
        int end = Math.min(all.size(), historyNext + HistoryEvents.PER_TURN);
        List<HistoryEvents.Event> batch = new ArrayList<>(all.subList(historyNext, end));
        historyNext = end;
        lastWasHistory = true;
        historyTopicSnapshot = AnswerEngine.lastTopic();
        historyAt = System.currentTimeMillis();
        boolean remaining = end < all.size();
        String intro = HistoryEvents.intro(historyMonth, historyDay, historyToday, continuation, tamil);
        List<String> texts = new ArrayList<>();
        for (HistoryEvents.Event e : batch) texts.add(SpokenText.toSpeakable(e.text));
        translateAll(texts, 0, tamil, new ArrayList<>(), translated -> {
            StringBuilder sb = new StringBuilder(intro);
            for (int i = 0; i < batch.size(); i++) {
                sb.append(' ').append(HistoryEvents.line(batch.get(i).year, translated.get(i), tamil));
            }
            if (remaining) sb.append(tamil ? " மேலும் கேட்க \"மேலும் சொல்\" என்று சொல்லுங்கள்." : " Say \"tell me more\" for more.");
            c.reply(sb.toString());
        });
    }

    private interface ListResult {
        void accept(List<String> texts);
    }

    /** Translates one text at a time (ML Kit keeps sentence boundaries better than one joined blob). */
    private static void translateAll(List<String> in, int i, boolean tamil, List<String> out, ListResult done) {
        if (i >= in.size()) {
            done.accept(out);
            return;
        }
        translateIfNeeded(in.get(i), tamil, t -> {
            out.add(t);
            translateAll(in, i + 1, tamil, out, done);
        });
    }

    // ---------------------------------------------------------------- air quality

    private void air(Conversation c, String city, boolean yesNo) {
        Context ctx = c.context();
        String home = ConfigManager.getHomeCity(ctx);
        String named = city;
        double[] here = null;
        if (KnowledgeIntent.HOME.equals(city)) {
            named = home == null || home.trim().isEmpty() ? null : home.trim();
            if (named == null) {
                askCity(c, yesNo, c.t("உங்கள் ஊர் இன்னும் அமைக்கப்படவில்லை. எந்த நகரத்தின் காற்றுத் தரத்தைப் பார்க்கட்டும்?",
                        "Your home city isn't set yet. Which city should I check?"));
                return;
            }
        } else if (city == null) {
            here = lastKnownLocation(ctx);
            if (here == null && home != null && !home.trim().isEmpty()) named = home.trim();
            if (here == null && named == null) {
                askCity(c, yesNo, c.t("எந்த நகரத்தின் காற்றுத் தரத்தைப் பார்க்கட்டும்?",
                        "Which city should I check the air quality for?"));
                return;
            }
        }
        fetchAir(c, named, here, yesNo);
    }

    private void askCity(Conversation c, boolean yesNo, String question) {
        c.ask(question, reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            String r = reply == null ? "" : reply.trim().replaceAll("^(?:in |at |for |the city of )", "").trim();
            // Anything longer than a place name is a new command.
            if (r.isEmpty() || TextMatcher.wordCount(r) > 4) return false;
            String parsed = KnowledgeIntent.city("air quality in " + r.toLowerCase(java.util.Locale.ROOT));
            fetchAir(c, parsed == null || KnowledgeIntent.HOME.equals(parsed) ? r : parsed, null, yesNo);
            return true;
        });
    }

    private void fetchAir(Conversation c, String named, double[] here, boolean yesNo) {
        boolean tamil = c.tamil();
        Once once = withTimeout(c);
        EXECUTOR.execute(() -> {
            String place = null;
            KnowledgeClient.Air air = null;
            boolean placeFound = true;
            try {
                if (here != null) {
                    air = KnowledgeClient.airQuality(here[0], here[1]);
                } else {
                    KnowledgeClient.Place p = KnowledgeClient.geocode(named);
                    if (p == null) {
                        placeFound = false;
                    } else {
                        place = p.name;
                        air = KnowledgeClient.airQuality(p.lat, p.lon);
                    }
                }
            } catch (RuntimeException e) {
                air = null;
            }
            final String placeName = place;
            final KnowledgeClient.Air result = air;
            final boolean found = placeFound;
            MAIN.post(() -> {
                if (!once.claim()) return;
                if (!found) {
                    c.reply(c.t("மன்னிக்கவும், " + named + " என்ற இடம் கிடைக்கவில்லை.",
                            "Sorry, I couldn't find a place called " + named + "."));
                } else if (result == null) {
                    c.reply(c.t("மன்னிக்கவும், இப்போது காற்றுத் தரத் தகவலைப் பெற முடியவில்லை.",
                            "Sorry, I couldn't get the air quality right now. Please try again in a bit."));
                } else {
                    c.reply(AirQuality.reply(result.aqi, result.pm25, placeName, yesNo, tamil));
                }
            });
        });
    }

    /** The newest last-known fix from any provider, if location access is allowed and it's recent enough. */
    private static double[] lastKnownLocation(Context ctx) {
        boolean allowed = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!allowed) return null;
        try {
            LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return null;
            Location best = null;
            for (String provider : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
            if (best == null || System.currentTimeMillis() - best.getTime() > LOCATION_MAX_AGE_MS) return null;
            return new double[]{best.getLatitude(), best.getLongitude()};
        } catch (SecurityException e) {
            return null;
        }
    }
}
