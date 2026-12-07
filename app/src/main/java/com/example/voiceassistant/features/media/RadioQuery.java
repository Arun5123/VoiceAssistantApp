package com.example.voiceassistant.features.media;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Turns a spoken station request ("tamil fm", "radio mirchi", "bbc world service") into Radio Browser
 * search parameters, and picks playable stations from the results. Pure Java so it can be unit-tested.
 */
public final class RadioQuery {
    private RadioQuery() {}

    /** One station from the Radio Browser directory. */
    public static final class Station {
        public final String uuid;
        public final String name;
        public final String url;
        public final String codec;
        public final boolean hls;
        public final String countryCode;

        public Station(String uuid, String name, String url, String codec, boolean hls, String countryCode) {
            this.uuid = uuid == null ? "" : uuid;
            this.name = name == null ? "" : name;
            this.url = url == null ? "" : url;
            this.codec = codec == null ? "" : codec;
            this.hls = hls;
            this.countryCode = countryCode == null ? "" : countryCode;
        }

        @Override
        public String toString() {
            return name + " <" + url + ">";
        }
    }

    /** Search plan: query strings (without limit/order) to try in order until enough stations come back. */
    public static final class Plan {
        public final List<String> searches;
        /** What to call the request when nothing is found ("Tamil FM", "Hello FM"). */
        public final String label;

        Plan(List<String> searches, String label) {
            this.searches = searches;
            this.label = label;
        }
    }

    /** Sort and filter appended to every search: the most-played working stations first. */
    public static final String SEARCH_SUFFIX = "&limit=15&hidebroken=true&order=clickcount&reverse=true";

    /** Known brands: spoken words -> directory name to search, and whether it is an Indian station. */
    private static final String[][] BRANDS = {
            {"hello fm", "hello fm", "IN", "Hello FM"},
            {"suryan", "suryan", "IN", "Suryan FM"},
            {"sooriyan", "sooriyan", "", "Sooriyan FM"},
            {"surya", "suryan", "IN", "Suryan FM"},
            {"mirchi", "mirchi", "IN", "Radio Mirchi"},
            {"big fm", "big fm", "IN", "Big FM"},
            {"radio city", "radio city", "IN", "Radio City"},
            {"rainbow", "rainbow", "IN", "FM Rainbow"},
            {"vividh bharati", "vividh bharati", "IN", "Vividh Bharati"},
            {"all india radio", "all india radio", "IN", "All India Radio"},
            {"akashvani", "akashvani", "IN", "Akashvani"},
            {"aahaa", "aahaa", "IN", "Aahaa FM"},
            {"bbc world service", "bbc world service", "", "BBC World Service"},
            {"bbc", "bbc", "", "BBC radio"},
    };

    private static final String[] LANGUAGES = {
            "tamil", "hindi", "english", "malayalam", "telugu", "kannada", "bengali", "marathi", "punjabi",
            "gujarati", "urdu", "sinhala", "arabic", "french", "spanish", "german", "japanese", "korean"};
    private static final Set<String> INDIAN = Set.of(
            "tamil", "hindi", "malayalam", "telugu", "kannada", "bengali", "marathi", "punjabi", "gujarati");

    private static final String[] GENRES = {
            "news", "jazz", "classical", "carnatic", "devotional", "bhakti", "pop", "rock", "lofi", "lo fi",
            "melody", "melodies", "hits", "talk", "sports", "cricket", "old songs", "retro", "kids", "instrumental",
            "country", "chill", "dance", "edm", "hip hop", "bollywood", "kollywood", "ilaiyaraaja", "ar rahman"};

    /** Words that carry no station identity. "fm" stays only inside brand names. */
    private static final Pattern FILLER = Pattern.compile(
            "\\b(?:play|the|a|an|some|any|me|my|on|to|in|live|online|internet|radio|fm|station|stations|channel"
            + "|channels|music|songs|song|station's|please|now|good|nice|favourite|favorite|stream|broadcast)\\b");

