package com.example.voiceassistant.features.media;

/** Normal pass: "play Anirudh songs on Spotify", "play Ilaiyaraaja on YouTube", "play Tamil FM". */
public class MediaPlayFeature extends MediaFeature {
    public MediaPlayFeature() {
        super(false);
    }

    @Override
    public String id() {
        return "media-play";
    }
}
