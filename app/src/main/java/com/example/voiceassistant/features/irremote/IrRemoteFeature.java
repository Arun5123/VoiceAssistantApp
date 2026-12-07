package com.example.voiceassistant.features.irremote;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.utils.Conversation;

/**
 * TV and AC remote through the phone's IR blaster. The user can say:
 * <ul>
 *   <li>"turn off the TV", "switch on the TV", "TV volume up", "turn the TV down by 3", "mute the TV",
 *       "TV channel up", "next channel on the TV";</li>
 *   <li>"turn off the AC", "turn on the AC at 24 degrees", "set the AC to 22";</li>
 *   <li>"my TV is a Samsung", "my AC is LG";</li>
 *   <li>"does my phone have an IR blaster", "can you control my TV".</li>
 * </ul>
 * Built in: Samsung, LG and Sony TVs, LG ACs. Without an IR blaster (most phones today) it says so honestly.
 * Early pass: "TV volume up" would otherwise go to the phone's volume.
 */
public class IrRemoteFeature implements Feature {
    private static final String STORE = "irremote";
    private static final String KEY_TV = "tv_brand";
    private static final String KEY_AC = "ac_brand";

    @Override
    public String id() {
        return "irremote";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return IrCommand.parse(command).kind != IrCommand.Kind.NONE;
    }

    @Override
    public void handle(Conversation c, String command) {
        IrCommand cmd = IrCommand.parse(command);
        Context ctx = c.context().getApplicationContext();
        boolean has = IrTransmitter.hasEmitter(ctx);
        JsonStore store = JsonStore.of(ctx, STORE);
        switch (cmd.kind) {
            case CAPABILITY:
                c.reply(has
                        ? c.t("ஆம், உங்கள் போனில் IR blaster இருக்கிறது. Samsung, LG, Sony டிவிகளையும் LG ஏசியையும் இயக்க முடியும். \"டிவியை ஆஃப் செய்\" என்று சொல்லுங்கள்.",
                        "Yes, your phone has an IR blaster. I can work Samsung, LG and Sony TVs and LG ACs. Just say \"turn off the TV\".")
                        : noBlaster(c, false));
                return;
            case TV_BRAND:
            case AC_BRAND:
                saveBrand(c, store, cmd.kind == IrCommand.Kind.TV_BRAND, cmd.brand, has);
                return;
            case TV:
                if (!has) {
                    c.reply(noBlaster(c, false));
                    return;
                }
                withTvBrand(c, store, brand -> sendTv(c, brand, cmd));
                return;
            case AC:
                if (!has) {
                    c.reply(noBlaster(c, true));
                    return;
                }
                withAcBrand(c, store, () -> sendAc(c, cmd));
                return;
            default:
                c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that. Try: turn off the TV."));
        }
    }

    static String noBlaster(Conversation c, boolean ac) {
        return ac
                ? c.t("உங்கள் போனில் IR blaster இல்லை, அதனால் ஏசியை நேரடியாக இயக்க முடியாது. ஏசி Wi-Fi வசதியுடையதென்றால் அதன் ஆப்பைப் பயன்படுத்துங்கள்.",
                "Your phone doesn't have an IR blaster, so I can't control the AC directly. If it's a Wi-Fi AC, its own app can do it.")
                : c.t("உங்கள் போனில் IR blaster இல்லை, அதனால் டிவியை நேரடியாக இயக்க முடியாது. ஸ்மார்ட் டிவி என்றால் அதன் ஆப் (SmartThings, LG ThinQ, Google TV) Wi-Fi மூலம் இயக்கும்.",
                "Your phone doesn't have an IR blaster, so I can't control the TV directly. If it's a smart TV, its own app (SmartThings, LG ThinQ or Google TV) can do it over Wi-Fi.");
    }

    private interface BrandThen {
        void run(IrCodes.Brand brand);
    }

    private static void withTvBrand(Conversation c, JsonStore store, BrandThen then) {
        IrCodes.Brand saved = IrCommand.tvBrand(store.string(KEY_TV, ""));
        if (saved != null) {
            then.run(saved);
            return;
        }
        c.ask(c.t("எந்த டிவி: Samsung, LG, அல்லது Sony?", "Which TV is it: Samsung, LG or Sony?"), reply -> {
            String word = brandWord(reply);
            if (word == null) return false;
            IrCodes.Brand b = IrCommand.tvBrand(word);
            store.put(KEY_TV, word);
            if (b == null) {
                c.reply(c.t("மன்னிக்கவும், " + word + " டிவிக்கான கோட்கள் என்னிடம் இல்லை. Samsung, LG, Sony மட்டுமே தெரியும்.",
                        "Sorry, I don't have codes for " + cap(word) + " TVs yet. I only know Samsung, LG and Sony."));
                return true;
            }
            then.run(b);
            return true;
        });
    }

    private static void withAcBrand(Conversation c, JsonStore store, Runnable then) {
        String saved = store.string(KEY_AC, "");
        if (IrCommand.acSupported(saved)) {
            then.run();
            return;
        }
        if (!saved.isEmpty()) {
            c.reply(acUnsupported(c, saved));
            return;
        }
        c.ask(c.t("எந்த நிறுவன ஏசி?", "Which brand is the AC?"), reply -> {
            String word = brandWord(reply);
            if (word == null) return false;
            store.put(KEY_AC, word);
            if (!IrCommand.acSupported(word)) {
                c.reply(acUnsupported(c, word));
                return true;
            }
            then.run();
            return true;
        });
    }

