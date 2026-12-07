package com.example.voiceassistant.features.phonehealth;

/** A file in shared storage (Downloads, WhatsApp media) as MediaStore lists it. */
final class MediaFile {
    /** content:// uri as a string (the key for the bin and the delete request). */
    final String uri;
    final String name;
    /** Folder relative to the storage root, e.g. "Download/" or "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/". */
    final String folder;
    final long size;
    final long modifiedMs;
    /** Content fingerprint for duplicate checks (filled in only for same-size candidates), or null. */
    String fingerprint;

    MediaFile(String uri, String name, String folder, long size, long modifiedMs) {
        this.uri = uri;
        this.name = name == null ? "" : name;
        this.folder = folder == null ? "" : folder;
        this.size = size;
        this.modifiedMs = modifiedMs;
    }

    boolean inDownloads() {
        return folder.toLowerCase(java.util.Locale.ROOT).startsWith("download/");
    }

    boolean inWhatsApp() {
        String f = folder.toLowerCase(java.util.Locale.ROOT);
        return f.contains("/whatsapp/media/") || f.startsWith("whatsapp/media/") || f.contains("whatsapp business/media/");
    }
}
