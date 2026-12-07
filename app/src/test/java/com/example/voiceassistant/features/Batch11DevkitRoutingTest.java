package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Batch 11 devkit feature: its phrases reach it through the real registry order, and it takes nothing that
 * belonged to the lists, reminders, focus/pomodoro, time tools, diary, notes, web answers or the built-ins.
 */
public class Batch11DevkitRoutingTest {
    private static final Map<String, String> OURS = new LinkedHashMap<>();

    private static void p(String owner, String... phrases) {
        for (String s : phrases) OURS.put(s, owner);
    }

    static {
        p("DevkitFeature(early)",
                // work log
                "log work: fixed the login bug", "log work reviewed Ravi's PR", "add to my work log fixed the build", "log 2 hours on the payment module",
                "what did I do yesterday", "what did I do today", "what did I do on Monday", "show my work log", "work log for yesterday",
                "give me my stand-up", "prepare my standup", "stand up notes", "weekly summary", "weekly work summary", "summarise my week", "timesheet for this week",
                "what did I do last week", "I'm blocked on the API access", "add a blocker waiting for the QA environment", "what are my blockers", "clear my blockers",
                "delete my last work log entry",
                // tasks
                "add task: review Ravi's PR, high priority, by Friday", "add a high priority task to fix the price rule bug", "new task write unit tests for the order service tomorrow",
                "create a ticket for the login timeout issue", "what's on my plate", "what is on my plate today", "my open tickets", "open tickets", "show my high priority tasks",
                "mark the PR review done", "mark the pr review as done", "I finished the PR review", "complete ticket login timeout", "the code review is done",
                "delete task PR review", "stop the morning task summary", "turn on the morning task summary",
                // cheat sheets
                "what is HTTP 502", "what does HTTP 404 mean", "what does error 429 mean", "http status 418", "what is a 4xx status code",
                "git command to undo the last commit", "get command to undo last commit", "how do I undo the last commit in git", "git command to create a new branch",
                "how to stash changes in git", "docker command to list containers", "doctor run command", "cube control command to list pods", "linux command to find a file",
                "linux command to check disk space", "adb command to install an apk", "adb command to take a screenshot", "sequel syntax for a left join", "sql query to find duplicates",
                "regex for digits", "regex for an email", "java snippet to read a file", "maven command to build", "ofbiz snippet to run a service", "ofbiz command to start the server",
                "what port does postgres use", "default port of mysql", "which port does redis run on", "what runs on port 443", "big o of binary search", "time complexity of quicksort",
                "what is the complexity of merge sort",
                // converters
                "convert 255 to hex", "255 in binary", "0xff to decimal", "what is 1010 binary in decimal", "epoch 1700000000 to date", "what is the current epoch time",
                "epoch for 25 December 2026 at 9 am", "convert 2 gb to mb", "how many mb in 5 gb", "1500000 bytes in mb", "explain cron expression 0 9 star star 1 to 5",
                "write a cron for every weekday at 9 am", "base64 encode hello world", "base64 decode aGVsbG8=", "url encode hello world", "json escape this text", "jason escape this text",
                "sprint progress 12 of 20 points", "percentage of sprint done 8 out of 13 story points", "meeting at 3 pm IST what time in New York", "standup at 10 am PST what time is it in India",
                // online
                "search stack overflow for java stream groupby", "stack overflow how to reverse a string in java", "is github down", "git hub status", "is npm down", "is cloudflare having issues",
                "any outage on docker hub", "what is the latest version of spring boot", "latest version of react on npm", "latest requests version in pypi", "what is the latest stable junit version",
                "latest version of python", "latest version of java",
                // rhythm
                "start a pomodoro on the login bug", "pomodoro for api work", "remind me to take breaks every 50 minutes", "remind me to stretch every hour", "start break reminders", "stop break reminders",
                "end my work day", "wrap up my workday", "end of day summary",
                "deploy at 4 pm", "schedule the release for Friday at 5 pm", "set a deploy reminder for tomorrow at 10 am", "code freeze on Thursday at 6 pm", "what deploys do I have",
                "when is the next release", "cancel the deploy reminder", "I'm on call this week", "I am on call from Monday to Friday", "am I on call", "I'm off call now");
    }

    /** Phrases next to the devkit that keep their old owner ("-" = no feature: built-in or web answer). */
    private static final Map<String, String> KEPT = new LinkedHashMap<>();

