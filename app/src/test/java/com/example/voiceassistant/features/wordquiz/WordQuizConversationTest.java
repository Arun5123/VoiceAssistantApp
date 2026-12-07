package com.example.voiceassistant.features.wordquiz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.os.Looper;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.utils.ConfigManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.lang.reflect.Field;

/**
 * The word quiz on Robolectric with the real store: yesterday's word at 7 PM (right answer, then
 * the new-word offer), turning it down, an unrelated reply, "quiz me on my words", and the
 * evening alarm when Jarvis isn't running.
 */
@RunWith(RobolectricTestRunner.class)
public class WordQuizConversationTest {
    private Application app;
    private FakeConversation c;
    private final WordQuizFeature feature = new WordQuizFeature();

    @Before
    public void setUp() throws Exception {
        app = RuntimeEnvironment.getApplication();
        c = new FakeConversation(app);
        ConfigManager.setOwnerName(app, "Arun");
        // The book is cached in a static; each test starts with a fresh store.
        Field cached = WordQuiz.class.getDeclaredField("cached");
        cached.setAccessible(true);
        cached.set(null, null);
    }

    /** Learned "candid" yesterday. */
    private WordBook.Entry yesterdaysWord() {
        WordBook b = WordQuiz.book(app);
        WordBook.Entry e = b.remember("candid", "truthful and straightforward; frank", "", WordQuiz.today() - 1);
        WordQuiz.save(app, b);
        return e;
    }

    private QuizFlow.Plan plan() {
        QuizFlow.Plan p = WordQuiz.plan(app);
        p.ai = null; // keywords only, no model in tests
        return p;
    }

    @Test
    public void rightAnswerIsPraisedThenNoNewWord() {
        WordBook.Entry e = yesterdaysWord();
        QuizFlow.evening(c, plan(), e);
        assertEquals("Quick quiz, Arun! Yesterday's word was 'candid'. What does it mean?", c.last());
        assertTrue(c.user("it means frank and truthful"));
        assertTrue(c.last(), c.last().endsWith("Want a new word for tomorrow?"));
        assertEquals(1, WordQuiz.book(app).find("candid").right);
        assertTrue(c.user("no"));
        assertEquals("Okay. See you tomorrow!", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void yesTeachesANewWordForTomorrow() {
        QuizFlow.evening(c, plan(), yesterdaysWord());
        c.user("frank");
        int before = WordQuiz.book(app).all().size();
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().endsWith("I'll ask you about it tomorrow!"));
        assertEquals(before + 1, WordQuiz.book(app).all().size());
    }

    @Test
    public void notNowEndsKindlyWithNothingScored() {
        QuizFlow.evening(c, plan(), yesterdaysWord());
        assertTrue(c.user("not now"));
        assertEquals("Okay, we'll do it another time.", c.last());
        WordBook.Entry e = WordQuiz.book(app).find("candid");
        assertEquals(0, e.right + e.wrong);
    }

    @Test
    public void unrelatedReplyToTheNewWordOfferRunsAsACommand() {
        QuizFlow.evening(c, plan(), yesterdaysWord());
        c.user("frank");
        assertFalse(c.user("call amma"));
    }

    @Test
    public void quizMeOnMyWordsWithAndWithoutWords() {
        assertTrue(feature.matches("quiz me on my words"));
        feature.handle(c, "quiz me on my words");
        assertTrue(c.last(), c.last().startsWith("You haven't learned any words with me yet."));
        yesterdaysWord();
        feature.handle(c, "quiz me on my words");
        assertEquals("Okay, one question. What does 'candid' mean?", c.last());
        assertTrue(c.user("stop the word quiz"));
        assertFalse(c.waiting());
    }

    @Test
    public void rememberHookFeedsTheQuiz() {
        WordQuiz.remember(app, "serendipity", null);
        assertNotNull(WordQuiz.book(app).find("serendipity"));
        feature.handle(c, "how many words have i learned");
        assertTrue(c.last(), c.last().contains("1"));
    }

    @Test
    public void eveningAlarmWithoutJarvisRunningDoesNotCrash() {
        yesterdaysWord();
        new WordQuiz.EveningReceiver().onReceive(app, new Intent());
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(c.said.isEmpty());
    }

    @Test
    public void turningTheEveningQuizOffAndOn() {
        feature.handle(c, "stop the evening word quiz");
        assertFalse(WordQuiz.isOn(app));
        feature.handle(c, "start the evening word quiz");
        assertTrue(WordQuiz.isOn(app));
    }
}
