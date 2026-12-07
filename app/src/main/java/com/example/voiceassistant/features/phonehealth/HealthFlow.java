package com.example.voiceassistant.features.phonehealth;

import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.regex.Pattern;

/**
 * The conversation after a health check: the answer, then "fix it" step by step (see {@link FixPlan}).
 * Every step is its own question and does nothing without a clear yes; "no" / "skip" moves on,
 * "stop" ends. Files are listed before they go, and then only move to the bin (recoverable for 30
 * days; deleting for good is a separate request and a second yes). Apps are uninstalled one at a time
 * through Android's own dialog. Settings pages come last because opening one ends the conversation.
 */
final class HealthFlow {

    /** What the flow does on the phone (a fake in tests). All callbacks come back on the main thread. */
    interface Phone {
        /** Clears Jarvis's own cache in the background; {@code freed} gets the bytes freed. */
        void clearOwnCache(LongConsumer freed);

        /** Whether Jarvis's accessibility service is on (needed to press Clear cache). */
        boolean accessibilityOn();

        /**
         * Opens each app's Storage page and presses Clear cache, one app at a time; {@code progress}
         * is told before each app (index from 0), {@code done} gets one outcome per app.
         */
        void clearAppCaches(List<AppStat> apps, Progress progress, Consumer<List<CacheOutcome>> done);

        /** Asks Android to move the files to the bin (its own confirmation dialog); false when it can't. */
        boolean moveToBin(List<MediaFile> files);

        /** Opens Android's uninstall dialog for the app; false when it couldn't. */
        boolean uninstall(AppStat app);

        boolean openBatterySettings();

        boolean openUsageAccess();
    }

    interface Progress {
        void before(int index, AppStat app);
    }

    static final int MAX_UNINSTALL_ASKS = 5;

    private static final Pattern STOP = Pattern.compile(
            "(?i)^(?:(?:ok(?:ay)?|no|please) )?(?:stop|cancel|that'?s (?:enough|all|it)|enough|no more|leave (?:it|the rest)|forget it|i'?m done|done)(?: (?:now|please|thanks|thank you))?$"
                    + "|நிறுத்து|போதும்");
    private static final Pattern SKIP = Pattern.compile(
            "(?i)^(?:skip|next|skip (?:it|this|that)(?: one)?|not (?:this|that) one|leave (?:this|that)(?: one)?|keep (?:it|this|that)(?: one)?|move on|later|not now|maybe later)$"
                    + "|அடுத்து|வேண்டாம்");
    private static final Pattern LIST_YES = Pattern.compile(
            "(?i)^(?:yes |yeah |ok |okay |sure )?(?:list|list them|read them|tell me|which ones|what are they|show me)(?: please)?$");

    private final Conversation c;
    private final Snapshot s;
    private final Phone phone;
    private final boolean ta;
    private final List<FixPlan.Step> steps;

    private HealthFlow(Conversation c, Snapshot s, Phone phone, List<FixPlan.Step> steps) {
        this.c = c;
        this.s = s;
        this.phone = phone;
        this.ta = c.tamil();
        this.steps = steps;
    }

    /** Answers {@code kind} and offers the fixes that apply. */
    static void start(Conversation c, Snapshot s, PhoneHealthCommand.Kind kind, Phone phone) {
        new HealthFlow(c, s, phone, order(FixPlan.steps(s, kind))).begin(kind);
    }

    /** Settings screens end the conversation, so Usage access goes before battery settings, both last. */
    private static List<FixPlan.Step> order(List<FixPlan.Step> in) {
        List<FixPlan.Step> out = new ArrayList<>();
        for (FixPlan.Step st : in) if (st != FixPlan.Step.USAGE_ACCESS && st != FixPlan.Step.BATTERY_SETTINGS) out.add(st);
        if (in.contains(FixPlan.Step.USAGE_ACCESS)) out.add(FixPlan.Step.USAGE_ACCESS);
        if (in.contains(FixPlan.Step.BATTERY_SETTINGS)) out.add(FixPlan.Step.BATTERY_SETTINGS);
        return out;
    }