    /**
     * @param request what followed "play" ("tamil fm", "radio mirchi", "" or "radio" for the default)
     */
    public static Plan plan(String request) {
        String s = request == null ? "" : request.toLowerCase(Locale.ROOT).trim();
        s = s.replaceAll("\\bf\\.?\\s?m\\b", "fm").replaceAll("\\s+", " ");
        List<String> out = new ArrayList<>();

        for (String[] b : BRANDS) {
            if (!Pattern.compile("\\b" + Pattern.quote(b[0]) + "\\b").matcher(s).find()) continue;
            String name = "name=" + enc(b[1]);
            // A city or language next to the brand narrows it: "radio mirchi tamil", "hello fm chennai".
            String extra = FILLER.matcher(s.replace(b[0], " ")).replaceAll(" ").replaceAll("\\s+", " ").trim();
            if (!extra.isEmpty()) out.add("name=" + enc(b[1] + " " + extra) + country(b[2]));
            out.add(name + country(b[2]));
            if (!b[2].isEmpty()) out.add(name);
            return new Plan(dedupe(out), b[3]);
        }

        String language = null;
        for (String l : LANGUAGES) {
            if (Pattern.compile("\\b" + l + "\\b").matcher(s).find()) {
                language = l;
                break;
            }
        }
        String genre = null;
        for (String g : GENRES) {
            if (Pattern.compile("\\b" + g + "\\b").matcher(s).find()) {
                genre = g;
                break;
            }
        }
        String rest = FILLER.matcher(s).replaceAll(" ");
        if (language != null) rest = rest.replace(language, " ");
        if (genre != null) rest = rest.replace(genre, " ");
        rest = rest.replaceAll("\\s+", " ").trim();

        if (language == null && genre == null && rest.isEmpty()) {
            // Plain "play the radio": the user lives in Tamil Nadu, so Tamil stations first.
            language = "tamil";
        }
        String langCountry = language != null && INDIAN.contains(language) ? "&countrycode=IN" : "";
        if (!rest.isEmpty()) {
            // A station name we don't know ("radio one", "kiss fm"), possibly with a language.
            String spokenName = s.replaceAll("\\b(?:play|the|some|any|live|online|internet|station|channel)\\b", " ")
                    .replaceAll("\\s+", " ").trim();
            if (!spokenName.isEmpty() && !spokenName.equals(rest)) out.add("name=" + enc(spokenName));
            out.add("name=" + enc(rest) + (language != null ? "&language=" + language : ""));
            out.add("name=" + enc(rest));
        }
        if (language != null && genre != null) {
            out.add("language=" + language + "&tag=" + enc(genre) + langCountry);
        }
        if (genre != null) out.add("tag=" + enc(genre) + langCountry);
        if (language != null) {
            out.add("language=" + language + langCountry);
            out.add("tag=" + language);
        }
        String label = labelFor(language, genre, rest);
        return new Plan(dedupe(out), label);
    }

    private static String labelFor(String language, String genre, String rest) {
        StringBuilder b = new StringBuilder();
        if (language != null) b.append(capitalise(language)).append(' ');
        if (genre != null) b.append(genre).append(' ');
        if (!rest.isEmpty()) b.append(rest).append(' ');
        b.append(rest.isEmpty() ? "radio" : "");
        return b.toString().trim();
    }

    private static String country(String code) {
        return code.isEmpty() ? "" : "&countrycode=" + code;
    }

    private static List<String> dedupe(List<String> in) {
        return new ArrayList<>(new LinkedHashSet<>(in));
    }

