package com.example.voiceassistant.answers;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.honesty.Feed;
import com.example.voiceassistant.features.honesty.Freshness;
import com.example.voiceassistant.features.honesty.Sources;
import com.example.voiceassistant.features.honesty.WikiGate;
import com.example.voiceassistant.utils.ConfigManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * Answers free-form questions without any paid API, by asking free public sources in turn:
 * on-device maths and unit conversion, exchange rates, Open-Meteo weather, Google News RSS,
 * Wikidata facts and Wikipedia text. Remembers the last subject so follow-ups like
 * "how old is he?" work, and the last answered question so "and Kerala?" works.
 *
 * Short or loosely worded questions are rewritten first ({@link QueryRewriter}): "modi age" is
 * asked as "How old is modi?", then as spoken, then as keywords, until one finds an answer.
 */
public class AnswerEngine {
    private static final String TAG = "AnswerEngine";
    /** No new search attempt starts after this long. */
    private static final long BUDGET_MS = 12_000;
    /** The caller hears "nothing found" after this long even if a slow request is still running. */
    private static final long HARD_LIMIT_MS = 14_000;

    public interface Callback {
        /**
         * Main thread. answer is null when nothing reliable was found. inReplyLanguage is false
         * for English text (Wikipedia, headlines) that must be translated for Tamil replies.
         */
        void onAnswer(String answer, boolean inReplyLanguage);

        /**
         * Nothing was found AND an encyclopedia article was held back by the sanity gate (a disambiguation page, or an article
         * that shares next to no words with the question): the caller should say "I'm not sure, shall I search Google?"
         * ({@link WikiGate#ask}). The default is the plain "nothing found" path.
         */
        default void onUnsure() {
            onAnswer(null, true);
        }

        void onOffline();
    }

    private final Context context;
    // One thread per question: a slow source (rate limit, weak signal) must not hold up the next one.
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile String lastSubject;
    /** The last subject any answer was about (for "tell me more" style follow-ups). */
    private static volatile String lastTopic;
    private volatile String lastPerson;
    /** The last question that found an answer (as searched), and its main subject as worded there. */
    private volatile String lastQuestion;
    private volatile String lastEntity;
    /** Set once the current question's answer (or "nothing found") was delivered (main thread). */
    private AtomicBoolean current;
    /** State of the question being answered on the current worker thread. */
    private final ThreadLocal<Run> run = ThreadLocal.withInitial(Run::new);
    /**
     * Responses already fetched for the current question (null for a failed request): the
     * rewritten forms of one question often need the same pages, and asking a rate-limited
     * service again only makes it slower.
     */
    private static final ThreadLocal<Map<String, String>> FETCHED = ThreadLocal.withInitial(HashMap::new);
    private static final String FAILED = "\0failed";

    private static final class Run {
        /** Set by sources that phrase their answer in the reply language (weather, facts, currency). */
        boolean phrasedInReplyLanguage;
        /** The attempt's question after pronouns were resolved. */
        String resolvedQuestion;
        /** No new source is asked after this time. */
        long deadline;
        /** Wikidata labels fetched for this question, by "lang:Qid". */
        final Map<String, String> labels = new HashMap<>();
        /** The conversation's context when the question was asked, for "how old is he?". */
        String contextSubject;
        String contextPerson;
        /**
         * What this attempt's answer is about. Kept here and only made the conversation's context
         * once the answer is actually delivered: a search that was given up on or replaced by a
         * newer question must not change what "he" or "it" means.
         */
        String subject;
        String person;
        String topic;
        /** The attempt reuses the last question with a new subject ("and madurai"): it may be a wrong guess. */
        boolean followUp;
        /** The answer only says nothing was found ("I couldn't find a place called ..."): try the other wordings first. */
        boolean weak;
        /** An encyclopedia article was held back by {@link WikiGate} for this question. */
        boolean unsure;
        /** A source's refresh failed and its last good copy was used: when it was read (0 = not the case) and from where. */
        long keptAt;
        String keptSource = "";
        /** The question as asked is a how-to ("how do I make tea"): an encyclopedia article is not its answer. */
        boolean howTo;
    }

    public AnswerEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Questions answerable instantly on the device (maths, units); null otherwise. */
    public static String answerOffline(String question) {
        String calc = Calculator.evaluate(question);
        if (calc != null) return calc;
        return UnitConverter.convert(question);
    }

    /** The Wikipedia/Wikidata subject of the most recent answer, or null. */
    public static String lastTopic() {
        return lastTopic;
    }

    public void resetContext() {
        lastSubject = null;
        lastPerson = null;
        lastQuestion = null;
        lastEntity = null;
    }