    private static String acUnsupported(Conversation c, String brand) {
        return c.t("மன்னிக்கவும், " + brand + " ஏசிக்கான கோட்கள் என்னிடம் இல்லை. பெரும்பாலான ஏசி ரிமோட்டுகள் எல்லா அமைப்புகளையும் சேர்த்து அனுப்புவதால், இப்போது LG ஏசி மட்டுமே.",
                "Sorry, I don't have codes for " + cap(brand) + " ACs. Most AC remotes send all their settings at once, so for now I only know LG.");
    }

    private static void saveBrand(Conversation c, JsonStore store, boolean tv, String word, boolean has) {
        store.put(tv ? KEY_TV : KEY_AC, word);
        boolean known = tv ? IrCommand.tvBrand(word) != null : IrCommand.acSupported(word);
        String what = tv ? c.t("டிவி", "TV") : c.t("ஏசி", "AC");
        String note = !has ? c.t(" ஆனால் உங்கள் போனில் IR blaster இல்லை, அதனால் இயக்க முடியாது.",
                " But your phone doesn't have an IR blaster, so I can't control it.")
                : !known ? c.t(" ஆனால் அதற்கான கோட்கள் என்னிடம் இன்னும் இல்லை.", " But I don't have codes for that brand yet.") : "";
        c.reply(c.t("சரி, உங்கள் " + what + " " + cap(word) + " என்று நினைவில் வைத்தேன்.",
                "Got it, your " + what + " is " + (word.length() <= 3 ? word.toUpperCase() : cap(word)) + ".") + note);
    }

    private static void sendTv(Conversation c, IrCodes.Brand brand, IrCommand cmd) {
        IrCodes.Signal s = IrCodes.tv(brand, cmd.key);
        Context ctx = c.context().getApplicationContext();
        new Thread(() -> {
            boolean ok = IrTransmitter.send(ctx, s, cmd.count);
            MainThread.get().post(() -> c.reply(ok ? tvDone(c, cmd) : failed(c)));
        }, "ir-send").start();
    }

    private static void sendAc(Conversation c, IrCommand cmd) {
        int temp = cmd.temp > 0 ? cmd.temp : IrCodes.AC_DEFAULT_C;
        IrCodes.Signal s = IrCodes.lgAc(cmd.on, temp);
        Context ctx = c.context().getApplicationContext();
        new Thread(() -> {
            boolean ok = IrTransmitter.send(ctx, s, 1);
            MainThread.get().post(() -> c.reply(!ok ? failed(c) : cmd.on
                    ? c.t("ஏசியை " + temp + " டிகிரியில் கூலிங்கில் ஆன் செய்ய சிக்னல் அனுப்பினேன்.", "Sent: AC on, cooling at " + temp + " degrees.")
                    : c.t("ஏசியை ஆஃப் செய்ய சிக்னல் அனுப்பினேன்.", "Sent: AC off.")));
        }, "ir-send").start();
    }

    static String tvDone(Conversation c, IrCommand cmd) {
        switch (cmd.key) {
            case POWER:
                return c.t("டிவியின் பவர் பட்டனை அழுத்தினேன்.", "Done, I pressed the TV's power button. Point the top of the phone at the TV if nothing happened.");
            case VOLUME_UP:
                return c.t("டிவி சத்தத்தைக் கூட்டினேன்.", cmd.count > 1 ? "Turned the TV up " + cmd.count + " steps." : "Turned the TV up.");
            case VOLUME_DOWN:
                return c.t("டிவி சத்தத்தைக் குறைத்தேன்.", cmd.count > 1 ? "Turned the TV down " + cmd.count + " steps." : "Turned the TV down.");
            case MUTE:
                return c.t("டிவியின் மியூட் பட்டனை அழுத்தினேன்.", "Pressed mute on the TV.");
            case CHANNEL_UP:
                return c.t("அடுத்த சேனல்.", "Next channel.");
            default:
                return c.t("முந்தைய சேனல்.", "Previous channel.");
        }
    }

    private static String failed(Conversation c) {
        return c.t("மன்னிக்கவும், IR சிக்னலை அனுப்ப முடியவில்லை.", "Sorry, I couldn't send the IR signal.");
    }

    /** The brand word from a short reply ("it's a Samsung" → "samsung"), or null when it isn't one. */
    static String brandWord(String reply) {
        String r = IrCommand.normalise(reply)
                .replaceAll("^(?:it is|it's|its|it s|a|an|my|the|we have|i have)\\s+", "")
                .replaceAll("^(?:a|an)\\s+", "")
                .replaceAll("\\s+(?:tv|television|ac|one|brand|company)$", "")
                .trim();
        if (r.equals("l g")) return "lg";
        if (!r.matches("[a-z]{2,12}") || r.matches("yes|no|okay|ok|cancel|stop|never|nothing|what|why|which")) return null;
        return r;
    }

    private static String cap(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