    /**
     * Picks distinct playable stations, keeping the directory's popularity order: drops empty URLs,
     * plain-http streams whose host may not use cleartext (review S7: only the radio hosts in network_security_config.xml),
     * and repeats of the same name or URL. Non-HLS streams go first because MediaPlayer starts them faster and more reliably.
     */
    public static List<Station> pick(List<Station> found, java.util.function.Predicate<String> cleartextHost, int max) {
        List<Station> direct = new ArrayList<>();
        List<Station> hls = new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        Set<String> urls = new LinkedHashSet<>();
        for (Station st : found) {
            String url = st.url.trim();
            if (url.isEmpty()) continue;
            String lower = url.toLowerCase(Locale.ROOT);
            if (!lower.startsWith("https://") && !(lower.startsWith("http://") && cleartextHost != null && cleartextHost.test(host(url))))
                continue;
            String key = spokenName(st.name).toLowerCase(Locale.ROOT);
            if (key.isEmpty() || !names.add(key) || !urls.add(lower)) continue;
            boolean isHls = st.hls || lower.contains(".m3u8");
            (isHls ? hls : direct).add(st);
        }
        List<Station> out = new ArrayList<>(direct);
        out.addAll(hls);
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    /** Same, with one answer for every host (tests, and a phone that allows or forbids all cleartext). */
    public static List<Station> pick(List<Station> found, boolean cleartextAllowed, int max) {
        return pick(found, h -> cleartextAllowed, max);
    }

    /** "http://Stream.Zeno.fm:80/abc" -> "stream.zeno.fm"; "" when there is none. */
    static String host(String url) {
        try {
            String h = java.net.URI.create(url.trim()).getHost();
            return h == null ? "" : h.toLowerCase(Locale.ROOT);
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static final Pattern NAME_JUNK = Pattern.compile("[^\\p{L}\\p{M}\\p{N}&'+.,\\- ]");
    private static final Pattern BITRATE = Pattern.compile("\\(?\\b\\d{2,3}\\s?k(?:bps)?\\b\\)?", Pattern.CASE_INSENSITIVE);

    /** "Tube Tamil FM Radio டியூப்..." / "BBC World Service (128k)" -> a name TTS can read. */
    public static String spokenName(String name) {
        if (name == null) return "";
        String s = BITRATE.matcher(name).replaceAll(" ");
        s = NAME_JUNK.matcher(s).replaceAll(" ");
        s = s.replace('_', ' ').replaceAll("\\s+", " ").trim();
        s = s.replaceAll("^[\\-.,' ]+|[\\-.,' ]+$", "").trim();
        // Some entries are ALL CAPS; TTS spells those out letter by letter.
        if (s.length() > 4 && s.equals(s.toUpperCase(Locale.ROOT)) && s.matches(".*[A-Z]{5,}.*")) {
            StringBuilder b = new StringBuilder();
            for (String w : s.split(" ")) {
                if (w.length() <= 3) b.append(w); // keep FM, AIR, BBC
                else b.append(capitalise(w.toLowerCase(Locale.ROOT)));
                b.append(' ');
            }
            s = b.toString().trim();
        }
        return s;
    }

    /** Index of the next station, wrapping round; -1 when there is no other station. */
    public static int step(int current, int size, boolean forward) {
        if (size <= 1) return -1;
        int next = forward ? current + 1 : current - 1;
        return ((next % size) + size) % size;
    }

    /** Whether the radio should be ducked for the assistant's own listening/speaking. */
    public static boolean shouldDuck(String assistantState) {
        return "LISTENING".equals(assistantState) || "BUSY".equals(assistantState);
    }

    private static String capitalise(String w) {
        return w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1);
    }

    static String enc(String s) {
        StringBuilder b = new StringBuilder();
        for (byte by : s.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            char ch = (char) (by & 0xff);
            if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')
                    || ch == '-' || ch == '_' || ch == '.' || ch == '~') {
                b.append(ch);
            } else {
                b.append('%').append(String.format(Locale.ROOT, "%02X", by & 0xff));
            }
        }
        return b.toString();
    }

    /** The station label for a reply, e.g. "Hello FM Chennai". */
    public static String label(Station st) {
        String n = spokenName(st.name);
        return n.isEmpty() ? "this station" : n;
    }
}
