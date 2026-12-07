package com.example.voiceassistant.answers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class QueryRewriterTest {
    // ------------------------------------------------------------------ clean

    @Test
    public void politeRequestsBecomeCommands() {
        assertEquals("call ravi", QueryRewriter.clean("can you call ravi"));
        assertEquals("open youtube", QueryRewriter.clean("could you open youtube"));
        assertEquals("set an alarm for 6 am", QueryRewriter.clean("please can you set an alarm for 6 am"));
        assertEquals("call amma", QueryRewriter.clean("can you please call amma"));
        assertEquals("open whatsapp", QueryRewriter.clean("would you open whatsapp"));
        assertEquals("turn on the torch", QueryRewriter.clean("will you turn on the torch"));
        assertEquals("call ravi", QueryRewriter.clean("would you mind calling ravi"));
    }

    @Test
    public void wakeWordsAndFillersAreStripped() {
        assertEquals("tell me a joke", QueryRewriter.clean("jarvis could you tell me a joke"));
        assertEquals("what is the time", QueryRewriter.clean("um what is the time please"));
        assertEquals("what's the weather", QueryRewriter.clean("hey jarvis okay so what's the weather"));
        assertEquals("what is the capital of france", QueryRewriter.clean("uh what is the uh capital of france"));
        assertEquals("open camera", QueryRewriter.clean("ok jarvis, open camera"));
        assertEquals("who is the prime minister", QueryRewriter.clean("well you know who is the prime minister"));
    }

    @Test
    public void knowledgeWrappersAreStripped() {
        assertEquals("tell me the weather in chennai", QueryRewriter.clean("could you tell me the weather in chennai"));
        assertEquals("who is the chief minister of kerala", QueryRewriter.clean("do you know who is the chief minister of kerala"));
        assertEquals("chola dynasty", QueryRewriter.clean("i want to know about chola dynasty"));
        assertEquals("what is photosynthesis", QueryRewriter.clean("i would like to know what is photosynthesis"));
        assertEquals("the weather tomorrow", QueryRewriter.clean("let me know the weather tomorrow"));
        assertEquals("who invented the telephone", QueryRewriter.clean("tell me who invented the telephone"));
        assertEquals("call ravi", QueryRewriter.clean("i want you to call ravi"));
        assertEquals("set a timer", QueryRewriter.clean("i need you to set a timer for me"));
    }

    @Test
    public void definitionalAndPlainCommandsAreKept() {
        assertEquals("tell me about the taj mahal", QueryRewriter.clean("tell me about the taj mahal"));
        assertEquals("can dogs eat chocolate", QueryRewriter.clean("can dogs eat chocolate"));
        assertEquals("tell me a joke", QueryRewriter.clean("tell me a joke"));
        assertEquals("what time is it now", QueryRewriter.clean("what time is it now"));
        assertEquals("yes", QueryRewriter.clean("yes"));
        assertEquals("no", QueryRewriter.clean("no"));
        assertEquals("one", QueryRewriter.clean("one"));
        assertEquals("stop", QueryRewriter.clean("stop"));
        assertEquals("okay", QueryRewriter.clean("okay"));
        assertEquals("well done", QueryRewriter.clean("well done"));
        assertEquals("is coffee good for me", QueryRewriter.clean("is coffee good for me"));
    }

    @Test
    public void stutteredWordsCollapse() {
        assertEquals("what is the time", QueryRewriter.clean("what is the the time"));
        assertEquals("call ravi", QueryRewriter.clean("can you can you call ravi"));
        assertEquals("call 98765 98765", QueryRewriter.clean("call 98765 98765"));
    }

    @Test
    public void neverEmpty() {
        assertEquals("jarvis", QueryRewriter.clean("jarvis"));
        assertEquals("please", QueryRewriter.clean("please"));
        assertEquals("um", QueryRewriter.clean("um"));
        assertEquals("can you", QueryRewriter.clean("can you"));
        assertTrue(QueryRewriter.isOnlyFiller("um"));
        assertTrue(QueryRewriter.isOnlyFiller("hmm, you know"));
        assertFalse(QueryRewriter.isOnlyFiller("okay"));
        assertFalse(QueryRewriter.isOnlyFiller("um call ravi"));
    }

    @Test
    public void dictatedTextIsKeptExactly() {
        assertEquals("send a message to ravi saying please come home please",
                QueryRewriter.clean("um can you send a message to ravi saying please come home please"));
        assertEquals("note down buy the the milk please", QueryRewriter.clean("could you note down buy the the milk please"));
    }

    @Test
    public void repliesToQuestionsOnlyLoseFillers() {
        assertEquals("come home soon please", QueryRewriter.cleanReply("um come home soon please"));
        assertEquals("yes", QueryRewriter.cleanReply("jarvis yes"));
        assertEquals("the second one", QueryRewriter.cleanReply("uh the second one"));
        assertEquals("um", QueryRewriter.cleanReply("um"));
    }

    @Test
    public void tamilIsLeftAlone() {
        assertEquals("ரவியை அழை", QueryRewriter.clean("ரவியை அழை"));
        assertEquals("முதல்வர் யார்", QueryRewriter.complete("முதல்வர் யார்", null, null));
    }

    // ------------------------------------------------------------------ complete

    @Test
    public void relationFragmentsBecomeQuestions() {
        assertEquals("How old is modi?", QueryRewriter.complete("modi age", null, null));
        assertEquals("How old is modi?", QueryRewriter.complete("age of modi", null, null));
        assertEquals("What is the capital of australia?", QueryRewriter.complete("capital australia", null, null));
        assertEquals("What is the capital of australia?", QueryRewriter.complete("australia capital", null, null));
        assertEquals("Who is the CEO of google?", QueryRewriter.complete("google ceo", null, null));
        assertEquals("When was sundar pichai born?", QueryRewriter.complete("sundar pichai birthday", null, null));
        assertEquals("What is the population of india?", QueryRewriter.complete("india population", null, null));
        assertEquals("What is the height of everest?", QueryRewriter.complete("everest height", null, null));
        assertEquals("Who wrote harry potter?", QueryRewriter.complete("harry potter author", null, null));
        assertEquals("Who invented telephone?", QueryRewriter.complete("telephone inventor", null, null));
        assertEquals("Who founded google?", QueryRewriter.complete("google founder", null, null));
        assertEquals("Who is the wife of modi?", QueryRewriter.complete("modi wife", null, null));
    }

    @Test
    public void abbreviationsAreSpelledOut() {
        assertEquals("Who is the chief minister of tamil nadu?", QueryRewriter.complete("tn cm", null, null));
        assertEquals("Who is the prime minister of india?", QueryRewriter.complete("india pm", null, null));
        assertEquals("who is the chief minister of kerala", QueryRewriter.complete("who is the cm of kerala", null, null));
        assertEquals("10 cm in inches", QueryRewriter.complete("10 cm in inches", null, null));
    }

    @Test
    public void namesThatContainRelationWordsAreTopics() {
        assertEquals("Tell me about stephen king", QueryRewriter.complete("stephen king", null, null));
        assertEquals("Tell me about mother teresa", QueryRewriter.complete("mother teresa", null, null));
        assertEquals("Tell me about ice age", QueryRewriter.complete("ice age", null, null));
        assertEquals("Tell me about tamil language", QueryRewriter.complete("tamil language", null, null));
        assertEquals("Tell me about capital market", QueryRewriter.complete("capital market", null, null));
    }

    @Test
    public void imperativeDefinitions() {
        assertEquals("What is photosynthesis?", QueryRewriter.complete("explain photosynthesis", null, null));
        assertEquals("What is GDP?", QueryRewriter.complete("define gdp", null, null));
        assertEquals("What is serendipity?", QueryRewriter.complete("meaning of serendipity", null, null));
        assertEquals("What is serendipity?", QueryRewriter.complete("what is the meaning of serendipity", null, null));
        assertEquals("What is inflation?", QueryRewriter.complete("what does inflation mean", null, null));
        assertEquals("explain how rainbows form", QueryRewriter.complete("explain how rainbows form", null, null));
    }

    @Test
    public void ellipsisFollowUpsReuseTheLastQuestion() {
        String last = "who is the chief minister of tamil nadu";
        assertEquals("Who is the chief minister of kerala?", QueryRewriter.complete("and kerala", last, "tamil nadu"));
        assertEquals("Who is the chief minister of kerala?", QueryRewriter.complete("what about kerala", last, "tamil nadu"));
        assertEquals("Who is the chief minister of kerala?", QueryRewriter.complete("how about kerala", last, "tamil nadu"));
        assertEquals("Who is the chief minister of kerala?", QueryRewriter.complete("kerala?", last, "tamil nadu"));
        assertEquals("Who is the chief minister of kerala?", QueryRewriter.complete("and kerala", "who is the chief minister", "tamil nadu"));
        assertEquals("What is the population of china?",
                QueryRewriter.complete("and china", "what is the population of india", "india"));
        assertEquals("What's the weather in chennai tomorrow?",
                QueryRewriter.complete("what about tomorrow", "what's the weather in chennai", "chennai"));
        assertEquals("Tell me about kerala", QueryRewriter.complete("and kerala", null, null));
        // Not a follow-up: the user asked something new.
        assertEquals("how old is he", QueryRewriter.complete("how old is he", last, "tamil nadu"));
        assertEquals("who is the president", QueryRewriter.complete("and who is the president", last, "tamil nadu"));
    }

    @Test
    public void timeSensitiveFragments() {
        assertEquals("Who won the latest IPL?", QueryRewriter.complete("ipl winner", null, null));
        assertEquals("Who won the IPL 2024?", QueryRewriter.complete("ipl 2024 winner", null, null));
        assertEquals("What is the petrol price in chennai?", QueryRewriter.complete("petrol price chennai", null, null));
        assertEquals("What is the gold price in chennai today?", QueryRewriter.complete("gold rate in chennai today", null, null));
        assertEquals("What is the latest india vs australia score?", QueryRewriter.complete("india vs australia score", null, null));
        assertEquals("What are the latest election results?", QueryRewriter.complete("election results", null, null));
    }

    @Test
    public void bareTopicsAndFullQuestions() {
        assertEquals("Tell me about photosynthesis", QueryRewriter.complete("photosynthesis", null, null));
        assertEquals("Tell me about black hole", QueryRewriter.complete("black hole", null, null));
        assertEquals("Tell me about the great wall of china", QueryRewriter.complete("the great wall of china", null, null));
        assertEquals("can dogs eat chocolate", QueryRewriter.complete("can dogs eat chocolate", null, null));
        assertEquals("what is photosynthesis", QueryRewriter.complete("what is photosynthesis", null, null));
        assertEquals("why is the sky blue", QueryRewriter.complete("why is the sky blue", null, null));
        assertEquals("good morning", QueryRewriter.complete("good morning", null, null));
        assertEquals("okay", QueryRewriter.complete("okay", null, null));
        assertEquals("dogs eat chocolate", QueryRewriter.complete("dogs eat chocolate", null, null));
        // Structured sources understand these already.
        assertEquals("weather chennai", QueryRewriter.complete("weather chennai", null, null));
        assertEquals("dollar rate", QueryRewriter.complete("dollar rate", null, null));
        assertEquals("cricket news", QueryRewriter.complete("cricket news", null, null));
    }

    // ------------------------------------------------------------------ variants & context

    @Test
    public void variantsAreOrderedAndDistinct() {
        List<String> v = QueryRewriter.variants("modi age", null, null);
        assertEquals("How old is modi?", v.get(0));
        assertEquals("modi age", v.get(1));
        assertEquals(2, v.size());

        v = QueryRewriter.variants("photosynthesis", null, null);
        assertEquals("Tell me about photosynthesis", v.get(0));
        assertEquals("photosynthesis", v.get(1));
        assertEquals(2, v.size());

        v = QueryRewriter.variants("how does a rainbow form", null, null);
        assertEquals("how does a rainbow form", v.get(0));
        assertEquals("rainbow form", v.get(1));

        v = QueryRewriter.variants("where is chennai", null, null);
        assertEquals("Tell me about chennai", v.get(1));

        assertTrue(QueryRewriter.variants("explain photosynthesis", null, null).size() <= 3);
        assertEquals(1, QueryRewriter.variants("how old is he", null, null).size());
        assertEquals(1, QueryRewriter.variants("who won the latest ipl", null, null).size());
    }

    @Test
    public void entityOfAnsweredQuestions() {
        assertEquals("tamil nadu", QueryRewriter.entityOf("who is the chief minister of tamil nadu"));
        assertEquals("modi", QueryRewriter.entityOf("How old is modi?"));
        assertEquals("chennai", QueryRewriter.entityOf("what's the weather in chennai"));
        assertEquals("photosynthesis", QueryRewriter.entityOf("what is photosynthesis"));
        assertEquals("photosynthesis", QueryRewriter.entityOf("Tell me about photosynthesis"));
    }

    // ------------------------------------------------------------------ regressions

    @Test
    public void acknowledgementsKeepTheirMeaning() {
        assertEquals("ok", QueryRewriter.clean("ok sir"));
        assertEquals("okay", QueryRewriter.clean("okay sir"));
        assertEquals("alright", QueryRewriter.clean("alright sir"));
        assertEquals("ok", QueryRewriter.clean("ok jarvis"));
        assertEquals("no", QueryRewriter.clean("no sir"));
        assertEquals("thank you", QueryRewriter.clean("thank you sir"));
        assertEquals("hey buddy", QueryRewriter.clean("hey buddy"));
    }

    @Test
    public void addressWordsAndContractionsAreStripped() {
        assertEquals("the capital of japan", QueryRewriter.clean("i'd like to know the capital of japan"));
        assertEquals("call ravi", QueryRewriter.clean("i'd like you to call ravi"));
        assertEquals("modi age", QueryRewriter.clean("sir modi age"));
        assertEquals("modi age", QueryRewriter.clean("yeah modi age"));
        assertEquals("modi age", QueryRewriter.clean("hey modi age"));
        assertEquals("modi age", QueryRewriter.clean("bro modi age"));
        assertEquals("modi age", QueryRewriter.clean("modi age sir"));
        assertEquals("modi age", QueryRewriter.clean("is it possible to know modi age"));
        assertEquals("what is the time", QueryRewriter.clean("okay google what is the time"));
        assertEquals("How old is modi?", QueryRewriter.complete(QueryRewriter.clean("sir modi age"), null, null));
    }

    @Test
    public void thousandsSeparatorsSurvive() {
        assertEquals("convert 2000 dollars to rupees", QueryRewriter.clean("convert 2,000 dollars to rupees"));
        assertEquals("150000 rupees in dollars", QueryRewriter.clean("1,50,000 rupees in dollars"));
        assertEquals(2000.0, QueryParsers.parseCurrency(QueryRewriter.clean("convert 2,000 dollars to rupees")).amount, 0.001);
        assertEquals("call ravi then amma", QueryRewriter.clean("call ravi, then amma"));
    }

    @Test
    public void repeatedNamesAreNotStutters() {
        assertEquals("who was raja raja chola", QueryRewriter.clean("who was raja raja chola"));
        assertEquals("sri sri ravi shankar", QueryRewriter.clean("sri sri ravi shankar"));
        assertEquals("weather in bora bora", QueryRewriter.clean("weather in bora bora"));
        assertEquals("new york new york", QueryRewriter.clean("new york new york"));
        assertEquals("tell amma bye bye on whatsapp", QueryRewriter.clean("tell amma bye bye on whatsapp"));
        assertEquals("what is the time", QueryRewriter.clean("what what is the time"));
    }

    @Test
    public void followUpsOnlyFillTheSameKindOfSlot() {
        String cm = "Who is the chief minister of tamil nadu?";
        String cmEntity = QueryRewriter.entityOf(cm);
        // A request of its own, not a new subject for the last question.
        assertEquals("weather", QueryRewriter.complete("and the weather", cm, cmEntity));
        assertEquals("weather tomorrow", QueryRewriter.complete("and the weather tomorrow", "What is the capital of australia?", "australia"));
        assertEquals("tamil nadu news", QueryRewriter.complete("what about tamil nadu news", "What is the capital of australia?", "australia"));
        assertEquals("How old is modi?", QueryRewriter.complete("and modi age", cm, cmEntity));
        // Topics are not places.
        String weather = "What's the weather in chennai?";
        String city = QueryRewriter.entityOf(weather);
        assertEquals("Tell me about cricket", QueryRewriter.complete("what about cricket", weather, city));
        assertEquals("What's the weather in madurai?", QueryRewriter.complete("and madurai", weather, city));
        assertEquals("What's the weather in madurai?", QueryRewriter.followUp("and madurai", weather, city));
        // A person is not a place either, but only the geocoder can tell: the attempt is marked as a guess.
        assertEquals("What's the weather in modi?", QueryRewriter.followUp("and modi", weather, city));
        assertEquals(null, QueryRewriter.followUp("what about cricket", weather, city));
        assertEquals(null, QueryRewriter.followUp("and the weather", cm, cmEntity));
        assertEquals("Who is the chief minister of kerala?", QueryRewriter.followUp("and kerala", cm, cmEntity));
        List<String> v = QueryRewriter.variants("and the weather", cm, cmEntity);
        assertFalse(v.toString(), v.get(0).contains("minister"));
    }

    @Test
    public void followUpsNamingARelationAskAboutTheSameSubject() {
        assertEquals("What is the population of australia?",
                QueryRewriter.complete("and population", "What is the capital of australia?", "australia"));
        assertEquals("What is the population of australia?",
                QueryRewriter.complete("and the population", "What is the capital of australia?", "australia"));
        assertEquals("Who is the wife of modi?", QueryRewriter.complete("and wife", "How old is modi?", "modi"));
        String cm = "Who is the chief minister of tamil nadu?";
        assertEquals("Who is the governor of tamil nadu?", QueryRewriter.complete("and the governor", cm, "tamil nadu"));
        assertEquals("Who is the prime minister of tamil nadu?", QueryRewriter.complete("and pm", cm, "tamil nadu"));
        assertEquals("Who is the deputy chief minister of tamil nadu?",
                QueryRewriter.complete("and the deputy chief minister", cm, "tamil nadu"));
        assertEquals("Who is the mayor of chennai?", QueryRewriter.complete("and chennai mayor", cm, "tamil nadu"));
        assertEquals("What is the capital of kerala?",
                QueryRewriter.complete("and kerala", "What is the capital of tamil nadu?", "tamil nadu"));
    }

    @Test
    public void attributeFragmentsAskForTheAttribute() {
        assertEquals("What is the exam date of NEET?", QueryRewriter.complete("neet exam date", null, null));
        assertEquals("When is diwali?", QueryRewriter.complete("diwali date", null, null));
        assertEquals("What is the distance to moon?", QueryRewriter.complete("moon distance", null, null));
        assertEquals("What is the distance from sun to earth?", QueryRewriter.complete("sun distance earth", null, null));
        assertEquals("What is the distance from chennai to madurai?",
                QueryRewriter.complete("chennai to madurai distance", null, null));
        assertEquals("Who is the chairman of ISRO?", QueryRewriter.complete("isro chairman", null, null));
        assertEquals("Who is the governor of RBI?", QueryRewriter.complete("rbi governor", null, null));
        assertEquals("Who is the governor of tamil nadu?", QueryRewriter.complete("tamil nadu governor", null, null));
        assertEquals("Who is the finance minister of india?", QueryRewriter.complete("india finance minister", null, null));
        assertEquals("Who is the leader of DMK?", QueryRewriter.complete("dmk leader", null, null));
        assertEquals("What are the symptoms of heart attack?", QueryRewriter.complete("heart attack symptoms", null, null));
        assertEquals("What are the benefits of turmeric?", QueryRewriter.complete("turmeric benefits", null, null));
        assertEquals("What is the GDP of india?", QueryRewriter.complete("india gdp", null, null));
        // Searches, not topics: searched as spoken.
        assertEquals("best mobile under 20000", QueryRewriter.complete("best mobile under 20000", null, null));
        assertEquals("next holiday", QueryRewriter.complete("next holiday", null, null));
        assertEquals("corona cases", QueryRewriter.complete("corona cases", null, null));
        // Names that merely contain such a word stay topics.
        assertEquals("Tell me about captain america", QueryRewriter.complete("captain america", null, null));
    }

    @Test
    public void attributeQuestionsAreNotDefinitional() {
        String q = "Who is the chairman of ISRO?";
        assertFalse(AnswerEngine.isDefinitional(q, SentenceRanker.keywords(q)));
        q = "Tell me about neet exam date";
        assertFalse(AnswerEngine.isDefinitional(q, SentenceRanker.keywords(q)));
        q = "Tell me about captain america";
        assertTrue(AnswerEngine.isDefinitional(q, SentenceRanker.keywords(q)));
        q = "Tell me about photosynthesis";
        assertTrue(AnswerEngine.isDefinitional(q, SentenceRanker.keywords(q)));
        assertTrue(QueryRewriter.asksForAttribute("who is the current chess champion"));
        assertFalse(QueryRewriter.asksForAttribute("tell me about captain america"));
    }

    @Test
    public void possessivesFromTranslationAreFacts() {
        assertEquals("How old is modi?", QueryRewriter.complete(QueryRewriter.clean("Modi's age"), null, null));
        assertEquals("Who is the wife of kohli?", QueryRewriter.complete(QueryRewriter.clean("Kohli's wife"), null, null));
        assertEquals("What is the population of india?", QueryRewriter.complete(QueryRewriter.clean("India's population"), null, null));
        assertEquals("What is the capital of india?", QueryRewriter.complete("the capital of india", null, null));
        assertEquals("modi", FactQuery.parse(QueryRewriter.complete("Modi's age", null, null)).entity);
    }

    @Test
    public void questionWordLastIsMovedToTheFront() {
        assertEquals("Who won the latest IPL?", QueryRewriter.complete("IPL who won", null, null));
        assertEquals("Who is the chief minister of tamil nadu?", QueryRewriter.complete("tamil nadu cm who", null, null));
        assertEquals("Why is sky blue?", QueryRewriter.complete("sky blue why", null, null));
        assertEquals("How old is modi?", QueryRewriter.complete("modi age what", null, null));
    }

    @Test
    public void championsHoldATitle() {
        assertEquals("Who is the current chess champion?", QueryRewriter.complete("chess champion", null, null));
        assertEquals("Who is the current world chess champion?", QueryRewriter.complete("world chess champion", null, null));
        assertEquals("Who won the latest world cup?", QueryRewriter.complete("world cup champion", null, null));
        assertEquals("Who won the latest IPL?", QueryRewriter.complete("ipl champions", null, null));
    }

    @Test
    public void winQuestionsKeepTheirContext() {
        String ipl = QueryRewriter.complete("ipl winner", null, null);
        String event = QueryRewriter.entityOf(ipl);
        assertEquals("ipl", event);
        assertEquals("Who won the latest world cup?", QueryRewriter.complete("and world cup", ipl, event));
        assertEquals("Who won the IPL 2024?", QueryRewriter.complete("and 2024", ipl, event));
        assertEquals("Who won the IPL 2023?", QueryRewriter.complete("and 2023", "Who won the IPL 2024?", "ipl 2024"));
        // Not an event: a new topic.
        assertEquals("Tell me about kerala", QueryRewriter.complete("and kerala", ipl, event));
        assertEquals("india vs australia",
                QueryRewriter.entityOf(QueryRewriter.complete("india vs australia score", null, null)));
    }
}
