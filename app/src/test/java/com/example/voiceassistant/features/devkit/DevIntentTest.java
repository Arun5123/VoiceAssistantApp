package com.example.voiceassistant.features.devkit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class DevIntentTest {
    /** Friday 14 November 2026. */
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);

    private static DevIntent p(String s) {
        return DevIntent.parse(s, TODAY);
    }

    private static void is(DevIntent.Type t, String s) {
        DevIntent i = p(s);
        assertNotNull("'" + s + "' should parse", i);
        assertEquals("'" + s + "'", t, i.type);
    }

    private static void no(String s) {
        DevIntent i = p(s);
        assertNull("'" + s + "' should not be ours but is " + (i == null ? "" : i.type), i);
    }

    @Test
    public void logWork() {
        DevIntent i = p("log work fixed the login bug");
        assertEquals(DevIntent.Type.LOG_WORK, i.type);
        assertEquals("fixed the login bug", i.text);
        assertEquals("i fixed the login bug", "i " + i.text);
        is(DevIntent.Type.LOG_WORK, "log work: reviewed ravi's pr");
        assertEquals("reviewed ravi's pr", p("log work: reviewed ravi's pr").text);
        assertEquals("fixed the login bug", p("add to my work log fixed the login bug").text);
        assertEquals("fixed the login bug", p("log work i fixed the login bug").text);
        DevIntent d = p("log 2 hours on the payment module");
        assertEquals(DevIntent.Type.LOG_WORK, d.type);
        assertEquals(120, d.minutes);
        assertEquals("the payment module", d.text);
        assertEquals(30, p("log work wrote unit tests for 30 minutes").minutes);
        assertEquals("wrote unit tests", p("log work wrote unit tests for 30 minutes").text);
        assertEquals(90, p("log 1.5 hours on code review").minutes);
        is(DevIntent.Type.LOG_DELETE_LAST, "delete my last work log entry");
    }

    @Test
    public void workLogQuestions() {
        DevIntent i = p("what did i do yesterday");
        assertEquals(DevIntent.Type.WORK_DAY, i.type);
        assertEquals(TODAY.minusDays(1), i.date);
        assertEquals(TODAY, p("what did i do today").date);
        assertEquals(TODAY, p("show my work log").date);
        assertEquals(LocalDate.of(2026, 11, 9), p("what did i do on monday").date);
        assertEquals(TODAY.minusDays(1), p("work log for yesterday").date);
        is(DevIntent.Type.STANDUP, "give me my stand up");
        is(DevIntent.Type.STANDUP, "prepare my standup");
        is(DevIntent.Type.STANDUP, "stand up notes");
        no("remind me about standup at 10 am");
        no("set a standup alarm at 10");
        is(DevIntent.Type.WEEK_SUMMARY, "weekly summary");
        is(DevIntent.Type.WEEK_SUMMARY, "weekly work summary");
        is(DevIntent.Type.WEEK_SUMMARY, "summarise my week");
        is(DevIntent.Type.WEEK_SUMMARY, "timesheet for this week");
        assertEquals(-1, p("timesheet for last week").weekOffset);
        assertEquals(-1, p("what did i do last week").weekOffset);
    }

    @Test
    public void blockers() {
        assertEquals("the api access", p("i'm blocked on the api access").text);
        is(DevIntent.Type.BLOCKER_ADD, "add a blocker waiting for qa environment");
        is(DevIntent.Type.BLOCKERS_LIST, "what are my blockers");
        is(DevIntent.Type.BLOCKER_CLEAR, "clear my blockers");
        assertEquals("one", p("remove blocker api access").word);
        no("i'm blocked");
        no("the road is blocked");
    }

    @Test
    public void tasks() {
        DevIntent i = p("add task review ravi's pr high priority by friday");
        assertEquals(DevIntent.Type.TASK_ADD, i.type);
        assertEquals("review ravi's pr", i.text);
        assertEquals(Tasks.HIGH, i.priority);
        assertEquals(LocalDate.of(2026, 11, 20), i.date);
        i = p("add task: review ravi's pr, high priority, by friday");
        assertEquals("review ravi's pr", i.text);
        assertEquals(Tasks.HIGH, i.priority);
        i = p("add a high priority task to fix the price rule bug");
        assertEquals(Tasks.HIGH, i.priority);
        assertEquals("fix the price rule bug", i.text);
        i = p("new task write unit tests for the order service tomorrow");
        assertEquals("write unit tests for the order service", i.text);
        assertEquals(TODAY.plusDays(1), i.date);
        assertEquals(Tasks.MEDIUM, i.priority);
        is(DevIntent.Type.TASK_ADD, "create a ticket for the login timeout issue");
        is(DevIntent.Type.TASK_LIST, "what's on my plate");
        is(DevIntent.Type.TASK_LIST, "what is on my plate today");
        is(DevIntent.Type.TASK_LIST, "my open tickets");
        no("my tickets");
        no("show my movie tickets");
        no("what tickets do i have for the train");
        is(DevIntent.Type.TASK_LIST, "open tickets");
        is(DevIntent.Type.TASK_LIST, "show my high priority tasks");
        assertEquals("high", p("show my high priority tasks").word);
        assertEquals("pr review", p("mark the pr review done").text);
        assertEquals("pr review", p("mark the pr review as done").text);
        assertEquals("pr review", p("i finished the pr review").text);
        is(DevIntent.Type.TASK_DONE, "complete ticket login timeout");
        is(DevIntent.Type.TASK_DONE, "the code review is done");
        is(DevIntent.Type.TASK_DELETE, "delete task pr review");
        is(DevIntent.Type.MORNING_TASKS_OFF, "stop the morning task summary");
        is(DevIntent.Type.MORNING_TASKS_ON, "turn on the morning task summary");
    }

    @Test
    public void everydayTaskPhrasesAreLeftAlone() {
        no("add buy milk to my to do list");
        no("add a task to my to do list");
        no("add task to my shopping list");
        no("add a reminder to call mom");
        no("remind me to finish the report");
        no("mark milk as done");
        no("i finished my workout");
        no("i finished dinner");
        no("what's on my calendar");
        no("what's on my list");
        no("what tasks do i have");
        no("add milk to the shopping list");
        no("task manager");
        no("delete the alarm");
        no("mark the alarm done");
    }

    @Test
    public void converters() {
        is(DevIntent.Type.BASE, "convert 255 to hex");
        is(DevIntent.Type.BASE, "255 in binary");
        is(DevIntent.Type.BASE, "0xff to decimal");
        is(DevIntent.Type.BASE, "what is 1010 binary in decimal");
        is(DevIntent.Type.EPOCH_TO_DATE, "epoch 1700000000 to date");
        is(DevIntent.Type.EPOCH_TO_DATE, "convert timestamp 1700000000000");
        is(DevIntent.Type.EPOCH_NOW, "what is the current epoch time");
        is(DevIntent.Type.DATE_TO_EPOCH, "epoch for 25 december 2026 at 9 am");
        is(DevIntent.Type.BYTES, "convert 2 gb to mb");
        is(DevIntent.Type.BYTES, "how many mb in 5 gb");
        is(DevIntent.Type.BYTES, "1500000 bytes in mb");
        is(DevIntent.Type.CRON, "explain cron expression 0 9 1 5");
        is(DevIntent.Type.CRON, "what does cron 0 9 star star 1 to 5 mean");
        is(DevIntent.Type.CRON, "write a cron for every weekday at 9 am");
        assertEquals("encode", p("base64 encode hello world").word);
        assertEquals("decode", p("base64 decode aGVsbG8=").word);
        assertEquals("decode", p("base 64 decode aGVsbG8").word);
        assertEquals("encode", p("url encode hello world").word);
        assertEquals("decode", p("url decode hello%20world").word);
        assertEquals("escape", p("json escape this text").word);
        assertEquals("escape", p("jason escape this text").word);
        is(DevIntent.Type.ZONE, "meeting at 3 pm ist what time in new york");
        is(DevIntent.Type.ZONE, "call at 10 am pst what time in ist");
        no("convert 10 am pst to ist");
        is(DevIntent.Type.SPRINT, "sprint progress 12 of 20 points");
        is(DevIntent.Type.SPRINT, "percentage of sprint done 8 out of 13 story points");
        is(DevIntent.Type.SPRINT, "we are on day 6 of a 10 day sprint with 12 of 20 points done");
    }

    @Test
    public void online() {
        assertEquals("java stream groupby", p("search stack overflow for java stream groupby").text);
        assertEquals("how to reverse a string in java", p("stack overflow how to reverse a string in java").text);
        assertEquals("how to reverse a string in java", p("stack over flow how do i reverse a string in java").text);
        assertEquals("nullpointerexception in a servlet", p("what does stack overflow say about nullpointerexception in a servlet").text);
        DevIntent s = p("is github down");
        assertEquals(DevIntent.Type.STATUS, s.type);
        assertEquals("github", s.text);
        is(DevIntent.Type.STATUS, "get hub status");
        is(DevIntent.Type.STATUS, "is npm down");
        is(DevIntent.Type.STATUS, "is cloudflare having issues");
        is(DevIntent.Type.STATUS, "any outage on docker hub");
        DevIntent v = p("what is the latest version of spring boot");
        assertEquals(DevIntent.Type.VERSION, v.type);
        assertEquals("spring boot", v.text);
        assertEquals("react", p("latest version of react on npm").text);
        assertEquals("npm", p("latest version of react on npm").word);
        assertEquals("requests", p("latest requests version in pypi").text);
        assertEquals("pypi", p("latest requests version in pypi").word);
        assertEquals("junit", p("what is the latest stable junit version").text);
        assertEquals("python", p("latest version of python").text);
    }

    @Test
    public void onlineLeavesEverydayQuestionsAlone() {
        no("latest news");
        no("is google down");
        no("is the shop down the road open");
        no("what is stack overflow");
        no("latest version of whatsapp");
        no("is the server up");
    }

    @Test
    public void rhythm() {
        assertEquals("login bug", p("start a pomodoro on the login bug").text);
        assertEquals("api work", p("pomodoro for api work").text);
        no("start pomodoro");
        no("start a pomodoro for 30 minutes");
        no("pomodoro for 2 rounds");
        DevIntent b = p("remind me to take breaks every 50 minutes");
        assertEquals(DevIntent.Type.BREAKS_ON, b.type);
        assertEquals(50, b.minutes);
        assertEquals(60, p("remind me to stretch every hour").minutes);
        assertEquals(50, p("start break reminders").minutes);
        is(DevIntent.Type.BREAKS_OFF, "stop break reminders");
        no("remind me to rest my eyes every 20 minutes");
        no("remind me to take a break in 10 minutes");
        no("turn off water reminders");
        is(DevIntent.Type.END_DAY, "end my work day");
        is(DevIntent.Type.END_DAY, "wrap up my workday");
        is(DevIntent.Type.END_DAY, "i'm done for the day");
        is(DevIntent.Type.END_DAY, "end of day summary");
        no("end my day");
        no("end the call");
    }

    @Test
    public void events() {
        DevIntent e = p("deploy at 4 pm");
        assertEquals(DevIntent.Type.EVENT_ADD, e.type);
        assertEquals("deploy", e.word);
        assertEquals(16 * 60, e.minutes);
        e = p("schedule the release for friday at 5 pm");
        assertEquals("release", e.word);
        assertEquals(LocalDate.of(2026, 11, 20), e.date);
        assertEquals(17 * 60, e.minutes);
        e = p("the release of version 2.3 is on monday at 10 am");
        assertEquals("release", e.word);
        assertEquals(LocalDate.of(2026, 11, 16), e.date);
        is(DevIntent.Type.EVENT_ADD, "set a deploy reminder for tomorrow at 10 am");
        is(DevIntent.Type.EVENT_ADD, "code freeze on thursday at 6 pm");
        is(DevIntent.Type.EVENT_LIST, "what deploys do i have");
        is(DevIntent.Type.EVENT_LIST, "when is the next release");
        is(DevIntent.Type.EVENT_CANCEL, "cancel the deploy reminder");
        no("when is the release at");
        no("did the deploy fail");
        no("release the brakes at 4 pm");
        DevIntent o = p("i'm on call this week");
        assertEquals(DevIntent.Type.ONCALL_ON, o.type);
        assertEquals(TODAY, o.date);
        assertEquals("2026-11-15", o.word);
        o = p("i am on call from monday to friday");
        assertEquals(LocalDate.of(2026, 11, 16), o.date);
        assertEquals("2026-11-20", o.word);
        is(DevIntent.Type.ONCALL_STATUS, "am i on call");
        is(DevIntent.Type.ONCALL_OFF, "i'm off call now");
        no("i'm on call with the client");
        no("i am on call with my mother");
    }

    @Test
    public void cheatPhrasesParse() {
        is(DevIntent.Type.CHEAT, "what is http 502");
        is(DevIntent.Type.CHEAT, "git command to undo last commit");
        is(DevIntent.Type.CHEAT, "docker command to list containers");
        is(DevIntent.Type.CHEAT, "what port does postgres use");
        is(DevIntent.Type.CHEAT, "big o of binary search");
        no("what is docker");
        no("what is git");
        no("what is the capital of france");
        no("how do i make tea");
        no("what is the port wine");
    }
}
