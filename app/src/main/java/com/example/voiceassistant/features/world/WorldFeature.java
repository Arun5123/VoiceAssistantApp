package com.example.voiceassistant.features.world;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Know your world: "know your world" opens the screen; "what's the breaking news", "Tamil Nadu news", "India news",
 * "world news" read the strongest stories from the on-phone record; "today's brief", "what happened today", "evening brief" give
 * the end-of-day brief; "turn off breaking news alerts" and "turn off the evening world brief" are the two settings.
 * Plain "news", "today's news", "brief me" and "daily brief" stay with the news answers and the briefing.
 */
public class WorldFeature implements Feature {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final long WEEK_MS = 7 * 24 * 3_600_000L;

    @Override
    public String id() {
        return "world";
    }

    @Override
    public boolean matches(String command) {
        return WorldCommands.parse(command) != null;
    }

    /** Early: "world news" must not become a web search, "stop breaking news alerts" not the stop built-in. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        WorldCommands.Cmd cmd = WorldCommands.parse(command);
        Context app = c.context().getApplicationContext();
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (cmd.kind) {
            case KNOW:
                know(c, app);
                return;
            case BREAKING:
                breaking(c, app);
                return;
            case SECTION:
                section(c, app, cmd.place);
                return;
            case BRIEF:
                c.progress(c.t("ஒரு நொடி, இன்றைய உலக சுருக்கத்தைத் தயாரிக்கிறேன்...", "One moment, putting today's brief together..."), null);
                WORK.execute(() -> WorldBriefRunner.prepare(app, c.tamil(), c::reply));
                return;
            case BREAKING_ON:
                WorldStore.setBreaking(app, true);
                c.reply(c.t("சரி, முக்கிய செய்தி அறிவிப்புகள் இயக்கப்பட்டன. இரவு 10 முதல் காலை 7 வரை அனுப்ப மாட்டேன்.",
                        "Okay, breaking news alerts are on. I stay quiet from 10 at night to 7 in the morning."));
                return;
            case BREAKING_OFF:
                WorldStore.setBreaking(app, false);
                c.reply(c.t("சரி, முக்கிய செய்தி அறிவிப்புகளை நிறுத்திவிட்டேன். கேட்டால் இன்னும் சொல்வேன்.",
                        "Okay, no more breaking news alerts. You can still ask me for the breaking news."));
                return;
            case BRIEF_ON:
                WorldStore.setBrief(app, true);
                WorldSchedule.scheduleBrief(app);
                c.reply(c.t("சரி, தினமும் இரவு 9 மணிக்கு உலக சுருக்கம் சொல்கிறேன்.", "Okay, I'll give you the world brief every evening at 9."));
                return;
            case BRIEF_OFF:
                WorldStore.setBrief(app, false);
                WorldSchedule.scheduleBrief(app);
                c.reply(c.t("சரி, இரவு உலக சுருக்கத்தை நிறுத்திவிட்டேன். 'இன்றைய சுருக்கம்' என்று கேட்டால் சொல்வேன்.",
                        "Okay, no more evening world brief. You can still ask for today's brief."));
                return;
            default:
                c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
        }
    }

    // ------------------------------------------------------------------ screen

    private void know(Conversation c, Context app) {
        try {
            app.startActivity(WorldActivity.intent(app));
            WORK.execute(() -> WorldRefresh.run(app, false, false));
            c.launchAndEnd(true, c.t("உங்கள் உலகத்தைத் திறக்கிறேன்.", "Opening Know your world."));
        } catch (RuntimeException e) {
            c.launchAndEnd(false, c.t("அந்தத் திரையைத் திறக்க முடியவில்லை.", "I couldn't open that screen."));
        }
    }

    // ------------------------------------------------------------------ spoken news

    private void breaking(Conversation c, Context app) {
        c.progress(c.t("ஒரு நொடி, முக்கிய செய்திகளைப் பார்க்கிறேன்...", "One moment, checking the breaking news..."), null);
        WORK.execute(() -> {
            WorldRefresh.run(app, false, false);
            long now = System.currentTimeMillis();
            List<WorldItem> all = WorldStore.load(app);
            List<WorldItem> hot = WorldLog.breaking(all, now, 3);
            boolean any = !hot.isEmpty();
            List<WorldItem> use = any ? hot : WorldLog.topStories(all, null, now, 6 * 3_600_000L, 2);
            if (use.isEmpty()) {
                MainThread.get().post(() -> c.reply(noNews(c)));
                return;
            }
            List<String> lines = new ArrayList<>();
            for (WorldItem it : use) lines.add(it.title);
            long asOf = WorldLog.newestFetch(all, null);
            speak(c, lines, any ? c.t("முக்கிய செய்தி. ", "Breaking news. ")
                    : c.t("இப்போது பெரிய முக்கிய செய்தி எதுவும் இல்லை. சமீபத்திய முக்கிய செய்திகள். ", "Nothing breaking right now. The strongest recent stories. "), asOf);
        });
    }

    private void section(Conversation c, Context app, String place) {
        c.progress(c.t("ஒரு நொடி...", "One moment..."), null);
        WORK.execute(() -> {
            WorldRefresh.run(app, false, false);
            long now = System.currentTimeMillis();
            List<WorldItem> all = WorldStore.load(app);
            List<WorldItem> top = WorldLog.topStories(all, place, now, 24 * 3_600_000L, 3);
            if (top.isEmpty()) top = WorldLog.topStories(all, place, now, WEEK_MS, 3);
            if (top.isEmpty()) {
                MainThread.get().post(() -> c.reply(noNews(c)));
                return;
            }
            List<String> lines = new ArrayList<>();
            for (WorldItem it : top) lines.add(it.title);
            String head = WorldItem.TN.equals(place) ? c.t("தமிழ்நாட்டின் முக்கிய செய்திகள். ", "Latest from Tamil Nadu. ")
                    : WorldItem.INDIA.equals(place) ? c.t("இந்தியாவின் முக்கிய செய்திகள். ", "Latest from India. ")
                    : c.t("உலகின் முக்கிய செய்திகள். ", "Latest from the world. ");
            speak(c, lines, head, WorldLog.newestFetch(all, null));
        });
    }

    private static String noNews(Conversation c) {
        return c.t("இப்போது செய்திகளைப் பெற முடியவில்லை. இணையம் இருக்கிறதா எனப் பாருங்கள், பிறகு மீண்டும் கேளுங்கள்.",
                "I couldn't get the news just now. Please check the internet and ask me again.");
    }

    /** Headlines are English; for Tamil replies they are translated on the phone first. Any thread. */
    private static void speak(Conversation c, List<String> lines, String head, long asOf) {
        boolean ta = c.tamil();
        String tail = asOf > 0 ? " " + WorldFmt.asOf(asOf, ta) + "." : "";
        if (!ta) {
            MainThread.get().post(() -> c.reply(head + join(lines) + tail));
            return;
        }
        MainThread.get().post(() -> WorldTranslate.all(lines, out -> c.reply(head + join(out) + tail)));
    }

    static String join(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l.replaceAll("[.!?]+$", "")).append(". ");
        return sb.toString().trim();
    }

}
