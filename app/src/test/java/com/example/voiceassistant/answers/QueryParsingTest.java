package com.example.voiceassistant.answers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class QueryParsingTest {
    @Test
    public void factQuestionsSplitIntoEntityAndProperty() {
        FactQuery q = FactQuery.parse("who is the prime minister of india");
        assertEquals("india", q.entity);
        assertEquals("P6", q.properties[0]);

        q = FactQuery.parse("what is the capital of australia");
        assertEquals("australia", q.entity);
        assertEquals("P36", q.properties[0]);

        q = FactQuery.parse("how old is sundar pichai");
        assertEquals("sundar pichai", q.entity);
        assertEquals(FactQuery.Kind.AGE, q.kind);

        q = FactQuery.parse("who founded google");
        assertEquals("google", q.entity);
        assertEquals("P112", q.properties[0]);

        q = FactQuery.parse("தமிழ்நாட்டின் முதல்வர் யார்");
        assertEquals("தமிழ்நாட்டின்", q.entity);
        assertTrue(q.searchForms().contains("தமிழ்நாடு"));

        q = FactQuery.parse("இந்தியாவின் தலைநகரம் என்ன");
        assertTrue(q.searchForms().contains("இந்தியா"));
    }

    @Test
    public void missingPlaceDefaultsToTamilNaduOrIndia() {
        assertEquals("tamil nadu", FactQuery.parse("who is the chief minister").entity);
        assertEquals("india", FactQuery.parse("who is the prime minister").entity);
        assertEquals("தமிழ்நாடு", FactQuery.parse("முதல்வர் யார்").entity);
    }

    @Test
    public void nonFactQuestionsAreNotParsed() {
        assertNull(FactQuery.parse("what is photosynthesis"));
        assertNull(FactQuery.parse("tell me a story about a king who lived in a big castle near the sea"));
    }

    @Test
    public void followUpPronounsUseLastSubject() {
        assertEquals("how old is Narendra Modi", FactQuery.resolvePronouns("how old is he", "Narendra Modi"));
        assertEquals("what is photosynthesis", FactQuery.resolvePronouns("what is photosynthesis", "India"));
    }

    @Test
    public void weatherQuestions() {
        assertTrue(QueryParsers.isWeatherQuestion("what's the weather like"));
        assertTrue(QueryParsers.isWeatherQuestion("சென்னையில் மழை பெய்யுமா"));
        assertFalse(QueryParsers.isWeatherQuestion("who is the prime minister"));
        assertNull(QueryParsers.weatherCity("what's the weather like today"));
        assertEquals("chennai", QueryParsers.weatherCity("weather in chennai"));
        assertEquals("madurai", QueryParsers.weatherCity("will it rain tomorrow in madurai"));
        assertEquals("சென்னை", QueryParsers.weatherCity("சென்னையில் மழை பெய்யுமா"));
        assertTrue(QueryParsers.wantsTomorrow("weather tomorrow"));
    }

    @Test
    public void newsRequests() {
        assertTrue(QueryParsers.isNewsRequest("today's news"));
        assertTrue(QueryParsers.isNewsRequest("இன்றைய செய்திகள்"));
        assertNull(QueryParsers.newsTopic("what's the latest news"));
        assertEquals("cricket", QueryParsers.newsTopic("cricket news"));
        assertNull(QueryParsers.newsTopic("i want to hear the news"));
        assertNull(QueryParsers.newsTopic("can you tell me the latest headlines"));
        assertEquals("cricket", QueryParsers.newsTopic("i want to hear the cricket news"));
    }

    @Test
    public void parsesRssHeadlines() {
        String rss = "<rss><channel><title>Top stories</title><item><title>RCB win IPL 2026 final - ESPNcricinfo</title>"
                + "</item><item><title>Rain alert for Chennai &amp; suburbs - The Hindu</title></item></channel></rss>";
        assertEquals(Arrays.asList("RCB win IPL 2026 final", "Rain alert for Chennai & suburbs"),
                QueryParsers.rssHeadlines(rss, 5));
    }

    @Test
    public void currencyQuestions() {
        QueryParsers.CurrencyQuery q = QueryParsers.parseCurrency("50 euros in rupees");
        assertEquals(50, q.amount, 0.001);
        assertEquals("EUR", q.from);
        assertEquals("INR", q.to);

        q = QueryParsers.parseCurrency("what is the dollar rate today");
        assertEquals("USD", q.from);
        assertEquals("INR", q.to);

        assertNotNull(QueryParsers.parseCurrency("டாலர் மதிப்பு என்ன"));
        assertNull(QueryParsers.parseCurrency("50 hours to minutes"));
    }

    @Test
    public void spokenFormatting() {
        assertEquals("1.33 billion", SpokenText.bigNumber(1_326_093_247, false));
        assertEquals("132.6 கோடி", SpokenText.bigNumber(1_326_093_247, true));
        assertEquals("10 June 1972", SpokenText.wikidataDate("+1972-06-10T00:00:00Z", 11, false));
        assertEquals("1947", SpokenText.wikidataDate("+1947-00-00T00:00:00Z", 9, false));
        assertEquals(54, SpokenText.yearsSince("+1972-06-10T00:00:00Z", 2026, 10, 30));
        assertEquals(53, SpokenText.yearsSince("+1972-12-10T00:00:00Z", 2026, 10, 30));
        assertEquals("Mount Everest is Earth's highest mountain.",
                SpokenText.toSpeakable("Mount Everest (Nepali: सगरमाथा; /ˈɛvərɪst/) is Earth's highest mountain[1]."));
    }

    @Test
    public void ranksTheAnsweringSentenceFirst() {
        String q = "when did india get independence";
        List<String> keywords = SentenceRanker.keywords(q);
        double answer = SentenceRanker.score(q, keywords,
                "India became independent from British rule on 15 August 1947.", 5, true);
        double other = SentenceRanker.score(q, keywords,
                "India is the most populous country in the world.", 0, true);
        assertTrue(answer > other);
    }

    @Test
    public void abbreviationsDoNotEndSentences() {
        List<String> s = SentenceRanker.sentences("He lived between 100 BCE and 450 பொ.ஊ. in Madurai. Dr. Kalam was born in 1931. It rained.");
        assertEquals("He lived between 100 BCE and 450 பொ.ஊ. in Madurai.", s.get(0));
        assertEquals("Dr. Kalam was born in 1931.", s.get(1));
    }

    @Test
    public void definitionalQuestions() {
        assertTrue(AnswerEngine.isDefinitional("what is photosynthesis", SentenceRanker.keywords("what is photosynthesis")));
        assertFalse(AnswerEngine.isDefinitional("when did india get independence",
                SentenceRanker.keywords("when did india get independence")));
    }
}
