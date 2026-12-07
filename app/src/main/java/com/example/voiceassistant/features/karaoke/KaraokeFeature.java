package com.example.voiceassistant.features.karaoke;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.music.FxState;
import com.example.voiceassistant.features.music.MusicApi;
import com.example.voiceassistant.features.music.MusicTrack;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.ConversationState;

import java.io.File;

/**
 * Voice for karaoke: "download the karaoke model" (asks first, says the size), "karaoke status", "clear karaoke cache",
 * "make karaoke version of this song". Turning karaoke on or off belongs to the music engine.
 */
public class KaraokeFeature implements Feature {
    @Override
    public String id() {
        return "karaoke";
    }

    @Override
    public boolean matches(String command) {
        return KaraokeCommands.parse(command) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        KaraokeCommands.Kind k = KaraokeCommands.parse(command);
        Context ctx = c.context().getApplicationContext();
        if (k == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        switch (k) {
            case DOWNLOAD_MODEL:
                download(c, ctx);
                return;
            case STATUS:
                c.reply(status(ctx));
                return;
            case CLEAR_CACHE:
                KaraokeJobs.cancelAll();
                long freed = KaraokeStore.clear(ctx);
                long mb = Math.round(freed / 1_000_000.0);
                c.reply(c.t("கரோக்கி நகல்கள் அழிக்கப்பட்டன, " + mb + " மெகாபைட் காலியானது.", "Cleared the karaoke copies, " + mb + " megabytes freed."));
                return;
            default:
                makeCopy(c, ctx, command);
        }
    }

    private void download(Conversation c, Context ctx) {
        ModelManifest m = ModelManifest.current();
        if (KaraokeStore.modelReady(ctx)) {
            c.reply(c.t("கரோக்கி மாடல் ஏற்கனவே பதிவிறக்கப்பட்டுள்ளது.", "The karaoke model is already downloaded."));
            return;
        }
        if (!m.configured()) {
            c.reply(c.t("இந்த பதிப்பில் கரோக்கி மாடல் இன்னும் அமைக்கப்படவில்லை.", "The karaoke model address is not set up in this version yet."));
            return;
        }
        String size = m.sizeWords();
        Confirm.ask(c, "karaoke", "Download the karaoke model" + (size.isEmpty() ? "" : ", " + size) + "? Only the model file is fetched.", true,
                permit -> {
                    if (!permit.use()) {
                        c.reply(ConversationState.noPermitLine().in(c.tamil()));
                        return;
                    }
                    c.reply(c.t("கரோக்கி மாடலைப் பதிவிறக்குகிறேன். முடிந்ததும் சொல்கிறேன்.", "Downloading the karaoke model. I will tell you when it is done."));
                    KaraokeDownloads.start(ctx);
                }, new ConversationState.Line("சரி, பதிவிறக்கவில்லை.", "Okay, not downloading."));
    }

    private String status(Context ctx) {
        StringBuilder sb = new StringBuilder();
        sb.append("Karaoke model: ").append(KaraokeStore.modelReady(ctx) ? "ready" : "not downloaded").append(". ");
        sb.append("AI engine: ").append(KaraokeEngines.get() != null ? "installed" : "not installed in this version").append(". ");
        sb.append(KaraokeStore.copiesCount(ctx)).append(" copies saved, ").append(Math.round(KaraokeStore.copiesBytes(ctx) / 1_000_000.0))
                .append(" megabytes. ");
        if (KaraokeJobs.busy()) sb.append("Now: ").append(KaraokeJobs.status()).append(".");
        else if (!KaraokeJobs.lastFailure().isEmpty()) sb.append("Last problem: ").append(KaraokeJobs.lastFailure()).append(".");
        return sb.toString().trim();
    }

    private void makeCopy(Conversation c, Context ctx, String command) {
        MusicTrack t = MusicApi.current();
        if (t == null) {
            c.reply(c.t("முதலில் ஒரு பாடலை இயக்குங்கள், பிறகு அதன் கரோக்கி பதிப்பைக் கேளுங்கள்.", "Play a song first, then ask me to make its karaoke version."));
            return;
        }
        int mode = KaraokeCommands.wantsAi(command) ? FxState.VOCAL_AI_KARAOKE : MusicApi.fx(ctx).vocalMode;
        if (mode == FxState.VOCAL_NORMAL) mode = FxState.VOCAL_QUICK_KARAOKE;
        File f = new File(KaraokeStore.copies(ctx), KaraokeCache.fileName(t.key(), t.durationMs, mode));
        if (f.isFile()) {
            c.reply(c.t("அந்தப் பாடலுக்கு ஏற்கனவே கரோக்கி பதிப்பு உள்ளது.", "That song already has a karaoke version."));
            return;
        }
        if (mode == FxState.VOCAL_AI_KARAOKE && (KaraokeEngines.get() == null || !KaraokeStore.modelReady(ctx))) {
            c.reply(KaraokeEngines.get() == null
                    ? c.t("AI கரோக்கி இன்னும் தயாராக இல்லை: இந்த பதிப்பில் அதன் இயந்திரம் இல்லை.", "The AI karaoke is not ready: the engine is not installed in this version.")
                    : c.t("AI கரோக்கி இன்னும் தயாராக இல்லை: முதலில் download the karaoke model என்று சொல்லுங்கள்.", "The AI karaoke is not ready: say download the karaoke model first."));
            return;
        }
        KaraokeJobs.request(ctx, t, mode);
        c.reply(c.t(t.title + " பாடலின் கரோக்கி பதிப்பைத் தயாரிக்கிறேன். தயாரானதும் சொல்கிறேன்.", "Making the karaoke version of " + t.title + ". I'll tell you when it is ready."));
    }
}
