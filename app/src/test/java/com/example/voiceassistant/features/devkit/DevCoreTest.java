package com.example.voiceassistant.features.devkit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DevCoreTest {
    /** Friday 14 November 2026. */
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    // ---------------------------------------------------------------- dates

    @Test
    public void spokenDates() {
        assertEquals(TODAY.plusDays(1), DevDates.parse("review the pr tomorrow", TODAY));
        assertEquals(LocalDate.of(2026, 11, 20), DevDates.parse("by friday", TODAY));
        assertEquals(LocalDate.of(2026, 11, 16), DevDates.parse("on monday", TODAY));
        assertEquals(LocalDate.of(2026, 11, 16), DevDates.parse("next week", TODAY));
        assertEquals(LocalDate.of(2026, 11, 14), DevDates.parse("by end of day", TODAY));
        assertEquals(LocalDate.of(2026, 11, 20), DevDates.parse("by the end of the week", TODAY));
        assertEquals(LocalDate.of(2026, 11, 17), DevDates.parse("in 3 days", TODAY));
        assertEquals(LocalDate.of(2026, 11, 28), DevDates.parse("in two weeks", TODAY));
        assertEquals(LocalDate.of(2026, 11, 30), DevDates.parse("by end of month", TODAY));
        assertEquals(LocalDate.of(2026, 11, 20), DevDates.parse("on the 20th", TODAY));
        assertEquals(LocalDate.of(2026, 12, 5), DevDates.parse("by 5 december", TODAY));
        assertEquals(LocalDate.of(2027, 1, 3), DevDates.parse("on january 3", TODAY));
        assertEquals(TODAY.plusDays(2), DevDates.parse("day after tomorrow", TODAY));
        assertNull(DevDates.parse("fix the login bug", TODAY));
        assertNull(DevDates.parse("sort the mon list", TODAY));
        assertEquals("review the pr", DevDates.strip("review the pr by friday", DevDates.find("review the pr by friday", TODAY)));
        assertEquals("Friday", DevDates.say(LocalDate.of(2026, 11, 20), TODAY).en);
        assertEquals("tomorrow", DevDates.say(TODAY.plusDays(1), TODAY).en);
        assertEquals("Monday 30 November", DevDates.say(LocalDate.of(2026, 11, 30), TODAY).en);
    }

    // ---------------------------------------------------------------- jargon

    @Test
    public void speechMistakes() {
        assertEquals("git commit", Jargon.fix("get commit"));
        assertEquals("git stash pop", Jargon.fix("get stash pop"));
        assertEquals("git status", Jargon.fix("get status"));
        assertEquals("get a coffee", Jargon.fix("get a coffee"));
        assertEquals("get the status of my order", Jargon.fix("get the status of my order"));
        assertEquals("json escape", Jargon.fix("jason escape"));
        assertEquals("sql syntax", Jargon.fix("sequel syntax"));
        assertEquals("mysql port", Jargon.fix("my sequel port"));
        assertEquals("docker run", Jargon.fix("doctor run"));
        assertEquals("see the doctor", Jargon.fix("see the doctor"));
        assertEquals("kubectl get pods", Jargon.fix("cube control get pods"));
        assertEquals("adb devices", Jargon.fix("a d b devices"));
        assertEquals("nginx port", Jargon.fix("engine x port"));
        assertEquals("regex for digits", Jargon.fix("regular expression for digits"));
        assertEquals("github status", Jargon.fix("git hub status"));
        assertEquals("http 502", Jargon.fix("http five oh two"));
        assertEquals("ofbiz entity query", Jargon.fix("o f biz entity query"));
        assertEquals("stack overflow", Jargon.fix("stackoverflow"));
    }

    // ---------------------------------------------------------------- work log

    private static long at(LocalDate d, int hour) {
        return d.atTime(hour, 0).atZone(IST).toInstant().toEpochMilli();
    }

    @Test
    public void workLogRoundTripAndReports() {
        List<WorkLog.Entry> all = new ArrayList<>();
        all.add(new WorkLog.Entry(1, at(TODAY.minusDays(1), 10), 120, "fixed the login bug"));
        all.add(new WorkLog.Entry(2, at(TODAY.minusDays(1), 15), 0, "reviewed ravi's pr"));
        all.add(new WorkLog.Entry(3, at(TODAY, 9), 30, "wrote tests\tfor orders\nnewline"));
        List<WorkLog.Entry> back = WorkLog.decode(WorkLog.encode(all));
        assertEquals(3, back.size());
        assertEquals("wrote tests for orders newline", back.get(2).text);
        assertEquals(2, WorkLog.forDay(back, TODAY.minusDays(1), IST).size());
        Say y = WorkLog.dayReport(WorkLog.forDay(back, TODAY.minusDays(1), IST), new Say("yesterday", "நேற்று"));
        assertEquals("Yesterday you logged 2 things: fixed the login bug and reviewed ravi's pr. That is 2 hours in total.", y.en);
        Say none = WorkLog.dayReport(new ArrayList<>(), new Say("today", "இன்று"));
        assertTrue(none.en.startsWith("Your work log is empty for today."));
        assertTrue(WorkLog.decode("garbage\n1\t2\n").isEmpty());
        assertEquals(LocalDate.of(2026, 11, 13), WorkLog.previousWorkday(TODAY));
        assertEquals(LocalDate.of(2026, 11, 13), WorkLog.previousWorkday(LocalDate.of(2026, 11, 16)));
        assertEquals(LocalDate.of(2026, 11, 13), WorkLog.previousWorkday(LocalDate.of(2026, 11, 15)));
        assertEquals(LocalDate.of(2026, 11, 9), WorkLog.monday(TODAY));
        assertEquals("1 hour 30 minutes", WorkLog.duration(90).en);
        assertEquals("45 minutes", WorkLog.duration(45).en);
    }

    @Test
    public void standupAndWeek() {
        List<WorkLog.Entry> y = Arrays.asList(new WorkLog.Entry(1, at(TODAY.minusDays(1), 10), 0, "fixed login bug"));
        Say s = WorkLog.standup(y, new Say("yesterday", "நேற்று"), Arrays.asList("review ravi's pr, high priority"), 2, Arrays.asList("api access"));
        assertEquals("Stand-up. Yesterday: fixed login bug. Today: review ravi's pr, high priority and 2 more. Blockers: api access.", s.en);
        Say empty = WorkLog.standup(new ArrayList<>(), new Say("yesterday", "நேற்று"), new ArrayList<>(), 0, new ArrayList<>());
        assertEquals("Stand-up. Yesterday: nothing logged. Today: no open tasks. Blockers: none.", empty.en);
        List<WorkLog.Entry> week = Arrays.asList(
                new WorkLog.Entry(1, at(LocalDate.of(2026, 11, 10), 10), 60, "a"),
                new WorkLog.Entry(2, at(LocalDate.of(2026, 11, 12), 10), 60, "b"));
        Say w = WorkLog.week(week, LocalDate.of(2026, 11, 9), TODAY, IST, new Say("this week", "இந்த வாரம்"));
        assertTrue(w.en, w.en.startsWith("Timesheet for this week: 2 entries, 2 hours logged. Tuesday 10 November: a (1 hour). Thursday 12 November: b (1 hour)."));
        assertTrue(WorkLog.week(new ArrayList<>(), LocalDate.of(2026, 11, 9), TODAY, IST, new Say("this week", "இந்த வாரம்")).en.contains("Nothing is logged"));
    }

    // ---------------------------------------------------------------- tasks

    @Test
    public void tasksOrderAndMatch() {
        long today = TODAY.toEpochDay();
        List<Tasks.Task> all = new ArrayList<>();
        all.add(new Tasks.Task(1, "write docs", Tasks.LOW, 0, today - 3, 0, false));
        all.add(new Tasks.Task(2, "review ravi's pr", Tasks.HIGH, today + 6, today - 1, 0, false));
        all.add(new Tasks.Task(3, "fix login timeout", Tasks.HIGH, today, today, 0, false));
        all.add(new Tasks.Task(4, "api access", Tasks.MEDIUM, 0, today, 0, true));
        all.add(new Tasks.Task(5, "old thing", Tasks.MEDIUM, 0, today - 9, 12345L, false));
        List<Tasks.Task> open = Tasks.open(all);
        assertEquals(3, open.size());
        assertEquals(3, open.get(0).id);
        assertEquals(2, open.get(1).id);
        assertEquals(1, open.get(2).id);
        assertEquals(1, Tasks.blockers(all).size());
        List<Tasks.Task> back = Tasks.decode(Tasks.encode(all));
        assertEquals(5, back.size());
        assertTrue(back.get(3).blocker);
        assertEquals(12345L, back.get(4).doneAt);
        assertEquals(2, Tasks.find(all, "pr review", false).id);
        assertEquals(2, Tasks.find(all, "the review of ravi pr", false).id);
        assertEquals(3, Tasks.find(all, "login", false).id);
        assertNull(Tasks.find(all, "deploy", false));
        assertNull(Tasks.find(all, "old thing", false));
        assertNull(Tasks.find(all, "api access", false));
        assertEquals(4, Tasks.find(all, "api access", true).id);
        Say plate = Tasks.plate(all, TODAY, 5);
        assertEquals("You have 3 open tasks: fix login timeout, high priority, due today, review ravi's pr, high priority, due Friday and write docs. 2 are carried over from earlier days.", plate.en);
        assertTrue(Tasks.plate(new ArrayList<>(), TODAY, 5).en.startsWith("Nothing is on your plate."));
        Say added = Tasks.added(open.get(1), TODAY);
        assertEquals("Added task: review ravi's pr, high priority, due Friday.", added.en);
        assertTrue(plate.ta.contains("அதிக முன்னுரிமை"));
    }

    // ---------------------------------------------------------------- versions

    @Test
    public void versionsReadingAndPicking() {
        assertEquals("3.22.0", Versions.highestStable(Arrays.asList("3.9", "3.22.0", "3.21.0", "3.23.0-RC1", "3.10")));
        assertEquals("4.1.2", Versions.highestStable(Arrays.asList("4.1.2", "4.2.0-RC2", "4.2.0-M1", "4.1.10-SNAPSHOT", "4.0.9")));
        assertEquals("33.8.0-jre", Versions.highestStable(Arrays.asList("33.8.0-jre", "33.7.0-jre", "33.9.0-rc1")));
        assertEquals("33.8.0-jre", Versions.highestStable(Arrays.asList("33.8.0-android", "33.8.0-jre", "33.7.0-android")));
        assertEquals("1.18.48", Versions.highestStable(Arrays.asList("1.18.48", "1.18.9", "1.19.0.Beta")));
        assertNull(Versions.highestStable(Arrays.asList("1.0-alpha", "1.0-beta")));
        String xml = "<metadata><versioning><latest>3.22.0</latest><release>3.22.0</release><versions><version>3.0</version><version>3.22.0</version></versions></versioning></metadata>";
        assertEquals(Arrays.asList("3.0", "3.22.0"), Versions.mavenVersions(xml.replace("<latest>3.22.0</latest>", "")));
        assertEquals("19.2.0", Versions.npmVersion("{\"name\":\"react\",\"version\":\"19.2.0\",\"description\":\"x\"}"));
        assertEquals("2.34.2", Versions.pypiVersion("{\"info\":{\"name\":\"requests\",\"version\":\"2.34.2\"},\"releases\":{}}"));
        String eol = "[{\"cycle\":\"27\",\"lts\":false,\"latest\":\"27.0.1\"},{\"cycle\":\"25\",\"lts\":\"2025-09-16\",\"latest\":\"25.0.4\"},{\"cycle\":\"21\",\"lts\":\"2023-09-19\",\"latest\":\"21.0.9\"}]";
        Versions.Eol e = Versions.eol(eol, TODAY);
        assertEquals("27.0.1", e.latest);
        assertEquals("25.0.4", e.lts);
        Versions.Eol py = Versions.eol("[{\"cycle\":\"3.15\",\"latest\":\"3.15.2\",\"lts\":false}]", TODAY);
        assertNull(py.lts);
        assertNull(Versions.eol("<html>Not found</html>", TODAY));
        assertEquals(Versions.Kind.MAVEN, Versions.resolve("spring boot", "").kind);
        assertEquals("org.springframework.boot:spring-boot", Versions.resolve("spring boot", "").id);
        assertEquals(Versions.Kind.NPM, Versions.resolve("react", "").kind);
        assertEquals(Versions.Kind.PYPI, Versions.resolve("requests", "").kind);
        assertEquals(Versions.Kind.EOL, Versions.resolve("java", "").kind);
        assertEquals("some-pkg", Versions.resolve("some pkg", "npm").id);
        assertNull(Versions.resolve("whatsapp", ""));
        assertTrue(Versions.say(Versions.resolve("java", ""), "27.0.1", "25.0.4").en.contains("long term support release is 25 point 0 point 4"));
        assertFalse(Versions.say(Versions.resolve("python", ""), "3.15.2", null).en.contains("long term"));
    }

    @Test
    public void miniJson() {
        String j = "{\"a\":\"x\\\"y\",\"b\":\"line\\nnext \\u00e9\",\"n\": 12, \"t\":true, \"items\":[{\"title\":\"One &amp; two\"},{\"title\":\"Two\"}]}";
        assertEquals("x\"y", MiniJson.string(j, "a"));
        assertEquals("line\nnext é", MiniJson.string(j, "b"));
        assertEquals("12", MiniJson.literal(j, "n"));
        assertEquals("true", MiniJson.literal(j, "t"));
        assertEquals(Arrays.asList("One &amp; two", "Two"), MiniJson.strings(j, "title"));
        assertNull(MiniJson.string(j, "zzz"));
        assertNull(MiniJson.string(null, "a"));
        assertEquals(2, MiniJson.objects("[{\"a\":1},{\"b\":\"}\"}]").size());
    }

    @Test
    public void nothingSaysSir() {
        Say[] says = {Tasks.plate(new ArrayList<>(), TODAY, 3), WorkLog.dayReport(new ArrayList<>(), new Say("today", "இன்று")), Convert.sprint("sprint 1 of 2"),
                Cron.explain("0 9 * * 1-5")};
        for (Say s : says) {
            assertFalse(s.en, s.en.toLowerCase().matches(".*\\bsir\\b.*"));
            assertNotNull(s.ta);
        }
    }
}
