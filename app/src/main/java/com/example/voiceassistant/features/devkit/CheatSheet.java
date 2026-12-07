package com.example.voiceassistant.features.devkit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline look-ups for a developer: HTTP status codes, ports, Big-O, and command / snippet cheat entries
 * ({@link CheatData}). Pure Java. {@link #lookup} returns null when the question is not ours or nothing fits.
 */
public final class CheatSheet {
    private CheatSheet() {}

    /** An answer: what to say, the exact text for the notification and clipboard ("" for none). */
    public static final class Hit {
        public final Say say;
        public final String code;

        Hit(Say say, String code) {
            this.say = say;
            this.code = code;
        }
    }

    /** The topics a question can name. A named topic restricts the cheat entries; "not found" is then said honestly. */
    private static final Map<String, String> TOPIC_WORDS = new LinkedHashMap<>();

    static {
        for (String t : new String[] {"git", "linux", "adb", "docker", "kubectl", "sql", "regex", "java", "ofbiz"}) TOPIC_WORDS.put(t, t);
        TOPIC_WORDS.put("github", "git");
        TOPIC_WORDS.put("unix", "linux");
        TOPIC_WORDS.put("shell", "linux");
        TOPIC_WORDS.put("bash", "linux");
        TOPIC_WORDS.put("terminal", "linux");
        TOPIC_WORDS.put("mysql", "sql");
        TOPIC_WORDS.put("postgres", "sql");
        TOPIC_WORDS.put("oracle", "sql");
        TOPIC_WORDS.put("query", "sql");
        TOPIC_WORDS.put("android", "adb");
        TOPIC_WORDS.put("k8s", "kubectl");
        TOPIC_WORDS.put("kubernetes", "kubectl");
        TOPIC_WORDS.put("maven", "java");
        TOPIC_WORDS.put("gradle", "java");
        TOPIC_WORDS.put("jvm", "java");
        TOPIC_WORDS.put("regular", "regex");
    }

    private static final Pattern ASK = Pattern.compile("\\b(?:command|commands|snippet|syntax|query|code|cheat ?sheet|one liner|oneliner|"
            + "how (?:do|can|to|would|should)|how do i|way to|example|pattern|to match)\\b|\\b(?:regex|sql|git|docker|kubectl|linux|adb|java|ofbiz) (?:for|to)\\b");
    private static final Pattern STOP = Pattern.compile("\\b(?:a|an|the|to|for|in|on|of|my|me|i|do|does|can|how|what|is|are|command|commands|snippet|"
            + "syntax|code|show|give|tell|please|with|using|use|from|and|or|it|that|this|get|make|way|cheat|sheet|one|liner|query|statement)\\b");

    // ------------------------------------------------------------------ HTTP status codes

    private static final Map<Integer, String[]> HTTP = new LinkedHashMap<>();

    private static void h(int code, String name, String en, String ta) {
        HTTP.put(code, new String[] {name, en, ta});
    }

    static {
        h(100, "Continue", "The server got the request headers and the client can go on sending the body.", "header கிடைத்தது, body-ஐத் தொடர்ந்து அனுப்பலாம்.");
        h(101, "Switching Protocols", "The server agrees to switch protocol, for example to websocket.", "protocol-ஐ மாற்ற server ஒப்புக்கொண்டது, எ.கா. websocket.");
        h(200, "OK", "The request worked.", "கோரிக்கை வெற்றி.");
        h(201, "Created", "The request worked and a new resource was created.", "கோரிக்கை வெற்றி, புதிய resource உருவானது.");
        h(202, "Accepted", "The request was accepted but is not finished yet.", "கோரிக்கை ஏற்கப்பட்டது, இன்னும் முடியவில்லை.");
        h(204, "No Content", "It worked and there is nothing to send back.", "வெற்றி, திருப்பி அனுப்ப எதுவும் இல்லை.");
        h(206, "Partial Content", "Only the part of the file that was asked for is sent, as in resumed downloads.", "கேட்ட பகுதி மட்டும் அனுப்பப்பட்டது.");
        h(301, "Moved Permanently", "The resource has a new address for good. Clients and search engines should use the new one.", "resource-க்கு நிரந்தரமாக புதிய முகவரி. புதியதைப் பயன்படுத்துங்கள்.");
        h(302, "Found", "A temporary redirect: go to another address this time, keep using the old one.", "தற்காலிக திசைதிருப்பல்; பழைய முகவரியே தொடரும்.");
        h(303, "See Other", "Go and get the result with a GET request at another address. Common after a POST.", "வேறு முகவரியில் GET மூலம் முடிவைப் பெறுங்கள். POST-க்குப் பிறகு வழக்கம்.");
        h(304, "Not Modified", "Nothing changed since your cached copy, so use the cache.", "உங்கள் cache-க்குப் பிறகு மாற்றம் இல்லை, cache-ஐப் பயன்படுத்துங்கள்.");
        h(307, "Temporary Redirect", "Like 302 but the same method and body must be used again.", "302 போன்றது, ஆனால் அதே method, body மீண்டும் பயன்படுத்த வேண்டும்.");
        h(308, "Permanent Redirect", "Like 301 but the same method and body must be used again.", "301 போன்றது, ஆனால் அதே method, body மீண்டும் பயன்படுத்த வேண்டும்.");
        h(400, "Bad Request", "The server could not understand the request: bad syntax, a missing field or wrong JSON.", "கோரிக்கை புரியவில்லை: தவறான syntax, விடுபட்ட field அல்லது தவறான JSON.");
        h(401, "Unauthorized", "You are not logged in or the credentials are wrong. In practice it means unauthenticated.", "நீங்கள் உள்நுழையவில்லை அல்லது சான்றுகள் தவறு.");
        h(403, "Forbidden", "The server knows who you are but you are not allowed to do this.", "நீங்கள் யார் என்று தெரியும், ஆனால் இதைச் செய்ய அனுமதி இல்லை.");
        h(404, "Not Found", "Nothing exists at that address. Check the URL or whether the record exists.", "அந்த முகவரியில் எதுவும் இல்லை. URL அல்லது record இருக்கிறதா என்று பாருங்கள்.");
        h(405, "Method Not Allowed", "That URL does not accept this method, for example a POST to a read-only endpoint.", "அந்த URL இந்த method-ஐ ஏற்காது, எ.கா. read-only endpoint-க்கு POST.");
        h(406, "Not Acceptable", "The server cannot give a response in a format the client accepts.", "client ஏற்கும் வடிவத்தில் server பதில் தர முடியாது.");
        h(408, "Request Timeout", "The server gave up waiting for the client to finish sending the request.", "கோரிக்கை முழுமையாக வருவதற்குள் server காத்திருப்பை நிறுத்தியது.");
        h(409, "Conflict", "The request clashes with the current state, such as a duplicate or an edit conflict.", "தற்போதைய நிலையுடன் மோதுகிறது, எ.கா. duplicate அல்லது edit conflict.");
        h(410, "Gone", "It existed but was removed on purpose, and it will not come back.", "இருந்தது, வேண்டுமென்றே நீக்கப்பட்டது, திரும்ப வராது.");
        h(413, "Content Too Large", "The request body is bigger than the server allows. Also called Payload Too Large.", "request body server அனுமதிப்பதை விடப் பெரியது.");
        h(414, "URI Too Long", "The URL is longer than the server accepts.", "URL server ஏற்பதை விட நீளமானது.");
        h(415, "Unsupported Media Type", "The server does not accept the content type you sent. Check the Content-Type header.", "நீங்கள் அனுப்பிய content type-ஐ server ஏற்காது. Content-Type header-ஐப் பாருங்கள்.");
        h(418, "I'm a teapot", "A joke code from an April Fools RFC: the server refuses to brew coffee because it is a teapot.", "ஏப்ரல் முட்டாள் RFC-இல் வந்த நகைச்சுவை code.");
        h(422, "Unprocessable Content", "The request is well formed but its content fails validation.", "கோரிக்கை சரியான வடிவில் உள்ளது, ஆனால் உள்ளடக்கம் validation-இல் தோல்வி.");
        h(429, "Too Many Requests", "You are being rate limited. Slow down and look for a Retry-After header.", "நீங்கள் rate limit ஆகிறீர்கள். மெதுவாக அனுப்புங்கள்; Retry-After header-ஐப் பாருங்கள்.");
        h(431, "Request Header Fields Too Large", "The headers, often cookies, are too big.", "header-கள், பெரும்பாலும் cookie-கள், மிகப் பெரியவை.");
        h(451, "Unavailable For Legal Reasons", "The content is blocked for legal reasons.", "சட்ட காரணங்களால் உள்ளடக்கம் தடுக்கப்பட்டுள்ளது.");
        h(500, "Internal Server Error", "The server hit an unexpected error. Look at the server log for the stack trace.", "server-இல் எதிர்பாராத பிழை. stack trace-க்கு server log-ஐப் பாருங்கள்.");
        h(501, "Not Implemented", "The server does not support what was asked.", "கேட்டதை server ஆதரிக்கவில்லை.");
        h(502, "Bad Gateway", "A gateway or proxy got an invalid answer from the server behind it. Usually the backend is down or crashed.", "gateway அல்லது proxy-க்கு பின்னால் உள்ள server-இடமிருந்து தவறான பதில் வந்தது. பெரும்பாலும் backend இயங்கவில்லை.");
        h(503, "Service Unavailable", "The server is overloaded or down for maintenance. It is usually temporary.", "server அதிக சுமையில் அல்லது பராமரிப்பில் உள்ளது. பெரும்பாலும் தற்காலிகம்.");
        h(504, "Gateway Timeout", "A gateway or proxy waited too long for the server behind it. The backend is slow or stuck.", "gateway அல்லது proxy பின்னால் உள்ள server-க்காக அதிக நேரம் காத்திருந்தது. backend மெதுவாக உள்ளது.");
        h(505, "HTTP Version Not Supported", "The server does not support that HTTP version.", "அந்த HTTP பதிப்பை server ஆதரிக்கவில்லை.");
    }

    private static final Pattern HTTP_Q = Pattern.compile("\\b(?:http|status|error|response|code)\\b.*?\\b([1-5]\\d{2})\\b|\\b([1-5]\\d{2}) (?:error|status|http)\\b|"
            + "\\b(?:what does|what is|whats|meaning of|explain) ([1-5]\\d{2}) mean\\b|\\b([45]\\d{2}) (?:bad|not|forbidden|unauthorized|internal|service|gateway|too|conflict)\\b");
    private static final Pattern HTTP_CLASS = Pattern.compile("\\b([1-5])xx\\b|\\b([1-5]) ?x ?x\\b|\\b([1-5]) hundred (?:series|codes|status)\\b");

    static Hit httpCode(String command) {
        if (command.matches(".*\\b(?:roman|numerals?|binary|hex|hexadecimal|octal|in words|spelling|spell|in tamil|in hindi|in english|times|plus|minus)\\b.*")) return null;
        Matcher m = HTTP_Q.matcher(command);
        if (m.find()) {
            for (int g = 1; g <= 4; g++) {
                if (m.group(g) != null) {
                    int code = Integer.parseInt(m.group(g));
                    String[] v = HTTP.get(code);
                    if (v == null) return unknownCode(code);
                    String lead = "HTTP " + code + " is " + v[0] + ". ";
                    String leadTa = "HTTP " + code + " என்பது " + v[0] + ". ";
                    return new Hit(new Say(lead + v[1], leadTa + v[2]), "");
                }
            }
        }
        Matcher c = HTTP_CLASS.matcher(command);
        if (c.find() && command.matches(".*\\b(?:http|status|code|codes|response|error)\\b.*")) {
            int d = Integer.parseInt(c.group(1) != null ? c.group(1) : c.group(2) != null ? c.group(2) : c.group(3));
            String[] en = {"", "informational: the server is still working on it", "success", "redirection: go somewhere else", "client error: the request is wrong", "server error: the server failed"};
            String[] ta = {"", "தகவல்: server இன்னும் செயலாற்றுகிறது", "வெற்றி", "திசைதிருப்பல்: வேறு இடத்துக்குச் செல்லுங்கள்", "client பிழை: கோரிக்கை தவறு", "server பிழை: server தோல்வி"};
            return new Hit(new Say("Status codes starting with " + d + " mean " + en[d] + ".", d + " இல் தொடங்கும் status code-கள்: " + ta[d] + "."), "");
        }
        return null;
    }

    private static Hit unknownCode(int code) {
        String kind = code < 200 ? "informational" : code < 300 ? "success" : code < 400 ? "redirection" : code < 500 ? "client error" : "server error";
        String kindTa = code < 200 ? "தகவல்" : code < 300 ? "வெற்றி" : code < 400 ? "திசைதிருப்பல்" : code < 500 ? "client பிழை" : "server பிழை";
        return new Hit(new Say("I don't have HTTP " + code + " in my list, but the " + code / 100 + "xx range is " + kind + ".",
                "HTTP " + code + " என் பட்டியலில் இல்லை, ஆனால் " + code / 100 + "xx என்பது " + kindTa + "."), "");
    }

    // ------------------------------------------------------------------ ports

    private static final Map<String, String[]> PORTS = new LinkedHashMap<>();

    private static void p(String port, String name, String... aliases) {
        String[] v = {port, name};
        PORTS.put(name.toLowerCase(Locale.ROOT), v);
        for (String a : aliases) PORTS.put(a, v);
    }

    static {
        p("21", "FTP", "ftp");
        p("22", "SSH", "ssh", "sftp");
        p("23", "Telnet", "telnet");
        p("25", "SMTP", "smtp");
        p("53", "DNS", "dns");
        p("80", "HTTP", "http");
        p("110", "POP3", "pop3", "pop");
        p("143", "IMAP", "imap");
        p("389", "LDAP", "ldap");
        p("443", "HTTPS", "https", "ssl", "tls");
        p("445", "SMB", "smb", "samba");
        p("465", "SMTP over SSL", "smtps");
        p("587", "SMTP submission", "smtp submission", "mail submission");
        p("636", "LDAPS", "ldaps");
        p("993", "IMAP over SSL", "imaps");
        p("995", "POP3 over SSL", "pop3s");
        p("1433", "SQL Server", "sql server", "mssql", "microsoft sql");
        p("1521", "Oracle database", "oracle", "oracle db", "oracle database");
        p("2181", "ZooKeeper", "zookeeper");
        p("2375", "Docker (unencrypted)", "docker daemon");
        p("3000", "the usual Node and React dev server", "node dev", "react", "react dev");
        p("3306", "MySQL", "mysql", "maria db", "mariadb");
        p("3389", "Remote Desktop", "rdp", "remote desktop");
        p("5037", "the adb server", "adb", "adb server");
        p("5432", "PostgreSQL", "postgres", "postgresql", "postgre");
        p("5555", "adb over wifi (tcpip)", "adb wifi", "adb tcpip");
        p("5601", "Kibana", "kibana");
        p("5672", "RabbitMQ", "rabbitmq", "rabbit mq", "amqp");
        p("6379", "Redis", "redis");
        p("8080", "alternate HTTP, the usual Tomcat and OFBiz HTTP port", "tomcat", "alternate http", "http alt", "ofbiz http", "jenkins");
        p("8443", "alternate HTTPS, the OFBiz secure port", "ofbiz", "ofbiz https", "ofbiz secure", "webtools");
        p("9092", "Kafka", "kafka");
        p("9200", "Elasticsearch", "elasticsearch", "elastic search", "elastic");
        p("11211", "Memcached", "memcached");
        p("27017", "MongoDB", "mongodb", "mongo", "mongo db");
    }

    private static final Pattern PORT_OF = Pattern.compile("\\bports?\\b");

    static Hit port(String command) {
        if (!PORT_OF.matcher(command).find()) return null;
        // number to service: "what runs on port 5432"
        Matcher n = Pattern.compile("\\bport (?:number )?(\\d{2,5})\\b").matcher(command);
        if (n.find() && !command.matches(".*\\b(?:open|close|forward|scan|kill|free|listening|busy|using|used|in use|process|processes|who|blocked|occupied|check)\\b.*")) {
            String number = n.group(1);
            List<String> names = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (String[] v : PORTS.values()) if (v[0].equals(number) && seen.add(v[1])) names.add(v[1]);
            if (names.isEmpty()) return null;
            String joined = String.join(" and ", names);
            return new Hit(new Say("Port " + number + " is " + joined + ".", "போர்ட் " + number + " என்பது " + joined + "."), "");
        }
        // service to number
        String best = null;
        int bestLen = 0;
        for (Map.Entry<String, String[]> e : PORTS.entrySet()) {
            if (e.getKey().length() > bestLen && Pattern.compile("\\b" + Pattern.quote(e.getKey()) + "\\b").matcher(command).find()) {
                best = e.getKey();
                bestLen = e.getKey().length();
            }
        }
        if (best == null) return null;
        String[] v = PORTS.get(best);
        return new Hit(new Say(v[1] + " uses port " + v[0] + " by default.", v[1] + " இயல்பாக " + v[0] + " போர்ட்டைப் பயன்படுத்தும்."), "");
    }

    // ------------------------------------------------------------------ Big-O

    private static final Map<String, String[]> BIGO = new LinkedHashMap<>();

    private static void o(String name, String en, String ta, String... aliases) {
        String[] v = {name, en, ta};
        BIGO.put(name.toLowerCase(Locale.ROOT), v);
        for (String a : aliases) BIGO.put(a, v);
    }

    static {
        o("binary search", "O of log n, on a sorted array. Space is constant.", "sorted array-வில் O(log n). இடம் மாறிலி.", "binary search");
        o("linear search", "O of n.", "O(n).", "linear search", "sequential search");
        o("bubble sort", "O of n squared on average and worst case, and O of n at best when it is already sorted.", "சராசரி, மோசமான நிலையில் O(n²); ஏற்கனவே sorted என்றால் O(n).");
        o("insertion sort", "O of n squared on average and worst case, and O of n at best.", "சராசரி, மோசமான நிலையில் O(n²); சிறந்த நிலையில் O(n).");
        o("selection sort", "O of n squared in every case.", "எல்லா நிலைகளிலும் O(n²).");
        o("merge sort", "O of n log n in every case, and it needs O of n extra space.", "எல்லா நிலைகளிலும் O(n log n); கூடுதலாக O(n) இடம் தேவை.");
        o("quick sort", "O of n log n on average, but O of n squared in the worst case, for example already sorted data with a bad pivot.", "சராசரி O(n log n); மோசமான நிலையில் O(n²).", "quicksort");
        o("heap sort", "O of n log n in every case with constant extra space.", "எல்லா நிலைகளிலும் O(n log n), கூடுதல் இடம் மாறிலி.", "heapsort");
        o("hash map", "Get and put are O of 1 on average. In the worst case they are O of n, or O of log n in Java 8 and later when buckets turn into trees.", "get, put சராசரி O(1). மோசமான நிலையில் O(n); Java 8-க்குப் பிறகு O(log n).", "hashmap", "hash table", "hashtable", "hash set", "hashset", "dictionary");
        o("array list", "Get by index is O of 1. Adding at the end is O of 1 amortised. Inserting in the middle, removing and contains are O of n.", "index மூலம் get O(1). இறுதியில் சேர்ப்பது சராசரி O(1). நடுவில் சேர்ப்பது, நீக்குவது, contains O(n).", "arraylist", "array list", "list", "vector");
        o("linked list", "Adding or removing at the ends is O of 1. Get by index and search are O of n.", "முனைகளில் சேர்ப்பது, நீக்குவது O(1). index மூலம் get, தேடல் O(n).", "linkedlist", "linked list");
        o("tree map", "Get, put and remove are O of log n, and the keys stay sorted.", "get, put, remove O(log n); key-கள் வரிசையில் இருக்கும்.", "treemap", "tree map", "red black tree", "balanced tree", "bst", "binary search tree");
        o("priority queue", "Add and remove the smallest are O of log n. Peek is O of 1.", "சேர்ப்பது, சிறியதை நீக்குவது O(log n). peek O(1).", "priorityqueue", "priority queue", "heap");
        o("stack", "Push, pop and peek are all O of 1.", "push, pop, peek எல்லாம் O(1).", "stack", "queue", "deque");
        o("bfs", "O of V plus E, which is the vertices plus the edges.", "O(V + E): முனைகள் + விளிம்புகள்.", "bfs", "dfs", "breadth first search", "depth first search", "graph traversal");
        o("dijkstra", "O of V plus E times log V with a priority queue.", "priority queue உடன் O((V + E) log V).", "dijkstra", "dijkstra's");
        o("array access", "O of 1.", "O(1).", "array access", "array index", "array");
        o("sorting", "The best general sorts are O of n log n. Java's Arrays.sort on objects and Collections.sort use TimSort, which is O of n log n and O of n when the data is already sorted.", "சிறந்த பொது sort-கள் O(n log n). Java-வின் Collections.sort TimSort; ஏற்கனவே sorted என்றால் O(n).", "sorting", "sort", "arrays sort", "collections sort", "timsort");
        o("matrix multiplication", "The simple method is O of n cubed.", "எளிய முறை O(n³).", "matrix multiplication", "matrix multiply");
        o("fibonacci", "The plain recursive version is O of 2 to the n. With memoisation or a loop it is O of n.", "எளிய recursion O(2ⁿ). memoisation அல்லது loop-உடன் O(n).", "fibonacci", "fibonacci recursion");
    }

    private static final Pattern BIGO_Q = Pattern.compile("\\b(?:big o|complexity|time complexity|space complexity|o of n|runtime of)\\b");

    static Hit bigO(String command) {
        if (!BIGO_Q.matcher(command).find()) return null;
        String best = null;
        int bestLen = 0;
        for (String k : BIGO.keySet()) {
            if (k.length() > bestLen && Pattern.compile("\\b" + Pattern.quote(k) + "\\b").matcher(command).find()) {
                best = k;
                bestLen = k.length();
            }
        }
        if (best == null) return null;
        String[] v = BIGO.get(best);
        return new Hit(new Say("The complexity of " + v[0] + ": " + v[1], v[0] + " சிக்கலான தன்மை: " + v[2]), "");
    }

    // ------------------------------------------------------------------ command entries

    /** The topic named in the question, or null. */
    static String topic(String command) {
        String found = null;
        int at = Integer.MAX_VALUE;
        for (Map.Entry<String, String> e : TOPIC_WORDS.entrySet()) {
            Matcher m = Pattern.compile("\\b" + Pattern.quote(e.getKey()) + "\\b").matcher(command);
            if (m.find() && m.start() < at) {
                at = m.start();
                found = e.getValue();
            }
        }
        return found;
    }

    private static String stem(String w) {
        if (w.length() > 4 && w.endsWith("ing")) return w.substring(0, w.length() - 3);
        if (w.length() > 3 && w.endsWith("es")) return w.substring(0, w.length() - 2);
        if (w.length() > 3 && w.endsWith("s")) return w.substring(0, w.length() - 1);
        if (w.length() > 3 && w.endsWith("ed")) return w.substring(0, w.length() - 2);
        return w;
    }

    private static Set<String> words(String command) {
        Set<String> out = new java.util.HashSet<>();
        // "command to ..." / "how to ..." : that "to" belongs to the question, not to the entry
        command = command.replaceAll("\\b(command|commands|snippet|code|how|way|query|syntax|statement) to\\b", "$1");
        for (String w : command.split(" ")) {
            if (w.isEmpty()) continue;
            out.add(w);
            out.add(stem(w));
        }
        return out;
    }

    /** Best entry for the question within the topic (all topics when null); null when nothing scores. */
    static CheatData.Entry best(String command, String topic) {
        Set<String> have = words(command);
        CheatData.Entry best = null;
        int bestScore = 0;
        for (CheatData.Entry e : CheatData.ALL) {
            if (topic != null && !e.topic.equals(topic)) continue;
            int score = 0;
            for (String alt : e.keys.split("\\|")) {
                String[] need = alt.split("\\+");
                boolean all = true;
                for (String n : need) {
                    if (!have.contains(n) && !have.contains(stem(n))) {
                        all = false;
                        break;
                    }
                }
                // a single-word alternative is weak: it must be the topic word's neighbour, so it scores low
                if (all) score = Math.max(score, need.length * 10 + (alt.equals(String.join("+", need)) ? 0 : 0));
            }
            if (score > bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    /** True when the sentence is a request for a command or snippet (so "what is docker" goes to the web). */
    static boolean asksForCommand(String command) {
        return ASK.matcher(command).find();
    }

    private static final Pattern CODE_NOUN = Pattern.compile("\\b(?:command|commands|snippet|syntax|query|code|one liner|oneliner|cheat ?sheet)\\b");

    /**
     * The answer for a sentence, or null when it isn't a cheat-sheet question. A sentence that names a
     * topic (git, docker, sql...) and asks for a command but has no entry gets a {@link #NOT_FOUND} hit.
     */
    public static Hit lookup(String rawCommand) {
        String command = Jargon.fix(rawCommand);
        Hit h = httpCode(command);
        if (h != null) return h;
        h = port(command);
        if (h != null) return h;
        h = bigO(command);
        if (h != null) return h;
        String topic = topic(command);
        boolean cheat = command.matches(".*\\bcheat ?sheet\\b.*");
        if (topic == null && !cheat) {
            return null;
        }
        if (!asksForCommand(command) && !cheat) return null;
        CheatData.Entry e = best(command, topic);
        if (e == null) {
            if (cheat && topic != null) return topicSummary(topic);
            return topic != null && CODE_NOUN.matcher(command).find() ? NOT_FOUND : null;
        }
        String said = spoken(e);
        if (said.length() > LONG_SPOKEN) {
            // too long to listen to: the words explain it, the exact text goes to the notification
            return new Hit(new Say(e.en + " It is a long one, so I won't read it out; it is in your notifications.", e.ta + " இது நீளமானது, அதனால் படிக்கவில்லை; அறிவிப்பில் உள்ளது."), e.code);
        }
        return new Hit(new Say(e.en + " The command is: " + said + ".", e.ta + " Command: " + said + "."), e.code);
    }

    /** Longest code read out loud, in characters of its spoken form. */
    static final int LONG_SPOKEN = 150;

    /** Marker: asked for a command on a known topic but the sheet has no entry. */
    public static final Hit NOT_FOUND = new Hit(new Say("", ""), "");

    static String spoken(CheatData.Entry e) {
        return Speak.lowerHead(Speak.code(e.code));
    }

    private static Hit topicSummary(String topic) {
        List<String> names = new ArrayList<>();
        for (CheatData.Entry e : CheatData.ALL) if (e.topic.equals(topic)) names.add(e.code);
        int n = names.size();
        return new Hit(new Say("My " + topic + " cheat sheet has " + n + " entries. Ask for one, for example: " + example(topic) + ".",
                "என் " + topic + " cheat sheet-இல் " + n + " பதிவுகள் உள்ளன. ஒன்றைக் கேளுங்கள், எ.கா: " + example(topic) + "."), "");
    }

    private static String example(String topic) {
        switch (topic) {
            case "git": return "git command to undo the last commit";
            case "linux": return "linux command to find a file";
            case "adb": return "adb command to install an apk";
            case "docker": return "docker command to list containers";
            case "kubectl": return "kubectl command to list pods";
            case "sql": return "sql syntax for a left join";
            case "regex": return "regex for digits";
            case "java": return "java snippet to read a file";
            default: return "ofbiz snippet to find a record";
        }
    }

    /** All entries, for tests. */
    static List<CheatData.Entry> entries() {
        return CheatData.ALL;
    }

    /** For tests: every HTTP code known. */
    static Map<Integer, String[]> httpCodes() {
        return new HashMap<>(HTTP);
    }
}
