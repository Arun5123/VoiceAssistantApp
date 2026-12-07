package com.example.voiceassistant.features.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** One multiple-choice question with four options. */
public final class QuizQuestion {
    public final String topic;
    public final String question;
    public final String[] options;
    public final int answer;

    public QuizQuestion(String topic, String question, int answer, String... options) {
        if (options.length != 4 || answer < 0 || answer > 3) throw new IllegalArgumentException(question);
        this.topic = topic;
        this.question = question;
        this.options = options;
        this.answer = answer;
    }

    public String correctOption() {
        return options[answer];
    }

    /** The same question with its options in a random order, so the answer isn't always "B". */
    public QuizQuestion shuffled(Random r) {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < 4; i++) order.add(i);
        Collections.shuffle(order, r);
        String[] opts = new String[4];
        int ans = 0;
        for (int i = 0; i < 4; i++) {
            opts[i] = options[order.get(i)];
            if (order.get(i) == answer) ans = i;
        }
        return new QuizQuestion(topic, question, ans, opts);
    }
}