    private void begin(PhoneHealthCommand.Kind kind) {
        String intro;
        switch (kind) {
            case BATTERY: intro = HealthSpeech.batteryReport(s, ta); break;
            case UNUSED: intro = HealthSpeech.unusedReport(s, ta); break;
            case FILES: intro = HealthSpeech.filesReport(s, ta); break;
            case CACHES: intro = cachesIntro(); break;
            case CLEAN: intro = join(HealthSpeech.storage(s, ta), HealthSpeech.caches(s, ta)); break;
            default: intro = HealthSpeech.report(s, ta); break;
        }
        if (steps.isEmpty()) {
            c.reply(join(intro, nothingToFix(kind)));
            return;
        }
        boolean fixable = steps.get(0) != FixPlan.Step.USAGE_ACCESS && steps.get(0) != FixPlan.Step.BATTERY_SETTINGS;
        if (kind == PhoneHealthCommand.Kind.REPORT && fixable) {
            c.ask(join(intro, c.t("நான் சரிசெய்யக்கூடியதைச் செய்யட்டுமா? ஒவ்வொன்றுக்கும் முன் கேட்கிறேன்.",
                    "Want me to fix what I can? I'll check with you before each step.")), reply -> {
                if (isStop(reply) || c.isNo(reply) || isSkip(reply)) {
                    c.reply(c.t("சரி, எதையும் மாற்றவில்லை.", "Okay, I'll leave everything as it is."));
                    return true;
                }
                if (c.isYes(reply) || reply.toLowerCase().matches(".*\\bfix (?:it|them|that|everything)\\b.*")) {
                    step(0, "");
                    return true;
                }
                return false;
            });
            return;
        }
        step(0, intro);
    }

    private String cachesIntro() {
        String own = s.ownCacheBytes >= FixPlan.MIN_OWN_CACHE ? "" : c.t("என் cache ஏற்கனவே சிறியது.", "My own cache is already tiny.");
        return join(HealthSpeech.caches(s, ta), own);
    }

    private String nothingToFix(PhoneHealthCommand.Kind kind) {
        switch (kind) {
            case UNUSED:
            case FILES:
            case BATTERY:
                return "";
            case CACHES:
                return c.t("அழிக்க வேண்டிய பெரிய cache எதுவும் இல்லை.", "There's no big cache worth clearing.");
            default:
                return c.t("சரிசெய்ய எதுவும் தேவையில்லை, போன் நன்றாக உள்ளது.", "Nothing needs fixing; your phone's in good shape.");
        }
    }

    // ------------------------------------------------------------------ the steps

    /** Asks about step {@code i} (with {@code lead} said first); after the last step, wraps up. */
    private void step(int i, String lead) {
        if (i >= steps.size()) {
            c.reply(join(lead, c.t("அவ்வளவுதான்.", "That's everything for now.")));
            return;
        }
        FixPlan.Step st = steps.get(i);
        c.ask(join(lead, HealthSpeech.question(st, s, ta)), reply -> {
            if (isStop(reply)) {
                c.reply(c.t("சரி, மீதியை விட்டுவிடுகிறேன்.", "Okay, I'll leave the rest."));
                return true;
            }
            if (c.isNo(reply) || isSkip(reply)) {
                step(i + 1, c.t("சரி.", "Okay."));
                return true;
            }
            boolean listing = (st == FixPlan.Step.OLD_DOWNLOADS || st == FixPlan.Step.DUPLICATES) && LIST_YES.matcher(reply.trim()).matches();
            if (!c.isYes(reply) && !listing) return false;
            run(i, st);
            return true;
        });
    }

