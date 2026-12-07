package com.example.voiceassistant.features.phonehealth;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.Conversation;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

/**
 * Phone health: storage, battery, app caches, heavy and unused apps, big files, and "fix it".
 * What the user can say:
 * <ul>
 *   <li>"How's my phone", "check my phone", "phone health check", "is my phone okay"</li>
 *   <li>"Clean my phone", "free up space", "my phone is full", "speed up my phone"</li>
 *   <li>"What's draining my battery", "which apps use the most battery"</li>
 *   <li>"Which apps don't I use", "unused apps"</li>
 *   <li>"Clear all app caches", "clear cache"</li>
 *   <li>"Big files", "clean my downloads", "duplicate WhatsApp photos", "what's taking up my space"</li>
 *   <li>"Empty the cleanup bin" (delete for good, after a yes), "restore the files you cleaned"</li>
 * </ul>
 * After the answer Jarvis offers each fix separately, and does each only after a yes: its own cache
 * is cleared directly; other apps' caches through Settings (App info, Storage, Clear cache, pressed
 * via accessibility, one app at a time) because Android blocks clearing them silently; old downloads
 * and duplicate WhatsApp media are listed, then moved to Android's bin (30 days to restore); unused
 * apps go through Android's uninstall dialog one by one; battery and Usage access settings are opened.
 */
public class PhoneHealthFeature implements Feature {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public String id() {
        return "phonehealth";
    }

    @Override
    public boolean matches(String command) {
        return PhoneHealthCommand.parse(command) != null;
    }

    /** "My phone is full" / "clear cache" / "battery draining" would otherwise reach the device and phone built-ins. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        PhoneHealthCommand.Kind kind = PhoneHealthCommand.parse(command);
        if (kind == null) kind = PhoneHealthCommand.Kind.REPORT;
        Context ctx = c.context().getApplicationContext();
        if (kind == PhoneHealthCommand.Kind.EMPTY_BIN || kind == PhoneHealthCommand.Kind.RESTORE) {
            bin(c, ctx, kind);
            return;
        }
        PhoneHealthCommand.Kind k = kind;
        boolean apps = k != PhoneHealthCommand.Kind.FILES;
        boolean files = k == PhoneHealthCommand.Kind.REPORT || k == PhoneHealthCommand.Kind.CLEAN || k == PhoneHealthCommand.Kind.FILES;
        c.progress(c.t("போனைச் சரிபார்க்கிறேன்...", "Let me take a look at your phone..."), null);
        EXECUTOR.execute(() -> {
            Snapshot s;
            try {
                s = PhoneProbe.read(ctx, apps, files);
            } catch (RuntimeException e) {
                MainThread.get().post(() -> c.reply(c.t("மன்னிக்கவும், போனின் நிலையைப் படிக்க முடியவில்லை.",
                        "Sorry, I couldn't read the phone's details just now.")));
                return;
            }
            MainThread.get().post(() -> HealthFlow.start(c, s, k, new AndroidPhone(ctx)));
        });
    }

    private static void bin(Conversation c, Context ctx, PhoneHealthCommand.Kind kind) {
        EXECUTOR.execute(() -> {
            List<FileBin.Entry> entries;
            try {
                entries = FileBin.binned(ctx);
            } catch (RuntimeException e) {
                entries = Collections.emptyList();
            }
            List<FileBin.Entry> list = entries;
            MainThread.get().post(() -> {
                if (list.isEmpty()) {
                    c.reply(c.t("நான் bin-க்கு நகர்த்திய கோப்புகள் எதுவும் இல்லை.", "There's nothing I've moved to the bin in the last 30 days."));
                    return;
                }
                long total = 0;
                for (FileBin.Entry e : list) total += Math.max(0, e.size);
                String what = c.t(list.size() + " கோப்புகள், " + Sizes.bytes(total), (list.size() == 1 ? "One file" : list.size() + " files") + ", " + Sizes.bytes(total));
                if (kind == PhoneHealthCommand.Kind.RESTORE) {
                    c.launchAndEnd(FileBin.restore(ctx, list), c.t(what + ". Android கேட்கும்; Allow அழுத்தினால் திரும்ப வந்துவிடும்.",
                            what + ". Android will ask; tap Allow and they're back where they were."));
                    return;
                }
                c.ask(c.t(what + " bin-இல் உள்ளன. நிரந்தரமாக நீக்கட்டுமா? திரும்பப் பெற முடியாது.",
                        what + " are in the bin. Delete them for good? There's no getting them back after that."), reply -> {
                    if (c.isNo(reply) || HealthFlow.isStop(reply) || HealthFlow.isSkip(reply)) {
                        c.reply(c.t("சரி, bin-இலேயே இருக்கும்.", "Okay, they stay in the bin."));
                        return true;
                    }
                    if (!c.isYes(reply)) return false;
                    c.launchAndEnd(FileBin.deleteForGood(ctx, list), c.t("Android ஒருமுறை கேட்கும்; Delete அழுத்துங்கள்.",
                            "Android will ask once more; tap Delete and the space is yours."));
                    return true;
                });
            });
        });
    }

    /** The real phone behind {@link HealthFlow}. */
    private static final class AndroidPhone implements HealthFlow.Phone {
        private final Context ctx;

        AndroidPhone(Context ctx) {
            this.ctx = ctx;
        }

        @Override
        public void clearOwnCache(LongConsumer freed) {
            EXECUTOR.execute(() -> {
                long total = 0;
                Set<String> keep = new HashSet<>(Collections.singletonList("backups"));
                for (File dir : PhoneProbe.ownCacheDirs(ctx)) {
                    try {
                        total += OwnCache.clear(dir, System.currentTimeMillis(), keep);
                    } catch (RuntimeException ignored) {
                        // keep going
                    }
                }
                long t = total;
                MainThread.get().post(() -> freed.accept(t));
            });
        }

        @Override
        public boolean accessibilityOn() {
            return AssistantAccessibilityService.isRunning();
        }

        @Override
        public void clearAppCaches(List<AppStat> apps, HealthFlow.Progress progress, Consumer<List<CacheOutcome>> done) {
            CacheClearer.clearAll(ctx, apps, progress, done);
        }

        @Override
        public boolean moveToBin(List<MediaFile> files) {
            return FileBin.moveToBin(ctx, files);
        }

        @Override
        public boolean uninstall(AppStat app) {
            if (app.pkg.equals(ctx.getPackageName())) return false;
            if (start(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg)))) return true;
            return start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.pkg)));
        }

        @Override
        public boolean openBatterySettings() {
            return start(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                    || start(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    || start(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS));
        }

        @Override
        public boolean openUsageAccess() {
            return start(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        }

        private boolean start(Intent i) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (RuntimeException e) {
                return false;
            }
        }
    }
}