    /**
     * @param question in English (the caller translates Tamil speech first); all searches use it
     * @param tamil    reply language: structured answers are phrased in Tamil directly
     */
    public void answer(String question, boolean tamil, Callback callback) {
        if (executor.isShutdown()) return;
        // BUG-33: a card or login secret never goes to a web search, whoever asks (belt and braces: the router refuses first).
        if (com.example.voiceassistant.utils.Secrets.isSecret(question)) {
            main.post(callback::onOffline);
            return;
        }
        if (!isOnline()) {
            main.post(callback::onOffline);
            return;
        }
        // A newer question replaces any still running: its late answer must not be spoken.
        if (current != null) current.set(true);
        AtomicBoolean delivered = new AtomicBoolean();
        current = delivered;
        Runnable giveUp = () -> {
            if (delivered.compareAndSet(false, true)) {
                Log.w(TAG, "No answer within " + HARD_LIMIT_MS + " ms");
                callback.onAnswer(null, true);
            }
        };
        main.postDelayed(giveUp, HARD_LIMIT_MS);
        // The context this question is asked in, read here on the main thread.
        final String priorQuestion = lastQuestion;
        final String priorEntity = lastEntity;
        final String priorSubject = lastSubject;
        final String priorPerson = lastPerson;
        executor.execute(() -> {
            Found found = null;
            Found weak = null;
            Run r = run.get();
            r.deadline = SystemClock.elapsedRealtime() + BUDGET_MS;
            r.labels.clear();
            r.contextSubject = priorSubject;
            r.contextPerson = priorPerson;
            FETCHED.get().clear();
            r.howTo = QueryRewriter.isHowTo(question);
            r.unsure = false;
            List<String> attempts = QueryRewriter.variants(question, priorQuestion, priorEntity);
            String followUp = QueryRewriter.followUp(question, priorQuestion, priorEntity);
            for (String attempt : attempts) {
                // Out of time, or the caller already heard "nothing found": free the thread for the next question.
                if (SystemClock.elapsedRealtime() >= r.deadline || delivered.get()) break;
                Log.i(TAG, "Searching: " + com.example.voiceassistant.utils.Redactor.text(attempt));
                r.phrasedInReplyLanguage = false;
                r.resolvedQuestion = attempt;
                r.subject = null;
                r.person = null;
                r.topic = null;
                r.followUp = attempt.equals(followUp);
                r.weak = false;
                String a = null;
                try {
                    a = answerBlocking(attempt, tamil);
                } catch (Exception e) {
                    Log.e(TAG, "Answer failed", e);
                }
                if (a == null || a.trim().isEmpty()) continue;
                Found f = new Found(a, r.phrasedInReplyLanguage || !tamil, r);
                if (!r.weak) {
                    found = f;
                    break;
                }
                if (weak == null) weak = f;
            }
            FETCHED.get().clear();
            final Found best = found != null ? found : weak;
            final boolean unsure = r.unsure;
            main.post(() -> {
                main.removeCallbacks(giveUp);
                if (!delivered.compareAndSet(false, true)) return;
                if (best == null || best.text.isEmpty()) {
                    if (unsure) callback.onUnsure();
                    else callback.onAnswer(null, true);
                    return;
                }
                // Only an answer the user actually hears becomes the context for "and kerala?" and "he".
                lastQuestion = best.question;
                lastEntity = QueryRewriter.entityOf(best.question);
                if (best.subject != null) lastSubject = best.subject;
                if (best.person != null) lastPerson = best.person;
                // BUG-20: the topic belongs to the answer that produced it. An answer without one (weather, news, a how-to) clears it,
                // so a later reply is never offered "hear more about <an older answer's topic>".
                lastTopic = best.topic;
                callback.onAnswer(best.text, best.inReplyLanguage);
            });
        });
    }

    /** An attempt's answer with what it was about (committed as context only when delivered). */
    private static final class Found {
        final String text;
        final boolean inReplyLanguage;
        final String question;
        final String subject;
        final String person;
        final String topic;

        Found(String answer, boolean inReplyLanguage, Run r) {
            this.text = SpokenText.toSpeakable(answer);
            this.inReplyLanguage = inReplyLanguage;
            this.question = r.resolvedQuestion;
            this.subject = r.subject;
            this.person = r.person;
            this.topic = r.topic;
        }
    }

    private boolean outOfTime() {
        return SystemClock.elapsedRealtime() >= run.get().deadline;
    }

    /** {@link Http#get} once per URL per question. */
    private static String fetch(String url) {
        Map<String, String> fetched = FETCHED.get();
        String known = fetched.get(url);
        if (known != null) return known.equals(FAILED) ? null : known;
        String body = Feed.get(Sources.of(url), url);
        fetched.put(url, body == null ? FAILED : body);
        return body;
    }

    /**
     * Like {@link #fetch} for a source whose last good copy may be spoken (rates, weather, news): at most {@code maxAgeMs} old,
     * else read again; when the read fails the last good copy, remembered in the run so the answer says when it is from.
     */
    private static String fetchKept(String source, String url, long maxAgeMs, Run r) {
        Feed.Reply reply = Feed.fetch(source, url, maxAgeMs, true);
        if (reply == null) return null;
        if (reply.stale) {
            r.keptAt = reply.at;
            r.keptSource = source;
        }
        return reply.body;
    }

    /** " I couldn't refresh the weather, this is from yesterday 5:30 pm." when the answer came from a last good copy. */
    private static String keptNote(Run r, boolean tamil) {
        if (r.keptAt <= 0) return "";
        String when = Freshness.asOf(r.keptAt, System.currentTimeMillis(), tamil);
        return tamil ? " புதுப்பிக்க முடியவில்லை; இது " + when + " (" + r.keptSource + ")."
                : " I couldn't refresh it, so this is the last good copy, " + when + ", from " + r.keptSource + ".";
    }

    private interface Source {
        String answer() throws Exception;
    }

    /** One failing source (timeout, rate limit, odd JSON) must not stop the others. */
    private static String attempt(String name, Source source) {
        try {
            return source.answer();
        } catch (Exception e) {
            Log.w(TAG, name + " failed: " + com.example.voiceassistant.utils.Redactor.error(e));
            return null;
        }
    }

    private String answerBlocking(String rawQuestion, boolean tamil) {
        QueryParsers.CurrencyQuery currency = QueryParsers.parseCurrency(rawQuestion);
        if (currency != null) {
            String a = attempt("currency", () -> currencyAnswer(currency, tamil));
            if (a != null) return phrased(a);
        }
        if (QueryParsers.isWeatherQuestion(rawQuestion)) {
            run.get().keptAt = 0;
            String w = attempt("weather", () -> weatherAnswer(rawQuestion, tamil));
            return phrased(w == null ? null : w + keptNote(run.get(), tamil));
        }
        if (QueryParsers.isNewsRequest(rawQuestion)) {
            // English sources; translated afterwards for Tamil replies.
            run.get().keptAt = 0;
            String a = attempt("news", () -> newsAnswer(QueryParsers.newsTopic(rawQuestion), false));
            if (a != null) return com.example.voiceassistant.utils.ReplyPost.tag(com.example.voiceassistant.utils.ReplyPost.Area.NEWS, a + keptNote(run.get(), false)); // decision 22: news budget; as-of/source kept
        }
        // "How old is he?" -> "How old is Narendra Modi?" (only for fact/encyclopedia questions).
        Run r = run.get();
        if (FactQuery.hasPronoun(rawQuestion) && r.contextSubject == null && r.contextPerson == null) return null;
        String question = FactQuery.resolvePronouns(rawQuestion, r.contextSubject, r.contextPerson);
        r.resolvedQuestion = question;
        FactQuery fact = FactQuery.parse(question);
        if (fact != null) {
            String a = attempt("wikidata", () -> factAnswer(fact, tamil));
            if (a != null) return phrased(a);
        }
        if (QueryParsers.isTimeSensitive(question) && !outOfTime()) {
            String a = attempt("recent news", () -> recentNewsAnswer(question, false));
            if (a != null) return a;
        }
        if (outOfTime()) return null;
        return attempt("wikipedia", () -> wikipediaAnswer(question));
    }

