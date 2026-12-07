package com.example.voiceassistant.features.world;

/** One headline on the phone: what the feed said plus what the on-device analysis made of it. Plain data. */
public final class WorldItem {
    public static final String WORLD = "WORLD";
    public static final String INDIA = "INDIA";
    public static final String TN = "TN";
    public static final String BUSINESS = "BUSINESS";

    public String id = "";
    public String title = "";
    public String link = "";
    public String source = "";
    public long pubMillis;
    public long fetchedMillis;
    /** Which feed it came from: WORLD, INDIA, TN or BUSINESS. */
    public String feed = WORLD;
    /** Where the story is about: WORLD, INDIA or TN (from the words, else the feed). */
    public String place = WORLD;
    public String clusterId = "";
    public int importance;
    /** -1 negative, 0 neutral, 1 positive (simple word counts). */
    public int sentiment;
    /** How many different publishers carry the same story. */
    public int sources = 1;

    public WorldItem() {}

    public WorldItem(String title, String link, String source, long pubMillis, String feed) {
        this.title = title == null ? "" : title;
        this.link = link == null ? "" : link;
        this.source = source == null ? "" : source;
        this.pubMillis = pubMillis;
        this.feed = feed == null ? WORLD : feed;
        this.place = this.feed.equals(BUSINESS) ? WORLD : this.feed;
        this.id = WorldAnalyzer.idOf(this.title);
        this.clusterId = this.id;
    }

    /** The section it is shown in: Business items stay business, the rest follow the place. */
    public String section() {
        return BUSINESS.equals(feed) ? BUSINESS : place;
    }

    /** When the story is dated: the publisher's time, else when the phone saw it. */
    public long when() {
        return pubMillis > 0 ? pubMillis : fetchedMillis;
    }
}