    private static void k(String owner, String... phrases) {
        for (String s : phrases) KEPT.put(s, owner);
    }

    static {
        k("FocusFeature(early)", "start pomodoro", "start a focus session", "start a pomodoro for 30 minutes", "stop focus mode", "how long is left in my focus session");
        k("ListsFeature(early)", "add buy milk to my to do list", "add milk to my shopping list", "what's on my shopping list", "add a task to my to do list", "add task to my shopping list",
                "what's on my to do list", "remove milk from my shopping list");
        k("FriendFeature(early)", "I'm done for the day");
        k("HealthReminderFeature(early)", "remind me to rest my eyes every 20 minutes", "remind me to drink water every 2 hours");
        k("WorldClockFeature(early)", "what time is it in London");
        k("ListsFeature(early)", "mark milk as done");
        k("MusicFeature(early)", "play some songs"); // owner 2026-12-01
        k("WorldClockFeature(early)", "convert 3 pm IST to EST", "convert 10 am PST to IST", "what is 3 pm in London in India");
        k("-", "what is docker", "what is git", "what is a branch", "what is the capital of France", "how do I make tea", "latest news", "is google down", "what is stack overflow",
                "latest version of whatsapp", "tell me about java the island", "what is the port wine", "what's the weather", "set an alarm for 6 am", "set a timer for 10 minutes", "remind me to buy milk at 6 pm", "remind me to call Amma tomorrow", "how was my day", "pomodoro with 2 rounds",
                "I finished my pomodoro", "end the call", "I'm on call with the client", "convert 100 dollars to rupees", "what is a cron job",
                "remind me about standup at 10 am", "when is the release at", "release the brakes at 4 pm", "i'm blocked", "what is the time complexity", "my mother is on call");
    }

    /** Everyday sentences with words the devkit also uses; none may reach it. */
    private static final String[] NOT_MINE = {
            "log my weight 70 kg", "log my water intake", "log a habit", "stand up comedy tonight", "stand up for yourself", "take a break", "I need a break", "take a break for 5 minutes",
            "what's the release date of Pushpa 2", "when is the new iPhone release", "convert 5 km to miles", "convert 100 dollars to euros", "convert 2 kg to pounds", "how many gb is my storage",
            "my storage is full", "how many mb is left", "what is binary", "decimal places in 3.14159", "show my movie tickets", "book a movie ticket", "add task to my calendar",
            "add a reminder to review the code", "remind me to deploy at 4 pm", "remind me to take my medicine every 8 hours", "remind me to stretch at 5 pm", "what is on my calendar today",
            "what did I eat yesterday", "what did I spend yesterday", "what did I buy yesterday", "mark the milk as bought", "add eggs to the grocery list", "delete the last photo",
            "I'm blocked from the website", "the road is blocked", "I'm on call with my mother", "any outage in my area", "is the wifi down", "is it up", "latest news about the budget",
            "latest version of the app", "what is the latest movie", "what is the weather in London", "tell me the port timings", "what is the speed of light", "what does 502 mean in roman numerals",
            "what is http", "what does git mean", "explain docker", "teach me java", "I want to learn sql", "how do I learn regex", "how do I cook rice", "how do I get to the airport",
            "what is the status of my order", "what is the status of my flight", "check my github", "open github", "open stack overflow", "open jira", "play java songs", "show me the code of conduct",
            "what's the time in London", "what time is it in New York", "5 pm in London is what time in India",
    };

    @Test
    public void everydaySentencesAreNotTakenByTheDevkit() {
        List<String> problems = new ArrayList<>();
        for (String s : NOT_MINE) {
            String got = owner(s);
            if (got.startsWith("DevkitFeature")) problems.add("'" + s + "' taken by " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }

    private static String owner(String spoken) {
        return Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(spoken));
    }

    @Test
    public void devkitPhrasesReachTheDevkit() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : OURS.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void neighbouringPhrasesKeepTheirOwner() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : KEPT.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void commonCommandsAreNotStolenByTheDevkit() {
        List<String> problems = new ArrayList<>();
        for (String s : Batch9CollisionTest.COMMON) {
            String got = owner(s);
            if (got.startsWith("DevkitFeature")) problems.add("'" + s + "' taken by " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }
}