    private String phrased(String answer) {
        if (answer != null) run.get().phrasedInReplyLanguage = true;
        return answer;
    }

    // ------------------------------------------------------------------ currency

    private String currencyAnswer(QueryParsers.CurrencyQuery q, boolean tamil) throws JSONException {
        Run r = run.get();
        r.keptAt = 0;
        String json = fetchKept(Sources.ERAPI, "https://open.er-api.com/v6/latest/" + q.from, 10 * 60_000L, r);
        if (json == null) return null;
        JSONObject root = new JSONObject(json);
        JSONObject rates = root.optJSONObject("rates");
        if (rates == null || !rates.has(q.to)) return null;
        double value = q.amount * rates.getDouble(q.to);
        String amount = Calculator.format(q.amount);
        String converted = SpokenText.trim(value, value >= 100 ? 0 : 2);
        // The rate's own age (the provider says when it was updated), else when it was read: "rate as of 5:30 am, from open.er-api".
        long updated = root.optLong("time_last_update_unix", 0) * 1000L;
        long asOf = updated > 0 ? updated : System.currentTimeMillis();
        String stamp = tamil ? " விகிதம் " + Freshness.asOfFrom(asOf, System.currentTimeMillis(), Sources.ERAPI, true) + "."
                : " Rate " + Freshness.asOfFrom(asOf, System.currentTimeMillis(), Sources.ERAPI, false) + ".";
        r.keptAt = 0; // the stamp above already carries the age of a kept copy: no second note
        if (tamil) return amount + " " + currencyName(q.from, true) + " = " + converted + " " + currencyName(q.to, true) + "." + stamp;
        return amount + " " + currencyName(q.from, false) + " is " + converted + " " + currencyName(q.to, false) + "." + stamp;
    }

    private static String currencyName(String code, boolean tamil) {
        switch (code) {
            case "INR": return tamil ? "ரூபாய்" : "Indian rupees";
            case "USD": return tamil ? "அமெரிக்க டாலர்" : "US dollars";
            case "EUR": return tamil ? "யூரோ" : "euros";
            case "GBP": return tamil ? "பவுண்ட்" : "British pounds";
            case "AED": return tamil ? "திர்ஹாம்" : "UAE dirhams";
            case "SAR": return tamil ? "சவுதி ரியால்" : "Saudi riyals";
            default: return code;
        }
    }

    // ------------------------------------------------------------------ weather

    /** The day asked about when the home town is looked up again ("weather tomorrow" without a city). */
    private int forcedDay = -1;

    private String weatherAnswer(String question, boolean tamil) throws JSONException {
        String city = QueryParsers.weatherCity(question);
        double lat, lon;
        String place;
        if (city != null) {
            boolean followUp = run.get().followUp;
            JSONObject r = geocode(city, tamil, followUp);
            if (r == null) {
                // "and modi" after a weather question was not a place after all: let the other wordings try.
                if (followUp) return null;
                run.get().weak = true;
                return tamil ? city + " என்ற இடம் கிடைக்கவில்லை." : "I couldn't find a place called " + city + ".";
            }
            lat = r.getDouble("latitude");
            lon = r.getDouble("longitude");
            place = r.optString("name", city);
        } else {
            Location location = lastKnownLocation();
            if (location != null) {
                lat = location.getLatitude();
                lon = location.getLongitude();
                place = placeName(location, tamil);
            } else {
                String home = ConfigManager.getHomeCity(context);
                if (home.isEmpty()) {
                    return tamil ? "எந்த ஊரின் வானிலை வேண்டும்? உதாரணமாக, சென்னை வானிலை என்று சொல்லுங்கள்."
                            : "I can't see your location right now. Which city should I check? For example, say weather in Chennai.";
                }
                // Keep the day: "weather tomorrow" without a city is still about tomorrow.
                forcedDay = QueryParsers.dayOffset(question, java.time.LocalDate.now());
                try {
                    return weatherAnswer("weather in " + home, tamil);
                } finally {
                    forcedDay = -1;
                }
            }
        }

        String json = fetchKept(Sources.METEO, "https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
                + "&timezone=auto&forecast_days=7", 5 * 60_000L, run.get());
        if (json == null) return null;
        JSONObject root = new JSONObject(json);
        JSONObject current = root.getJSONObject("current");
        JSONObject daily = root.getJSONObject("daily");
        int day = forcedDay >= 0 ? forcedDay : QueryParsers.dayOffset(question, java.time.LocalDate.now());
        boolean tomorrow = day > 0;
        // "weather on 20 november": the forecast only reaches a week ahead, so say so before today's.
        String beyond = forcedDay < 0 && QueryParsers.beyondForecast(question, java.time.LocalDate.now())
                ? (tamil ? "ஒரு வாரத்துக்கு மேல் முன்னறிவிப்பு கிடைக்காது. இன்றைய நிலவரம்: "
                : "I can only see the forecast about a week ahead, so here's today. ") : "";
        long max = Math.round(daily.getJSONArray("temperature_2m_max").getDouble(day));
        long min = Math.round(daily.getJSONArray("temperature_2m_min").getDouble(day));
        int rain = daily.getJSONArray("precipitation_probability_max").optInt(day, 0);
        String dailyDesc = QueryParsers.weatherDescription(daily.getJSONArray("weather_code").getInt(day), tamil);

        if (day > 1) {
            String when = java.time.LocalDate.now().plusDays(day).format(java.time.format.DateTimeFormatter.ofPattern("EEEE", java.util.Locale.ENGLISH));
            return tamil
                    ? place + " " + when + ": " + dailyDesc + ". அதிகபட்சம் " + max + ", குறைந்தபட்சம் " + min + " டிகிரி. மழை வாய்ப்பு " + rain + " சதவீதம்."
                    : "On " + when + " in " + place + ": " + dailyDesc + ", a high of " + max + " and a low of " + min
                    + " degrees, with " + aOrAn(rain) + " " + rain + " percent chance of rain.";
        }
        if (tomorrow) {
            return tamil
                    ? place + " நாளை " + dailyDesc + ". அதிகபட்சம் " + max + ", குறைந்தபட்சம் " + min + " டிகிரி. மழை வாய்ப்பு " + rain + " சதவீதம்."
                    : "Tomorrow in " + place + ": " + dailyDesc + ", a high of " + max + " and a low of " + min
                    + " degrees, with " + aOrAn(rain) + " " + rain + " percent chance of rain.";
        }
        long now = Math.round(current.getDouble("temperature_2m"));
        long feels = Math.round(current.getDouble("apparent_temperature"));
        String desc = QueryParsers.weatherDescription(current.getInt("weather_code"), tamil);
        if (tamil) {
            return beyond + place + " இப்போது " + now + " டிகிரி, " + desc + ". உணர்வு வெப்பநிலை " + feels
                    + ". இன்று அதிகபட்சம் " + max + " டிகிரி, மழை வாய்ப்பு " + rain + " சதவீதம்.";
        }
        String rainAdvice = rain >= 60 ? " You may want an umbrella." : "";
        return beyond + "It's currently " + now + " degrees and " + desc + " in " + place + ", feels like " + feels
                + ". Today's high is " + max + " with " + aOrAn(rain) + " " + rain + " percent chance of rain." + rainAdvice;
    }

