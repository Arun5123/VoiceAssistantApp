package com.example.voiceassistant.features.devkit;

import com.example.voiceassistant.answers.Http;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The keyless online helpers: Stack Overflow (api.stackexchange.com without a key), Statuspage JSON of the
 * developer services, Maven Central, npm, PyPI and endoflife.date. Network work belongs on {@link #WORK};
 * answers are cached for a while. A null result means "could not reach it".
 */
public final class DevOnline {
    private DevOnline() {}

    public static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "devkit-online");
        t.setDaemon(true);
        return t;
    });

    private static final long STACK_TTL = 30 * 60_000L, STATUS_TTL = 60_000L, VERSION_TTL = 30 * 60_000L;

    private static final class Cached {
        final Object value;
        final long at;

        Cached(Object value, long at) {
            this.value = value;
            this.at = at;
        }
    }

    private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    private static <T> T cached(String key, long ttl) {
        Cached c = CACHE.get(key);
        if (c == null || System.currentTimeMillis() - c.at > ttl) return null;
        return (T) c.value;
    }

    private static void remember(String key, Object value) {
        if (CACHE.size() > 60) CACHE.clear();
        CACHE.put(key, new Cached(value, System.currentTimeMillis()));
    }

    /** The reply and the extra text for a notification ("" for none). */
    public static final class Answer {
        public final Say say;
        public final String text;

        Answer(Say say, String text) {
            this.say = say;
            this.text = text;
        }
    }

    public static Say offline(String what) {
        return new Say("I couldn't reach " + what + " just now. Check your internet connection and ask me again.",
                what + "-ஐ இப்போது அணுக முடியவில்லை. இணைய இணைப்பைச் சரிபார்த்து மீண்டும் கேளுங்கள்.");
    }

    // ------------------------------------------------------------------ Stack Overflow

    /** Null when offline; an answer with a "nothing found" reply when there is no accepted answer. */
    public static Answer stack(String query) {
        String key = "so:" + query.toLowerCase();
        Answer hit = cached(key, STACK_TTL);
        if (hit != null) return hit;
        String json = Http.get("https://api.stackexchange.com/2.3/search/advanced?order=desc&sort=relevance&accepted=True&pagesize=3&site=stackoverflow&q=" + Http.enc(query));
        if (json == null) return null;
        OnlineParse.Question q = OnlineParse.firstQuestion(json);
        if (q == null) {
            return new Answer(new Say("Stack Overflow has no answered question for that. Try different words.", "அதற்கு பதில் உள்ள கேள்வி Stack Overflow-இல் இல்லை. வேறு சொற்களில் முயலுங்கள்."), "");
        }
        String body = Http.get("https://api.stackexchange.com/2.3/answers/" + q.acceptedAnswerId + "?site=stackoverflow&filter=withbody");
        OnlineParse.Answer a = body == null ? null : OnlineParse.answer(body);
        if (a == null) return null;
        String prose = OnlineParse.prose(a.html, 320);
        String code = OnlineParse.firstCode(a.html);
        String link = "https://stackoverflow.com/questions/" + q.id;
        String en = "From Stack Overflow: " + q.title + ". The accepted answer, with " + a.score + " votes, says: ";
        String ta = "Stack Overflow-இலிருந்து: " + q.title + ". ஏற்கப்பட்ட பதில் (" + a.score + " வாக்குகள்): ";
        if (prose.length() >= 40) {
            en += prose;
            ta += prose;
        } else if (!code.isEmpty()) {
            String firstLines = code.length() > 200 ? code.substring(0, 200) : code;
            en += "it is mostly code: " + Speak.code(firstLines.replace('\n', ' '));
            ta += "பெரும்பாலும் code: " + Speak.code(firstLines.replace('\n', ' '));
        } else {
            en += prose;
            ta += prose;
        }
        if (!code.isEmpty() && prose.length() >= 40) {
            en += " There is a code sample; I've put it in a notification.";
            ta += " ஒரு code மாதிரி உள்ளது; அதை அறிவிப்பில் வைத்துள்ளேன்.";
        }
        Answer out = new Answer(new Say(en, ta), (code.isEmpty() ? "" : code + "\n\n") + link);
        remember(key, out);
        return out;
    }

    // ------------------------------------------------------------------ status

    /** Null when offline. */
    public static Say status(String service) {
        String[] host = OnlineParse.statusHost(service);
        if (host == null) {
            return new Say("I can't read " + service + "'s status without an account, so I can't tell you. Open its status page in the browser.",
                    service + " நிலையை கணக்கு இல்லாமல் படிக்க முடியாது. அதன் status பக்கத்தை browser-இல் திறந்து பாருங்கள்.");
        }
        String key = "st:" + host[0];
        Say hit = cached(key, STATUS_TTL);
        if (hit != null) return hit;
        String json = Http.get("https://" + host[0] + "/api/v2/summary.json");
        OnlineParse.Status s = OnlineParse.status(json);
        if (s == null) return null;
        Say say = OnlineParse.statusSay(host[1], s);
        remember(key, say);
        return say;
    }

    // ------------------------------------------------------------------ versions

    public static final class Version {
        public final Say say;
        public final boolean found;

        Version(Say say, boolean found) {
            this.say = say;
            this.found = found;
        }
    }

    /** Null when offline. */
    public static Version version(String lib, String ecosystem, LocalDate today) {
        Versions.Source src = Versions.resolve(lib, ecosystem);
        if (src == null && ecosystem.equals("maven")) src = searchMaven(lib);
        if (src == null) return new Version(notFound(lib), false);
        String key = "ver:" + src.kind + ":" + src.id;
        Version hit = cached(key, VERSION_TTL);
        if (hit != null) return hit;
        String stable = null;
        String lts = null;
        switch (src.kind) {
            case MAVEN: {
                String[] ga = src.id.split(":");
                String xml = Http.get("https://repo1.maven.org/maven2/" + ga[0].replace('.', '/') + "/" + ga[1] + "/maven-metadata.xml");
                if (xml == null) return null;
                stable = Versions.highestStable(Versions.mavenVersions(xml));
                break;
            }
            case NPM: {
                String json = Http.get("https://registry.npmjs.org/" + src.id + "/latest");
                if (json == null) return notFoundOrOffline(lib);
                stable = Versions.npmVersion(json);
                break;
            }
            case PYPI: {
                String json = Http.get("https://pypi.org/pypi/" + src.id + "/json");
                if (json == null) return notFoundOrOffline(lib);
                stable = Versions.pypiVersion(json);
                break;
            }
            default: {
                String json = Http.get("https://endoflife.date/api/" + src.id + ".json");
                if (json == null) return null;
                Versions.Eol e = Versions.eol(json, today);
                if (e != null) {
                    stable = e.latest;
                    lts = e.lts;
                }
            }
        }
        if (stable == null) return new Version(notFound(lib), false);
        Version out = new Version(Versions.say(src, stable, lts), true);
        remember(key, out);
        return out;
    }

    /** A 404 and a lost connection look the same through {@link Http}; say both. */
    private static Version notFoundOrOffline(String lib) {
        return new Version(new Say("I couldn't get the version of " + lib + ". Either the name is not right or I'm offline.",
                lib + " பதிப்பைப் பெற முடியவில்லை. பெயர் தவறாக இருக்கலாம் அல்லது இணையம் இல்லை."), false);
    }

    private static Say notFound(String lib) {
        return new Say("I couldn't find a version for " + lib + ".", lib + " பதிப்பு கிடைக்கவில்லை.");
    }

    private static Versions.Source searchMaven(String name) {
        String json = Http.get("https://search.maven.org/solrsearch/select?rows=1&wt=json&q=" + Http.enc(name));
        if (json == null) return null;
        String g = MiniJson.string(json, "g");
        String a = MiniJson.string(json, "a");
        if (g == null || a == null) return null;
        return Versions.mavenSource(g + ":" + a, name);
    }
}
