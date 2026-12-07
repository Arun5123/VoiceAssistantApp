package com.example.voiceassistant.features.devkit;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Latest stable versions: which registry to ask for a name, and how to read each answer. Names are only
 * accepted from the tables here (or when the user names the registry), so "latest version of WhatsApp"
 * stays a web question. Pure Java; the network part is in {@link DevOnline}.
 */
public final class Versions {
    private Versions() {}

    public enum Kind { MAVEN, NPM, PYPI, EOL }

    public static final class Source {
        public final Kind kind;
        /** Maven "group:artifact", npm or PyPI package name, or the endoflife.date product. */
        public final String id;
        public final String label;

        Source(Kind kind, String id, String label) {
            this.kind = kind;
            this.id = id;
            this.label = label;
        }
    }

    private static final Map<String, Source> TABLE = new LinkedHashMap<>();

    private static void maven(String coords, String label, String... names) {
        Source s = new Source(Kind.MAVEN, coords, label);
        for (String n : names) TABLE.put(n, s);
    }

    private static void npm(String id, String label, String... names) {
        Source s = new Source(Kind.NPM, id, label);
        for (String n : names) TABLE.put("npm:" + n, s);
    }

    private static void pypi(String id, String label, String... names) {
        Source s = new Source(Kind.PYPI, id, label);
        for (String n : names) TABLE.put("pypi:" + n, s);
    }

    private static void eol(String product, String label, String... names) {
        Source s = new Source(Kind.EOL, product, label);
        for (String n : names) TABLE.put(n, s);
    }

    static {
        maven("junit:junit", "JUnit 4", "junit 4", "junit4");
        maven("org.junit.jupiter:junit-jupiter", "JUnit 5", "junit", "junit 5", "junit5", "junit jupiter", "jupiter");
        maven("org.springframework.boot:spring-boot", "Spring Boot", "spring boot", "springboot");
        maven("org.springframework:spring-core", "Spring Framework", "spring", "spring framework", "spring core");
        maven("com.google.guava:guava", "Guava", "guava");
        maven("org.apache.commons:commons-lang3", "Apache Commons Lang", "commons lang", "commons lang3", "apache commons lang", "commons lang 3");
        maven("com.fasterxml.jackson.core:jackson-databind", "Jackson", "jackson", "jackson databind");
        maven("com.google.code.gson:gson", "Gson", "gson");
        maven("org.slf4j:slf4j-api", "SLF4J", "slf4j");
        maven("org.projectlombok:lombok", "Lombok", "lombok");
        maven("org.mockito:mockito-core", "Mockito", "mockito");
        maven("org.hibernate.orm:hibernate-core", "Hibernate", "hibernate");
        maven("com.squareup.okhttp3:okhttp", "OkHttp", "okhttp", "ok http");
        maven("com.squareup.retrofit2:retrofit", "Retrofit", "retrofit");
        maven("org.postgresql:postgresql", "PostgreSQL JDBC driver", "postgres driver", "postgresql driver", "postgres jdbc", "postgresql jdbc");
        maven("com.mysql:mysql-connector-j", "MySQL Connector/J", "mysql connector", "mysql driver", "mysql jdbc", "mysql connector j");
        maven("com.h2database:h2", "H2 database", "h2", "h2 database");
        maven("org.apache.logging.log4j:log4j-core", "Log4j", "log4j", "log4j 2", "log4j2");
        maven("org.apache.tomcat.embed:tomcat-embed-core", "Tomcat", "tomcat", "embedded tomcat");
        maven("org.apache.maven.plugins:maven-compiler-plugin", "Maven compiler plugin", "maven compiler plugin");
        maven("org.apache.httpcomponents.client5:httpclient5", "Apache HttpClient", "httpclient", "http client", "apache httpclient");
        maven("commons-io:commons-io", "Commons IO", "commons io");
        maven("org.apache.commons:commons-collections4", "Commons Collections", "commons collections");
        maven("org.apache.poi:poi", "Apache POI", "poi", "apache poi");
        maven("org.assertj:assertj-core", "AssertJ", "assertj");
        maven("org.jetbrains.kotlin:kotlin-stdlib", "Kotlin", "kotlin");
        maven("io.netty:netty-all", "Netty", "netty");

        npm("react", "React", "react");
        npm("react-dom", "React DOM", "react dom");
        npm("express", "Express", "express", "express js", "expressjs");
        npm("vue", "Vue", "vue", "vue js", "vuejs");
        npm("lodash", "Lodash", "lodash");
        npm("typescript", "TypeScript", "typescript");
        npm("next", "Next.js", "next js", "nextjs", "next");
        npm("webpack", "Webpack", "webpack");
        npm("axios", "Axios", "axios");
        npm("jest", "Jest", "jest");
        npm("@angular/core", "Angular", "angular");
        npm("svelte", "Svelte", "svelte");
        npm("eslint", "ESLint", "eslint");
        npm("prettier", "Prettier", "prettier");
        npm("vite", "Vite", "vite");
        npm("jquery", "jQuery", "jquery");
        npm("moment", "Moment.js", "moment", "moment js");
        npm("tailwindcss", "Tailwind CSS", "tailwind", "tailwind css");
        npm("npm", "npm", "npm");

        pypi("requests", "Requests", "requests");
        pypi("django", "Django", "django");
        pypi("flask", "Flask", "flask");
        pypi("numpy", "NumPy", "numpy");
        pypi("pandas", "pandas", "pandas");
        pypi("fastapi", "FastAPI", "fastapi", "fast api");
        pypi("pytest", "pytest", "pytest");
        pypi("scipy", "SciPy", "scipy");
        pypi("pillow", "Pillow", "pillow");
        pypi("sqlalchemy", "SQLAlchemy", "sqlalchemy", "sql alchemy");
        pypi("boto3", "boto3", "boto3", "boto 3");
        pypi("matplotlib", "Matplotlib", "matplotlib");
        pypi("pydantic", "Pydantic", "pydantic");
        pypi("selenium", "Selenium", "selenium");
        pypi("beautifulsoup4", "Beautiful Soup", "beautiful soup", "beautifulsoup", "bs4");
        pypi("pip", "pip", "pip");

        eol("oracle-jdk", "Java", "java", "jdk", "java development kit", "openjdk", "oracle jdk");
        eol("python", "Python", "python");
        eol("nodejs", "Node.js", "node", "nodejs", "node js");
        eol("go", "Go", "go", "golang", "go language");
        eol("ruby", "Ruby", "ruby");
        eol("php", "PHP", "php");
        eol("postgresql", "PostgreSQL", "postgres", "postgresql", "postgre sql");
        eol("mysql", "MySQL", "mysql");
        eol("kubernetes", "Kubernetes", "kubernetes", "k8s", "kubectl");
        eol("docker-engine", "Docker Engine", "docker", "docker engine");
        eol("ubuntu", "Ubuntu", "ubuntu");
        eol("spring-boot", "Spring Boot", "spring boot support");
    }