    /**
     * First populated place (city/town) matching the name; airports and landmarks come last.
     *
     * @param exact only a place with exactly this name, in India or a town of some size: the
     *              geocoder matches loosely ("modi" -> Modinagar, "kerala" -> a Finnish village)
     */
    private static JSONObject geocode(String city, boolean tamil, boolean exact) throws JSONException {
        JSONObject fallback = null;
        String geo = fetch("https://geocoding-api.open-meteo.com/v1/search?count=5&language="
                + (tamil && !exact ? "ta" : "en") + "&name=" + Http.enc(city));
        JSONArray results = geo == null ? null : new JSONObject(geo).optJSONArray("results");
        if (results == null) return null;
        for (int i = 0; i < results.length(); i++) {
            JSONObject r = results.getJSONObject(i);
            if (exact) {
                if (sameName(r.optString("name"), city)
                        && (r.optString("country_code").equals("IN") || r.optLong("population", 0) >= 5000)) {
                    return r;
                }
                continue;
            }
            if (r.optString("feature_code").startsWith("PPL")) return r;
            if (fallback == null) fallback = r;
        }
        if (exact) return null;
        // Tamil names sometimes only match a landmark (e.g. the city's airport): same coordinates,
        // but say the place the user named.
        if (fallback != null) fallback.put("name", city);
        return fallback;
    }

    /** "Kerälä" and "kerala" are the same name; "Modīnagar" and "modi" are not. */
    static boolean sameName(String a, String b) {
        return plain(a).equals(plain(b));
    }

