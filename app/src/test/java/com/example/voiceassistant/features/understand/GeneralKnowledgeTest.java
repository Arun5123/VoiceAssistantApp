package com.example.voiceassistant.features.understand;

import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** General-knowledge and everyday web questions must still reach the web search: the fallback may neither run nor offer anything for them. */
public class GeneralKnowledgeTest {
    static final String[] QUESTIONS = {
            "what is the capital of France", "who invented the telephone", "how tall is mount everest", "who is the president of the united states",
            "what is photosynthesis", "how many planets are in the solar system", "when did world war two end", "who wrote the ramayana",
            "what is the population of india", "how far is the moon from the earth", "why is the sky blue", "how does a refrigerator work",
            "what is the boiling point of water", "who won the world cup in 2011", "what is the meaning of serendipity", "how do vaccines work",
            "what is the speed of light", "who painted the mona lisa", "what is the largest ocean", "how many days are there in a leap year",
            "what causes earthquakes", "who is the richest man in the world", "what is the national animal of india", "how old is the universe",
            "what is machine learning", "how do airplanes fly", "what is the gdp of japan", "who discovered gravity",
            "what is the difference between a virus and a bacteria", "how long does it take to boil an egg", "what is the tallest building in the world",
            "who is the captain of the indian cricket team", "what is the plot of inception", "how do i cook biryani", "what is the best way to learn guitar",
            "how to tie a tie", "what is the recipe for sambar", "how do i lose weight fast", "what is the stock market", "what is a mutual fund",
            "what is inflation", "how does the stock exchange work", "what is the price of an iphone 15", "how much does a tesla cost", "what is the meaning of gst",
            "how does a bank loan work", "what is a credit score", "who is the governor of the reserve bank", "what is bitcoin", "how much is one dollar in rupees",
            "tell me about the history of chennai", "tell me about albert einstein", "tell me a story about a lion", "explain quantum computing", "how many calories in a banana",
            "what is the weather like in paris in june", "which is the longest river in india", "what are the symptoms of dengue", "how to treat a cold at home", "what is blood pressure",
            "why do we dream", "who is the father of the nation", "when is diwali this year", "what is the full form of isro", "how many states are in india",
            "what does the word ephemeral mean", "how do i reset my wifi router", "how to remove a stain from a shirt", "how do i make tea", "where is the taj mahal",
            "which team won the ipl last year", "what is the time zone of japan", "what is the difference between call and put options", "how is the economy doing",
            "what is the health benefit of turmeric", "who sent the first email", "what is my favourite colour", "is the earth flat", "do fish sleep",
            "why is the market crash a big deal", "what happened in the 1991 economic reforms", "what is the plan for the next mars mission", "how do i get to the moon",
            "what did gandhi say about truth", "can dogs eat chocolate", "what is a good tip for a first date", "what is the limit of my imagination",
            "what is a settings menu in photoshop", "how do i call a function in python", "how do i send a file in java", "what is the message of the bhagavad gita",
            "what is the alarm clock invention history", "how long should i boil the rice", "how to read a balance sheet", "what is a stock split",
            // everyday web questions that share words with commands
            "call of duty release date", "who called the first world war", "text to speech software free", "what is the meaning of the word message",
            "how to set an alarm on an iphone", "what is a countdown timer used for", "who is the plan b of the movie", "plan b movie cast",
            "when is the next lunar eclipse", "when did the stock market crash in 1929", "what is a dividend", "what is gst council", "how is gst calculated in india",
            "how does a sip work", "is the earth round", "where is the nearest hospital in the world", "where is the nse headquarters", "what is the weather forecast for the weekend",
            "who is the best friend of krishna", "how to talk to a girl", "what is the best way to spend the weekend", "how to spend money wisely", "how much do doctors earn",
            "how to save money on petrol", "how much does petrol cost in france", "what is the tip of the iceberg", "what is rahu in astrology", "history of the tamil calendar",
            "what is a pomodoro", "what is github", "how to learn hex", "list of countries in europe", "list the planets", "what is a scam call", "how to detect fake news",
            "who is the next prime minister", "who sent the first sms in the world", "what does the army do", "what is a hotspot", "how do i go to the airport from t nagar",
            "where did the name tamil nadu come from", "how do batteries work", "what is the best phone under 20000", "who is the best batsman in the world",
    };

    @Test
    public void webQuestionsAreNotHijacked() {
        List<String> problems = new ArrayList<>();
        int considered = 0;
        for (String q : QUESTIONS) {
            String routed = Probe.prepare(q);
            if (!Probe.firstMatch(routed).equals("-")) continue; // a feature already takes it today; not this work's business
            considered++;
            if (Probe.builtInHandles(routed)) continue;
            String normal = Understand.asRouted(Normaliser.normalise(routed));
            if (!normal.equals(routed) && !Probe.firstMatch(normal).equals("-")) {
                problems.add("normaliser moved '" + q + "' to '" + normal + "' -> " + Probe.firstMatch(normal));
                continue;
            }
            Understand.Decision d = Understand.decide(normal);
            if (d.kind != Understand.Kind.NONE) problems.add(d.kind + " '" + q + "' -> '" + d.command + "' (" + d.score + ")");
        }
        System.out.println("general-knowledge questions reaching the fallback: " + considered + " of " + QUESTIONS.length);
        if (QUESTIONS.length < 60 || considered < 60) problems.add("need at least 60 questions that reach the fallback, got " + considered);
        if (!problems.isEmpty()) fail(problems.size() + " problems:\n" + String.join("\n", problems));
    }
}