    /** A Maven source for coordinates found by a search. */
    static Source mavenSource(String coords, String label) {
        return new Source(Kind.MAVEN, coords, label);
    }

    private static String norm(String lib) {
        return lib.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9. ]", " ").replaceAll("\\s+", " ").trim();
    }

    public static boolean recognizes(String lib) {
        return resolve(lib, "") != null;
    }

    /** The registry for a name, honouring "npm"/"pypi"/"maven" when the user said it; null when unknown. */
    public static Source resolve(String lib, String ecosystem) {
        String n = norm(lib);
        if (ecosystem.equals("npm")) {
            Source s = TABLE.get("npm:" + n);
            return s != null ? s : new Source(Kind.NPM, n.replace(' ', '-'), lib);
        }
        if (ecosystem.equals("pypi")) {
            Source s = TABLE.get("pypi:" + n);
            return s != null ? s : new Source(Kind.PYPI, n.replace(' ', '-'), lib);
        }
        if (ecosystem.equals("maven")) {
            Source s = TABLE.get(n);
            if (s != null && s.kind == Kind.MAVEN) return s;
            return null;
        }
        Source s = TABLE.get(n);
        if (s != null) return s;
        s = TABLE.get("npm:" + n);
        if (s != null) return s;
        return TABLE.get("pypi:" + n);
    }

    // ------------------------------------------------------------------ reading answers

    private static final Pattern PRE = Pattern.compile("(?i).*(?:alpha|beta|[-.]rc|[-.]cr|milestone|[-.]m\\d|snapshot|preview|[-.]ea|[-.]dev|[-.]pre|[-.]b\\d|\\.0-b|incubat|nightly|canary|next).*");

    public static boolean stable(String version) {
        return version != null && !version.isEmpty() && !PRE.matcher(version).matches();
    }

    /** Numeric parts of a version, "33.8.0-jre" is 33, 8, 0. */
    static int[] parts(String v) {
        List<Integer> out = new ArrayList<>();
        Matcher m = Pattern.compile("\\d+").matcher(v.split("[-+]", 2)[0]);
        while (m.find() && out.size() < 6) {
            try {
                out.add(Integer.parseInt(m.group()));
            } catch (NumberFormatException e) {
                out.add(Integer.MAX_VALUE);
            }
        }
        int[] a = new int[out.size()];
        for (int i = 0; i < a.length; i++) a[i] = out.get(i);
        return a;
    }

    static int compare(String a, String b) {
        int[] x = parts(a);
        int[] y = parts(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? x[i] : 0;
            int q = i < y.length ? y[i] : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }

    /** The highest stable version in the list, or null. */
    public static String highestStable(List<String> versions) {
        String best = null;
        for (String v : versions) {
            if (!stable(v)) continue;
            int cmp = best == null ? 1 : compare(v, best);
            // Guava publishes -jre and -android builds of one version: the server-side -jre build is the one meant
            if (cmp > 0 || (cmp == 0 && v.endsWith("-jre") && !best.endsWith("-jre"))) best = v;
        }
        return best;
    }

    /** All {@code <version>} entries of a maven-metadata.xml. */
    public static List<String> mavenVersions(String xml) {
        List<String> out = new ArrayList<>();
        if (xml == null) return out;
        Matcher m = Pattern.compile("<version>([^<]+)</version>").matcher(xml);
        while (m.find()) out.add(m.group(1).trim());
        return out;
    }

    public static String npmVersion(String json) {
        return MiniJson.string(json, "version");
    }

    public static String pypiVersion(String json) {
        int info = json == null ? -1 : json.indexOf("\"info\"");
        return info < 0 ? null : MiniJson.string(json, "version", info);
    }

    /** endoflife.date: the first (newest) cycle's latest release, and the latest LTS release if any. */
    public static final class Eol {
        public final String latest;
        public final String lts;

        Eol(String latest, String lts) {
            this.latest = latest;
            this.lts = lts;
        }
    }

    public static Eol eol(String json, LocalDate today) {
        List<String> objs = MiniJson.objects(json);
        if (objs.isEmpty()) return null;
        String latest = MiniJson.string(objs.get(0), "latest");
        if (latest == null) return null;
        String lts = null;
        for (String o : objs) {
            String flag = MiniJson.literal(o, "lts");
            String date = MiniJson.string(o, "lts");
            boolean isLts = "true".equals(flag);
            if (!isLts && date != null && date.matches("\\d{4}-\\d{2}-\\d{2}")) {
                try {
                    isLts = !LocalDate.parse(date).isAfter(today);
                } catch (RuntimeException e) {
                    isLts = false;
                }
            }
            if (isLts) {
                lts = MiniJson.string(o, "latest");
                break;
            }
        }
        return new Eol(latest, lts);
    }

    /** "27.0.1.0.3" -> "27 point 0 point 1 point 0 point 3" (a long segment like a build date goes digit by digit); other characters stay. */
    public static String spoken(String version) {
        if (version == null) return "";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d+(?:\\.\\d+)+").matcher(version);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            StringBuilder sb = new StringBuilder();
            for (String seg : m.group().split("\\.")) {
                if (sb.length() > 0) sb.append(" point ");
                if (seg.length() > 3) {
                    for (int i = 0; i < seg.length(); i++) sb.append(i > 0 ? " " : "").append(seg.charAt(i));
                } else {
                    sb.append(seg);
                }
            }
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(sb.toString()));
        }
        m.appendTail(out);
        return out.toString();
    }

    public static Say say(Source s, String version, String lts) {
        String l = s.label;
        version = spoken(version);
        lts = lts == null ? null : spoken(lts);
        String en = "The latest stable " + l + (s.kind == Kind.EOL ? " release" : " version") + " is " + version + ".";
        String ta = "சமீபத்திய நிலையான " + l + (s.kind == Kind.EOL ? " வெளியீடு " : " பதிப்பு ") + version + ".";
        if (lts != null && !lts.equals(version)) {
            en += " The latest long term support release is " + lts + ".";
            ta += " சமீபத்திய நீண்டகால ஆதரவு வெளியீடு " + lts + ".";
        }
        String where = s.kind == Kind.MAVEN ? "Maven Central" : s.kind == Kind.NPM ? "the npm registry" : s.kind == Kind.PYPI ? "PyPI" : "endoflife dot date";
        String whereTa = s.kind == Kind.MAVEN ? "Maven Central" : s.kind == Kind.NPM ? "npm registry" : s.kind == Kind.PYPI ? "PyPI" : "endoflife.date";
        return new Say(en + " Source: " + where + ".", ta + " ஆதாரம்: " + whereTa + ".");
    }
}