    private static String plain(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).trim();
    }

    private Location lastKnownLocation() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return null;
        Location best = null;
        for (String provider : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException ignored) {
            }
        }
        return best;
    }

    @SuppressWarnings("deprecation") // the synchronous API is fine here: we're already off the main thread
    private String placeName(Location location, boolean tamil) {
        if (Geocoder.isPresent()) {
            try {
                List<Address> addresses = new Geocoder(context, tamil ? new Locale("ta", "IN") : Locale.ENGLISH)
                        .getFromLocation(location.getLatitude(), location.getLongitude(), 1);
                if (addresses != null && !addresses.isEmpty()) {
                    Address a = addresses.get(0);
                    String name = a.getLocality() != null ? a.getLocality() : a.getSubAdminArea();
                    if (name != null) return name;
                }
            } catch (Exception e) {
                Log.w(TAG, "Reverse geocoding failed: " + e.getMessage());
            }
        }
        return tamil ? "உங்கள் பகுதியில்" : "your area";
    }

    // ------------------------------------------------------------------ news

    private static String newsFeedUrl(String topic, boolean tamil) {
        String locale = tamil ? "hl=ta&gl=IN&ceid=IN:ta" : "hl=en-IN&gl=IN&ceid=IN:en";
        return topic == null ? "https://news.google.com/rss?" + locale
                : "https://news.google.com/rss/search?q=" + Http.enc(topic) + "&" + locale;
    }

    private String newsAnswer(String topic, boolean tamil) {
        List<String> headlines = QueryParsers.rssHeadlines(fetchKept(Sources.NEWS, newsFeedUrl(topic, tamil), 5 * 60_000L, run.get()), 4);
        // The top-stories feed starts with section titles; skip ones without a real sentence.
        List<String> stories = new ArrayList<>();
        for (String h : headlines) if (h.split(" ").length >= 4) stories.add(h);
        if (stories.isEmpty()) return null;
        StringBuilder sb = new StringBuilder(tamil ? "முக்கிய செய்திகள். " : "Here are the latest headlines. ");
        for (int i = 0; i < Math.min(3, stories.size()); i++) sb.append(stories.get(i)).append(". ");
        return sb.toString().trim();
    }

    private String recentNewsAnswer(String question, boolean tamil) {
        List<String> keywords = SentenceRanker.keywords(question);
        if (keywords.isEmpty()) return null;
        boolean tamilQuestion = TextScript.isTamil(question);
        List<String> headlines = QueryParsers.rssHeadlines(
                fetch(newsFeedUrl(newsSearchTerms(question, keywords), tamilQuestion)), 8);
        String best = null;
        double bestScore = 1.5;
        for (int i = 0; i < headlines.size(); i++) {
            String h = headlines.get(i);
            if (h.toLowerCase(Locale.ROOT).matches(".*\\b(full list|how to|watch|explained|quiz|photos)\\b.*")) continue;
            if (!fitsWinQuestion(question, h)) continue;
            double s = SentenceRanker.score(question, keywords, h, i * 3, false);
            // A result headline answers "who won" even without the word "won" ("RCB beat GT to win the title").
            if (isWinQuestion(question)) s += 0.6;
            if (s > bestScore) {
                bestScore = s;
                best = h;
            }
        }
        if (best == null) return null;
        return (tamil ? "சமீபத்திய செய்தியின்படி: " : "According to the latest news: ") + best + ".";
    }

    private static final Pattern WIN_QUESTION = Pattern.compile(
            "\\b(who won|winner|winners|champion|champions)\\b", Pattern.CASE_INSENSITIVE);

    private static boolean isWinQuestion(String question) {
        return WIN_QUESTION.matcher(question).find();
    }

    /** "who won the latest ipl" searches "ipl final won": plain "ipl won" finds off-season gossip. */
    static String newsSearchTerms(String question, List<String> keywords) {
        String terms = String.join(" ", keywords);
        if (isWinQuestion(question) && !terms.matches(".*\\b(final|finals)\\b.*")) {
            terms = terms.replaceAll("\\b(won|winner|winners|champion|champions)\\b", "").replaceAll("\\s+", " ").trim();
            if (!terms.isEmpty()) terms += " final won";
        }
        return terms.isEmpty() ? String.join(" ", keywords) : terms;
    }

    /**
     * "Who won the latest IPL?" needs a headline about a result ("RCB beat PBKS to win the IPL
     * title"), not just any IPL story ("Mumbai Indians name batting coach").
     */
    static boolean fitsWinQuestion(String question, String headline) {
        if (!isWinQuestion(question)) return true;
        String h = headline.toLowerCase(Locale.ROOT);
        if (h.matches(".*\\b(coach|auction|retain|retained|retention|schedule|tickets?|squad|injury|sign|signs|"
                + "appoint|appoints|appointed|name|names|named)\\b.*")) {
            return false;
        }
        return h.matches(".*\\b(won|win|wins|beat|beats|clinch|clinches|clinched|lift|lifts|lifted|crowned|"
                + "champions?|title|trophy|victory|triumph|triumphs)\\b.*");
    }

    // ------------------------------------------------------------------ Wikidata facts

    private String factAnswer(FactQuery fact, boolean tamil) throws JSONException {
        String lang = tamil ? "ta" : "en";
        List<String> tried = new ArrayList<>();
        // Wikipedia's search knows what people usually mean ("modi" -> Narendra Modi); Wikidata's
        // own search ranks by label only ("modi" -> Modigliani), so it is only asked when the
        // popular match has no such fact (fewer requests: the free APIs rate-limit busy networks).
        List<String> forms = fact.searchForms();
        String popular = wikipediaItem(forms.get(0));
        if (popular != null) {
            tried.add(popular);
            String answer = factFor(fact, popular, tamil, lang);
            if (answer != null) return answer;
        }
        for (String form : forms) {
            if (outOfTime()) return null;
            String searchLang = TextScript.isTamil(form) ? "ta" : "en";
            String json = fetch("https://www.wikidata.org/w/api.php?action=wbsearchentities&format=json&limit=3&type=item"
                    + "&language=" + searchLang + "&uselang=" + lang + "&search=" + Http.enc(form));
            JSONArray results = json == null ? null : new JSONObject(json).optJSONArray("search");
            if (results == null || results.length() == 0) continue;
            // "telephone" first matches a song; use the first candidate that actually has the fact.
            for (int i = 0; i < results.length() && !outOfTime(); i++) {
                String qid = results.getJSONObject(i).getString("id");
                if (tried.contains(qid)) continue;
                tried.add(qid);
                String answer = factFor(fact, qid, tamil, lang);
                if (answer != null) return answer;
            }
            return null;
        }
        return null;
    }

    /** Wikidata id of the top Wikipedia search hit for a name, or null. */
    private static String wikipediaItem(String name) throws JSONException {
        String host = TextScript.isTamil(name) ? "ta.wikipedia.org" : "en.wikipedia.org";
        String json = fetch("https://" + host + "/w/api.php?action=query&format=json&generator=search&gsrlimit=1"
                + "&prop=pageprops&ppprop=wikibase_item&redirects=1&gsrsearch=" + Http.enc(name));
        JSONObject query = json == null ? null : new JSONObject(json).optJSONObject("query");
        JSONObject pages = query == null ? null : query.optJSONObject("pages");
        if (pages == null) return null;
        Iterator<String> keys = pages.keys();
        if (!keys.hasNext()) return null;
        JSONObject props = pages.getJSONObject(keys.next()).optJSONObject("pageprops");
        String id = props == null ? "" : props.optString("wikibase_item");
        return id.isEmpty() ? null : id;
    }

    private String factFor(FactQuery fact, String qid, boolean tamil, String lang) throws JSONException {
        String entityLabel = null;
        for (String property : fact.properties) {
            // Only this property's statements: a country's full record is several megabytes.
            String json = fetch("https://www.wikidata.org/w/api.php?action=wbgetclaims&format=json&entity="
                    + qid + "&property=" + property);
            JSONObject claims = json == null ? null : new JSONObject(json).optJSONObject("claims");
            if (claims == null || claims.optJSONArray(property) == null) continue;
            JSONArray all = claims.optJSONArray(property);
            // Populations: the newest figure, even when an older census is marked preferred.
            JSONObject claim = property.equals("P1082") ? latestClaim(all) : bestClaim(all);
            if (claim == null) continue;
            JSONObject value = claim.getJSONObject("mainsnak").getJSONObject("datavalue");
            // The subject's and the answer's names in one request.
            List<String> ids = new ArrayList<>();
            if (entityLabel == null) ids.add(qid);
            if (value.optString("type").equals("wikibase-entityid")) {
                if (fact.allowsMultiple()) {
                    List<String> current = currentEntityIds(all);
                    ids.addAll(current.subList(0, Math.min(3, current.size())));
                } else {
                    ids.add(value.getJSONObject("value").getString("id"));
                }
            }
            fetchLabels(ids, lang);
            if (entityLabel == null) {
                entityLabel = labelOf(qid, lang);
                if (entityLabel == null) return null;
            }
            String answer;
            String died = fact.kind == FactQuery.Kind.AGE && property.equals("P569") ? deathTime(qid) : null;
            if (died != null) {
                answer = phraseDeceased(entityLabel, value.getJSONObject("value").getString("time"), died, tamil);
            } else if (fact.allowsMultiple() && value.optString("type").equals("wikibase-entityid")) {
                answer = phraseMany(fact, property, entityLabel, currentEntityIds(all), tamil, lang);
            } else {
                answer = phrase(fact, property, entityLabel, value, tamil, lang);
                if (answer != null && property.equals("P1082")) answer = withYear(answer, claim, tamil);
            }
            if (answer != null) {
                Run r = run.get();
                r.subject = entityLabel;
                r.topic = entityLabel;
                // "Who is the prime minister of India?" -> "tell me more" is about Narendra Modi, not India.
                if (!fact.allowsMultiple() && died == null && value.optString("type").equals("wikibase-entityid")) {
                    String answerLabel = labelOf(value.getJSONObject("value").optString("id"), lang);
                    if (answerLabel != null && !answerLabel.isEmpty()) r.topic = answerLabel;
                }
                if (fact.entityIsPerson()) r.person = entityLabel;
                return answer;
            }
        }
        return null;
    }

    /** "... about 1.33 billion, as of 2020." Census figures can be years old; say which year. */
    private static String withYear(String answer, JSONObject claim, boolean tamil) {
        String time = qualifierTime(claim.optJSONObject("qualifiers"), "P585");
        if (time.length() < 5) return answer;
        String year = time.substring(1, 5);
        if (!year.matches("\\d{4}")) return answer;
        String base = answer.endsWith(".") ? answer.substring(0, answer.length() - 1) : answer;
        return tamil ? base + " (" + year + " கணக்கின்படி)." : base + ", as of " + year + ".";
    }

    /** Date of death (P570) as a Wikidata time, or null for the living. */
    private static String deathTime(String qid) throws JSONException {
        String json = fetch("https://www.wikidata.org/w/api.php?action=wbgetclaims&format=json&entity=" + qid + "&property=P570");
        JSONObject claims = json == null ? null : new JSONObject(json).optJSONObject("claims");
        JSONObject claim = claims == null ? null : bestClaim(claims.optJSONArray("P570"));
        JSONObject dv = claim == null ? null : claim.getJSONObject("mainsnak").optJSONObject("datavalue");
        JSONObject v = dv == null ? null : dv.optJSONObject("value");
        return v == null ? null : v.optString("time", null);
    }

    /** "Amedeo Modigliani died in 1920, at the age of 35." rather than an age today. */
    private static String phraseDeceased(String entity, String born, String died, boolean tamil) {
        String[] d = (died.startsWith("+") || died.startsWith("-") ? died.substring(1) : died).split("T")[0].split("-");
        if (d.length < 3) return null;
        int year = Integer.parseInt(d[0]);
        int age = SpokenText.yearsSince(born, year, Math.max(1, Integer.parseInt(d[1])), Math.max(1, Integer.parseInt(d[2])));
        String when = SpokenText.wikidataDate(died, 9, tamil);
        if (tamil) return entity + " " + when + " இல் காலமானார்" + (age > 0 ? ", அப்போது வயது " + age + "." : ".");
        return entity + " passed away in " + when + (age > 0 ? ", at the age of " + age + "." : ".");
    }

    private JSONObject fetchEntity(String qid, String props, String lang) throws JSONException {
        String json = fetch("https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=" + props
                + "&languages=" + lang + "%7Cmul%7Cen&ids=" + qid);
        if (json == null) return null;
        JSONObject entities = new JSONObject(json).optJSONObject("entities");
        return entities == null ? null : entities.optJSONObject(qid);
    }

    /** Fetches the names of several items in one request; {@link #labelOf} then reads them. */
    private void fetchLabels(List<String> ids, String lang) throws JSONException {
        Map<String, String> cache = run.get().labels;
        List<String> missing = new ArrayList<>();
        for (String id : ids) if (!id.isEmpty() && !cache.containsKey(lang + ":" + id) && !missing.contains(id)) missing.add(id);
        if (missing.isEmpty()) return;
        String json = fetch("https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels"
                + "&languages=" + lang + "%7Cmul%7Cen&ids=" + String.join("%7C", missing));
        JSONObject entities = json == null ? null : new JSONObject(json).optJSONObject("entities");
        if (entities == null) return;
        for (String id : missing) {
            JSONObject entity = entities.optJSONObject(id);
            String name = entity == null ? null : label(entity, lang);
            if (name != null && !name.isEmpty()) cache.put(lang + ":" + id, name);
        }
    }

    /** The item's name in the reply language (English or multilingual as fallback), or null. */
    private String labelOf(String id, String lang) throws JSONException {
        Map<String, String> cache = run.get().labels;
        String cached = cache.get(lang + ":" + id);
        if (cached != null) return cached;
        JSONObject entity = fetchEntity(id, "labels", lang);
        String name = entity == null ? null : label(entity, lang);
        if (name != null && !name.isEmpty()) cache.put(lang + ":" + id, name);
        return name;
    }

    private static String label(JSONObject entity, String lang) {
        JSONObject labels = entity.optJSONObject("labels");
        if (labels == null) return null;
        for (String l : new String[]{lang, "mul", "en"}) {
            JSONObject o = labels.optJSONObject(l);
            if (o != null) return o.optString("value");
        }
        Iterator<String> keys = labels.keys();
        return keys.hasNext() ? labels.optJSONObject(keys.next()).optString("value") : null;
    }

    /**
     * The current value: ignores deprecated and ended (P582) statements, prefers "preferred" rank,
     * then the most recent point in time (P585) or start time (P580).
     */
    private static JSONObject bestClaim(JSONArray claims) throws JSONException {
        if (claims == null) return null;
        JSONObject best = null;
        int bestRank = -1;
        String bestTime = "";
        for (int i = 0; i < claims.length(); i++) {
            JSONObject c = claims.getJSONObject(i);
            String rank = c.optString("rank");
            if (rank.equals("deprecated") || !c.getJSONObject("mainsnak").has("datavalue")) continue;
            JSONObject qualifiers = c.optJSONObject("qualifiers");
            if (qualifiers != null && qualifiers.has("P582")) continue;
            int r = rank.equals("preferred") ? 1 : 0;
            String time = qualifierTime(qualifiers, "P585");
            if (time.isEmpty()) time = qualifierTime(qualifiers, "P580");
            if (r > bestRank || (r == bestRank && time.compareTo(bestTime) > 0)) {
                best = c;
                bestRank = r;
                bestTime = time;
            }
        }
        return best;
    }

    private static JSONObject latestClaim(JSONArray claims) throws JSONException {
        if (claims == null) return null;
        JSONObject best = null;
        String bestTime = null;
        for (int i = 0; i < claims.length(); i++) {
            JSONObject c = claims.getJSONObject(i);
            if (c.optString("rank").equals("deprecated") || !c.getJSONObject("mainsnak").has("datavalue")) continue;
            String time = qualifierTime(c.optJSONObject("qualifiers"), "P585");
            if (best == null || time.compareTo(bestTime) > 0) {
                best = c;
                bestTime = time;
            }
        }
        return best;
    }

    private static String qualifierTime(JSONObject qualifiers, String property) {
        if (qualifiers == null) return "";
        JSONArray q = qualifiers.optJSONArray(property);
        if (q == null || q.length() == 0) return "";
        JSONObject dv = q.optJSONObject(0).optJSONObject("datavalue");
        JSONObject v = dv == null ? null : dv.optJSONObject("value");
        return v == null ? "" : v.optString("time");
    }

    private String phrase(FactQuery fact, String property, String entity, JSONObject value, boolean tamil, String lang)
            throws JSONException {
        String type = value.getString("type");
        if (type.equals("wikibase-entityid")) {
            String name = labelOf(value.getJSONObject("value").getString("id"), lang);
            if (name == null) return null;
            if (fact.answerIsPerson()) run.get().person = name;
            return phraseEntity(fact, property, entity, name, tamil);
        }
        return phraseLiteral(fact, property, entity, value, tamil);
    }

    /** Several values joined: "Google was founded by Larry Page and Sergey Brin." */
    private String phraseMany(FactQuery fact, String property, String entity, List<String> ids, boolean tamil, String lang)
            throws JSONException {
        List<String> names = new ArrayList<>();
        for (String id : ids.subList(0, Math.min(3, ids.size()))) {
            String name = labelOf(id, lang);
            if (name != null) names.add(name);
        }
        if (names.isEmpty()) return null;
        String joined = names.size() == 1 ? names.get(0)
                : String.join(", ", names.subList(0, names.size() - 1)) + (tamil ? " மற்றும் " : " and ") + names.get(names.size() - 1);
        if (names.size() == 1 && fact.answerIsPerson()) run.get().person = names.get(0);
        return phraseEntity(fact, property, entity, joined, tamil);
    }

    private static List<String> currentEntityIds(JSONArray claims) throws JSONException {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < claims.length(); i++) {
            JSONObject c = claims.getJSONObject(i);
            JSONObject q = c.optJSONObject("qualifiers");
            if (c.optString("rank").equals("deprecated") || (q != null && q.has("P582"))) continue;
            JSONObject dv = c.getJSONObject("mainsnak").optJSONObject("datavalue");
            if (dv != null && dv.optJSONObject("value") != null) ids.add(dv.getJSONObject("value").optString("id"));
        }
        return ids;
    }

    private static String phraseEntity(FactQuery fact, String property, String entity, String name, boolean tamil) {
        if (tamil) return entity + " " + fact.relationTa + " " + name + ".";
        entity = Character.toUpperCase(entity.charAt(0)) + entity.substring(1);
        switch (property) {
            case "P112": return entity + " was founded by " + name + ".";
            case "P61": return entity + " was invented by " + name + ".";
            case "P50": return entity + " was written by " + name + ".";
            case "P57": return entity + " was directed by " + name + ".";
            default: return "The " + fact.relationEn + " of " + entity + " is " + name + ".";
        }
    }

    private String phraseLiteral(FactQuery fact, String property, String entity, JSONObject value, boolean tamil)
            throws JSONException {
        String type = value.getString("type");
        if (type.equals("quantity")) {
            JSONObject v = value.getJSONObject("value");
            double amount = Double.parseDouble(v.getString("amount"));
            if (property.equals("P1082")) {
                return tamil ? entity + " மக்கள் தொகை சுமார் " + SpokenText.bigNumber(amount, true) + "."
                        : entity + " has a population of about " + SpokenText.bigNumber(amount, false) + ".";
            }
            String unit = SpokenText.unitName(v.optString("unit"), tamil);
            String number = SpokenText.bigNumber(amount, tamil);
            return tamil ? entity + " " + fact.relationTa + " " + number + " " + unit + "."
                    : "The " + fact.relationEn + " of " + entity + " is " + number + " " + unit + ".";
        }
        if (type.equals("time")) {
            JSONObject v = value.getJSONObject("value");
            String time = v.getString("time");
            int precision = v.optInt("precision", 11);
            if (fact.kind == FactQuery.Kind.AGE) {
                Calendar now = Calendar.getInstance();
                int years = SpokenText.yearsSince(time, now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1,
                        now.get(Calendar.DAY_OF_MONTH));
                if (years < 0) return null;
                if (property.equals("P571")) {
                    String since = SpokenText.wikidataDate(time, 9, tamil);
                    return tamil ? entity + " " + since + " இல் தொடங்கப்பட்டது, " + years + " ஆண்டுகள் ஆகின்றன."
                            : entity + " was established in " + since + ", " + years + " years ago.";
                }
                return tamil ? entity + " வயது " + years + "." : entity + " is " + years + " years old.";
            }
            String date = SpokenText.wikidataDate(time, precision, tamil);
            return tamil ? entity + " " + fact.relationTa + " " + date + "." : entity + " was born on " + date + ".";
        }
        if (type.equals("string") || type.equals("monolingualtext")) {
            Object raw = value.get("value");
            String text = raw instanceof JSONObject ? ((JSONObject) raw).optString("text") : String.valueOf(raw);
            return tamil ? entity + " " + fact.relationTa + ": " + text + "." : "The " + fact.relationEn + " of " + entity + " is " + text + ".";
        }
        return null;
    }

    // ------------------------------------------------------------------ Wikipedia

    private String wikipediaAnswer(String question) throws JSONException {
        // BUG-24: "how do I make tea" matched the article on the East India Company's tea trade. An article summary is not
        // instructions, so a how-to gets no encyclopedia answer (the caller then offers a Google search honestly).
        if (run.get().howTo) return null;
        boolean tamil = TextScript.isTamil(question);
        String host = tamil ? "ta.wikipedia.org" : "en.wikipedia.org";
        List<String> keywords = SentenceRanker.keywords(question);
        // "What is the capital of X" is a fact, not a definition: rank sentences instead of
        // reading the first article's lead (when Wikidata had no answer).
        boolean definitional = isDefinitional(question, keywords) && FactQuery.parse(question) == null;
        // A single keyword ("how old is he" -> "old") matches anything; don't guess.
        if (keywords.isEmpty() || (keywords.size() < 2 && !definitional)) return null;

        String search = fetch("https://" + host + "/w/api.php?action=query&list=search&srlimit=3&format=json&srsearch="
                + Http.enc(String.join(" ", keywords)));
        if (search == null) return null;
        JSONArray hits = new JSONObject(search).getJSONObject("query").optJSONArray("search");
        if (hits == null || hits.length() == 0) return null;

        String bestSentence = null;
        double bestScore = 1.4;
        for (int i = 0; i < Math.min(definitional ? 1 : 2, hits.length()); i++) {
            String title = hits.getJSONObject(i).getString("title");
            String text = extract(host, title, definitional);
            if (text == null) continue;
            // Batch 12 (decision 16.4): a disambiguation page, or an article that shares next to no words with the question, is not read out.
            if (WikiGate.unsure(keywords, title, text)) {
                run.get().unsure = true;
                if (definitional) return null;
                continue;
            }
            List<String> sentences = SentenceRanker.sentences(text);
            if (sentences.isEmpty()) continue;
            if (definitional) {
                run.get().subject = title;
                run.get().topic = title;
                String lead = sentences.get(0);
                if (sentences.size() > 1 && lead.length() < 160) lead += " " + sentences.get(1);
                return lead;
            }
            boolean titleMatch = !SentenceRanker.keywords(title).isEmpty()
                    && keywords.containsAll(lowercase(SentenceRanker.keywords(title)));
            for (int s = 0; s < sentences.size(); s++) {
                double score = SentenceRanker.score(question, keywords, sentences.get(s), s + i * 5, titleMatch);
                if (score > bestScore) {
                    bestScore = score;
                    bestSentence = sentences.get(s);
                    run.get().subject = title;
                    run.get().topic = title;
                }
            }
        }
        return bestSentence == null ? null : "According to Wikipedia, " + lowerFirstWord(bestSentence);
    }

    /** "The tower is..." -> "the tower is..." after the prefix; names ("Chennai is...") stay capitalised. */
    static String lowerFirstWord(String sentence) {
        if (sentence.matches("^(?:The|A|An|It|In|On|At|This|That|These|Those|There|They|He|She|Its|As|By|For|From|"
                + "With|During|After|Before|Since|When|While|According|Although|However|Some|Most|Many|Each)\\b.*")) {
            return Character.toLowerCase(sentence.charAt(0)) + sentence.substring(1);
        }
        return sentence;
    }

    private static List<String> lowercase(List<String> words) {
        List<String> out = new ArrayList<>();
        for (String w : words) out.add(w.toLowerCase(Locale.ROOT));
        return out;
    }

    /** "what is X", "who was X", "tell me about X", "X யார்", "X என்றால் என்ன" with a short X. */
    static boolean isDefinitional(String question, List<String> keywords) {
        String q = question.toLowerCase(Locale.ROOT).trim();
        boolean shape = q.matches("^(what is|what are|what's|whats|who is|who was|who's|whos|tell me about|define|meaning of|what does) .*")
                || q.matches(".*(என்றால் என்ன|என்பது என்ன|யார்|பற்றி சொல்லு)\\??$");
        // "Who is the chairman of ISRO?" asks for one thing about ISRO, not for its introduction.
        if (keywords.size() >= 2 && QueryRewriter.asksForAttribute(q)) return false;
        return shape && keywords.size() <= 3;
    }

    private static String extract(String host, String title, boolean introOnly) throws JSONException {
        String json = fetch("https://" + host + "/w/api.php?action=query&prop=extracts&explaintext=1&redirects=1&format=json"
                + (introOnly ? "&exintro=1" : "") + "&titles=" + Http.enc(title));
        if (json == null) return null;
        JSONObject pages = new JSONObject(json).getJSONObject("query").getJSONObject("pages");
        Iterator<String> keys = pages.keys();
        if (!keys.hasNext()) return null;
        String text = pages.getJSONObject(keys.next()).optString("extract", "");
        return text.length() > 20000 ? text.substring(0, 20000) : text;
    }

    // ------------------------------------------------------------------

    /** Whether a network with internet access is up (answers need it; maths and units don't). */
    public boolean isOnline() {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return true;
        NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    /** "an 8 percent", "an 11 percent", "an 80 percent"; otherwise "a". */
    static String aOrAn(Object number) {
        String n = String.valueOf(number);
        return n.startsWith("8") || n.equals("11") || n.equals("18") || n.matches("1[18]\\d\\d") ? "an" : "a";
    }
}