    private void run(int i, FixPlan.Step st) {
        switch (st) {
            case OWN_CACHE:
                phone.clearOwnCache(freed -> step(i + 1, freed > 0
                        ? c.t("என் cache-இலிருந்து " + Sizes.bytes(freed) + " அழித்துவிட்டேன்.", "Done, I cleared " + Sizes.bytes(freed) + " of my own cache.")
                        : c.t("அழிக்க எதுவும் மீதமில்லை.", "There was nothing left to clear.")));
                return;
            case APP_CACHES:
                appCaches(i);
                return;
            case OLD_DOWNLOADS:
                files(i, s.oldDownloads());
                return;
            case DUPLICATES:
                files(i, s.duplicates);
                return;
            case UNUSED_APPS:
                uninstallWalk(i, 0, "");
                return;
            case USAGE_ACCESS:
                c.launchAndEnd(phone.openUsageAccess(), c.t("Usage access திறந்துள்ளேன். Jarvis-ஐ ON செய்து, மீண்டும் கேளுங்கள்.",
                        "Here's Usage access. Switch Jarvis on, then ask me again."));
                return;
            case BATTERY_SETTINGS:
                c.launchAndEnd(phone.openBatterySettings(), c.t("பேட்டரி அமைப்புகள் இதோ.",
                        "Here are the battery settings. Heavy apps can be put to sleep from there."));
                return;
            default:
                step(i + 1, "");
        }
    }

    private void appCaches(int i) {
        if (!phone.accessibilityOn()) {
            step(i + 1, c.t("அதற்கு Jarvis-இன் accessibility அனுமதி ON ஆக இருக்க வேண்டும்; Settings, Accessibility-இல் உள்ளது.",
                    "For that I need Jarvis's accessibility switch on; it's in Settings, Accessibility."));
            return;
        }
        List<AppStat> hogs = s.cacheHogs();
        phone.clearAppCaches(hogs, (index, app) -> c.progress(index == 0
                        ? c.t(app.label + "-இலிருந்து தொடங்குகிறேன்.", "Okay, starting with " + app.label + ".")
                        : c.t(app.label + ", " + HealthSpeech.percent(index + 1, hogs.size()) + ".",
                        "Now " + app.label + ", " + HealthSpeech.percent(index + 1, hogs.size()) + "."), null),
                outcomes -> step(i + 1, cacheSummary(hogs, outcomes)));
    }

    /** "Cleared Chrome and Instagram, about 1.1 GB. YouTube's button didn't show up; you may need to tap it yourself." */
    String cacheSummary(List<AppStat> apps, List<CacheOutcome> outcomes) {
        List<String> cleared = new ArrayList<>(), empty = new ArrayList<>(), failed = new ArrayList<>();
        long freed = 0;
        for (int k = 0; k < apps.size(); k++) {
            CacheOutcome o = k < outcomes.size() ? outcomes.get(k) : CacheOutcome.FAILED;
            AppStat a = apps.get(k);
            if (o == CacheOutcome.CLEARED) {
                cleared.add(a.label);
                freed += Math.max(0, a.cacheBytes);
            } else if (o == CacheOutcome.ALREADY_EMPTY) {
                empty.add(a.label);
            } else {
                failed.add(a.label);
            }
        }
        StringBuilder b = new StringBuilder();
        if (!cleared.isEmpty()) {
            b.append(c.t(Sizes.join(cleared, true) + " cache அழிக்கப்பட்டது, சுமார் " + Sizes.bytes(freed) + ".",
                    "Cleared the cache of " + Sizes.join(cleared, false) + ", about " + Sizes.bytes(freed) + "."));
        }
        if (!empty.isEmpty()) {
            b.append(' ').append(c.t(Sizes.join(empty, true) + " ஏற்கனவே காலி.", Sizes.join(empty, false) + " had nothing to clear."));
        }
        if (!failed.isEmpty()) {
            b.append(' ').append(c.t(Sizes.join(failed, true) + "-இல் பொத்தானைக் கண்டுபிடிக்க முடியவில்லை; நீங்களே அழுத்த வேண்டியிருக்கும்.",
                    "I couldn't find the button for " + Sizes.join(failed, false) + ", so that one needs a tap from you."));
        }
        return b.toString().trim();
    }

