package com.example.voiceassistant.features.payguard;

/**
 * What Jarvis does when the screen changes. Pure: the caller passes in the facts and carries out the {@link Plan}.
 *
 * <p>Jarvis never hides from a payment app's checks. It steps aside: it hides its bubble and cards and pauses the mic
 * while a payment app is in front. It switches off its own screen-reading service only when the owner turned on
 * "step aside for payment apps" and that service is on; then a notification says how to turn it back on.
 */
public final class StepAside {
    private StepAside() {}

    public enum Action {
        /** Nothing to change. */
        NONE,
        /** A payment app (or a UPI launch) is starting: step aside. */
        ENTER,
        /** The payment app is gone: put the mic and bubble back. */
        LEAVE
    }

    /** What to do now. Flags are only meaningful for the action they belong to. */
    public static final class Plan {
        public final Action action;
        /** The package that started the step-aside (or the UPI sentinel); null for NONE and LEAVE. */
        public final String payPackage;
        /** The name said in the notification. */
        public final String payLabel;
        public final boolean hideOverlays;
        public final boolean pauseMic;
        public final boolean resumeMic;
        /** Call disableSelf() on the accessibility service. */
        public final boolean disableSelf;
        /** Post the "tap to turn it back on" notification (only when disableSelf). */
        public final boolean notifyTurnBack;

        Plan(Action action, String payPackage, String payLabel, boolean hideOverlays, boolean pauseMic,
             boolean resumeMic, boolean disableSelf, boolean notifyTurnBack) {
            this.action = action;
            this.payPackage = payPackage;
            this.payLabel = payLabel;
            this.hideOverlays = hideOverlays;
            this.pauseMic = pauseMic;
            this.resumeMic = resumeMic;
            this.disableSelf = disableSelf;
            this.notifyTurnBack = notifyTurnBack;
        }

        static Plan none() {
            return new Plan(Action.NONE, null, null, false, false, false, false, false);
        }
    }

    /** Sentinel package used when UPI opens its app chooser (no single app is known yet). */
    public static final String UPI_CHOOSER = "chooser-upi";

    /**
     * A window came to the front.
     *
     * @param activePay       the payment package Jarvis is stepping aside for now, or null
     * @param pkg             the package now in front
     * @param payApp          whether {@code pkg} is a payment app
     * @param ignorable       Jarvis itself, the system UI or a keyboard: never changes the state
     * @param stepAsideOn     the owner's "step aside for payment apps" setting
     * @param accessibilityOn Jarvis's accessibility service is enabled
     */
    public static Plan onWindow(String activePay, String pkg, boolean payApp, boolean ignorable, boolean stepAsideOn,
                                boolean accessibilityOn) {
        if (pkg == null || pkg.isEmpty() || ignorable) return Plan.none();
        if (payApp) {
            // Already stepped aside: moving between payment apps changes nothing.
            if (activePay != null) return Plan.none();
            return enter(pkg, PayApps.labelOf(pkg), stepAsideOn, accessibilityOn);
        }
        if (activePay == null) return Plan.none();
        return new Plan(Action.LEAVE, null, null, false, false, true, false, false);
    }

    /**
     * Jarvis is about to open a UPI app for a payment (before the launch). {@code pkg} is null for the chooser.
     */
    public static Plan beforeUpi(String activePay, String pkg, String label, boolean stepAsideOn, boolean accessibilityOn) {
        if (activePay != null) return Plan.none();
        String name = label == null || label.isEmpty() ? "your UPI app" : label;
        return enter(pkg == null ? UPI_CHOOSER : pkg, name, stepAsideOn, accessibilityOn);
    }

    private static Plan enter(String pkg, String label, boolean stepAsideOn, boolean accessibilityOn) {
        boolean disable = stepAsideOn && accessibilityOn;
        return new Plan(Action.ENTER, pkg, label, true, true, false, disable, disable);
    }

    /** Jarvis's own app, the system UI, the keyboard and the permission dialogs never count as leaving or entering. */
    public static boolean isIgnorable(String pkg, String ownPackage) {
        if (pkg == null || pkg.isEmpty()) return true;
        if (pkg.equals(ownPackage)) return true;
        if (pkg.equals("com.android.systemui")) return true;
        if (pkg.equals("com.android.permissioncontroller") || pkg.equals("com.google.android.permissioncontroller")) return true;
        String lower = pkg.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("inputmethod") || lower.contains("keyboard") || lower.contains("honeyboard");
    }
}
