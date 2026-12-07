package com.example.voiceassistant.features.perms;

/**
 * Pure helpers for the colon-separated lists Android keeps in Settings.Secure (enabled accessibility services, enabled
 * notification listeners). Jarvis only ever ADDS its own entry: other apps' entries are kept exactly as they were.
 */
public final class SecureList {
    private SecureList() {}

    /** The short form of "pkg/pkg.Cls" is "pkg/.Cls"; Android may store either. Anything else comes back unchanged. */
    public static String shortForm(String component) {
        if (component == null) return "";
        int slash = component.indexOf('/');
        if (slash <= 0) return component;
        String pkg = component.substring(0, slash);
        String cls = component.substring(slash + 1);
        if (cls.startsWith(pkg + ".")) return pkg + "/" + cls.substring(pkg.length());
        return component;
    }

    /** True when the list already holds the component, in its full or short form. */
    public static boolean contains(String existing, String component) {
        if (existing == null || component == null || component.isEmpty()) return false;
        String full = component;
        String shortName = shortForm(component);
        for (String entry : existing.split(":")) {
            String e = entry.trim();
            if (e.equals(full) || e.equals(shortName) || shortForm(e).equals(shortName)) return true;
        }
        return false;
    }

    /** The list with the component added once at the end; null, empty or blank input gives just the component. */
    public static String merge(String existing, String component) {
        if (component == null || component.isEmpty()) return existing == null ? "" : existing;
        if (existing == null || existing.trim().isEmpty() || existing.trim().equals("null")) return component;
        if (contains(existing, component)) return existing;
        String base = existing;
        while (base.endsWith(":")) base = base.substring(0, base.length() - 1);
        return base.isEmpty() ? component : base + ":" + component;
    }
}