    private void files(int i, List<MediaFile> files) {
        c.ask(HealthSpeech.fileList(files, 5, ta) + " " + HealthSpeech.binQuestion(files, ta), reply -> {
            if (isStop(reply)) {
                c.reply(c.t("சரி, எதையும் நீக்கவில்லை.", "Okay, nothing's been touched."));
                return true;
            }
            if (c.isNo(reply) || isSkip(reply)) {
                step(i + 1, c.t("சரி, அவை அப்படியே இருக்கும்.", "Okay, they stay."));
                return true;
            }
            if (!c.isYes(reply)) return false;
            boolean asked = phone.moveToBin(files);
            step(i + 1, asked
                    ? c.t("Android உறுதி கேட்கும்; Allow அழுத்துங்கள். 'நான் அழித்த கோப்புகளைத் திருப்பு' என்றால் திரும்பக் கொண்டுவருவேன். நிரந்தரமாக இடம் விடுவிக்க 'empty the cleanup bin' என்று சொல்லுங்கள்.",
                    "Android will ask you to confirm; tap Allow. If you change your mind, say \"restore the files you cleaned\". They free their space"
                            + " once the bin empties, or say \"empty the cleanup bin\" to delete them for good.")
                    : c.t("இந்த Android பதிப்பில் bin-க்கு நகர்த்த முடியவில்லை; My Files-இல் நீக்கலாம்.",
                    "I couldn't move them to the bin on this phone; you can delete them in My Files."));
            return true;
        });
    }

    private void uninstallWalk(int i, int k, String lead) {
        List<AppStat> unused = s.unused();
        if (k >= Math.min(unused.size(), MAX_UNINSTALL_ASKS)) {
            step(i + 1, lead);
            return;
        }
        AppStat a = unused.get(k);
        String size = a.totalBytes > 0 ? (ta ? ", " + Sizes.bytes(a.totalBytes) : ", " + Sizes.bytes(a.totalBytes)) : "";
        String q = c.t(HealthSpeech.unusedName(a, s.now, true) + size + ". இதை நீக்கட்டுமா?",
                HealthSpeech.unusedName(a, s.now, false) + size + ". Uninstall it?");
        c.ask(join(lead, q), reply -> {
            if (isStop(reply)) {
                step(i + 1, c.t("சரி, மற்ற செயலிகள் அப்படியே.", "Okay, the rest stay."));
                return true;
            }
            if (c.isNo(reply) || isSkip(reply)) {
                uninstallWalk(i, k + 1, c.t("சரி, வைத்துக்கொள்கிறேன்.", "Okay, keeping it."));
                return true;
            }
            if (!c.isYes(reply)) return false;
            boolean shown = phone.uninstall(a);
            uninstallWalk(i, k + 1, shown
                    ? c.t("Android கேட்கிறது; OK அழுத்துங்கள்.", "Android's asking now; tap OK to remove it.")
                    : c.t(a.label + "-ஐ நீக்கும் திரையைத் திறக்க முடியவில்லை.", "I couldn't open the uninstall screen for " + a.label + "."));
            return true;
        });
    }

    // ------------------------------------------------------------------ helpers

    static boolean isStop(String reply) {
        return reply != null && STOP.matcher(reply.trim()).find();
    }

    static boolean isSkip(String reply) {
        return reply != null && SKIP.matcher(reply.trim()).find();
    }

    private static String join(String a, String b) {
        if (a == null || a.trim().isEmpty()) return b == null ? "" : b.trim();
        if (b == null || b.trim().isEmpty()) return a.trim();
        return a.trim() + " " + b.trim();
    }
}
