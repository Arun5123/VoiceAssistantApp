package com.example.voiceassistant.features.neverread;

import com.example.voiceassistant.features.payguard.PayApps;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Review S8 / R10: the one "never read" list. Every piece of code that reads text off the screen through the accessibility
 * service asks {@link #isBlocked} first and skips password fields ({@link #skipNode}). Blocked: bank apps, UPI and wallet
 * apps, password managers and authenticator apps. Asking "what's on my screen" over one of them gets a refusal, not text.
 *
 * <p>Four sources, merged: the known packages below, a few package prefixes, the payment heuristic and owner-added apps of
 * {@link PayApps} (payguard), and the apps installed on this phone that handle UPI pay links ({@link UpiHandlers} fills
 * that set). Chat, mail and shop apps that Jarvis deliberately drives (WhatsApp, Telegram, Gmail, Amazon, Flipkart...) also
 * take UPI payments, so they are exempt from the upi-handler merge only ({@link #EXEMPT_UPI_HANDLERS}); a known entry, a
 * prefix, the heuristic or an owner-added app can never be exempted.
 *
 * <p>Pure: package names in, answers out; the two caches are set from outside. Thread-safe (volatile immutable sets).
 */
public final class NeverRead {
    private NeverRead() {}

    /** Why an app is never read. */
    public enum Kind { BANK, UPI, PASSWORDS, AUTHENTICATOR }

    /**
     * Known packages: package, kind, the name Jarvis says aloud. Only names we are confident of.
     *
     * <p>Not listed because the package name is uncertain (the prefix list, the heuristic or the upi-handler merge covers most
     * of them anyway; confirm on the phone with {@code pm list packages} before adding): PNB ONE ("com.Version1"?), IndusInd
     * IndusMobile ("com.fss.indus"?), Union Bank Vyom ("com.infrasoft.uboi"?), Federal Bank FedMobile ("com.fedmobile"?),
     * Kotak 811's newer app, BHIM Baroda Pay, super.money, NordPass, Enpass, Zoho OneAuth.
     * Amazon Pay lives inside the Amazon shopping app (shop drives it), so it is not a separate package. Airtel Thanks is a
     * general app with a payments bank inside; if it handles UPI pay links it is caught by the merge.
     */
    static final String[][] KNOWN = {
            // UPI and wallets
            {"com.google.android.apps.nbu.paisa.user", "UPI", "Google Pay"},
            {"com.phonepe.app", "UPI", "PhonePe"},
            {"net.one97.paytm", "UPI", "Paytm"},
            {"in.org.npci.upiapp", "UPI", "BHIM"},
            {"com.dreamplug.androidapp", "UPI", "CRED"},
            {"com.mobikwik_new", "UPI", "MobiKwik"},
            {"com.freecharge.android", "UPI", "Freecharge"},
            {"com.sbi.upi", "UPI", "BHIM SBI Pay"},
            {"com.enstage.wibmo.hdfc", "UPI", "PayZapp"},
            {"com.naviapp", "UPI", "Navi"},
            {"com.samsung.android.spay", "UPI", "Samsung Wallet"},
            {"com.google.android.apps.walletnfcrel", "UPI", "Google Wallet"},
            // Banks
            {"com.sbi.lotusintouch", "BANK", "SBI YONO"},
            {"com.sbi.SBIFreedomPlus", "BANK", "SBI YONO Lite"},
            {"com.snapwork.hdfc", "BANK", "HDFC Bank"},
            {"com.csam.icici.bank.imobile", "BANK", "ICICI iMobile"},
            {"com.axis.mobile", "BANK", "Axis Mobile"},
            {"com.msf.kbank.mobile", "BANK", "Kotak"},
            {"com.bankofbaroda.mconnect", "BANK", "bob World"},
            {"com.canarabank.mobility", "BANK", "Canara ai1"},
            {"com.idfcfirstbank.optimus", "BANK", "IDFC FIRST Bank"},
            // Password managers
            {"com.x8bit.bitwarden", "PASSWORDS", "Bitwarden"},
            {"com.agilebits.onepassword", "PASSWORDS", "1Password"},
            {"com.lastpass.lpandroid", "PASSWORDS", "LastPass"},
            {"com.dashlane", "PASSWORDS", "Dashlane"},
            {"keepass2android.keepass2android", "PASSWORDS", "Keepass2Android"},
            {"keepass2android.keepass2android_nonet", "PASSWORDS", "Keepass2Android Offline"},
            {"com.kunzisoft.keepass.free", "PASSWORDS", "KeePassDX"},
            {"com.kunzisoft.keepass.libre", "PASSWORDS", "KeePassDX"},
            {"com.samsung.android.samsungpass", "PASSWORDS", "Samsung Pass"},
            {"proton.android.pass", "PASSWORDS", "Proton Pass"},
            {"com.callpod.android_apps.keeper", "PASSWORDS", "Keeper"},
            // Authenticators
            {"com.google.android.apps.authenticator2", "AUTHENTICATOR", "Google Authenticator"},
            {"com.azure.authenticator", "AUTHENTICATOR", "Microsoft Authenticator"},
            {"com.authy.authy", "AUTHENTICATOR", "Authy"},
            {"com.beemdevelopment.aegis", "AUTHENTICATOR", "Aegis"},
            {"org.fedorahosted.freeotp", "AUTHENTICATOR", "FreeOTP"},
            {"com.duosecurity.duomobile", "AUTHENTICATOR", "Duo Mobile"},
            {"com.twofasapp", "AUTHENTICATOR", "2FAS"},
            {"com.okta.android.auth", "AUTHENTICATOR", "Okta Verify"},
            {"com.bitwarden.authenticator", "AUTHENTICATOR", "Bitwarden Authenticator"}
    };

    /** Package prefixes of a bank, UPI or password publisher: every app of theirs is blocked ("com.sbi." covers all SBI apps). */
    static final String[] PAY_PREFIXES = {"com.sbi.", "com.snapwork.hdfc", "com.csam.icici.", "com.msf.kbank.",
            "in.org.npci.", "com.phonepe.", "net.one97.", "com.bankofbaroda.", "com.canarabank.", "com.idfcfirstbank."};
    static final String[] SECRET_PREFIXES = {"keepass2android.", "com.kunzisoft.keepass", "com.x8bit.", "com.agilebits.",
            "com.lastpass.", "com.authy.", "com.bitwarden.", "proton.android.pass"};

    /** A package segment containing one of these is a password manager or an authenticator. */
    private static final String[] SECRET_WORDS = {"authenticator", "keepass", "password", "bitwarden", "lastpass", "onepassword"};

    /**
     * Apps that handle UPI pay links but are chat, mail or shop apps Jarvis drives on purpose. Exempt from the upi-handler merge
     * only; their PIN screens are still covered by the password-node rule.
     */
    static final Set<String> EXEMPT_UPI_HANDLERS = Collections.unmodifiableSet(new LinkedHashSet<>(java.util.Arrays.asList(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web",
            "org.thoughtcrime.securesms", "com.google.android.gm", "com.microsoft.office.outlook", "com.microsoft.teams",
            "com.instagram.android", "com.facebook.orca", "com.samsung.android.messaging", "com.google.android.apps.messaging",
            "com.android.mms", "com.yahoo.mobile.client.android.mail", "com.samsung.android.email.provider",
            "in.amazon.mShop.android.shopping", "com.flipkart.android", "com.flipkart.shopsy", "com.meesho.supply",
            "com.grofers.customerapp", "com.application.zomato", "in.swiggy.android", "com.Dominos")));

    private static volatile Set<String> upiHandlers = Collections.emptySet();
    private static volatile Set<String> userPackages = Collections.emptySet();

    /**
     * True when Jarvis must never read this app's screen: a bank, UPI or wallet app, a password manager or an authenticator,
     * an app the owner called a payment app, or a non-exempt UPI pay-link handler on this phone. Null or blank: false.
     */
    public static boolean isBlocked(String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return false;
        String p = pkg.trim();
        return isPaymentLike(p) || isSecretKeeper(p) || PayApps.isPaymentApp(p, userPackages);
    }

    /** {@link #isBlocked} for an AccessibilityNodeInfo / event package (a CharSequence that may be null). */
    public static boolean isBlocked(CharSequence pkg) {
        return pkg != null && isBlocked(pkg.toString());
    }

    /**
     * A bank, UPI or wallet app by this list: known, a publisher prefix, or a non-exempt UPI pay-link handler. Payguard adds this
     * to its own payment test, so step-aside covers the same apps (it never gets narrower).
     */
    public static boolean isPaymentLike(String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return false;
        String p = pkg.trim();
        Kind k = kindOf(p);
        if (k == Kind.BANK || k == Kind.UPI) return true;
        for (String prefix : PAY_PREFIXES) if (p.startsWith(prefix)) return true;
        return upiHandlers.contains(p);
    }

    /** A password manager or an authenticator: known, a publisher prefix, or a word in the package name. */
    public static boolean isSecretKeeper(String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return false;
        String p = pkg.trim();
        Kind k = kindOf(p);
        if (k == Kind.PASSWORDS || k == Kind.AUTHENTICATOR) return true;
        for (String prefix : SECRET_PREFIXES) if (p.startsWith(prefix)) return true;
        for (String s : p.toLowerCase(Locale.ROOT).split("\\.")) {
            for (String w : SECRET_WORDS) if (s.contains(w)) return true;
        }
        return false;
    }

    /**
     * Whether one accessibility node's text may be read: never a password field, never a node of a blocked app.
     * {@code nodePkg} may be null (then only the password flag counts).
     */
    public static boolean skipNode(CharSequence nodePkg, boolean isPassword) {
        return isPassword || isBlocked(nodePkg);
    }

    /** The kind of a known package, or null. */
    public static Kind kindOf(String pkg) {
        if (pkg == null) return null;
        for (String[] row : KNOWN) if (row[0].equals(pkg)) return Kind.valueOf(row[1]);
        return null;
    }

    /** The spoken name of a known package, or null. */
    public static String labelOf(String pkg) {
        if (pkg == null) return null;
        for (String[] row : KNOWN) if (row[0].equals(pkg.trim())) return row[2];
        return null;
    }

    /**
     * The UPI pay-link handlers found on the phone, cleaned for the cache: blanks, Jarvis itself and the exempt chat/mail/shop
     * apps dropped. Pure; {@link UpiHandlers} feeds it the PackageManager answer.
     */
    public static Set<String> mergeUpiHandlers(Collection<String> found, String ownPackage) {
        Set<String> out = new LinkedHashSet<>();
        if (found == null) return out;
        for (String f : found) {
            if (f == null || f.trim().isEmpty()) continue;
            String p = f.trim();
            if (p.equals(ownPackage) || EXEMPT_UPI_HANDLERS.contains(p)) continue;
            out.add(p);
        }
        return out;
    }

    /** Replaces the cached UPI pay-link handlers (already merged). */
    public static void setUpiHandlers(Set<String> handlers) {
        upiHandlers = handlers == null ? Collections.emptySet() : Collections.unmodifiableSet(new LinkedHashSet<>(handlers));
    }

    /** Replaces the cached owner-added payment apps (payguard's "that app is a payment app"). */
    public static void setUserPackages(Set<String> pkgs) {
        userPackages = pkgs == null ? Collections.emptySet() : Collections.unmodifiableSet(new LinkedHashSet<>(pkgs));
    }

    /** The cached UPI pay-link handlers, for logs and tests. */
    public static Set<String> upiHandlers() {
        return upiHandlers;
    }
}
