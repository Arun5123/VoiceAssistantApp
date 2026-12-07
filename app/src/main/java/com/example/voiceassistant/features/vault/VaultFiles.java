package com.example.voiceassistant.features.vault;

/** Review S6 seam: the vault folder's files by name, so the key migration runs on the JVM. No method throws. */
interface VaultFiles {

    boolean exists(String name);

    /** The file's bytes, or null when it is missing or can't be read. */
    byte[] read(String name);

    /** Writes a temporary copy, syncs it to disk, then renames it over {@code name}. False on any failure. */
    boolean writeAtomic(String name, byte[] bytes);

    /** Renames {@code from} to {@code to} (replacing {@code to}). False on failure. */
    boolean rename(String from, String to);

    /** True when the file is gone (or never existed). */
    boolean delete(String name);
}
