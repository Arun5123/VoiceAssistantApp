package com.example.voiceassistant.features.health;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Steps, water log, BMI and guided breathing: "how many steps today", "I drank a glass of water",
 * "how much water did I drink today", "calculate my BMI, I'm 70 kg and 175 cm", "I'm stressed".
 * Normal pass: none of these collide with a built-in command.
 */
public class HealthFeature implements Feature {
    @Override
    public String id() {
        return "health";
    }

    @Override
    public boolean matches(String command) {
        HealthCommands.Cmd cmd = HealthCommands.parse(command);
        return cmd != null && !HealthCommands.isEarly(cmd.kind);
    }

    @Override
    public void handle(Conversation c, String command) {
        HealthCommands.Cmd cmd = HealthCommands.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், அது புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        HealthActions.handle(c, cmd, command);
    }
}
