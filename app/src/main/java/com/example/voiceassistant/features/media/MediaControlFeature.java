package com.example.voiceassistant.features.media;

/**
 * Early pass: "pause the music", "stop the radio", "next song", "previous station", "resume music",
 * "what song is this". Runs before the built-ins because the short "stop" rule would end the
 * conversation and "start the music" would go to the open-app rule.
 */
public class MediaControlFeature extends MediaFeature {
    public MediaControlFeature() {
        super(true);
    }

    @Override
    public String id() {
        return "media";
    }
}
